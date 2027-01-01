package com.farminos.print

import android.content.Intent
import android.provider.Settings.ACTION_BLUETOOTH_SETTINGS
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.farminos.print.driver.closeDriverUuid
import com.farminos.print.ui.theme.OpenESCPOSPrintServiceTheme

@Composable
fun ExpandableCard(
    header: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
    )

    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(10.dp)
                .animateContentSize(
                    animationSpec =
                        tween(
                            durationMillis = 300,
                            easing = LinearOutSlowInEasing,
                        ),
                ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            open = !open
                        },
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                ) {
                    header()
                }
                IconButton(
                    modifier = Modifier.rotate(rotation),
                    onClick = {
                        open = !open
                    },
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.arrow_drop_down_24px),
                        contentDescription = "drop down arrow",
                    )
                }
            }
            if (open) {
                content()
            }
        }
    }
}

data class Option(
    val value: Int,
    val label: String,
)

@Composable
fun MenuSelect(
    label: String,
    options: Array<Option>,
    selectedValue: Int,
    onSelect: (value: Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedOption = options.find { it.value == selectedValue }

    return Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(label)
                },
                textStyle =
                    TextStyle(
                        textAlign = TextAlign.End,
                    ),
                value = selectedOption?.label ?: "",
                onValueChange = {
                    // noop
                },
                readOnly = true,
                trailingIcon = {
                    Icon(
                        painter = painterResource(id = R.drawable.arrow_drop_down_24px),
                        contentDescription = "expand driver select menu",
                    )
                },
            )
            // This box is rendered on top of the TextField above and catches the clicks as we
            // cannot have clickable TextFields that are not disabled
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .clickable(
                            onClick = {
                                expanded = true
                            },
                        ),
            )
            DropdownMenu(
                modifier = Modifier.align(Alignment.TopEnd),
                expanded = expanded,
                onDismissRequest = {
                    expanded = false
                },
            ) {
                options.forEach {
                    DropdownMenuItem(
                        text = {
                            Text(it.label)
                        },
                        onClick = {
                            onSelect(it.value)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun LabelledSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
fun <T> LabelledTextField(
    label: String,
    suffix: String? = null,
    value: String,
    onValueChange: (T) -> Unit,
    transform: (String) -> T?,
    keyboardType: KeyboardType = KeyboardType.Number,
) {
    var valueState by remember { mutableStateOf(value) }
    OutlinedTextField(
        suffix = {
            if (suffix != null) {
                Text(suffix)
            }
        },
        modifier = Modifier.fillMaxWidth(),
        label = {
            Text(label)
        },
        textStyle =
            TextStyle(
                textAlign = TextAlign.End,
            ),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        value = valueState,
        onValueChange = {
            valueState = it
            val transformed = transform(it)
            if (transformed != null) {
                onValueChange(transformed)
            }
        },
        isError = transform(valueState) == null,
    )
}

@Composable
fun PrinterCard(
    context: PrintActivity,
    uuid: String,
    settings: PrinterSettings,
    defaultPrinterAddress: String,
) {
    ExpandableCard(
        header = {
            Column {
                Text(
                    text = settings.name,
                )
                Text(
                    text = settings.address,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        },
        content = {
            Column {
                LabelledSwitch(
                    label = "Enabled",
                    checked = settings.enabled,
                    onCheckedChange = { enabled ->
                        context.updatePrinterSetting(uuid = uuid) {
                            it.setEnabled(enabled)
                        }
                        if (!enabled && uuid == defaultPrinterAddress) {
                            // disabled printer can't be set as default
                            context.updateDefaultPrinter("")
                        }
                    },
                )
                LabelledSwitch(
                    label = "Default printer",
                    checked = uuid == defaultPrinterAddress,
                    onCheckedChange = { isDefault ->
                        if (isDefault) {
                            // disabled printer can't be set as default
                            context.updatePrinterSetting(uuid = uuid) {
                                it.setEnabled(true)
                            }
                        }
                        context.updateDefaultPrinter(address = if (isDefault) uuid else "")
                    },
                )
                LabelledSwitch(
                    label = "Keep connection alive",
                    checked = settings.keepAlive,
                    onCheckedChange = { keepAlive ->
                        context.updatePrinterSetting(uuid = uuid) {
                            it.setKeepAlive(keepAlive)
                        }
                        if (keepAlive) {
                            return@LabelledSwitch
                        }
                        val app = context.applicationContext as OpenEscPosPrintServiceApplication
                        closeDriverUuid(app, uuid)
                    },
                )
                if (settings.`interface` == Interface.TCP_IP) {
                    LabelledTextField(
                        label = "Name",
                        value = settings.name,
                        transform = { name ->
                            name
                        },
                        onValueChange = { name ->
                            context.updatePrinterSetting(uuid = uuid) {
                                it.setName(name)
                            }
                        },
                        keyboardType = KeyboardType.Text,
                    )
                    LabelledTextField(
                        label = "Address and port",
                        value = settings.address,
                        transform = { address ->
                            address
                        },
                        onValueChange = { address ->
                            context.updatePrinterSetting(uuid = uuid) {
                                it.setAddress(address)
                            }
                        },
                        keyboardType = KeyboardType.Text,
                    )
                }
                Button(
                    onClick = {
                        context.deletePrinterSetting(uuid)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.elevatedButtonColors(),
                ) {
                    Text(text = "Delete this printer")
                }
                Button(
                    onClick = {
                        context.printTestPage(uuid)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.elevatedButtonColors(),
                ) {
                    Text(text = "Print test page")
                }
                MenuSelect(
                    label = "Driver",
                    options =
                        arrayOf(
                            Option(value = Driver.ESC_POS_VALUE, label = "ESC / POS"),
                            Option(value = Driver.CPCL_VALUE, label = "CPCL"),
                            Option(value = Driver.TSPL_VALUE, label = "TSPL"),
                            Option(value = Driver.ZPL_VALUE, label = "ZPL"),
                        ),
                    selectedValue = settings.driverValue,
                    onSelect = { value ->
                        context.updatePrinterSetting(uuid = uuid) {
                            it.setDriverValue(value)
                        }
                    },
                )
                if (settings.driver == Driver.TSPL) {
                    MenuSelect(
                        label = "Media type",
                        options =
                            arrayOf(
                                Option(value = TsplMediaType.GAP_VALUE, label = "Gap"),
                                Option(value = TsplMediaType.BLACK_MARK_VALUE, label = "Black mark"),
                                Option(value = TsplMediaType.CONTINUOUS_VALUE, label = "Continuous"),
                            ),
                        selectedValue = settings.tsplMediaTypeValue,
                        onSelect = { value ->
                            context.updatePrinterSetting(uuid = uuid) {
                                it.setTsplMediaTypeValue(value)
                            }
                        },
                    )
                    if (settings.tsplMediaType != TsplMediaType.CONTINUOUS) {
                        LabelledTextField(
                            label = "Gap / mark",
                            suffix = "cm",
                            value = settings.tsplGap.toString(),
                            transform = { value ->
                                value.toFloatOrNull()
                            },
                            onValueChange = { gap ->
                                context.updatePrinterSetting(uuid = uuid) {
                                    it.setTsplGap(gap)
                                }
                            },
                        )
                    }
                    MenuSelect(
                        label = "Density",
                        options =
                            (1..15)
                                .map { value ->
                                    Option(value = value, label = value.toString())
                                }.toTypedArray(),
                        selectedValue = settings.tsplDensity,
                        onSelect = { value ->
                            context.updatePrinterSetting(uuid = uuid) {
                                it.setTsplDensity(value)
                            }
                        },
                    )
                } else {
                    MenuSelect(
                        label = "Media type",
                        options =
                            arrayOf(
                                Option(value = 0, label = "Receipt"),
                                Option(value = 1, label = "Label"),
                            ),
                        selectedValue = if (settings.cut) 1 else 0,
                        onSelect = { value ->
                            context.updatePrinterSetting(uuid = uuid) {
                                it.setCut(value == 1)
                            }
                        },
                    )
                }
                if (settings.driver == Driver.ZPL) {
                    MenuSelect(
                        label = "Density",
                        options =
                            (0..30)
                                .map { value ->
                                    Option(value = value, label = value.toString())
                                }.toTypedArray(),
                        selectedValue = settings.zplDensity.toInt(),
                        onSelect = { value ->
                            context.updatePrinterSetting(uuid = uuid) {
                                it.setZplDensity(value.toFloat())
                            }
                        },
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Media size")
                LabelledTextField(
                    label = "Width",
                    suffix = "cm",
                    value = settings.width.toString(),
                    transform = { value ->
                        value.toFloatOrNull()
                    },
                    onValueChange = { width ->
                        context.updatePrinterSetting(uuid = uuid) {
                            it.setWidth(width)
                        }
                    },
                )
                LabelledTextField(
                    label = "Height",
                    suffix = "cm",
                    value = settings.height.toString(),
                    transform = { value ->
                        value.toFloatOrNull()
                    },
                    onValueChange = { height ->
                        context.updatePrinterSetting(uuid = uuid) {
                            it.setHeight(height)
                        }
                    },
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Margins")
                LabelledTextField(
                    label = "Left",
                    suffix = "cm",
                    value = settings.marginLeft.toString(),
                    transform = { cm ->
                        cm.toFloatOrNull()
                    },
                    onValueChange = { cm ->
                        context.updatePrinterSetting(uuid = uuid) {
                            it.setMarginLeft(cm)
                        }
                    },
                )
                LabelledTextField(
                    label = "Top",
                    suffix = "cm",
                    value = settings.marginTop.toString(),
                    transform = { cm ->
                        cm.toFloatOrNull()
                    },
                    onValueChange = { cm ->
                        context.updatePrinterSetting(uuid = uuid) {
                            it.setMarginTop(cm)
                        }
                    },
                )
                LabelledTextField(
                    label = "Right",
                    suffix = "cm",
                    value = settings.marginRight.toString(),
                    transform = { cm ->
                        cm.toFloatOrNull()
                    },
                    onValueChange = { cm ->
                        context.updatePrinterSetting(uuid = uuid) {
                            it.setMarginRight(cm)
                        }
                    },
                )
                LabelledTextField(
                    label = "Bottom",
                    suffix = "cm",
                    value = settings.marginBottom.toString(),
                    transform = { cm ->
                        cm.toFloatOrNull()
                    },
                    onValueChange = { cm ->
                        context.updatePrinterSetting(uuid = uuid) {
                            it.setMarginBottom(cm)
                        }
                    },
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Advanced settings")
                MenuSelect(
                    label = "Dithering",
                    options =
                        arrayOf(
                            Option(value = Dithering.NONE_VALUE, label = "None"),
                            Option(value = Dithering.GRADIENT_VALUE, label = "Gradient"),
                            Option(value = Dithering.FLOYD_STEINBERG_VALUE, label = "Floyd-Steinberg"),
                            Option(value = Dithering.ATKINSON_VALUE, label = "Atkinson"),
                        ),
                    selectedValue = settings.ditheringValue,
                    onSelect = { value ->
                        context.updatePrinterSetting(uuid = uuid) {
                            it.setDitheringValue(value)
                        }
                    },
                )
                LabelledTextField(
                    label = "DPI",
                    value = settings.dpi.toString(),
                    transform = { dpi ->
                        dpi.toIntOrNull()
                    },
                    onValueChange = { dpi ->
                        context.updatePrinterSetting(uuid = uuid) {
                            it.setDpi(dpi)
                        }
                    },
                )
                if (settings.driver == Driver.ESC_POS) {
                    LabelledSwitch(
                        label = "Limit command size",
                        checked = settings.escposImageBytesLimitEnabled,
                        onCheckedChange = { escposImageBytesLimitEnabled ->
                            context.updatePrinterSetting(uuid = uuid) {
                                it.setEscposImageBytesLimitEnabled(escposImageBytesLimitEnabled)
                            }
                        },
                    )
                    if (settings.escposImageBytesLimitEnabled) {
                        LabelledTextField(
                            label = "Max command size",
                            suffix = "bytes",
                            value = settings.escposImageBytesLimit.toString(),
                            transform = { value ->
                                value.toIntOrNull()
                            },
                            onValueChange = { limit ->
                                context.updatePrinterSetting(uuid = uuid) {
                                    it.setEscposImageBytesLimit(limit)
                                }
                            },
                        )
                    }
                }
                if (settings.driver == Driver.ESC_POS || settings.driver == Driver.TSPL) {
                    LabelledTextField(
                        label = "Speed limit",
                        suffix = "cm/s",
                        value = settings.speedLimit.toString(),
                        transform = { speedLimit ->
                            speedLimit.toFloatOrNull()
                        },
                        onValueChange = { speedLimit ->
                            context.updatePrinterSetting(uuid = uuid) {
                                it.setSpeedLimit(speedLimit)
                            }
                        },
                    )
                    LabelledTextField(
                        label = "Delay per label",
                        suffix = "s",
                        value = settings.cutDelay.toString(),
                        transform = { cutDelay ->
                            cutDelay.toFloatOrNull()
                        },
                        onValueChange = { cutDelay ->
                            context.updatePrinterSetting(uuid = uuid) {
                                it.setCutDelay(cutDelay)
                            }
                        },
                    )
                }
                LabelledSwitch(
                    label = "Skip white space at page end",
                    checked = settings.skipWhiteLinesAtPageEnd,
                    onCheckedChange = { skipWhiteLinesAtPageEnd ->
                        context.updatePrinterSetting(uuid = uuid) {
                            it.setSkipWhiteLinesAtPageEnd(skipWhiteLinesAtPageEnd)
                        }
                    },
                )
            }
        },
    )
}

@Composable
fun SettingsScreen(context: PrintActivity) {
    val settings: Settings by context.settingsDataStore.data.collectAsState(Settings.getDefaultInstance())
    val bluetoothAllowed by context.bluetoothAllowed.collectAsState()
    val bluetoothEnabled by context.bluetoothEnabled.collectAsState()

    OpenESCPOSPrintServiceTheme {
        Surface(
            modifier =
                Modifier
                    .fillMaxSize(),
        ) {
            Column(
                verticalArrangement = Arrangement.Top,
                modifier =
                    Modifier.verticalScroll(
                        rememberScrollState(),
                    ),
            ) {
                Text(
                    "Bluetooth printers",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                )
                if (!bluetoothAllowed) {
                    Button(
                        onClick = {
                            context.requestBluetoothPermissions()
                        },
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                    ) {
                        Text(text = "Request bluetooth permissions")
                    }
                } else if (!bluetoothEnabled) {
                    Button(
                        onClick = {
                            context.enableBluetooth()
                        },
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                    ) {
                        Text(text = "Enable bluetooth")
                    }
                } else if (settings.printersMap.values.none { it.`interface` == Interface.BLUETOOTH }) {
                    Text(
                        "There are no paired Bluetooth printers, you need to pair a printer in the Bluetooth settings first.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                    )
                    Button(
                        onClick = {
                            val intent = Intent(ACTION_BLUETOOTH_SETTINGS)
                            context.startActivity(intent, null)
                        },
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                    ) {
                        Text(text = "Bluetooth settings")
                    }
                } else {
                    settings.printersMap
                        .filter { it.value.`interface` == Interface.BLUETOOTH }
                        .forEach { (uuid, printerSettings) ->
                            PrinterCard(
                                context = context,
                                uuid = uuid,
                                settings = printerSettings,
                                defaultPrinterAddress = settings.defaultPrinter,
                            )
                        }
                }
                Text(
                    "USB printers",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                )
                if (settings.printersMap.values.none { it.`interface` == Interface.USB }) {
                    Text(
                        "There are no connected USB printers",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                    )
                } else {
                    settings.printersMap
                        .filter { it.value.`interface` == Interface.USB }
                        .forEach { (id, printerSettings) ->
                            PrinterCard(
                                context = context,
                                uuid = id,
                                settings = printerSettings,
                                defaultPrinterAddress = settings.defaultPrinter,
                            )
                        }
                }
                Text(
                    "Network printers",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                )
                settings.printersMap
                    .filter { it.value.`interface` == Interface.TCP_IP }
                    .forEach { (uuid, printerSettings) ->
                        PrinterCard(
                            context = context,
                            uuid = uuid,
                            settings = printerSettings,
                            defaultPrinterAddress = settings.defaultPrinter,
                        )
                    }
                Button(
                    onClick = {
                        context.addPrinterSetting()
                    },
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                ) {
                    Text(text = "Add a network printer")
                }
            }
        }
    }
}

val DEFAULT_PRINTER_SETTINGS: PrinterSettings =
    PrinterSettings
        .newBuilder()
        .setEnabled(false)
        .setDriver(Driver.ESC_POS)
        .setTsplMediaType(TsplMediaType.GAP)
        .setTsplGap(0.3F)
        .setTsplDensity(7)
        .setDithering(Dithering.FLOYD_STEINBERG)
        .setDpi(203)
        .setWidth(4.8F)
        .setHeight(8.0F)
        .setMarginLeft(0.0F)
        .setMarginTop(0.0F)
        .setMarginRight(0.0F)
        .setMarginBottom(0.0F)
        .setCut(true)
        .setSkipWhiteLinesAtPageEnd(false)
        .setSpeedLimit(2.0F)
        .setCutDelay(0.0F)
        .build()
