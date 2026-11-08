package com.farminos.print.driver

import android.content.Context
import android.util.Base64
import com.farminos.print.BinaryImage
import com.farminos.print.PrinterSettings
import com.farminos.print.writeLine
import java.io.ByteArrayOutputStream
import java.lang.Thread.sleep
import java.util.Locale
import java.util.concurrent.TimeoutException
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

fun bytesToZ64(bitmapData: ByteArray): String {
    val compressed = ByteArrayOutputStream()
    DeflaterOutputStream(
        compressed,
        Deflater(Deflater.DEFAULT_COMPRESSION, false),
    ).use {
        it.write(bitmapData)
    }
    val encoded =
        Base64.encodeToString(
            compressed.toByteArray(),
            Base64.NO_WRAP,
        )
    val crc = crc16Xmodem(encoded.toByteArray())
    val crcHex = "%04X".format(crc)
    return ":Z64:$encoded:$crcHex"
}

private fun crc16Xmodem(data: ByteArray): Int {
    var crc = 0
    for (byte in data) {
        crc = crc xor ((byte.toInt() and 0xFF) shl 8)
        repeat(8) {
            crc =
                if ((crc and 0x8000) != 0) {
                    (crc shl 1) xor 0x1021
                } else {
                    crc shl 1
                }
            crc = crc and 0xFFFF
        }
    }
    return crc
}

data class ZplPrinterStatus(
    val formatsInBuffer: Int,
    val bufferFull: Boolean,
    val paperOut: Boolean,
    val paused: Boolean,
    val headOpen: Boolean,
    val ribbonOut: Boolean,
)

fun parseStatus(response: String): ZplPrinterStatus {
    val lines = response.trim().lines()

    val first = lines[0].trim().split(",")
    val second = lines[1].trim().split(",")

    return ZplPrinterStatus(
        formatsInBuffer = first[4].toInt(),
        bufferFull = first[5] == "1",
        paperOut = first[1] == "1",
        paused = first[2] == "1",
        headOpen = second[2] == "1",
        ribbonOut = second[3] == "1",
    )
}

class ZplDriver(
    context: Context,
    settings: PrinterSettings,
) : PrinterDriver(context, settings) {
    val initialized = false

    fun switchToZpl() {
        socket.writeLine("! U1 setvar \"device.languages\" \"zpl\"")
    }

    fun switchToLabel() {
        socket.writeLine("! U1 setvar \"media.type\" \"label\"")
        socket.writeLine("! U1 setvar \"media.sense_mode\" \"gap\"")
    }

    fun switchToReceipt() {
        socket.writeLine("! U1 setvar \"media.type\" \"journal\"")
        socket.writeLine("! U1 setvar \"media.sense_mode\" \"bar\"")
    }

    private fun getStatus(): ZplPrinterStatus {
        socket.writeLine("! U1 getvar \"device.host_status\"")
        sleep(20)
        val res = socket.readExactly(76)
        val resString = res.toString(Charsets.UTF_8)
        return parseStatus(resString)
    }

    private fun waitUntilReady(timeout: Duration = 10.seconds) {
        val deadline = TimeSource.Monotonic.markNow() + timeout
        do {
            if (deadline.hasPassedNow()) {
                throw TimeoutException("Printer was not ready after $timeout")
            }
            val status = getStatus()
            val ready =
                status.formatsInBuffer <= 1 && // 0 would wait a bit between prints
                    !status.paperOut &&
                    !status.paused &&
                    !status.headOpen &&
                    !status.ribbonOut
        } while (!ready)
    }

    override fun reset() {
        // noop: every label is a self-contained ^XA ... ^XZ format
    }

    override fun cutPaper() {
        // noop: label/gap handling is done by the printer's media settings
    }

    private fun init() {
        if (initialized) {
            return
        }
        // The test printer (Zebra ZQ310) switches back to CPCL when turned off
        switchToZpl()
        if (settings.cut) { // `cut` means media type label
            switchToLabel()
        } else {
            switchToReceipt()
        }
    }

    private fun zplBitmapToBytes(bitmap: BinaryImage): ByteArray {
        val compress = true // TODO: make it configurable?
        val data = bitmap.pack(inverted = true)
        val total = data.size
        val job = ByteArrayOutputStream()
        job.writeLine("^XA")
        job.writeLine("^PW${bitmap.width}")
        job.writeLine("^LL${bitmap.height}")
        job.writeLine("^LH0,0")
        job.writeLine("^POI")
        job.writeLine("^PRA")
        job.writeLine("~SD%.1f".format(Locale.US, settings.zplDensity))
        // GFA sends ASCII data, here we send the raw bytes compressed then base64 encoded
        // GFB sends raw bytes
        // GFC is supposed to send compressed bytes but the compression isn't documented anywhere
        // see https://docs.zebra.com/us/en/printers/software/zpl-pg/c-zpl-zpl-commands/r-zpl-gf.html
        if (compress) {
            val compressed = bytesToZ64(data)
            job.writeLine("^FO0,0^GFA,${compressed.length},$total,${bitmap.bytesPerLine},$compressed")
        } else {
            job.write("^FO0,0^GFB,$total,$total,${bitmap.bytesPerLine},".toByteArray())
            job.write(data)
        }
        job.writeLine("^FS")
        job.writeLine("^PQ1")
        job.writeLine("^XZ")
        return job.toByteArray()
    }

    override fun printBitmap(bitmap: BinaryImage) {
        init()
        socket.write(zplBitmapToBytes(bitmap))
        waitUntilReady()
    }
}
