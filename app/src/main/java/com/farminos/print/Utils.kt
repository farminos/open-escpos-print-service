package com.farminos.print

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

@Throws(IOException::class)
fun decompress(compressed: ByteArray?): String {
    val bufferSize = 32
    val data = ByteArray(bufferSize)
    var bytesRead: Int
    ByteArrayOutputStream().use { outputBytes ->
        ByteArrayInputStream(compressed).use { inputStream ->
            GZIPInputStream(inputStream, bufferSize).use { gis ->
                while (gis.read(data).also { bytesRead = it } != -1) {
                    outputBytes.write(data, 0, bytesRead)
                }
            }
        }
        return String(outputBytes.toByteArray())
    }
}

fun argbToRgbOnWhite(bitmap: Bitmap): Bitmap {
    val result = createBitmap(bitmap.width, bitmap.height)
    val canvas = Canvas(result)
    canvas.drawColor(Color.WHITE)
    canvas.drawBitmap(bitmap, 0f, 0f, null)
    return result
}

fun pdfToBitmaps(
    renderer: PdfRenderer,
    dpi: Int,
    w: Float,
    h: Float,
) = sequence {
    val pageCount = renderer.pageCount
    for (i in 0 until pageCount) {
        val width = cmToPixels(w, dpi)
        val height = cmToPixels(h, dpi)
        val transform = Matrix()
        renderer.openPage(i).use { page ->
            val ratio = width.toFloat() / page.width
            transform.postScale(ratio, ratio)
            val bitmap = createBitmap(width, height)
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
            yield(bitmap)
        }
    }
}

data class Tile(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

fun bitmapTiles(
    bitmap: Bitmap,
    tileWidth: Int,
    tileHeight: Int,
) = sequence {
    for (y in 0 until bitmap.height step tileHeight) {
        for (x in 0 until bitmap.width step tileWidth) {
            val width = min(tileWidth, bitmap.width - x)
            val height = min(tileHeight, bitmap.height - y)
            yield(Tile(x, y, width, height))
        }
    }
}

fun bitmapRegionIsWhite(
    bitmap: Bitmap,
    tile: Tile,
): Boolean {
    val pixels = IntArray(tile.width * tile.height)
    bitmap.getPixels(pixels, 0, tile.width, tile.x, tile.y, tile.width, tile.height)
    for (pixel in pixels) {
        if (pixel != Color.WHITE) {
            return false
        }
    }
    return true
}

fun bitmapLastNonWhiteLine(bitmap: Bitmap): Int {
    var lastNonWhiteLine = 0
    for ((index, line) in bitmapTiles(bitmap, bitmap.width, 1).withIndex()) {
        if (!bitmapRegionIsWhite(bitmap, line)) {
            lastNonWhiteLine = index
        }
    }
    return lastNonWhiteLine
}

fun bitmapCropWhiteEnd(bitmap: Bitmap): Bitmap {
    val lastNonWhiteLine = bitmapLastNonWhiteLine(bitmap)
    val height = lastNonWhiteLine + 1
    if (bitmap.height == height) {
        return bitmap
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, height)
}

class TmpFile(
    val file: File,
) : Closeable {
    override fun close() {
        file.delete()
    }
}

fun withTmpFile(
    prefix: String,
    suffix: String?,
    cacheDir: File,
): TmpFile = TmpFile(File.createTempFile(prefix, suffix, cacheDir))

fun copy(
    from: FileDescriptor,
    to: File,
) {
    FileOutputStream(to).use { outputStream ->
        FileInputStream(from).use { inputStream ->
            inputStream.copyTo(outputStream)
        }
    }
}

fun addMargins(
    bitmap: Bitmap,
    marginLeftPx: Int,
    marginTopPx: Int,
    marginRightPx: Int,
    marginBottomPx: Int,
): Bitmap {
    val result =
        createBitmap(
            marginLeftPx + bitmap.width + marginRightPx,
            marginTopPx + bitmap.height + marginBottomPx,
            bitmap.config ?: Bitmap.Config.ARGB_8888,
        )
    result.eraseColor(Color.WHITE)
    val canvas = Canvas(result)
    canvas.drawBitmap(bitmap, marginLeftPx.toFloat(), marginTopPx.toFloat(), Paint())
    return result
}

private const val INCH = 2.54F

fun cmToMils(cm: Float): Int = ceil(cm / INCH * 1000).roundToInt()

fun cmToPixels(
    cm: Float,
    dpi: Int,
): Int = (cm / INCH * dpi).roundToInt()

fun cmToInches(cm: Float): Float = cm / INCH

fun pixelsToCm(
    pixels: Int,
    dpi: Int,
): Float = pixels.toFloat() / dpi * INCH

fun scaleBitmap(
    bitmap: Bitmap,
    printerSettings: PrinterSettings,
): Bitmap {
    val width = printerSettings.width
    val marginLeft = printerSettings.marginLeft
    val marginTop = printerSettings.marginTop
    val marginRight = printerSettings.marginRight
    val marginBottom = printerSettings.marginBottom
    val dpi = printerSettings.dpi
    val widthPx = cmToPixels(width, dpi)
    val marginLeftPx = cmToPixels(marginLeft, dpi)
    val marginTopPx = cmToPixels(marginTop, dpi)
    val marginRightPx = cmToPixels(marginRight, dpi)
    val marginBottomPx = cmToPixels(marginBottom, dpi)
    val renderWidthPx = widthPx - marginLeftPx - marginRightPx
    val ratio = renderWidthPx.toFloat() / bitmap.width
    val resizedBitmap = bitmap.scale(renderWidthPx, (bitmap.height * ratio).roundToInt())
    return if (marginLeftPx == 0 && marginTopPx == 0 && marginRightPx == 0 && marginBottomPx == 0) {
        resizedBitmap
    } else {
        addMargins(resizedBitmap, marginLeftPx, marginTopPx, marginRightPx, marginBottomPx)
    }
}

fun rotateBitmap(
    bitmap: Bitmap,
    orientation: Int,
): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> {
            matrix.postRotate(90f)
            matrix.postTranslate(bitmap.height.toFloat(), 0f)
        }

        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postScale(-1f, 1f)
            matrix.postTranslate(bitmap.width.toFloat(), 0f)
            matrix.postRotate(90f)
            matrix.postTranslate(bitmap.height.toFloat(), 0f)
        }

        ExifInterface.ORIENTATION_ROTATE_180 -> {
            matrix.postRotate(180f)
            matrix.postTranslate(bitmap.width.toFloat(), bitmap.height.toFloat())
        }

        ExifInterface.ORIENTATION_ROTATE_270 -> {
            matrix.postRotate(270f)
            matrix.postTranslate(0f, bitmap.width.toFloat())
        }

        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postScale(-1f, 1f)
            matrix.postTranslate(bitmap.width.toFloat(), 0f)
            matrix.postRotate(270f)
            matrix.postTranslate(0f, bitmap.width.toFloat())
        }

        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
            matrix.postScale(-1f, 1f)
            matrix.postTranslate(bitmap.width.toFloat(), 0f)
        }

        ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
            matrix.postScale(1f, -1f)
            matrix.postTranslate(0f, bitmap.height.toFloat())
        }
    }
    val rotatedRect = RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
    matrix.mapRect(rotatedRect)
    val newWidth = rotatedRect.width().roundToInt()
    val newHeight = rotatedRect.height().roundToInt()
    return createBitmap(newWidth, newHeight, bitmap.config ?: Bitmap.Config.ARGB_8888).apply {
        val canvas = Canvas(this)
        canvas.concat(matrix)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
    }
}

fun iterateUsbPrinters(context: Context) =
    sequence {
        val usbManager = ContextCompat.getSystemService(context, UsbManager::class.java)
        val usbDevices = usbManager?.getDeviceList()
        usbDevices?.values?.forEach {
            for (i in 0 until it.interfaceCount) {
                val usbDeviceInterface = it.getInterface(i)
                if (usbDeviceInterface.interfaceClass == UsbConstants.USB_CLASS_PRINTER) {
                    yield(it)
                    continue
                }
            }
        }
    }

fun parsePort(value: String): Int {
    val msg = "Invalid port"
    val port =
        try {
            value.toInt(10)
        } catch (e: Exception) {
            throw Exception(msg)
        }
    require(port in 1..65535) { msg }
    return port
}

fun styles(stylesMap: Map<String, String>): String = stylesMap.entries.joinToString("; ") { (key, value) -> "$key: $value" }

fun ByteArrayOutputStream.writeLine(line: String) {
    write(line.toByteArray())
    write("\r\n".toByteArray())
}

fun InputStream.readExactly(n: Int): ByteArray {
    require(n > 0) { "n must be greater than 0" }
    val result = ByteArray(n)
    var offset = 0
    while (offset < n) {
        val count = read(result, offset, n - offset)
        if (count < 0) {
            throw EOFException("Expected $n bytes, but received $offset")
        }
        require(count != 0) { "InputStream.read read 0 bytes" }
        offset += count
    }
    return result
}
