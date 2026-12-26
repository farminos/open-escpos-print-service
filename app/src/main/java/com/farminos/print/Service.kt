package com.farminos.print

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.print.PrintAttributes
import android.print.PrintAttributes.Margins
import android.print.PrintAttributes.Resolution
import android.print.PrintJobInfo
import android.print.PrinterCapabilitiesInfo
import android.print.PrinterId
import android.print.PrinterInfo
import android.printservice.PrintJob
import android.printservice.PrintService
import android.printservice.PrinterDiscoverySession
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.farminos.print.driver.useDriver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import kotlin.use

data class Printer(
    val uuid: String,
    val address: String,
    val name: String,
)

class OpenEscPosPrinterDiscoverySession(
    private val context: OpenEscPosPrintService,
) : PrinterDiscoverySession() {
    private val scope = CoroutineScope(Dispatchers.Main)
    private var job: Job? = null

    private suspend fun settingsObserver() {
        context.settingsDataStore.data
            .map { settings ->
                val oldIds = printers.map { it.id }
                val newPrinters = listPrinters(settings)
                val newPrinterIds = newPrinters.map { it.info.id }
                // remove no longer present printers
                oldIds.forEach {
                    if (!newPrinterIds.contains(it)) {
                        context.printersMap.remove(it)
                        removePrinters(listOf(it))
                    }
                }
                // add or update printers
                newPrinters.forEach {
                    context.printersMap[it.info.id] = it
                    addPrinters(listOf(it.info))
                }
            }.collect()
    }

    override fun onStartPrinterDiscovery(priorityList: MutableList<PrinterId>) {
        job =
            scope.launch {
                settingsObserver()
            }
    }

    private fun listBluetoothPrinters(settings: Settings): List<PrinterWithSettingsAndInfo> {
        val allowed =
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) ||
                ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        if (!allowed) {
            return listOf()
        }
        val bluetoothAdapter = ContextCompat.getSystemService(context, BluetoothManager::class.java)?.adapter ?: return listOf()
        val printers =
            settings.printersMap
                .filterValues { it.enabled && it.`interface` == Interface.BLUETOOTH }
                .mapNotNull { (uuid, printerSettings) ->
                    val id = context.generatePrinterId(uuid)
                    val btPrinter = bluetoothAdapter.bondedDevices.find { it.address == uuid } ?: return@mapNotNull null
                    val address = btPrinter.address
                    val name = btPrinter.name
                    PrinterWithSettingsAndInfo(
                        printer = Printer(uuid = uuid, address = address, name = name),
                        settings = printerSettings,
                        info = buildPrinterInfo(id, name, printerSettings),
                        isDefault = uuid == settings.defaultPrinter,
                    )
                }
        return printers
    }

    private fun listUsbPrinters(settings: Settings): List<PrinterWithSettingsAndInfo> {
        return iterateUsbPrinters(context)
            .mapNotNull {
                val usbId = "%04x:%04x".format(it.vendorId, it.productId)
                val printerSettings = settings.printersMap[usbId] ?: return@mapNotNull null
                if (printerSettings.`interface` != Interface.USB) {
                    return@mapNotNull null
                }
                val name = printerSettings.name
                val id = context.generatePrinterId(usbId)
                return@mapNotNull PrinterWithSettingsAndInfo(
                    printer = Printer(uuid = usbId, address = usbId, name = name),
                    settings = printerSettings,
                    info = buildPrinterInfo(id, name, printerSettings),
                    isDefault = usbId == settings.defaultPrinter,
                )
            }.toList()
    }

    private fun listNetworkPrinters(settings: Settings): List<PrinterWithSettingsAndInfo> {
        val printers =
            settings.printersMap
                .filterValues { it.enabled && it.`interface` == Interface.TCP_IP }
                .mapNotNull { (uuid, printerSettings) ->
                    val id = context.generatePrinterId(uuid)
                    val address = uuid
                    val name = printerSettings.name
                    PrinterWithSettingsAndInfo(
                        printer = Printer(uuid = uuid, address = address, name = name),
                        settings = printerSettings,
                        info = buildPrinterInfo(id, name, printerSettings),
                        isDefault = uuid == settings.defaultPrinter,
                    )
                }
        return printers
    }

    private fun listPrinters(settings: Settings): List<PrinterWithSettingsAndInfo> =
        (listBluetoothPrinters(settings) + listUsbPrinters(settings) + listNetworkPrinters(settings)).sortedBy {
            if (it.isDefault) 0 else 1
        }

    override fun onStopPrinterDiscovery() {
        job?.cancel("Printer discovery stopped")
    }

    override fun onValidatePrinters(printerIds: MutableList<PrinterId>) {}

    override fun onStartPrinterStateTracking(printerId: PrinterId) {}

    override fun onStopPrinterStateTracking(printerId: PrinterId) {}

    override fun onDestroy() {}
}

data class PrinterWithSettingsAndInfo(
    val printer: Printer,
    val settings: PrinterSettings,
    val info: PrinterInfo,
    val isDefault: Boolean,
)

fun buildPrinterInfo(
    id: PrinterId,
    name: String,
    settings: PrinterSettings,
): PrinterInfo {
    val dpi = settings.dpi.coerceAtLeast(1)
    val width = settings.width.coerceAtLeast(0.1f)
    val height = settings.height.coerceAtLeast(0.1f)
    val df = DecimalFormat("#.#")
    val mediaSizeLabel = "${df.format(width)}x${df.format(height)}cm"
    return PrinterInfo
        .Builder(id, if (name == "") "no name" else name, PrinterInfo.STATUS_IDLE)
        .setCapabilities(
            PrinterCapabilitiesInfo
                .Builder(id)
                .addMediaSize(
                    PrintAttributes.MediaSize(
                        mediaSizeLabel,
                        mediaSizeLabel,
                        cmToMils(width),
                        cmToMils(height),
                    ),
                    true,
                ).addResolution(
                    Resolution("${dpi}dpi", "${dpi}dpi", dpi, dpi),
                    true,
                ).setColorModes(
                    PrintAttributes.COLOR_MODE_MONOCHROME,
                    PrintAttributes.COLOR_MODE_MONOCHROME,
                ).setMinMargins(
                    Margins(
                        cmToMils(settings.marginLeft),
                        cmToMils(settings.marginTop),
                        cmToMils(settings.marginRight),
                        cmToMils(settings.marginBottom),
                    ),
                ).build(),
        ).build()
}

class OpenEscPosPrintService : PrintService() {
    val printersMap: MutableMap<PrinterId, PrinterWithSettingsAndInfo> = mutableMapOf()
    private lateinit var session: OpenEscPosPrinterDiscoverySession
    private val serviceScope =
        CoroutineScope(
            Dispatchers.IO,
        )

    override fun onCreatePrinterDiscoverySession(): PrinterDiscoverySession {
        session = OpenEscPosPrinterDiscoverySession(this)
        return session
    }

    override fun onPrintJobQueued(printJob: PrintJob) {
        // TODO: actual queue
        serviceScope.launch {
            try {
                withContext(Dispatchers.Main) {
                    printJob.start()
                }
                val info =
                    withContext(Dispatchers.Main) {
                        printJob.info
                    }
                val document =
                    withContext(Dispatchers.Main) {
                        printJob.document.data
                    }
                printDocument(info, document)
                withContext(Dispatchers.Main) {
                    printJob.complete()
                }
            } catch (exception: Exception) {
                withContext(Dispatchers.Main) {
                    printJob.fail(exception.message)
                }
            }
        }
    }

    private fun printDocument(
        info: PrintJobInfo,
        document: ParcelFileDescriptor?,
    ) {
        require(document != null) { "No document found" }
        val printerId = info.printerId
        val printer = printersMap[printerId] ?: throw Exception("No printer found")
        val mediaSize = info.attributes.mediaSize
        val resolution = info.attributes.resolution
        require(mediaSize != null) { "No media size in print job info" }
        require(resolution != null) { "No resolution in print job info" }
        // copy to make the file seekable
        withTmpFile("doc", null, this@OpenEscPosPrintService.cacheDir).use { tmpFile ->
            copy(document.fileDescriptor, tmpFile.file)
            document.close()
            val fd = ParcelFileDescriptor.open(tmpFile.file, ParcelFileDescriptor.MODE_READ_ONLY)
            // PdfRenderer will take care of closing fd
            PdfRenderer(fd).use { renderer ->
                useDriver(this@OpenEscPosPrintService, printer.printer.uuid, printer.settings) {
                    for (i in 0 until info.copies) {
                        it.printDocument(renderer)
                    }
                }
            }
        }
    }

    override fun onRequestCancelPrintJob(printJob: PrintJob?) {
        // TODO: remove from queue or cancel if running
        printJob?.cancel()
    }
}
