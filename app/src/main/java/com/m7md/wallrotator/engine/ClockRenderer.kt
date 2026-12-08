package com.m7md.wallrotator.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Typeface
import com.m7md.wallrotator.core.model.ClockFontStyle
import com.m7md.wallrotator.core.model.ClockLayout
import com.m7md.wallrotator.core.model.ClockSettings
import com.m7md.wallrotator.core.model.SecondHandMode
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draws the lock-screen clock on any Canvas (skill §3 + §5).
 * The same instance renders the real wallpaper (WallpaperService.Engine) and the in-app
 * live preview, so what the user designs is exactly what the lock screen shows.
 *
 * All sizes are expressed in "units" = 1% of the shorter screen side, so the clock keeps
 * its proportions on phones, tablets and the small preview.
 *
 * Threading: every caller draws on the main thread, so the reusable Paint objects are safe.
 */
@Singleton
class ClockRenderer @Inject constructor(
    private val fonts: ClockFontProvider,
) {
    private class DigitStyle(
        val typeface: Typeface,
        val font: ClockFontStyle,
        val stretch: Float,
        val scaleX: Float,
        val color: Int,
        val fontBundled: Boolean,
    )

    private val digitPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val railPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bounds = Rect()
    private val longDateFormatters = HashMap<Locale, DateTimeFormatter>()
    private val shortDateFormatters = HashMap<Locale, DateTimeFormatter>()

    /**
     * @param notificationProgress 0 = no notifications, 1 = clock parked at the top at 75% size.
     *        Values slightly outside 0..1 come from spring overshoot and are allowed.
     * @param visibility 0..1 fade used when the device unlocks / locks.
     */
    fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        settings: ClockSettings,
        nowMillis: Long,
        notificationProgress: Float,
        visibility: Float,
    ) {
        if (visibility <= MIN_VISIBLE || width <= 0 || height <= 0) return

        val unit = min(width, height) / 100f
        val progress = notificationProgress.coerceIn(-OVERSHOOT_LIMIT, 1f + OVERSHOOT_LIMIT)
        val baseX = settings.positionX * width
        val baseY = settings.positionY * height
        val parkedY = height * NOTIFICATION_PARK_Y
        val centerY = baseY - (baseY - parkedY).coerceAtLeast(0f) * progress
        val scale = settings.sizeScale * (1f + (ClockSettings.NOTIFICATION_SCALE - 1f) * progress)

        val opacity = (settings.alpha * visibility).coerceIn(0f, 1f)
        val color = withAlpha(settings.color, opacity)
        val accent = withAlpha(ACCENT_COLOR, opacity)
        val shadowAlpha = (SHADOW_ALPHA * opacity).roundToInt()

        val fontBundled = fonts.isBundled(settings.font)
        val widthAxis = if (settings.font.supportsWidthAxis) {
            (ClockFontProvider.DEFAULT_WIDTH_AXIS / settings.stretch)
                .coerceIn(ClockFontProvider.MIN_WIDTH_AXIS.toFloat(), ClockFontProvider.MAX_WIDTH_AXIS.toFloat())
        } else {
            ClockFontProvider.DEFAULT_WIDTH_AXIS
        }
        // Without the real variable font the width axis is emulated with a horizontal squeeze.
        val scaleX = if (settings.font.supportsWidthAxis && !fontBundled) {
            (1f / settings.stretch).coerceIn(MIN_EMULATED_SCALE_X, 1f)
        } else {
            1f
        }
        val style = DigitStyle(
            typeface = fonts.typeface(settings.font, settings.weight, widthAxis),
            font = settings.font,
            stretch = settings.stretch,
            scaleX = scaleX,
            color = color,
            fontBundled = fontBundled,
        )
        val local = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault())

        val save = canvas.save()
        canvas.translate(baseX, centerY)
        canvas.scale(scale, scale)
        when (settings.layout) {
            ClockLayout.HORIZONTAL -> drawHorizontal(canvas, unit, local, settings, style, shadowAlpha)
            ClockLayout.VERTICAL_STACKED -> drawStacked(canvas, unit, local, settings, style, shadowAlpha)
            ClockLayout.ANALOG_CLASSIC -> drawAnalog(canvas, unit, local, nowMillis, settings, style, accent, shadowAlpha, classic = true)
            ClockLayout.ANALOG_MINIMAL -> drawAnalog(canvas, unit, local, nowMillis, settings, style, accent, shadowAlpha, classic = false)
            ClockLayout.DUAL -> drawDual(canvas, unit, nowMillis, local, settings, style, shadowAlpha)
        }
        canvas.restoreToCount(save)
    }

    // ───────────────────────── digital layouts ─────────────────────────

    /** Apple: "9:41" side by side, date above, optional small seconds at the top-right. */
    private fun drawHorizontal(
        canvas: Canvas,
        unit: Float,
        time: ZonedDateTime,
        settings: ClockSettings,
        style: DigitStyle,
        shadowAlpha: Int,
    ) {
        val size = HORIZONTAL_SIZE * unit
        val text = timeText(time, settings.use24Hour, padHour = false)
        val half = digitHalfHeight(style, size) * style.stretch
        drawDigits(canvas, text, 0f, 0f, size, style, shadowAlpha)

        if (settings.showSeconds) {
            val secSize = size * SECONDS_RATIO
            val mainWidth = measure(style, size, text)
            val seconds = twoDigits(time.second)
            val secWidth = measure(style, secSize, seconds)
            val secHalf = digitHalfHeight(style, secSize) * style.stretch
            val x = mainWidth / 2f + unit * 1.4f + secWidth / 2f
            drawDigits(canvas, seconds, x, -half + secHalf, secSize, style, shadowAlpha)
        }
        if (settings.showDate) {
            val dateSize = DATE_SIZE * unit
            drawLabel(canvas, longDate(time), 0f, -half - dateSize * 1.1f, dateSize, style.color, shadowAlpha)
        }
    }

    /** Samsung One UI: hours on top, minutes below, both large. */
    private fun drawStacked(
        canvas: Canvas,
        unit: Float,
        time: ZonedDateTime,
        settings: ClockSettings,
        style: DigitStyle,
        shadowAlpha: Int,
    ) {
        val size = STACKED_SIZE * unit
        val half = digitHalfHeight(style, size) * style.stretch
        val gap = size * STACKED_GAP_RATIO
        val hoursY = -(half + gap / 2f)
        val minutesY = half + gap / 2f
        drawDigits(canvas, hourText(time, settings.use24Hour, padHour = true), 0f, hoursY, size, style, shadowAlpha)
        drawDigits(canvas, twoDigits(time.minute), 0f, minutesY, size, style, shadowAlpha)

        if (settings.showSeconds) {
            val secSize = size * SECONDS_RATIO
            val secHalf = digitHalfHeight(style, secSize) * style.stretch
            drawDigits(canvas, twoDigits(time.second), 0f, minutesY + half + unit * 2f + secHalf, secSize, style, shadowAlpha)
        }
        if (settings.showDate) {
            val dateSize = DATE_SIZE * unit
            drawLabel(canvas, longDate(time), 0f, hoursY - half - dateSize * 1.1f, dateSize, style.color, shadowAlpha)
        }
    }

    /** Two time zones side by side with city labels. */
    private fun drawDual(
        canvas: Canvas,
        unit: Float,
        nowMillis: Long,
        local: ZonedDateTime,
        settings: ClockSettings,
        style: DigitStyle,
        shadowAlpha: Int,
    ) {
        val secondaryZone = zoneOrDefault(settings.secondaryZoneId)
        val other = Instant.ofEpochMilli(nowMillis).atZone(secondaryZone)
        val size = DUAL_SIZE * unit
        val half = digitHalfHeight(style, size) * style.stretch
        val column = DUAL_COLUMN * unit
        val labelSize = DUAL_LABEL_SIZE * unit

        drawLabel(canvas, cityName(local.zone), -column, -half - labelSize * 1.2f, labelSize, style.color, shadowAlpha)
        drawLabel(canvas, cityName(secondaryZone), column, -half - labelSize * 1.2f, labelSize, style.color, shadowAlpha)
        drawDigits(canvas, timeText(local, settings.use24Hour, padHour = false), -column, 0f, size, style, shadowAlpha)
        drawDigits(canvas, timeText(other, settings.use24Hour, padHour = false), column, 0f, size, style, shadowAlpha)

        val dayDelta = other.toLocalDate().toEpochDay() - local.toLocalDate().toEpochDay()
        if (dayDelta != 0L) {
            val marker = if (dayDelta > 0) "+$dayDelta" else dayDelta.toString()
            drawLabel(canvas, marker, column, half + labelSize * 1.6f, labelSize, style.color, shadowAlpha)
        }

        linePaint.strokeWidth = unit * 0.3f
        linePaint.color = withAlpha(style.color, SEPARATOR_ALPHA)
        linePaint.clearShadowLayer()
        canvas.drawLine(0f, -half - labelSize, 0f, half, linePaint)

        if (settings.showDate) {
            val dateSize = DATE_SIZE * unit
            drawLabel(canvas, longDate(local), 0f, -half - labelSize * 2.6f - dateSize, dateSize, style.color, shadowAlpha)
        }
    }

    // ───────────────────────── analog layouts ─────────────────────────

    private fun drawAnalog(
        canvas: Canvas,
        unit: Float,
        time: ZonedDateTime,
        nowMillis: Long,
        settings: ClockSettings,
        style: DigitStyle,
        accent: Int,
        shadowAlpha: Int,
        classic: Boolean,
    ) {
        val radius = (if (classic) CLASSIC_RADIUS else MINIMAL_RADIUS) * unit
        linePaint.setShadowLayer(unit * 0.5f, 0f, unit * 0.2f, Color.argb(shadowAlpha, 0, 0, 0))

        if (classic) {
            linePaint.color = withAlpha(style.color, RING_ALPHA)
            linePaint.strokeWidth = unit * 0.45f
            canvas.drawCircle(0f, 0f, radius, linePaint)
            for (i in 0 until 60) {
                val major = i % 5 == 0
                linePaint.strokeWidth = if (major) unit * 0.9f else unit * 0.35f
                linePaint.color = if (major) style.color else withAlpha(style.color, MINOR_TICK_ALPHA)
                val inner = if (major) radius * 0.86f else radius * 0.92f
                canvas.save()
                canvas.rotate(i * 6f, 0f, 0f)
                canvas.drawLine(0f, -radius * 0.97f, 0f, -inner, linePaint)
                canvas.restore()
            }
            val numeralSize = radius * NUMERAL_RATIO
            for (n in 1..12) {
                val angle = Math.toRadians(n * 30.0)
                val x = (sin(angle) * radius * NUMERAL_RADIUS).toFloat()
                val y = (-cos(angle) * radius * NUMERAL_RADIUS).toFloat()
                drawDigits(canvas, n.toString(), x, y, numeralSize, style, shadowAlpha)
            }
        } else {
            for (i in 0 until 12) {
                val quarter = i % 3 == 0
                linePaint.strokeWidth = if (quarter) unit * 1.5f else unit * 0.8f
                linePaint.color = style.color
                canvas.save()
                canvas.rotate(i * 30f, 0f, 0f)
                canvas.drawLine(0f, -radius, 0f, -radius * (if (quarter) 0.82f else 0.9f), linePaint)
                canvas.restore()
            }
        }

        if (settings.showDate) {
            val dateSize = DATE_SIZE * unit
            drawLabel(canvas, shortDate(time), 0f, radius + dateSize * 1.8f, dateSize, style.color, shadowAlpha)
        }

        // skill §5 angle formulas
        val seconds = time.second
        val millis = (nowMillis % 1000L).toFloat()
        val secondAngle = when (settings.secondHand) {
            SecondHandMode.SWEEP -> (seconds + millis / 1000f) * 6f
            SecondHandMode.TICK -> seconds * 6f
        }
        val minuteAngle = (time.minute + seconds / 60f) * 6f
        val hourAngle = ((time.hour % 12) + time.minute / 60f) * 30f

        val handScale = if (classic) 1f else MINIMAL_HAND_SCALE
        drawHand(canvas, hourAngle, radius * 0.52f, radius * 0.08f, unit * 1.9f * handScale, style.color)
        drawHand(canvas, minuteAngle, radius * 0.80f, radius * 0.08f, unit * 1.3f * handScale, style.color)
        if (settings.showSeconds) {
            drawHand(canvas, secondAngle, radius * 0.90f, radius * 0.20f, unit * 0.45f, accent)
        }
        linePaint.clearShadowLayer()

        fillPaint.color = style.color
        canvas.drawCircle(0f, 0f, unit * 1.4f, fillPaint)
        fillPaint.color = if (settings.showSeconds) accent else style.color
        canvas.drawCircle(0f, 0f, unit * 0.65f, fillPaint)
    }

    /** canvas.save() → rotate(angle, cx, cy) → draw → restore(), exactly as skill §5 requires. */
    private fun drawHand(canvas: Canvas, angle: Float, length: Float, tail: Float, width: Float, color: Int) {
        linePaint.strokeWidth = width
        linePaint.color = color
        canvas.save()
        canvas.rotate(angle, 0f, 0f)
        canvas.drawLine(0f, tail, 0f, -length, linePaint)
        canvas.restore()
    }

    // ───────────────────────── text ─────────────────────────

    /**
     * Draws [text] centered at (x, centerY), stretched vertically by style.stretch
     * (Dynamic Stretch). Rails = outlined double line; Stencil without its font = cut band.
     */
    private fun drawDigits(
        canvas: Canvas,
        text: String,
        x: Float,
        centerY: Float,
        size: Float,
        style: DigitStyle,
        shadowAlpha: Int,
    ) {
        prepareDigitPaint(style, size)
        digitPaint.getTextBounds(REFERENCE_DIGIT, 0, REFERENCE_DIGIT.length, bounds)
        val baseline = centerY - bounds.exactCenterY()

        val save = canvas.save()
        canvas.scale(1f, style.stretch, x, centerY)
        when {
            style.font.outlined -> drawRails(canvas, text, x, centerY, baseline, size, style)
            style.font == ClockFontStyle.STENCIL && !style.fontBundled ->
                drawStencilFallback(canvas, text, x, centerY, baseline, size, style, shadowAlpha)
            else -> {
                digitPaint.setShadowLayer(size * 0.04f, 0f, size * 0.015f, Color.argb(shadowAlpha, 0, 0, 0))
                canvas.drawText(text, x, baseline, digitPaint)
                digitPaint.clearShadowLayer()
            }
        }
        canvas.restoreToCount(save)
    }

    private fun drawRails(
        canvas: Canvas,
        text: String,
        x: Float,
        centerY: Float,
        baseline: Float,
        size: Float,
        style: DigitStyle,
    ) {
        val width = digitPaint.measureText(text) * style.scaleX
        val layer = canvas.saveLayer(x - width, centerY - size * 1.3f, x + width, centerY + size * 1.3f, null)
        railPaint.set(digitPaint)
        railPaint.style = Paint.Style.STROKE
        railPaint.strokeJoin = Paint.Join.ROUND
        railPaint.strokeWidth = size * RAIL_OUTER
        canvas.drawText(text, x, baseline, railPaint)

        cutPaint.typeface = digitPaint.typeface
        cutPaint.textSize = digitPaint.textSize
        cutPaint.textAlign = digitPaint.textAlign
        cutPaint.textScaleX = digitPaint.textScaleX
        // A thin CLEAR stroke along the outline splits the thick stroke into two parallel rails.
        cutPaint.style = Paint.Style.STROKE
        cutPaint.strokeJoin = Paint.Join.ROUND
        cutPaint.strokeWidth = size * RAIL_INNER
        canvas.drawText(text, x, baseline, cutPaint)
        canvas.restoreToCount(layer)
    }

    private fun drawStencilFallback(
        canvas: Canvas,
        text: String,
        x: Float,
        centerY: Float,
        baseline: Float,
        size: Float,
        style: DigitStyle,
        shadowAlpha: Int,
    ) {
        val width = digitPaint.measureText(text) * style.scaleX
        val layer = canvas.saveLayer(x - width, centerY - size * 1.3f, x + width, centerY + size * 1.3f, null)
        digitPaint.setShadowLayer(size * 0.04f, 0f, size * 0.015f, Color.argb(shadowAlpha, 0, 0, 0))
        canvas.drawText(text, x, baseline, digitPaint)
        digitPaint.clearShadowLayer()
        cutPaint.style = Paint.Style.FILL
        canvas.drawRect(x - width, centerY - size * STENCIL_BAND, x + width, centerY + size * STENCIL_BAND, cutPaint)
        canvas.restoreToCount(layer)
    }

    private fun drawLabel(canvas: Canvas, text: String, x: Float, centerY: Float, size: Float, color: Int, shadowAlpha: Int) {
        labelPaint.textSize = size
        labelPaint.color = color
        labelPaint.setShadowLayer(size * 0.12f, 0f, size * 0.05f, Color.argb(shadowAlpha, 0, 0, 0))
        labelPaint.getTextBounds(text, 0, text.length, bounds)
        canvas.drawText(text, x, centerY - bounds.exactCenterY(), labelPaint)
        labelPaint.clearShadowLayer()
    }

    private fun prepareDigitPaint(style: DigitStyle, size: Float) {
        digitPaint.style = Paint.Style.FILL
        digitPaint.typeface = style.typeface
        digitPaint.textSize = size
        digitPaint.textAlign = Paint.Align.CENTER
        digitPaint.textScaleX = style.scaleX
        digitPaint.color = style.color
    }

    private fun digitHalfHeight(style: DigitStyle, size: Float): Float {
        prepareDigitPaint(style, size)
        digitPaint.getTextBounds(REFERENCE_DIGIT, 0, REFERENCE_DIGIT.length, bounds)
        return bounds.height() / 2f
    }

    private fun measure(style: DigitStyle, size: Float, text: String): Float {
        prepareDigitPaint(style, size)
        return digitPaint.measureText(text) * style.scaleX
    }

    // ───────────────────────── formatting ─────────────────────────

    private fun hourText(time: ZonedDateTime, use24Hour: Boolean, padHour: Boolean): String {
        val hour = if (use24Hour) time.hour else (time.hour % 12).let { if (it == 0) 12 else it }
        return if (use24Hour || padHour) twoDigits(hour) else hour.toString()
    }

    private fun timeText(time: ZonedDateTime, use24Hour: Boolean, padHour: Boolean): String =
        hourText(time, use24Hour, padHour) + ":" + twoDigits(time.minute)

    private fun twoDigits(value: Int): String = if (value < 10) "0$value" else value.toString()

    private fun longDate(time: ZonedDateTime): String {
        val locale = Locale.getDefault()
        val formatter = longDateFormatters.getOrPut(locale) { DateTimeFormatter.ofPattern("EEEE d MMMM", locale) }
        return formatter.format(time)
    }

    private fun shortDate(time: ZonedDateTime): String {
        val locale = Locale.getDefault()
        val formatter = shortDateFormatters.getOrPut(locale) { DateTimeFormatter.ofPattern("EEE d", locale) }
        return formatter.format(time)
    }

    private fun zoneOrDefault(id: String): ZoneId = try {
        ZoneId.of(id)
    } catch (_: DateTimeException) {
        ZoneId.of(ClockSettings.DEFAULT_SECONDARY_ZONE)
    }

    private fun cityName(zone: ZoneId): String =
        zone.id.substringAfterLast('/').replace('_', ' ')

    private fun withAlpha(color: Int, alpha: Float): Int = Color.argb(
        (Color.alpha(color) * alpha).roundToInt().coerceIn(0, 255),
        Color.red(color),
        Color.green(color),
        Color.blue(color),
    )

    private companion object {
        const val MIN_VISIBLE = 0.004f
        const val OVERSHOOT_LIMIT = 0.25f
        /** Where the clock center parks when notifications arrive (fraction of height). */
        const val NOTIFICATION_PARK_Y = 0.12f

        const val ACCENT_COLOR = -0x60f6 // 0xFFFF9F0A — iOS orange second hand
        const val SHADOW_ALPHA = 70
        const val RING_ALPHA = 0.5f
        const val MINOR_TICK_ALPHA = 0.55f
        const val SEPARATOR_ALPHA = 0.35f

        const val HORIZONTAL_SIZE = 24f
        const val STACKED_SIZE = 30f
        const val STACKED_GAP_RATIO = 0.10f
        const val DUAL_SIZE = 13f
        const val DUAL_COLUMN = 22f
        const val DUAL_LABEL_SIZE = 3.4f
        const val DATE_SIZE = 4.4f
        const val SECONDS_RATIO = 0.30f

        const val CLASSIC_RADIUS = 34f
        const val MINIMAL_RADIUS = 30f
        const val NUMERAL_RATIO = 0.19f
        const val NUMERAL_RADIUS = 0.70f
        const val MINIMAL_HAND_SCALE = 1.25f

        const val RAIL_OUTER = 0.085f
        const val RAIL_INNER = 0.028f
        const val STENCIL_BAND = 0.035f
        const val MIN_EMULATED_SCALE_X = 0.55f
        const val REFERENCE_DIGIT = "0"
    }
}
