package com.earstats.app.diagnostics

import android.content.Context
import android.util.Log
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors

object DiagLog {
    private const val MAX_LINES = 160
    private const val MAX_LINE_CHARS = 320
    private const val MAX_EVENTS_BYTES = 64 * 1024
    private const val MAX_CRASH_BYTES = 32 * 1024
    private val timestamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)
    // Device IDs use "bt:mac:…". The "ac" at the end of that prefix is not an octet.
    private val mac = Regex("""(?i)(?<![a-z0-9])(?:(?:[0-9a-f]{2}|xx):){4}([0-9a-f]{2}:[0-9a-f]{2})(?![0-9a-f])""")

    private class Logs(val app: Context) {
        val diagDir = File(app.filesDir, "diag")
        val events = File(diagDir, "events.log")
        val crash = File(diagDir, "crash.log")
    }

    private val writer = Executors.newSingleThreadExecutor { task ->
        Thread(task, "EarStats-Diagnostics").apply { isDaemon = true }
    }
    private val diskLock = Any()
    private val ring = ArrayDeque<String>(MAX_LINES)
    private val pending = ArrayDeque<String>(MAX_LINES)
    private var logs: Logs? = null
    private var flushing = false

    @Synchronized
    fun init(context: Context) {
        if (logs != null) return
        val files = Logs(context.applicationContext)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // The process may exit immediately after delegation. Persist synchronously.
            runCatching {
                val trace = redactSensitive("${now()} [${thread.name}]\n${error.stackTraceToString()}\n")
                synchronized(diskLock) {
                    files.diagDir.mkdirs()
                    appendBounded(files.crash, trace.toByteArray(), MAX_CRASH_BYTES, MAX_CRASH_BYTES)
                }
            }
            runCatching { previous?.uncaughtException(thread, error) }
        }
        synchronized(ring) {
            logs = files
            scheduleFlush(files, restore = true)
        }
    }

    private fun now() = timestamp.format(LocalDateTime.now())

    fun redactSensitive(text: String): String = mac.replace(text, "**:**:**:**:$1")

    fun log(tag: String, message: String) {
        val line = redactSensitive("${now()} [$tag] $message")
            .replace('\r', ' ').replace('\n', ' ').take(MAX_LINE_CHARS).dropLastWhile { it.isHighSurrogate() }
        synchronized(ring) {
            if (ring.size == MAX_LINES) ring.removeFirst()
            ring.addLast(line)
            val files = logs ?: return
            if (pending.size == MAX_LINES) pending.removeFirst()
            pending.addLast(line)
            scheduleFlush(files)
        }
    }

    // Keep a bounded queue and at most one drain task even if disk writes fall behind.
    private fun scheduleFlush(files: Logs, restore: Boolean = false) {
        if (flushing) return
        flushing = true
        writer.execute {
            if (restore) synchronized(diskLock) {
                // App startup logs immediately. Keep events leading up to the preceding crash too.
                val previous = readLog(files.events).lineSequence().filter(String::isNotBlank).toList()
                synchronized(ring) {
                    ring.addAll(0, previous.takeLast(MAX_LINES - ring.size))
                }
            }
            do {
                synchronized(diskLock) {
                    val batch = synchronized(ring) { pending.toList().also { pending.clear() } }
                    runCatching {
                        files.diagDir.mkdirs()
                        val bytes = if (batch.isEmpty()) byteArrayOf()
                        else batch.joinToString("\n", postfix = "\n").toByteArray()
                        appendBounded(files.events, bytes, MAX_EVENTS_BYTES, MAX_EVENTS_BYTES / 2)
                    }.onFailure { Log.w("DiagLog", "Unable to persist diagnostics") }
                }
                val more = synchronized(ring) {
                    flushing = pending.isNotEmpty()
                    flushing
                }
            } while (more)
        }
    }

    private fun Byte.isContinuationByte() = toInt() and 0xC0 == 0x80

    private fun appendBounded(file: File, bytes: ByteArray, limit: Int, retain: Int) {
        if (file.length() + bytes.size <= limit) {
            if (bytes.isNotEmpty()) file.appendBytes(bytes)
            return
        }
        val old = if (file.isFile && bytes.size < retain) file.readBytes() else byteArrayOf()
        file.writeBytes(rollLog(old, bytes, limit, retain))
    }

    internal fun rollLog(old: ByteArray, bytes: ByteArray, limit: Int, retain: Int): ByteArray {
        if (limit == retain && bytes.size > limit) {
            // Preserve the exception header and the first frames of an oversized trace.
            var end = limit - 1
            while (bytes[end].isContinuationByte()) end--
            return bytes.copyOf(end + 1).also { it[end] = '\n'.code.toByte() }
        }
        val combined = old + bytes
        var start = (combined.size - retain).coerceAtLeast(0)
        if (retain < limit) {
            // Do not start an event log in the middle of a record.
            while (start > 0 && start < combined.size && combined[start - 1] != '\n'.code.toByte()) start++
        } else {
            while (start < combined.size && combined[start].isContinuationByte()) start++
        }
        return combined.copyOfRange(start, combined.size)
    }

    internal fun recentLines(maxLines: Int): String = synchronized(ring) {
        ring.takeLast(maxLines.coerceAtLeast(0)).joinToString("\n")
    }

    fun readRecentEvents(context: Context, maxLines: Int = 80): String {
        if (maxLines <= 0) return ""
        return recentLines(maxLines).ifEmpty {
            synchronized(diskLock) {
                readLog(Logs(context.applicationContext).events).trimEnd('\n')
                    .lines().takeLast(maxLines).joinToString("\n")
            }
        }
    }

    private fun readLog(file: File): String = runCatching {
        if (file.isFile) redactSensitive(file.readText()) else ""
    }.getOrDefault("")

    fun readRecentCrash(context: Context, maxChars: Int = 4000): String = synchronized(diskLock) {
        readLog(Logs(context.applicationContext).crash).takeLast(maxChars.coerceAtLeast(0))
            .dropWhile { it.isLowSurrogate() }
    }

    fun hasCrashLog(context: Context): Boolean = runCatching {
        val crash = Logs(context.applicationContext).crash
        crash.isFile && crash.length() > 0
    }.getOrDefault(false)

    fun clearLogs(context: Context) {
        val files = Logs(context.applicationContext)
        // Use the writer's lock order so cleared entries cannot reappear from a pending batch.
        synchronized(diskLock) {
            synchronized(ring) {
                ring.clear()
                pending.clear()
            }
            val exports = File(files.app.cacheDir, "diag_exports").listFiles().orEmpty()
            for (file in listOf(files.events, files.crash) + exports) {
                if (file.isFile && !file.delete()) Log.w("DiagLog", "Unable to clear a diagnostic file")
            }
        }
    }
}
