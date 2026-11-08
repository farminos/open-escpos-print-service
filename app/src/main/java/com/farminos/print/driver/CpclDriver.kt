package com.farminos.print.driver

import android.content.Context
import com.farminos.print.BinaryImage
import com.farminos.print.PrinterSettings
import com.farminos.print.cmToPixels
import com.farminos.print.writeLine
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeoutException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class CpclPrinterStatus(
    private val status: Int,
) {
    val isReady: Boolean get() = ((status shr 0) and 0b1) == 0
    val hasPaper: Boolean get() = ((status shr 1) and 0b1) == 0
    val latchIsClosed: Boolean get() = ((status shr 2) and 0b1) == 0
    val batteryLevelIsOk: Boolean get() = ((status shr 3) and 0b1) == 0
    val contrast: Int get() = ((status shr 8) and 0b1111)
    val isReadyToReceiveData: Boolean get() = isReady && hasPaper && latchIsClosed
}

fun cpclBitmapToBytes(
    bitmap: BinaryImage,
    settings: PrinterSettings,
): ByteArray {
    val dpi = settings.dpi
    val horizontalOffset = 0
    val labelHeightCm = settings.height
    val labelHeightMarginCm = 0.15f
    val labelHeightPx = if (settings.cut) cmToPixels(labelHeightCm - labelHeightMarginCm, dpi) else bitmap.height
    val count = 1
    val output = ByteArrayOutputStream()
    output.writeLine("! $horizontalOffset $dpi $dpi $labelHeightPx $count")
    if (!settings.cut) {
        output.writeLine("JOURNAL")
    }
    output.write("CG ${bitmap.bytesPerLine} ${bitmap.height} 0 0 ".toByteArray())
    output.write(bitmap.pack(inverted = true))
    output.writeLine("")
    if (settings.cut) {
        output.writeLine("FORM")
    }
    output.writeLine("PRINT")
    return output.toByteArray()
}

class CpclDriver(
    context: Context,
    settings: PrinterSettings,
) : PrinterDriver(context, settings) {
    override fun reset() {
        // noop
    }

    override fun cutPaper() {
        // noop
    }

    private fun getStatus(): CpclPrinterStatus {
        socket.write(byteArrayOf(0x1b, 0x68))
        return CpclPrinterStatus(socket.read())
    }

    private fun waitUntilReady(timeout: Duration = 10.seconds) {
        val deadline = TimeSource.Monotonic.markNow() + timeout
        do {
            if (deadline.hasPassedNow()) {
                throw TimeoutException("Printer was not ready after $timeout")
            }
            val status = getStatus()
            val ready = status.isReadyToReceiveData
        } while (!ready)
    }

    override fun printBitmap(bitmap: BinaryImage) {
        waitUntilReady()
        socket.write(cpclBitmapToBytes(bitmap, settings))
        // Wait until ready again as the Citizen CMP-30 connected through Bluetooth will cancel the print if the connection is closed
        waitUntilReady()
    }
}
