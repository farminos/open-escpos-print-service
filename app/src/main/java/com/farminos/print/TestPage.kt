package com.farminos.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import kotlin.math.max
import kotlin.math.min

// line thickness and dashes, in printer dots
private const val LINE_WIDTH = 4f
private const val DASH_LENGTH = 16f
private const val DASH_GAP = 8f
private const val EDGE_MARK_WIDTH = 3f

private const val TICK_LENGTH_CM = 0.3f
private const val TEXT_SIZE_CM = 0.35f

private const val EDGE_MARK_COUNT = 3
private const val EDGE_MARK_LENGTH_MM = 2f
private const val EDGE_MARK_SPACING_MM = 2.5f

// position of the marks along the edges, away from the settings text
private const val EDGE_MARKS_X = 0.6f
private const val EDGE_MARKS_Y = 0.75f

fun testPageBitmap(
    settings: PrinterSettings,
    version: String,
): Bitmap {
    val dpi = settings.dpi.coerceAtLeast(1)
    val width = cmToDots(settings.width.coerceAtLeast(0.1f), dpi).coerceAtLeast(1)
    val height = cmToDots(settings.height.coerceAtLeast(0.1f), dpi).coerceAtLeast(1)
    val bitmap = createBitmap(width, height)
    bitmap.eraseColor(Color.WHITE)
    val canvas = Canvas(bitmap)
    val line =
        Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = LINE_WIDTH
        }
    // paper edge, half of the stroke falls outside the bitmap
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), line)

    val left = cmToPixels(settings.marginLeft.coerceAtLeast(0f), dpi).toFloat()
    val top = cmToPixels(settings.marginTop.coerceAtLeast(0f), dpi).toFloat()
    val right = width - cmToPixels(settings.marginRight.coerceAtLeast(0f), dpi).toFloat()
    val bottom = height - cmToPixels(settings.marginBottom.coerceAtLeast(0f), dpi).toFloat()
    // the outer side of the stroke is the margin, without margins it is the paper edge
    val hasMargins = left > 0 || top > 0 || right < width || bottom < height
    if (hasMargins && right > left + LINE_WIDTH && bottom > top + LINE_WIDTH) {
        line.pathEffect = DashPathEffect(floatArrayOf(DASH_LENGTH, DASH_GAP), 0f)
        val inset = LINE_WIDTH / 2
        canvas.drawRect(left + inset, top + inset, right - inset, bottom - inset, line)
    }

    // ruler with a tick every cm, measured from the margins
    line.pathEffect = null
    val tick = cmToPixels(TICK_LENGTH_CM, dpi).toFloat()
    for (cm in 1..pixelsToCm((right - left).toInt(), dpi).toInt()) {
        val x = left + cmToInches(cm.toFloat()) * dpi
        canvas.drawLine(x, top, x, top + tick, line)
    }
    for (cm in 1..pixelsToCm((bottom - top).toInt(), dpi).toInt()) {
        val y = top + cmToInches(cm.toFloat()) * dpi
        canvas.drawLine(left, y, left + tick, y, line)
    }

    drawEdgeMarks(canvas, width, height, left, top, dpi)

    val lines =
        listOfNotNull(
            settings.name.ifBlank { null },
            "version: $version",
            "driver: ${settings.driver}",
            "interface: ${settings.`interface`}",
            "dpi: $dpi",
            "paper: ${settings.width} x ${settings.height} cm",
            "dots: $width x $height",
            "margins (cm):",
            " left ${settings.marginLeft} right ${settings.marginRight}",
            " top ${settings.marginTop} bottom ${settings.marginBottom}",
            "dithering: ${settings.dithering}",
            if (settings.driver == Driver.TSPL) {
                "media: ${settings.tsplMediaType}"
            } else {
                "media: ${if (settings.cut) "label" else "receipt"}"
            },
            if (settings.driver == Driver.TSPL && settings.tsplMediaType != TsplMediaType.CONTINUOUS) {
                "gap: ${settings.tsplGap} cm"
            } else {
                null
            },
            if (settings.driver == Driver.TSPL) "density: ${settings.tsplDensity}" else null,
        )
    val textInset = tick * 2
    val availableWidth = right - left - textInset * 2
    val availableHeight = bottom - top - textInset * 2
    if (availableWidth > 0 && availableHeight > 0) {
        val text =
            Paint().apply {
                typeface = Typeface.MONOSPACE
                textSize = cmToPixels(TEXT_SIZE_CM, dpi).toFloat().coerceAtLeast(1f)
            }
        val maxLineWidth = lines.maxOf { text.measureText(it) }
        val totalTextHeight = text.fontSpacing * lines.size
        var scale = 1f
        if (maxLineWidth > availableWidth) {
            scale = min(scale, availableWidth / maxLineWidth)
        }
        if (totalTextHeight > availableHeight) {
            scale = min(scale, availableHeight / totalTextHeight)
        }
        text.textSize = (text.textSize * scale).coerceAtLeast(1f)
        var y = top + textInset
        for (string in lines) {
            y += text.fontSpacing
            canvas.drawText(string, left + textInset, y, text)
        }
    }
    return bitmap
}

// center the marks inside a 1 cm ruler interval so they stay clear of the cm ticks
private fun edgeMarkStart(
    origin: Float,
    size: Int,
    targetFraction: Float,
    dpi: Int,
    totalSpan: Float,
): Float {
    val mm = cmToInches(0.1f) * dpi
    val cm = cmToInches(1f) * dpi
    val offsetInCm = (cm - totalSpan) / 2
    val clearance = (EDGE_MARK_COUNT + 1) * mm
    val targetCm = ((size * targetFraction - origin) / cm).toInt()
    val maxCm = ((size - origin - offsetInCm - totalSpan - clearance) / cm).toInt()
    val chosenCm = min(targetCm, maxCm).coerceAtLeast(0)
    return (origin + chosenCm * cm + offsetInCm).coerceIn(0f, (size - totalSpan).coerceAtLeast(0f))
}

// steps 1 mm apart from each paper edge, to read how much gets clipped
private fun drawEdgeMarks(
    canvas: Canvas,
    width: Int,
    height: Int,
    left: Float,
    top: Float,
    dpi: Int,
) {
    val mm = cmToInches(0.1f) * dpi
    val totalSpan = ((EDGE_MARK_COUNT - 1) * EDGE_MARK_SPACING_MM + EDGE_MARK_LENGTH_MM) * mm
    val x = edgeMarkStart(left, width, EDGE_MARKS_X, dpi, totalSpan)
    val y = edgeMarkStart(top, height, EDGE_MARKS_Y, dpi, totalSpan)
    val paint =
        Paint().apply {
            strokeWidth = EDGE_MARK_WIDTH
        }
    val clear =
        Paint().apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
    val pad = EDGE_MARK_WIDTH
    val near = max(LINE_WIDTH / 2, mm - pad)
    val far = EDGE_MARK_COUNT * mm + pad
    // clear dashed margin lines behind the marks while keeping the paper border intact
    canvas.drawRect(x - pad, near, x + totalSpan + pad, far, clear)
    canvas.drawRect(x - pad, height - far, x + totalSpan + pad, height - near, clear)
    canvas.drawRect(near, y - pad, far, y + totalSpan + pad, clear)
    canvas.drawRect(width - far, y - pad, width - near, y + totalSpan + pad, clear)

    val length = EDGE_MARK_LENGTH_MM * mm
    for (i in 1..EDGE_MARK_COUNT) {
        val start = (i - 1) * EDGE_MARK_SPACING_MM * mm
        val end = start + length
        val depth = i * mm
        canvas.drawLine(x + start, depth, x + end, depth, paint)
        canvas.drawLine(x + start, height - depth, x + end, height - depth, paint)
        canvas.drawLine(depth, y + start, depth, y + end, paint)
        canvas.drawLine(width - depth, y + start, width - depth, y + end, paint)
    }
}
