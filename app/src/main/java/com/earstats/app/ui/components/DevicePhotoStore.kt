package com.earstats.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Persists user-picked device product photos into internal storage (512px max, PNG to keep transparency)
 * and provides a bounded 12 MiB LruCache for smooth carousel scrolling without unbounded memory growth.
 */
object DevicePhotoStore {
    private const val MAX_CACHE_BYTES = 12 * 1024 * 1024
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width * value.height * 4).coerceAtLeast(1)
    }

    fun getCached(path: String?): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        return synchronized(cache) { cache.get(path) }
    }

    fun importFromUri(context: Context, deviceId: String, uri: Uri): String? {
        return runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val maxDim = 512
            var sample = 1
            while (max(bounds.outWidth / sample, bounds.outHeight / sample) > maxDim * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?: return null

            val scale = maxDim.toFloat() / max(raw.width, raw.height).toFloat()
            val finalBmp = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { if (it !== raw) raw.recycle() }
            } else {
                raw
            }

            val dir = File(context.filesDir, "device_photos").apply { mkdirs() }
            val safeId = deviceId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40)
            val file = File(dir, "${safeId}_${System.currentTimeMillis()}.png")
            val compressed = FileOutputStream(file).use { out ->
                finalBmp.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
            if (!compressed) {
                runCatching { file.delete() }
                finalBmp.recycle()
                return null
            }
            synchronized(cache) { cache.put(file.absolutePath, finalBmp.asImageBitmap()) }
            file.absolutePath
        }.getOrNull()
    }

    fun deletePhotoBlocking(path: String?) {
        if (path.isNullOrBlank()) return
        synchronized(cache) { cache.remove(path) }
        runCatching { File(path).takeIf { it.exists() }?.delete() }
    }

    fun deletePhotoAsync(path: String?) {
        if (path.isNullOrBlank()) return
        synchronized(cache) { cache.remove(path) }
        ioScope.launch {
            runCatching { File(path).takeIf { it.exists() }?.delete() }
        }
    }

    suspend fun load(path: String?): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        getCached(path)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val file = File(path)
                if (!file.exists()) return@runCatching null
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()?.also { bmp ->
                    synchronized(cache) { cache.put(path, bmp) }
                }
            }.getOrNull()
        }
    }
}

@Composable
fun rememberDevicePhotoBitmap(photoPath: String?): ImageBitmap? {
    val cached = remember(photoPath) { DevicePhotoStore.getCached(photoPath) }
    val state = produceState<ImageBitmap?>(initialValue = cached, key1 = photoPath) {
        if (photoPath.isNullOrBlank()) {
            value = null
            return@produceState
        }
        val hit = DevicePhotoStore.getCached(photoPath)
        if (hit != null) {
            value = hit
        } else {
            // Clear previous device's bitmap immediately to avoid visual flash while decoding
            value = null
            value = DevicePhotoStore.load(photoPath)
        }
    }
    return state.value
}
