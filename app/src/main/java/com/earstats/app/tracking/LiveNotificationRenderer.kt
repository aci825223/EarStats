package com.earstats.app.tracking

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import com.earstats.app.MainActivity
import com.earstats.app.R
import com.earstats.app.data.ActiveConnectionState
import com.earstats.app.data.DeviceIconKey
import com.earstats.app.data.HeadphoneDevice
import com.earstats.app.data.NotificationVisualizerStyle
import com.earstats.app.data.TimelineSegment
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlin.math.min
import kotlin.math.roundToInt

internal data class LiveNotificationModel(
    val active: ActiveConnectionState,
    val todayWearMs: Long,
    val todayMusicMs: Long,
    val timelineSegments: List<TimelineSegment>,
    val hasRecentTracks: Boolean,
    val earRestProgress: Float,
    val earRestPending: Boolean,
    val richStyle: Boolean,
    val visualizerStyle: NotificationVisualizerStyle = NotificationVisualizerStyle.MOONLIT_TIDE
)

@IdRes
internal fun resolveVisualizerViewId(style: NotificationVisualizerStyle, isPlaying: Boolean): Int =
    when (style) {
        NotificationVisualizerStyle.MOONLIT_TIDE ->
            if (isPlaying) R.id.notif_viz_moonlit_play else R.id.notif_viz_moonlit_idle
        NotificationVisualizerStyle.ETHEREAL_STAFF ->
            if (isPlaying) R.id.notif_viz_staff_play else R.id.notif_viz_staff_idle
        NotificationVisualizerStyle.SILK_NOTES ->
            if (isPlaying) R.id.notif_viz_harp_play else R.id.notif_viz_harp_idle
        NotificationVisualizerStyle.AURORA_VEIL ->
            if (isPlaying) R.id.notif_viz_veil_play else R.id.notif_viz_veil_idle
    }

/**
 * Renders an understated, HyperOS-native frosted-glass persistent notification:
 * - Zero double-icon clutter (omits DecoratedCustomViewStyle so the floating studio headphone IS the sole hero icon)
 * - Zero opaque white circle stickers (headphone floats transparently over the OS glass card with only a whisper contact shadow)
 * - Native system notification TextAppearance so lockscreen, light shade, and dark shade all inherit crisp OEM typography
 * - Zero-CPU native Chronometer ticking live wear duration + slim acoustic tide bar + twin frosted action pills.
 */
internal object LiveNotificationRenderer {
    const val EXTRA_OPEN_RECENT_TRACKS = "open_recent_tracks"
    const val EXTRA_OPEN_DEVICE_ID = "open_device_id"
    const val ACTION_REST_SNOOZE = "com.earstats.app.ACTION_REST_SNOOZE"
    const val ACTION_REST_DISMISS = "com.earstats.app.ACTION_REST_DISMISS"

    private const val COLOR_AMBER = 0xFFF5A623.toInt()

    private val visualizerIds = NotificationVisualizerStyle.entries.flatMap { style ->
        listOf(resolveVisualizerViewId(style, true), resolveVisualizerViewId(style, false))
    }

    fun buildFingerprint(context: Context, model: LiveNotificationModel, nowMs: Long): String {
        val dark = isNightMode(context)
        val a = model.active
        val d = a.device
        val track = a.currentTrack?.takeIf { it.isPlaying && it.title.isNotBlank() }
        val dbBucket = (a.currentEstimatedDb / 3f).roundToInt()
        val minuteBucket = nowMs / 60_000L
        return listOf(
            dark,
            model.richStyle,
            model.visualizerStyle,
            a.isConnected,
            d?.deviceId.orEmpty(),
            d?.displayName.orEmpty(),
            d?.iconKey?.name.orEmpty(),
            d?.customPhotoPath.orEmpty(),
            d?.accentColorHex.orEmpty(),
            a.wearStartTime / 1000L,
            a.batteryPercent ?: -1,
            a.isPlayingMusic,
            track?.title.orEmpty(),
            track?.artist.orEmpty(),
            track?.appLabel.orEmpty(),
            dbBucket,
            model.todayWearMs / 60_000L,
            model.todayMusicMs / 60_000L,
            model.hasRecentTracks,
            (model.earRestProgress * 20f).roundToInt(),
            model.earRestPending,
            minuteBucket
        ).joinToString("|")
    }

    fun build(
        context: Context,
        channelId: String,
        model: LiveNotificationModel,
        nowMs: Long = System.currentTimeMillis()
    ): Notification {
        val openHomeIntent = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(context, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }

        val active = model.active
        val device = active.device
        val isDark = isNightMode(context)
        val accentInt = resolveAccentColor(device, isDark)
        val effectiveAccent = if (model.earRestPending || model.earRestProgress >= 0.85f) COLOR_AMBER else accentInt

        val wearElapsedMs = if (active.isConnected && active.wearStartTime > 0L) {
            (nowMs - active.wearStartTime).coerceAtLeast(0L)
        } else 0L
        val batteryText = active.batteryPercent?.takeIf { it in 0..100 }?.let { "电量 $it%" }
        val dbText = active.currentEstimatedDb.takeIf { it >= 25f }?.roundToInt()?.let { "$it dB" }
        val track = active.currentTrack?.takeIf { it.isPlaying && it.title.isNotBlank() }

        val fallbackTitle = if (active.isConnected && device != null) {
            device.displayName
        } else {
            "耳迹 · 后台监测中"
        }
        val fallbackText = if (active.isConnected) {
            listOfNotNull(
                "本次 ${formatShortDuration(wearElapsedMs)}",
                batteryText,
                "今日 ${formatShortDuration(model.todayWearMs)}"
            ).joinToString(" · ")
        } else {
            "今日佩戴 ${formatShortDuration(model.todayWearMs)} · 听歌 ${formatShortDuration(model.todayMusicMs)}"
        }

        builder
            .setSmallIcon(R.drawable.ic_stat_earstats)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openHomeIntent)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentTitle(fallbackTitle)
            .setContentText(fallbackText)

        if (!model.richStyle) {
            if (active.isConnected && device != null) {
                builder.setLargeIcon(renderFloatingHeadphone(context, device, effectiveAccent, sizePx = 144, subtleGlow = false))
            }
            return builder.build()
        }

        val collapsedArt = renderFloatingHeadphone(
            context = context,
            device = device,
            accentColor = effectiveAccent,
            sizePx = 144,
            subtleGlow = active.isConnected
        )
        val expandedArt = renderFloatingHeadphone(
            context = context,
            device = device,
            accentColor = effectiveAccent,
            sizePx = 176,
            subtleGlow = active.isConnected
        )
        val tideBitmap = renderTideStrip(
            segments = model.timelineSegments,
            accentColor = effectiveAccent,
            nowMs = nowMs
        )

        val chronoBase = SystemClock.elapsedRealtime() - wearElapsedMs

        // --- Collapsed View: Ultra-clean single floating headphone + full name + crisp timer ---
        val collapsed = RemoteViews(context.packageName, R.layout.notification_live_collapsed).apply {
            setImageViewBitmap(R.id.notif_collapsed_art, collapsedArt)
            val selected = resolveVisualizerViewId(model.visualizerStyle, active.isConnected && active.isPlayingMusic)
            // SystemUI can reapply this RemoteViews to an existing notification.
            for (id in visualizerIds) {
                setViewVisibility(id, if (id == selected) View.VISIBLE else View.GONE)
            }
            val showTimer = active.isConnected && device != null
            setViewVisibility(R.id.notif_viz_idle_spacer, if (showTimer) View.GONE else View.VISIBLE)
            setViewVisibility(R.id.notif_collapsed_timer_box, if (showTimer) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.notif_collapsed_timer_label, if (showTimer) View.VISIBLE else View.GONE)
            if (showTimer) {
                setTextViewText(R.id.notif_collapsed_title, device.displayName)
                val sub = when {
                    model.earRestPending -> "听完这首记得歇一歇 · 今日 ${formatShortDuration(model.todayWearMs)}"
                    track != null -> buildString {
                        append("♪ ").append(track.title)
                        if (track.artist.isNotBlank()) append(" · ").append(track.artist)
                    }
                    else -> listOfNotNull(
                        batteryText,
                        dbText,
                        "今日 ${formatShortDuration(model.todayWearMs)}"
                    ).joinToString(" · ")
                }
                setTextViewText(R.id.notif_collapsed_subtitle, sub)
                setChronometer(R.id.notif_collapsed_chronometer, chronoBase, "%s", true)
                setTextViewText(R.id.notif_collapsed_timer_label, "佩戴时长")
            } else {
                setTextViewText(R.id.notif_collapsed_title, "耳迹 · 静默守候中")
                setTextViewText(
                    R.id.notif_collapsed_subtitle,
                    "今日佩戴 ${formatShortDuration(model.todayWearMs)} · 听歌 ${formatShortDuration(model.todayMusicMs)}"
                )
            }
        }

        // --- Expanded View: Floating headphone + full stats + slim tide bar + HyperOS twin glass pills ---
        val openRecentIntent = PendingIntent.getActivity(
            context,
            101,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_RECENT_TRACKS, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val secondaryIntent = if (model.earRestPending) {
            PendingIntent.getService(
                context,
                102,
                Intent(context, HeadphoneMonitorService::class.java).apply { action = ACTION_REST_SNOOZE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else if (device != null && active.isConnected) {
            PendingIntent.getActivity(
                context,
                103,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_OPEN_DEVICE_ID, device.deviceId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            openHomeIntent
        }

        val expanded = RemoteViews(context.packageName, R.layout.notification_live_expanded).apply {
            setImageViewBitmap(R.id.notif_expanded_art, expandedArt)
            setImageViewBitmap(R.id.notif_tide_strip, tideBitmap)

            if (active.isConnected && device != null) {
                setTextViewText(R.id.notif_expanded_device, device.displayName)
                setViewVisibility(R.id.notif_expanded_chronometer, View.VISIBLE)
                setChronometer(R.id.notif_expanded_chronometer, chronoBase, "%s", true)
                val meta = listOfNotNull(
                    batteryText,
                    "今日 ${formatShortDuration(model.todayWearMs)}",
                    "听歌 ${formatShortDuration(model.todayMusicMs)}",
                    dbText
                ).joinToString(" · ")
                setTextViewText(R.id.notif_expanded_summary, meta)
            } else {
                setTextViewText(R.id.notif_expanded_device, "耳迹 · 静默守候中")
                setViewVisibility(R.id.notif_expanded_chronometer, View.GONE)
                setTextViewText(
                    R.id.notif_expanded_summary,
                    "今日佩戴 ${formatShortDuration(model.todayWearMs)} · 听歌 ${formatShortDuration(model.todayMusicMs)}"
                )
            }

            if (track != null) {
                setViewVisibility(R.id.notif_expanded_track, View.VISIBLE)
                val line = buildString {
                    append("♪ ").append(track.title)
                    if (track.artist.isNotBlank()) append(" — ").append(track.artist)
                    if (track.appLabel.isNotBlank()) append(" · ").append(track.appLabel)
                }
                setTextViewText(R.id.notif_expanded_track, line)
            } else if (model.earRestPending) {
                setViewVisibility(R.id.notif_expanded_track, View.VISIBLE)
                setTextViewText(R.id.notif_expanded_track, "听息提醒：当前歌曲播完后记得歇一歇")
            } else {
                setViewVisibility(R.id.notif_expanded_track, View.GONE)
            }

            setTextViewText(R.id.notif_btn_recent, if (model.hasRecentTracks) "刚才那首" else "今日耳迹")
            setOnClickPendingIntent(R.id.notif_btn_recent, if (model.hasRecentTracks) openRecentIntent else openHomeIntent)

            setTextViewText(
                R.id.notif_btn_secondary,
                when {
                    model.earRestPending -> "稍后 15 分钟"
                    active.isConnected && device != null -> "设备详情"
                    else -> "打开耳迹"
                }
            )
            setOnClickPendingIntent(R.id.notif_btn_secondary, secondaryIntent)
        }

        // Deliberately omit DecoratedCustomViewStyle so HyperOS does NOT prepend a duplicate app icon!
        builder
            .setCustomContentView(collapsed)
            .setCustomBigContentView(expanded)
            .setColor(accentInt)

        return builder.build()
    }

    private fun isNightMode(context: Context): Boolean {
        val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiMode == Configuration.UI_MODE_NIGHT_YES
    }

    private fun resolveAccentColor(device: HeadphoneDevice?, isDark: Boolean): Int {
        device?.accentColorHex?.let { hex ->
            runCatching { Color.parseColor(hex) }.getOrNull()?.let { return it }
        }
        val palette = if (isDark) {
            intArrayOf(0xFF47C79B.toInt(), 0xFF6B8AFF.toInt(), 0xFF9F7AEA.toInt(), 0xFF38BDF8.toInt(), 0xFFF59E0B.toInt())
        } else {
            intArrayOf(0xFF2B8A6E.toInt(), 0xFF4C6EF5.toInt(), 0xFF7950F2.toInt(), 0xFF0C8599.toInt(), 0xFFD97706.toInt())
        }
        val id = device?.deviceId ?: return palette[0]
        val idx = (id.hashCode() and 0x7FFFFFFF) % palette.size
        return palette[idx]
    }

    @DrawableRes
    private fun studioDrawableRes(key: DeviceIconKey): Int = when (key) {
        DeviceIconKey.OVER_EAR -> R.drawable.hw_over_ear
        DeviceIconKey.OPEN_EAR_CLIP -> R.drawable.hw_open_ear_clip
        DeviceIconKey.AIRPODS_PRO -> R.drawable.hw_in_ear_stem
        DeviceIconKey.BUDS_CASE -> R.drawable.hw_buds_case
        DeviceIconKey.EARPODS -> R.drawable.hw_wired_earbuds
        DeviceIconKey.USB_C -> R.drawable.hw_usb_dac
        DeviceIconKey.NECKBAND -> R.drawable.hw_neckband
    }

    private fun loadHardwareBitmap(context: Context, device: HeadphoneDevice?, targetPx: Int): Pair<Bitmap?, Boolean> {
        val customPath = device?.customPhotoPath
        if (!customPath.isNullOrBlank()) {
            val f = File(customPath)
            if (f.isFile && f.length() > 0L) {
                val decoded = runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(f.absolutePath, opts)
                    val sample = (min(opts.outWidth, opts.outHeight) / targetPx.coerceAtLeast(1)).coerceAtLeast(1)
                    BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                }.getOrNull()
                if (decoded != null) return decoded to true
            }
        }
        val resId = studioDrawableRes(device?.iconKey ?: DeviceIconKey.BUDS_CASE)
        val decoded = runCatching {
            BitmapFactory.decodeResource(context.resources, resId)
        }.getOrNull()
        return decoded to false
    }

    /**
     * Renders ONLY the clean transparent studio headphone hardware floating directly on the OS glass
     * with a whisper-soft ambient shadow — ZERO opaque white circle sticker!
     */
    private fun renderFloatingHeadphone(
        context: Context,
        device: HeadphoneDevice?,
        accentColor: Int,
        sizePx: Int,
        subtleGlow: Boolean
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Subtle diffused ambient aura (no hard circle edge!)
        if (subtleGlow) {
            paint.shader = RadialGradient(
                cx, cy, sizePx * 0.48f,
                intArrayOf(withAlpha(accentColor, 38), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, sizePx * 0.48f, paint)
            paint.shader = null
        }

        // Whisper contact shadow under hardware base
        paint.shader = RadialGradient(
            cx, cy + sizePx * 0.36f, sizePx * 0.34f,
            intArrayOf(0x30000000, Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.save()
        canvas.scale(1f, 0.28f, cx, cy + sizePx * 0.36f)
        canvas.drawCircle(cx, cy + sizePx * 0.36f, sizePx * 0.34f, paint)
        canvas.restore()
        paint.shader = null

        val (hwBmp, isPhoto) = loadHardwareBitmap(context, device, (sizePx * 0.9f).roundToInt())
        if (hwBmp != null) {
            val inset = sizePx * 0.44f
            val dst = RectF(cx - inset, cy - inset, cx + inset, cy + inset)
            if (isPhoto) {
                canvas.save()
                val clipPath = Path().apply { addRoundRect(dst, sizePx * 0.24f, sizePx * 0.24f, Path.Direction.CW) }
                canvas.clipPath(clipPath)
                val minSide = min(hwBmp.width, hwBmp.height)
                val sx = (hwBmp.width - minSide) / 2
                val sy = (hwBmp.height - minSide) / 2
                canvas.drawBitmap(hwBmp, Rect(sx, sy, sx + minSide, sy + minSide), dst, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.restore()
                if (!hwBmp.isRecycled) hwBmp.recycle()
            } else {
                val scale = min(dst.width() / hwBmp.width.toFloat(), dst.height() / hwBmp.height.toFloat())
                val w = hwBmp.width * scale
                val h = hwBmp.height * scale
                val centered = RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
                canvas.drawBitmap(hwBmp, null, centered, Paint(Paint.FILTER_BITMAP_FLAG))
            }
        }
        return bmp
    }

    /** Ultra-slim neutral-translucent 24h listening tide bar (adapts cleanly to both dark & light glass). */
    private fun renderTideStrip(
        segments: List<TimelineSegment>,
        accentColor: Int,
        nowMs: Long
    ): Bitmap {
        val w = 640
        val h = 28
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val padX = 6f
        val barW = w - padX * 2f
        val barTop = h * 0.34f
        val barBottom = h * 0.66f
        val radius = (barBottom - barTop) / 2f

        // Soft neutral frosted rail
        paint.color = 0x268892A4
        canvas.drawRoundRect(RectF(padX, barTop, padX + barW, barBottom), radius, radius, paint)

        val wearColor = 0x80D2DBE8.toInt()
        for (seg in segments) {
            val x1 = padX + (seg.startHourFraction / 24f).coerceIn(0f, 1f) * barW
            val x2 = padX + (seg.endHourFraction / 24f).coerceIn(0f, 1f) * barW
            val right = maxOf(x2, x1 + 6f).coerceAtMost(padX + barW)
            paint.color = if (seg.isMusic) accentColor else wearColor
            canvas.drawRoundRect(RectF(x1, barTop, right, barBottom), radius, radius, paint)
        }

        // Current time pin
        val local = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
        val px = padX + ((local.hour + local.minute / 60f) / 24f).coerceIn(0f, 1f) * barW
        paint.color = withAlpha(accentColor, 110)
        canvas.drawCircle(px, h / 2f, 9f, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(px, h / 2f, 4.8f, paint)
        return bmp
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (alpha.coerceIn(0, 255) shl 24) or (color and 0x00FFFFFF)

    private fun formatShortDuration(ms: Long): String {
        val totalMin = (ms / 60_000L).coerceAtLeast(0L)
        val h = totalMin / 60L
        val m = totalMin % 60L
        return if (h > 0L) "${h}h ${m}m" else "${m}m"
    }
}
