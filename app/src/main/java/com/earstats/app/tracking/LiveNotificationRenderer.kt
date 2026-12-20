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
import android.graphics.LinearGradient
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
import com.earstats.app.MainActivity
import com.earstats.app.R
import com.earstats.app.data.ActiveConnectionState
import com.earstats.app.data.DeviceIconKey
import com.earstats.app.data.HeadphoneDevice
import com.earstats.app.data.TimelineSegment
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class LiveNotificationModel(
    val active: ActiveConnectionState,
    val todayWearMs: Long,
    val todayMusicMs: Long,
    val timelineSegments: List<TimelineSegment>,
    val hasRecentTracks: Boolean,
    val earRestProgress: Float,
    val earRestPending: Boolean,
    val richStyle: Boolean
)

/**
 * Renders the flagship persistent live notification for EarStats:
 * - Collapsed: floating studio headphone prototype lens + live native Chronometer wear timer + battery/status pill
 * - Expanded: 28-dot luminous acoustic ring encircling the headphone prototype + today's listening tide ribbon
 *   + live playing track strip + quick action pills ("刚才那首" / "设备详情" or "稍后 15 分钟").
 */
internal object LiveNotificationRenderer {
    const val EXTRA_OPEN_RECENT_TRACKS = "open_recent_tracks"
    const val EXTRA_OPEN_DEVICE_ID = "open_device_id"
    const val ACTION_REST_SNOOZE = "com.earstats.app.ACTION_REST_SNOOZE"
    const val ACTION_REST_DISMISS = "com.earstats.app.ACTION_REST_DISMISS"

    private const val COLOR_AMBER = 0xFFF5A623.toInt()
    private const val COLOR_LIVE_GREEN_LIGHT = 0xFF1E9E68.toInt()
    private const val COLOR_LIVE_GREEN_DARK = 0xFF38D399.toInt()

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
            (model.earRestProgress * 28f).roundToInt(),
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

        builder
            .setSmallIcon(R.drawable.ic_stat_earstats)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openHomeIntent)
            .setVisibility(Notification.VISIBILITY_PRIVATE)

        // Safe fallback title/text for lockscreen & standard mode
        val fallbackTitle = if (active.isConnected && device != null) {
            device.displayName
        } else {
            "耳迹 · 后台监测中"
        }
        val fallbackText = if (active.isConnected) {
            val wear = formatShortDuration((nowMs - active.wearStartTime).coerceAtLeast(0L))
            val bat = active.batteryPercent?.takeIf { it in 0..100 }?.let { " · 电量 $it%" }.orEmpty()
            "本次佩戴 $wear$bat · 今日 ${formatShortDuration(model.todayWearMs)}"
        } else {
            "今日佩戴 ${formatShortDuration(model.todayWearMs)} · 听歌 ${formatShortDuration(model.todayMusicMs)}"
        }
        builder.setContentTitle(fallbackTitle).setContentText(fallbackText)

        if (!model.richStyle) {
            return builder.build()
        }

        val isDark = isNightMode(context)
        val accentInt = resolveAccentColor(device, isDark)
        val effectiveRingColor = if (model.earRestPending || model.earRestProgress >= 0.85f) {
            COLOR_AMBER
        } else {
            accentInt
        }
        val musicShare = if (model.todayWearMs > 0L) {
            (model.todayMusicMs.toFloat() / model.todayWearMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val ringFill = when {
            !active.isConnected -> 0f
            model.earRestProgress > 0f -> model.earRestProgress.coerceIn(0.06f, 1f)
            musicShare > 0f -> musicShare.coerceIn(0.08f, 1f)
            else -> 0.25f
        }

        val collapsedArt = renderHeadphoneBadge(
            context = context,
            device = device,
            isConnected = active.isConnected,
            accentColor = effectiveRingColor,
            isDark = isDark,
            sizePx = 144,
            withDotRing = false,
            ringProgress = 0f,
            isPlaying = active.isPlayingMusic
        )
        val expandedArt = renderHeadphoneBadge(
            context = context,
            device = device,
            isConnected = active.isConnected,
            accentColor = effectiveRingColor,
            isDark = isDark,
            sizePx = 216,
            withDotRing = true,
            ringProgress = ringFill,
            isPlaying = active.isPlayingMusic
        )
        val tideBitmap = renderTideStrip(
            segments = model.timelineSegments,
            accentColor = accentInt,
            isDark = isDark,
            nowMs = nowMs
        )

        val wearElapsedMs = if (active.isConnected && active.wearStartTime > 0L) {
            (nowMs - active.wearStartTime).coerceAtLeast(0L)
        } else 0L
        val chronoBase = SystemClock.elapsedRealtime() - wearElapsedMs

        val track = active.currentTrack?.takeIf { it.isPlaying && it.title.isNotBlank() }
        val batteryText = active.batteryPercent?.takeIf { it in 0..100 }?.let { "$it%" }
        val dbText = active.currentEstimatedDb.takeIf { it >= 25f }?.roundToInt()?.let { "$it dB" }

        // --- Collapsed RemoteViews ---
        val collapsed = RemoteViews(context.packageName, R.layout.notification_live_collapsed).apply {
            setImageViewBitmap(R.id.notif_collapsed_art, collapsedArt)
            if (active.isConnected && device != null) {
                setTextViewText(R.id.notif_collapsed_title, device.displayName)
                val pillText = when {
                    model.earRestPending -> "歌毕轻歇"
                    batteryText != null -> "● $batteryText"
                    active.isPlayingMusic -> "● 听歌中"
                    else -> "● 已连接"
                }
                setTextViewText(R.id.notif_collapsed_pill, pillText)
                setTextColor(
                    R.id.notif_collapsed_pill,
                    if (model.earRestPending) COLOR_AMBER
                    else if (isDark) COLOR_LIVE_GREEN_DARK else COLOR_LIVE_GREEN_LIGHT
                )
                setViewVisibility(R.id.notif_collapsed_pill, View.VISIBLE)

                val sub = when {
                    track != null -> buildString {
                        append("♪ ").append(track.title)
                        if (track.artist.isNotBlank()) append(" · ").append(track.artist)
                    }
                    active.isPlayingMusic && !active.activeAppName.isNullOrBlank() ->
                        "♪ 正在播放 · ${active.activeAppName}"
                    else -> listOfNotNull(
                        dbText?.let { "估算 $it" },
                        "今日 ${formatShortDuration(model.todayWearMs)}"
                    ).joinToString(" · ")
                }
                setTextViewText(R.id.notif_collapsed_subtitle, sub)
                setViewVisibility(R.id.notif_collapsed_timer_box, View.VISIBLE)
                setChronometer(R.id.notif_collapsed_chronometer, chronoBase, "%s", true)
                setTextViewText(R.id.notif_collapsed_timer_label, "本次佩戴")
            } else {
                setTextViewText(R.id.notif_collapsed_title, "耳迹 · 待机监测")
                setViewVisibility(R.id.notif_collapsed_pill, View.GONE)
                setTextViewText(
                    R.id.notif_collapsed_subtitle,
                    "今日佩戴 ${formatShortDuration(model.todayWearMs)} · 听歌 ${formatShortDuration(model.todayMusicMs)}"
                )
                setViewVisibility(R.id.notif_collapsed_timer_box, View.GONE)
            }
        }

        // --- Expanded RemoteViews ---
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
                val badge = listOfNotNull(
                    if (model.earRestPending) "即将歇耳" else "LIVE",
                    batteryText
                ).joinToString(" · ")
                setTextViewText(R.id.notif_expanded_badge, badge)
                setTextColor(
                    R.id.notif_expanded_badge,
                    if (model.earRestPending) COLOR_AMBER
                    else if (isDark) COLOR_LIVE_GREEN_DARK else COLOR_LIVE_GREEN_LIGHT
                )
                setViewVisibility(R.id.notif_expanded_chronometer, View.VISIBLE)
                setChronometer(R.id.notif_expanded_chronometer, chronoBase, "%s", true)
                setTextViewText(
                    R.id.notif_expanded_timer_caption,
                    listOfNotNull("本次佩戴", dbText).joinToString(" · ")
                )
            } else {
                setTextViewText(R.id.notif_expanded_device, "耳迹 · 静默守候中")
                setTextViewText(R.id.notif_expanded_badge, "待机")
                setTextColor(R.id.notif_expanded_badge, if (isDark) 0xFFA6B1C4.toInt() else 0xFF556072.toInt())
                setViewVisibility(R.id.notif_expanded_chronometer, View.GONE)
                setTextViewText(R.id.notif_expanded_timer_caption, "戴上耳机自动开始计时")
            }

            setTextViewText(
                R.id.notif_expanded_summary,
                "今日佩戴 ${formatShortDuration(model.todayWearMs)} · 听歌 ${formatShortDuration(model.todayMusicMs)}"
            )

            if (track != null) {
                setViewVisibility(R.id.notif_track_strip, View.VISIBLE)
                val line = if (track.artist.isNotBlank()) "♪  ${track.title} — ${track.artist}" else "♪  ${track.title}"
                setTextViewText(R.id.notif_track_text, line)
                setTextViewText(R.id.notif_track_app, track.appLabel.ifBlank { "" })
            } else {
                setViewVisibility(R.id.notif_track_strip, View.GONE)
            }

            if (model.hasRecentTracks) {
                setViewVisibility(R.id.notif_btn_recent, View.VISIBLE)
                setTextViewText(R.id.notif_btn_recent, "刚才那首")
                setOnClickPendingIntent(R.id.notif_btn_recent, openRecentIntent)
            } else {
                setViewVisibility(R.id.notif_btn_recent, View.VISIBLE)
                setTextViewText(R.id.notif_btn_recent, "今日耳迹")
                setOnClickPendingIntent(R.id.notif_btn_recent, openHomeIntent)
            }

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

        builder
            .setStyle(Notification.DecoratedCustomViewStyle())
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

    private fun renderHeadphoneBadge(
        context: Context,
        device: HeadphoneDevice?,
        isConnected: Boolean,
        accentColor: Int,
        isDark: Boolean,
        sizePx: Int,
        withDotRing: Boolean,
        ringProgress: Float,
        isPlaying: Boolean
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // 1. Subtle frosted glass medallion with radial accent glow
        val lensRadius = if (withDotRing) sizePx * 0.36f else sizePx * 0.45f
        val baseGlowAlpha = if (isConnected) (if (isDark) 62 else 40) else (if (isDark) 22 else 16)
        paint.shader = RadialGradient(
            cx, cy, sizePx * 0.49f,
            intArrayOf(
                withAlpha(accentColor, baseGlowAlpha),
                withAlpha(accentColor, baseGlowAlpha / 3),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, sizePx * 0.49f, paint)
        paint.shader = null

        // Frosted inner glass disc
        paint.style = Paint.Style.FILL
        paint.color = if (isDark) 0x22FFFFFF else 0xC8FFFFFF.toInt()
        canvas.drawCircle(cx, cy, lensRadius, paint)

        // Top-left specular catchlight rim
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = sizePx * 0.012f
        paint.shader = LinearGradient(
            cx - lensRadius, cy - lensRadius, cx + lensRadius, cy + lensRadius,
            intArrayOf(
                if (isDark) 0x66FFFFFF else 0xFFFFFFFF.toInt(),
                withAlpha(accentColor, if (isConnected) 90 else 28),
                if (isDark) 0x18FFFFFF else 0x22000000
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, lensRadius, paint)
        paint.shader = null
        paint.style = Paint.Style.FILL

        // 2. Signature 28-dot luminous acoustic ring (expanded view)
        if (withDotRing) {
            val dotCount = 28
            val ringRadius = sizePx * 0.445f
            val dotRadius = sizePx * 0.019f
            val litCount = if (isConnected) (ringProgress * dotCount).roundToInt().coerceIn(1, dotCount) else 0
            val dimColor = if (isDark) 0x33FFFFFF else 0x2617202C
            for (i in 0 until dotCount) {
                val angle = -PI / 2.0 + (2.0 * PI * i / dotCount)
                val dx = cx + (ringRadius * cos(angle)).toFloat()
                val dy = cy + (ringRadius * sin(angle)).toFloat()
                val lit = i < litCount
                if (lit) {
                    paint.color = withAlpha(accentColor, if (isDark) 82 else 65)
                    canvas.drawCircle(dx, dy, dotRadius * 1.9f, paint)
                    paint.color = accentColor
                    canvas.drawCircle(dx, dy, dotRadius * 1.15f, paint)
                } else {
                    paint.color = dimColor
                    canvas.drawCircle(dx, dy, dotRadius * 0.85f, paint)
                }
            }
        }

        // 3. Soft floating contact shadow under the hardware prototype
        val shadowRect = RectF(
            cx - lensRadius * 0.55f,
            cy + lensRadius * 0.46f,
            cx + lensRadius * 0.55f,
            cy + lensRadius * 0.64f
        )
        paint.color = if (isDark) 0x55000000 else 0x24000000
        canvas.drawOval(shadowRect, paint)

        // 4. Actual worn headphone prototype (user photo or studio product render)
        val (hwBmp, isPhoto) = loadHardwareBitmap(context, device, (lensRadius * 1.7f).roundToInt())
        if (hwBmp != null) {
            val inset = if (isPhoto) lensRadius * 0.86f else lensRadius * 0.78f
            val dst = RectF(cx - inset, cy - inset, cx + inset, cy + inset)
            if (isPhoto) {
                canvas.save()
                val clipPath = Path().apply { addCircle(cx, cy, inset, Path.Direction.CW) }
                canvas.clipPath(clipPath)
                val minSide = min(hwBmp.width, hwBmp.height)
                val sx = (hwBmp.width - minSide) / 2
                val sy = (hwBmp.height - minSide) / 2
                canvas.drawBitmap(hwBmp, Rect(sx, sy, sx + minSide, sy + minSide), dst, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.restore()
            } else {
                val scale = min(dst.width() / hwBmp.width.toFloat(), dst.height() / hwBmp.height.toFloat())
                val w = hwBmp.width * scale
                val h = hwBmp.height * scale
                val centered = RectF(cx - w / 2f, cy - h / 2f - sizePx * 0.015f, cx + w / 2f, cy + h / 2f - sizePx * 0.015f)
                canvas.drawBitmap(hwBmp, null, centered, Paint(Paint.FILTER_BITMAP_FLAG))
            }
            if (!hwBmp.isRecycled && isPhoto) hwBmp.recycle()
        }

        // 5. Live jewel dot at lower-right when connected
        if (isConnected) {
            val jewelX = cx + lensRadius * 0.72f
            val jewelY = cy + lensRadius * 0.72f
            val jr = sizePx * 0.056f
            paint.color = if (isDark) 0xFF151820.toInt() else 0xFFFFFFFF.toInt()
            canvas.drawCircle(jewelX, jewelY, jr * 1.45f, paint)
            paint.color = if (isPlaying) accentColor else (if (isDark) COLOR_LIVE_GREEN_DARK else COLOR_LIVE_GREEN_LIGHT)
            canvas.drawCircle(jewelX, jewelY, jr, paint)
        }

        return bmp
    }

    private fun renderTideStrip(
        segments: List<TimelineSegment>,
        accentColor: Int,
        isDark: Boolean,
        nowMs: Long
    ): Bitmap {
        val w = 640
        val h = 44
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val padX = 10f
        val barW = w - padX * 2f
        val barTop = h * 0.28f
        val barBottom = h * 0.72f
        val radius = (barBottom - barTop) / 2f

        // Background track
        paint.color = if (isDark) 0x22FFFFFF else 0x1617202C
        canvas.drawRoundRect(RectF(padX, barTop, padX + barW, barBottom), radius, radius, paint)

        // Subtle 6h tick marks (06:00, 12:00, 18:00)
        paint.color = if (isDark) 0x2AFFFFFF else 0x2217202C
        for (q in 1..3) {
            val tx = padX + barW * (q / 4f)
            canvas.drawCircle(tx, h / 2f, 2.5f, paint)
        }

        // Draw wear segments first, then glowing music segments on top
        val wearColor = if (isDark) 0x66DCE4F2 else 0x666E7C91
        for (seg in segments) {
            val x1 = padX + (seg.startHourFraction / 24f).coerceIn(0f, 1f) * barW
            val x2 = padX + (seg.endHourFraction / 24f).coerceIn(0f, 1f) * barW
            val right = maxOf(x2, x1 + 6f).coerceAtMost(padX + barW)
            paint.color = if (seg.isMusic) accentColor else wearColor
            canvas.drawRoundRect(RectF(x1, barTop, right, barBottom), radius, radius, paint)
        }

        // Current-time luminous pearl pin
        val local = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
        val hourFrac = (local.hour + local.minute / 60f) / 24f
        val px = padX + hourFrac.coerceIn(0f, 1f) * barW
        paint.color = withAlpha(accentColor, 95)
        canvas.drawCircle(px, h / 2f, 12f, paint)
        paint.color = if (isDark) 0xFFFFFFFF.toInt() else 0xFF141822.toInt()
        canvas.drawCircle(px, h / 2f, 6.2f, paint)
        paint.color = accentColor
        canvas.drawCircle(px, h / 2f, 3.4f, paint)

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
