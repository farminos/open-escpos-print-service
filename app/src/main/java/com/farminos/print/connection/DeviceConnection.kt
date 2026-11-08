package com.farminos.print.connection

import com.farminos.print.readExactly
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream

class EscPosConnectionException(
    errorMessage: String?,
) : Exception(errorMessage)

abstract class DeviceConnection : Closeable {
    protected lateinit var outputStream: OutputStream
    protected lateinit var inputStream: InputStream

    override fun close() {
        try {
            outputStream.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            inputStream.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun read(): Int = inputStream.read()

    fun readExactly(n: Int): ByteArray = inputStream.readExactly(n)

    fun write(bytes: ByteArray) {
        outputStream.write(bytes)
        outputStream.flush()
    }

    fun writeLine(line: String) {
        write("$line\r\n".toByteArray())
    }
}
