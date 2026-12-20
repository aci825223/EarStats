package com.earstats.app.features

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.ColorUtils
import com.earstats.app.R
import com.earstats.app.data.DeviceIconKey
import com.earstats.app.data.HeadphoneDevice
import com.earstats.app.data.MoodSummary
import com.earstats.app.data.MoodType
import com.earstats.app.data.TodaySummary
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

enum class VinylDotState { EMPTY, WEAR, MUSIC }

data class VinylSlotDetail(
    val slotIndex: Int,
    val hour: Int,
    val minute: Int,
    val state: VinylDotState,
    val deviceName: String?,
    val trackTitle: String?,
    val trackArtist: String?
)

data class VinylRecordModel(
    val dateLabel: String,
    val totalWearMs: Long,
    val totalMusicMs: Long,
    val uniqueTrackCount: Int,
    val moodLabel: String,
    val accentColorInt: Int,
    val primaryDevice: HeadphoneDevice?,
    val ringDots: List<List<VinylDotState>>,
    val slots: List<VinylSlotDetail>
)

data class VinylExportOptions(val showDeviceName: Boolean = false, val showTracks: Boolean = false)

// Same stagger and radii as RadialDotMatrixRing. Indexing is ring-major for drawing and hit testing.
internal data class VinylPoint(val x: Float, val y: Float, val start: Double, val end: Double)

internal val vinylRings = run {
    val turns = listOf(32, 38, 44, 48, 54, 60).mapIndexed { ring, count ->
        List(count) { (it + (ring % 2) * 0.5) / count }
    }
    // Each sector ends at the next distinct angle across ALL rings. Short sessions between
    // two dots still leave a mark. Aligned dots share a sector, including at midnight.
    val ends = (turns.flatten().distinct().sorted() + 1.0).zipWithNext().toMap()
    turns.mapIndexed { ring, angles ->
        val radius = 0.555f + 0.08f * ring
        angles.map { turn ->
            val angle = turn * 2 * PI
            VinylPoint(sin(angle).toFloat() * radius, -cos(angle).toFloat() * radius, turn, ends.getValue(turn))
        }
    }
}

private val recordDate = DateTimeFormatter.ofPattern("MMM dd / uuuu", Locale.US)

fun buildVinylRecord(
    today: TodaySummary,
    devices: List<HeadphoneDevice>,
    moodSummary: MoodSummary?,
    accentColorInt: Int,
    date: LocalDate = LocalDate.now()
): VinylRecordModel {
    val zone = ZoneId.systemDefault()
    val midnight = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val dayMs = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - midnight
    fun time(fraction: Double) = midnight + (fraction * dayMs).roundToLong()
    // A Float day fraction can fall a few milliseconds short of a minute boundary.
    // Recover exact whole minutes only when they encode to the same fraction.
    fun segmentTime(fraction: Float): Long {
        val offset = fraction.toDouble() * dayMs
        val minute = (offset / 60_000).roundToLong() * 60_000L
        return midnight + if (minute.toFloat() / dayMs == fraction) minute else offset.roundToLong()
    }
    val byId = devices.associateBy { it.deviceId }
    val wearByDevice = today.todaySessions.groupBy { it.deviceId }
        .mapValues { (_, sessions) -> sessions.sumOf { it.wearMs } }
    val primary = wearByDevice.maxByOrNull { it.value }?.key?.let(byId::get)
        ?: today.activeState.device
        ?: today.timelineSegments.maxByOrNull { it.durationMs }?.let { segment ->
            devices.find { it.displayName == segment.deviceName }
        }

    val tracks = today.todayTracks.filter { it.title.isNotBlank() }.sortedByDescending { it.startTime }
    val unique = tracks.distinctBy { it.title.trim().lowercase() to it.artist.trim().lowercase() }
    val segments = today.timelineSegments.filter { it.startHourFraction < it.endHourFraction }
        .sortedByDescending { it.isMusic }
    val slots = ArrayList<VinylSlotDetail>(276)
    val rings = vinylRings.map { ring ->
        ring.map { point ->
            val segment = segments.firstOrNull {
                it.startHourFraction < point.end.toFloat() && it.endHourFraction > point.start.toFloat()
            }
            val state = when (segment?.isMusic) {
                true -> VinylDotState.MUSIC
                false -> VinylDotState.WEAR
                null -> VinylDotState.EMPTY
            }
            val start = maxOf(time(point.start), segmentTime(segment?.startHourFraction ?: 0f))
            val end = minOf(time(point.end), segmentTime(segment?.endHourFraction ?: 1f))
            val track = if (segment?.isMusic == true) tracks.firstOrNull {
                it.startTime < end && it.endTime > start &&
                    (byId[it.deviceId]?.displayName ?: it.deviceId) == segment.deviceName
            } else null
            val at = Instant.ofEpochMilli(maxOf(start, track?.startTime ?: start)).atZone(zone)
            slots += VinylSlotDetail(slots.size, at.hour, at.minute, state, segment?.deviceName, track?.title, track?.artist)
            state
        }
    }
    return VinylRecordModel(
        recordDate.format(date).uppercase(Locale.US), today.todayWearMs, today.todayMusicMs, unique.size,
        moodSummary?.current?.mood?.label ?: "静听", accentColorInt, primary, rings, slots
    )
}

object VinylPosterExporter {
    private val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)
    private val posterName = Regex("""EarStats-Vinyl-\d{8}-\d{6}\.png""")

    @Synchronized
    fun renderAndSavePoster(context: Context, model: VinylRecordModel, options: VinylExportOptions): File {
        val dir = File(context.cacheDir, "diag_exports")
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) throw IOException("无法创建海报目录")
        val poster = render(context, model, options, 1080)
        try {
            // A second export with different privacy options must never replace an already shared URI.
            var now = LocalDateTime.now()
            var file: File
            do {
                file = File(dir, "EarStats-Vinyl-${timestamp.format(now)}.png")
                now = now.plusSeconds(1)
            } while (!file.createNewFile())
            file.outputStream().use {
                if (!poster.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("无法写入海报")
            }
            dir.listFiles().orEmpty().filter { it != file && it.isFile && posterName.matches(it.name) }
                .sortedByDescending { it.lastModified() }.drop(4).forEach {
                    if (!it.delete() && it.exists()) throw IOException("无法清理过期海报")
                }
            return file
        } finally {
            poster.recycle()
        }
    }

    internal fun render(
        context: Context,
        model: VinylRecordModel,
        options: VinylExportOptions,
        width: Int
    ): Bitmap {
        val image = Bitmap.createBitmap(width, width * 4 / 3, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.scale(width / 1080f, width / 1080f)
        val accent = ColorUtils.blendARGB(model.accentColorInt, Color.WHITE, 0.26f)
        val glow = when (model.moodLabel) {
            MoodType.CALM.label -> 0xFF56D6C8.toInt()
            MoodType.UPBEAT.label -> 0xFFFFA56D.toInt()
            MoodType.NIGHT_OWL.label -> 0xFF9681FF.toInt()
            MoodType.OVERLOAD.label -> 0xFFFB7185.toInt()
            MoodType.FOCUS.label -> 0xFF679EFF.toInt()
            else -> accent
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.shader = LinearGradient(0f, 0f, 700f, 1440f, 0xFF151723.toInt(), 0xFF050608.toInt(), Shader.TileMode.CLAMP)
        canvas.drawPaint(paint)
        paint.shader = RadialGradient(710f, 390f, 820f, ColorUtils.setAlphaComponent(glow, 115), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawPaint(paint)
        canvas.save()
        canvas.translate(540f, 551f)
        paint.shader = RadialGradient(0f, 0f, 452f, 0xFF252736.toInt(), 0xFF0A0B11.toInt(), Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, 0f, 452f, paint)
        paint.shader = SweepGradient(0f, 0f, intArrayOf(0, 0x26FFFFFF, 0, 0, 0x1FFFFFFF, 0, 0), null)
        canvas.drawCircle(0f, 0f, 452f, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f
        paint.color = 0x14FFFFFF
        repeat(60) { canvas.drawCircle(0f, 0f, 210f + it * 4f, paint) }
        paint.color = 0x55FFFFFF
        canvas.drawCircle(0f, 0f, 452f, paint)
        repeat(96) {
            paint.color = if (it % 4 == 0) 0xAAFFFFFF.toInt() else 0x40FFFFFF
            canvas.drawLine(0f, -464f, 0f, if (it % 4 == 0) -479f else -470f, paint)
            canvas.rotate(3.75f)
        }
        paint.style = Paint.Style.FILL
        vinylRings.forEachIndexed { ring, points ->
            points.forEachIndexed { index, point ->
                val state = model.ringDots[ring][index]
                val x = point.x * 450f
                val y = point.y * 450f
                if (state == VinylDotState.MUSIC) {
                    paint.color = ColorUtils.setAlphaComponent(accent, 42)
                    canvas.drawCircle(x, y, 16f, paint)
                }
                paint.color = when (state) {
                    VinylDotState.EMPTY -> 0x38DEDFEB
                    VinylDotState.WEAR -> 0xFFFFC67A.toInt()
                    VinylDotState.MUSIC -> accent
                }
                canvas.drawCircle(x, y, if (state == VinylDotState.EMPTY) 5.2f else 9f, paint)
            }
        }
        paint.shader = RadialGradient(0f, 0f, 218f, ColorUtils.setAlphaComponent(glow, 164), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, 0f, 218f, paint)
        paint.shader = null
        drawDevice(context, canvas, model.primaryDevice, paint)
        canvas.restore()
        drawType(canvas, model, options, accent)
        return image
    }

    private fun drawDevice(context: Context, canvas: Canvas, device: HeadphoneDevice?, paint: Paint) {
        val photo = device?.customPhotoPath?.takeIf { it.isNotBlank() }?.let { BitmapFactory.decodeFile(it) }
        // DeviceIcons.studioDrawableRes is private to the Compose component.
        val studioDrawableRes = when (device?.iconKey ?: DeviceIconKey.OVER_EAR) {
            DeviceIconKey.OVER_EAR -> R.drawable.hw_over_ear
            DeviceIconKey.OPEN_EAR_CLIP -> R.drawable.hw_open_ear_clip
            DeviceIconKey.AIRPODS_PRO -> R.drawable.hw_in_ear_stem
            DeviceIconKey.BUDS_CASE -> R.drawable.hw_buds_case
            DeviceIconKey.EARPODS -> R.drawable.hw_wired_earbuds
            DeviceIconKey.USB_C -> R.drawable.hw_usb_dac
            DeviceIconKey.NECKBAND -> R.drawable.hw_neckband
        }
        val bitmap = photo ?: BitmapFactory.decodeResource(context.resources, studioDrawableRes) ?: return
        canvas.save()
        val scale = if (photo != null) {
            canvas.clipPath(Path().apply { addCircle(0f, 0f, 176f, Path.Direction.CW) })
            352f / minOf(bitmap.width, bitmap.height)
        } else 374f / maxOf(bitmap.width, bitmap.height)
        val w = bitmap.width * scale / 2
        val h = bitmap.height * scale / 2
        paint.alpha = 255
        canvas.drawBitmap(bitmap, null, RectF(-w, -h, w, h), paint)
        canvas.restore()
        bitmap.recycle()
    }

    private fun drawType(canvas: Canvas, model: VinylRecordModel, options: VinylExportOptions, accent: Int) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        val muted = 0xFFB2B4C2.toInt()
        val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        fun line(text: String, y: Float, size: Float, color: Int, spacing: Float = 0f) {
            paint.textSize = size
            paint.color = color
            paint.letterSpacing = spacing
            paint.typeface = if (size > 48f) Typeface.DEFAULT else medium
            val clean = text.replace('\n', ' ').replace('\r', ' ')
            val label = TextUtils.ellipsize(clean, paint, 928f, TextUtils.TruncateAt.END)
            canvas.drawText(label.toString(), 76f, y, paint)
        }
        line(model.dateLabel, 1082f, 27f, accent, 0.13f)
        val minutes = model.totalWearMs / 60_000L
        line(String.format(Locale.US, "%02dh %02dmin  ·  %s", minutes / 60, minutes % 60, model.moodLabel),
            1176f, 76f, Color.WHITE)
        line("今天，有 ${model.uniqueTrackCount} 首歌陪过你。", 1240f, 36f, Color.WHITE)
        val details = buildList {
            if (options.showDeviceName) model.primaryDevice?.displayName?.let { add(it) }
            if (options.showTracks) {
                val songs = model.slots.filter { it.trackTitle != null }
                    .sortedByDescending { it.hour * 60 + it.minute }
                    .distinctBy { it.trackTitle to it.trackArtist }.take(3)
                songs.forEach { add("《${it.trackTitle}》") }
            }
        }
        if (details.isNotEmpty()) line(details.joinToString("  ·  "), 1300f, 28f, muted)
        paint.color = 0x38FFFFFF
        paint.strokeWidth = 1.5f
        canvas.drawLine(76f, 1340f, 1004f, 1340f, paint)
        line("EARSTATS   /   DAILY RECORD", 1394f, 23f, muted, 0.18f)
        paint.color = accent
        repeat(6) { i -> canvas.drawCircle(894f + i * 21f, 1385f, 3f + i * 0.7f, paint) }
    }
}
