package com.farminos.print

import android.content.Context
import kotlinx.html.FlowContent
import kotlinx.html.body
import kotlinx.html.div
import kotlinx.html.h3
import kotlinx.html.head
import kotlinx.html.html
import kotlinx.html.stream.createHTML
import kotlinx.html.style
import kotlinx.html.table
import kotlinx.html.td
import kotlinx.html.th
import kotlinx.html.tr

val globalStyle =
    """
    @page {
        margin: 0mm 0mm 0mm 0mm;
    }
    @media all {
        body {
            width: 100%;
            margin: 0;
        }
    }
    th {
        font-weight: 900;
        text-align: start;
    }
    td {
        font-weight: 700;
    }
    """.trimIndent()

fun FlowContent.ruler(
    orientation: String,
    dpi: Int,
) {
    val division = cmToPixels(1f, dpi)
    val subDivision = division / 10
    val direction = if (orientation == "horizontal") "right" else "bottom"
    val width = if (orientation == "horizontal") "100%" else "30px"
    val height = if (orientation == "horizontal") "30px" else "100%"
    val backgroundSize = if (orientation == "horizontal") "100% 12px, 100% 30px" else "12px 100%, 30px 100%"
    val backgroundRepeat = if (orientation == "horizontal") "repeat-x" else "repeat-y"
    div {
        style =
            styles(
                mapOf(
                    "width" to width,
                    "height" to height,
                    "background" to
                        """
                        repeating-linear-gradient(
                            to $direction,
                            black 0px,
                            black 1px,
                            transparent 1px,
                            transparent ${subDivision}px
                        ),
                        repeating-linear-gradient(
                            to $direction,
                            black 0px,
                            black 1px,
                            transparent 1px,
                            transparent ${division}px
                        )
                        """.trimIndent(),
                    "background-size" to backgroundSize,
                    "background-repeat" to backgroundRepeat,
                ),
            )
    }
}

fun createTestPage(
    context: Context,
    settings: PrinterSettings,
): String {
    val appName =
        context.packageManager
            .getApplicationLabel(context.applicationInfo)
            .toString()
    val versionName =
        context.packageManager
            .getPackageInfo(context.packageName, 0)
            .versionName
    val dpi = settings.dpi
    val width = cmToPixels(settings.width, dpi)
    val height = cmToPixels(settings.height, dpi)
    val settingsTable =
        buildMap {
            put("App version", "$versionName")
            put("Printer name", "${settings.name}")
            put("Driver", "${settings.driver}")
            put("Interface", "${settings.`interface`}")
            put("Address", "${settings.address}")
            if (settings.driver == Driver.TSPL) {
                put("Media type", "${settings.tsplMediaType}")
                if (settings.tsplMediaType != TsplMediaType.CONTINUOUS) {
                    put("Gap", "${settings.tsplGap}")
                }
                put("Density", "${settings.tsplDensity}")
            } else {
                put("Media type", if (settings.cut) "Label" else "Receipt")
            }
            put("DPI", "${settings.dpi}")
            put("Dithering", "${settings.dithering}")
            put("Media size", "${settings.width}cm x ${settings.height}cm")
            put("Left margin", "${settings.marginLeft}cm")
            put("Right margin", "${settings.marginRight}cm")
            put("Top margin", "${settings.marginTop}cm")
            put("Bottom margin", "${settings.marginBottom}cm")
        }
    return createHTML().html {
        head {
            style {
                +globalStyle
            }
        }
        body {
            style =
                styles(
                    mapOf(
                        "position" to "relative",
                    ),
                )
            div {
                style =
                    styles(
                        mapOf(
                            "width" to "${width}px",
                            "height" to "${height}px",
                            "box-sizing" to "border-box",
                            "border" to "2px solid black",
                            "display" to "flex",
                            "align-items" to "center",
                            "flex-direction" to "column",
                        ),
                    )
                h3 {
                    +appName
                }
                div {
                    style =
                        styles(
                            mapOf(
                                "display" to "flex",
                                "flex-direction" to "row",
                            ),
                        )
                    div {
                        style =
                            styles(
                                mapOf(
                                    "font-size" to "30vw",
                                ),
                            )
                        +"\uD83D\uDDA8"
                    }
                    div {
                        style =
                            styles(
                                mapOf(
                                    "width" to "30vw",
                                    "height" to "30vw",
                                    "border-radius" to "50%",
                                    "background" to "radial-gradient(circle, white 0%, black 100%)",
                                ),
                            )
                    }
                }
                table {
                    settingsTable.map { (key, value) ->
                        tr {
                            th {
                                +key
                            }
                            td {
                                +value
                            }
                        }
                    }
                }
                div {
                    style =
                        styles(
                            mapOf(
                                "width" to "90%",
                                "height" to "40px",
                                "background" to "linear-gradient(to right, black, white)",
                                "border" to "2px solid black",
                            ),
                        )
                }
                div {
                    style =
                        styles(
                            mapOf(
                                "position" to "absolute",
                                "top" to "0",
                                "left" to "0",
                                "height" to "30px",
                                "width" to "100%",
                            ),
                        )
                    ruler(orientation = "horizontal", dpi = dpi)
                }
                div {
                    style =
                        styles(
                            mapOf(
                                "position" to "absolute",
                                "bottom" to "0",
                                "left" to "0",
                                "height" to "30px",
                                "width" to "100%",
                                "transform" to "scale(1, -1)",
                            ),
                        )
                    ruler(orientation = "horizontal", dpi = dpi)
                }
                div {
                    style =
                        styles(
                            mapOf(
                                "position" to "absolute",
                                "top" to "0",
                                "left" to "0",
                                "height" to "100%",
                                "width" to "30px",
                            ),
                        )
                    ruler(orientation = "vertical", dpi = dpi)
                }
                div {
                    style =
                        styles(
                            mapOf(
                                "position" to "absolute",
                                "top" to "0",
                                "right" to "0",
                                "height" to "100%",
                                "width" to "30px",
                                "transform" to "scale(-1, 1)",
                            ),
                        )
                    ruler(orientation = "vertical", dpi = dpi)
                }
            }
        }
    }
}
