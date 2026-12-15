package org.centrexcursionistalcoi.app.ui.dialog

import com.mohamedrejeb.calf.ui.gesture.adaptiveClickable
import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppTextButton
import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppOutlinedButton
import org.centrexcursionistalcoi.app.ui.icons.AppIcon
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.cancel
import cea_app.composeapp.generated.resources.close
import cea_app.composeapp.generated.resources.delete
import cea_app.composeapp.generated.resources.inventory_item_manufacturer_details
import cea_app.composeapp.generated.resources.inventory_item_set_manufacturer_details
import cea_app.composeapp.generated.resources.inventory_item_set_manufacturer_details_help
import cea_app.composeapp.generated.resources.inventory_item_type_title
import cea_app.composeapp.generated.resources.nfc_store
import cea_app.composeapp.generated.resources.nfc_store_help
import cea_app.composeapp.generated.resources.nfc_waiting
import cea_app.composeapp.generated.resources.nfc_write
import cea_app.composeapp.generated.resources.nfc_write_help
import cea_app.composeapp.generated.resources.qrcode
import com.diamondedge.logging.logging
import io.github.alexzhirkevich.qrose.ImageFormat
import io.github.alexzhirkevich.qrose.rememberQrCodePainter
import io.github.alexzhirkevich.qrose.toByteArray
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.centrexcursionistalcoi.app.data.NfcPayload
import org.centrexcursionistalcoi.app.data.ReferencedInventoryItem
import org.centrexcursionistalcoi.app.data.manufacturer.ManufacturerItemDetails
import org.centrexcursionistalcoi.app.di.DispatcherProvider
import org.centrexcursionistalcoi.app.platform.PlatformDragAndDrop
import org.centrexcursionistalcoi.app.platform.PlatformNFC
import org.centrexcursionistalcoi.app.platform.PlatformPrinter
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Delete
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Nfc
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Print
import org.centrexcursionistalcoi.app.ui.reusable.Scanner
import org.centrexcursionistalcoi.app.ui.reusable.buttons.DeleteButton
import org.centrexcursionistalcoi.app.ui.utils.modIf
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private val log = logging()

@Composable
fun InventoryItemInformationDialog(
    item: ReferencedInventoryItem,
    onReadNfc: (NfcPayload) -> Unit,
    onReadManufacturerData: (String) -> Unit,
    onDeleteRequest: (() -> Unit)? = null,
    onDismissRequest: () -> Unit
) {
    val dispatcherProvider = koinInject<DispatcherProvider>()
    val dragAndDrop = koinInject<PlatformDragAndDrop>()
    val nfcLogic = koinInject<PlatformNFC>()

    var writingNFC by remember { mutableStateOf(false) }
    var readingNFC by remember { mutableStateOf(false) }
    if (writingNFC || readingNFC) {
        var job by remember { mutableStateOf<Job?>(null) }
        LaunchedEffect(Unit) {
            job = CoroutineScope(dispatcherProvider.io).launch {
                if (writingNFC) {
                    nfcLogic.writeNFC(item.id.toString())
                    writingNFC = false
                } else {
                    val nfcValue = nfcLogic.readNFC()
                    if (nfcValue != null) {
                        log.d { "Read NFC: $nfcValue" }
                        onReadNfc(nfcValue)
                    }
                    readingNFC = false
                }
            }
        }

        AlertDialog(
            onDismissRequest = {
                job?.cancel()
                writingNFC = false
                readingNFC = false
            },
            title = { Text(stringResource(Res.string.nfc_waiting)) },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(MaterialSymbols.Nfc, null, modifier = Modifier.size(64.dp).padding(16.dp))
                }
            },
            confirmButton = {
                AppTextButton(
                    onClick = {
                        job?.cancel()
                        writingNFC = false
                        readingNFC = false
                    }
                ) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    var showingScanner by remember { mutableStateOf(false) }
    if (showingScanner) {
        Scanner(
            onScan = { barcode ->
                val data = barcode.data
                log.i { "Barcode: ${barcode.data}, format: ${barcode.format}" }
                onReadManufacturerData(data)
            },
            onDismissRequest = {
                showingScanner = false
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(Res.string.inventory_item_type_title)) },
        text = {
            Column {
                val qrCodePainter = rememberQrCodePainter(item.id.toString())
                ImageDisplay(
                    qrCodePainter,
                    stringResource(Res.string.qrcode),
                    imageModifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .modIf(dragAndDrop.isSupported) {
                            dragAndDropSource { _ ->
                                dragAndDrop.qrImageTransferData(qrCodePainter)
                            }
                        }
                )

                if (item.manufacturerTraceabilityCode == null) {
                    AppOutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { showingScanner = true },
                    ) { Text(stringResource(Res.string.inventory_item_set_manufacturer_details)) }
                    Text(
                        text = stringResource(Res.string.inventory_item_set_manufacturer_details_help),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    val manufacturerItemDetails = remember(item) {
                        item.manufacturerTraceabilityCode?.let(ManufacturerItemDetails::decode)
                    }
                    if (manufacturerItemDetails != null) {
                        OutlinedCard(
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Image(
                                    painter = painterResource(manufacturerItemDetails.logo),
                                    contentDescription = manufacturerItemDetails.name,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = stringResource(
                                        Res.string.inventory_item_manufacturer_details,
                                        manufacturerItemDetails.name
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f).padding(start = 8.dp)
                                )
                                AppIcon(
                                    MaterialSymbols.Delete,
                                    stringResource(Res.string.delete),
                                    modifier = Modifier.adaptiveClickable { onReadManufacturerData("") }
                                )
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp)
                            ) {
                                manufacturerItemDetails.DataShowcase()
                            }
                        }
                    }
                }

                if (nfcLogic.isSupported) {
                    AppOutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { writingNFC = true },
                    ) { Text(stringResource(Res.string.nfc_write)) }
                    Text(
                        text = stringResource(Res.string.nfc_write_help),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )

                    AppOutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { readingNFC = true },
                    ) { Text(stringResource(Res.string.nfc_store)) }
                    Text(
                        text = stringResource(Res.string.nfc_store_help),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        dismissButton = if (onDeleteRequest != null) {
            { DeleteButton { onDeleteRequest() } }
        } else {
            null
        },
        confirmButton = {
            AppTextButton(onClick = onDismissRequest) {
                Text(stringResource(Res.string.close))
            }
        },
    )
}

@Composable
private fun ImageDisplay(
    painter: Painter,
    contentDescription: String? = null,
    imageModifier: Modifier = Modifier,
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Image(
            painter,
            contentDescription,
            modifier = imageModifier.padding(8.dp),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (PlatformPrinter.isSupported) {
                AdaptiveIconButton(
                    onClick = {
                        val imageData = painter.toByteArray(1024, 1024, ImageFormat.PNG)
                        PlatformPrinter.printImage(imageData)
                    }
                ) {
                    AppIcon(MaterialSymbols.Print, null)
                }
            }
            // TODO: Implement sharing QR codes and barcodes
            /*if (PlatformShareLogic.sharingSupported) {
                AdaptiveIconButton(
                    onClick = {
                        val imageData = painter.toByteArray(1024, 1024, ImageFormat.PNG)
                        PlatformShareLogic.share(imageData, ContentType.Image.PNG)
                    }
                ) {
                    AppIcon(Icons.Default.Share, null)
                }
            }*/
        }
    }
}
