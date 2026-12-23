package org.centrexcursionistalcoi.app.ui.dialog

import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppTextButton
import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppOutlinedButton
import org.centrexcursionistalcoi.app.ui.icons.AppIcon
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.close
import cea_app.composeapp.generated.resources.femecv_2026
import cea_app.composeapp.generated.resources.femecv_2027
import cea_app.composeapp.generated.resources.insurance
import cea_app.composeapp.generated.resources.insurance_cancelled_message
import cea_app.composeapp.generated.resources.insurance_company
import cea_app.composeapp.generated.resources.insurance_end_date
import cea_app.composeapp.generated.resources.insurance_license_number
import cea_app.composeapp.generated.resources.insurance_policy_number
import cea_app.composeapp.generated.resources.insurance_start_date
import cea_app.composeapp.generated.resources.insurance_view_document
import cea_app.composeapp.generated.resources.insurance_view_document_number
import cea_app.composeapp.generated.resources.share
import com.mohamedrejeb.calf.core.ExperimentalCalfApi
import com.mohamedrejeb.calf.share.rememberShareLauncher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import org.centrexcursionistalcoi.app.data.UserInsurance
import org.centrexcursionistalcoi.app.data.fetchDocumentFilePath
import org.centrexcursionistalcoi.app.platform.PlatformOpenFileLogic
import org.centrexcursionistalcoi.app.process.Progress
import org.centrexcursionistalcoi.app.process.ProgressNotifier
import org.centrexcursionistalcoi.app.storage.fs.AppFile
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Share
import org.centrexcursionistalcoi.app.ui.reusable.LinearLoadingIndicator
import org.centrexcursionistalcoi.app.viewmodel.FileProviderModel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.uuid.Uuid

@Composable
private fun InsuranceInfoText(labelRes: StringResource, value: String) {
    Text(
        text = buildAnnotatedString {
            withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) {
                append(stringResource(labelRes) + ": ")
            }
            append(value)
        },
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
@OptIn(ExperimentalCalfApi::class)
fun InsuranceDialog(
    insurance: UserInsurance,
    fpm: FileProviderModel = koinViewModel(),
    onDismissRequest: () -> Unit
) {
    val shareLauncher = rememberShareLauncher { /* ignore result */ }

    InsuranceDialog(
        insurance = insurance,
        loadingProgress = fpm.progress,
        onShareFile = { fpm.shareFile(shareLauncher, fileProvider = it) },
        onOpenFile = { fpm.openFile(fileProvider = it) },
        onDismissRequest = onDismissRequest
    )
}

private val femecvLicenseCardDrawable = mapOf(
    2026 to Res.drawable.femecv_2026,
    2027 to Res.drawable.femecv_2027,
)

@Composable
@OptIn(ExperimentalCalfApi::class)
private fun InsuranceDialog(
    insurance: UserInsurance,
    loadingProgress: StateFlow<Progress?>,
    onShareFile: (fileProvider: suspend (ProgressNotifier) -> AppFile) -> Unit,
    onOpenFile: (fileProvider: suspend (ProgressNotifier) -> AppFile) -> Unit,
    onDismissRequest: () -> Unit
) {
    val openFile = koinInject<PlatformOpenFileLogic>()

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(Res.string.insurance)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                val femecvLicense = insurance.femecvLicense
                if (femecvLicense != null) {
                    val isYearly = femecvLicense.validFrom.month == Month.JANUARY && femecvLicense.validFrom.day == 1
                            && femecvLicense.validTo.month == Month.DECEMBER && femecvLicense.validTo.day == 31
                    val cardDrawable = femecvLicenseCardDrawable[femecvLicense.validFrom.year]
                    if (isYearly && cardDrawable != null && !insurance.cancelled) {
                        // Only yearly licenses have card
                        Image(
                            painter = painterResource(cardDrawable),
                            contentDescription = null,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (insurance.cancelled) {
                    Text(
                        text = stringResource(Res.string.insurance_cancelled_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                InsuranceInfoText(Res.string.insurance_company, insurance.insuranceCompany)
                if (insurance.policyNumber.isNotBlank()) {
                    InsuranceInfoText(Res.string.insurance_policy_number, insurance.policyNumber)
                }
                if (femecvLicense != null) {
                    InsuranceInfoText(Res.string.insurance_license_number, femecvLicense.code)
                }
                InsuranceInfoText(Res.string.insurance_start_date, insurance.validFrom.toString())
                InsuranceInfoText(Res.string.insurance_end_date, insurance.validTo.toString())

                val documents = insurance.documents
                documents.forEachIndexed { index, document ->
                    // Numbered only when there's more than one, to tell them apart.
                    val label = if (documents.size == 1) {
                        stringResource(Res.string.insurance_view_document)
                    } else {
                        stringResource(Res.string.insurance_view_document_number, index + 1)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AdaptiveIconButton(
                            onClick = {
                                onShareFile { insurance.fetchDocumentFilePath(document) }
                            },
                        ) {
                            AppIcon(MaterialSymbols.Share, stringResource(Res.string.share))
                        }
                        if (openFile.isSupported) {
                            AppOutlinedButton(
                                onClick = {
                                    onOpenFile { insurance.fetchDocumentFilePath(document) }
                                },
                                modifier = Modifier.weight(1f).padding(start = 8.dp)
                            ) {
                                Text(label)
                            }
                        } else if (documents.size > 1) {
                            // Without an open button, the share buttons still need telling apart.
                            Text(label, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        }
                    }
                }

                loadingProgress.LinearLoadingIndicator()
            }
        },
        confirmButton = {
            AppTextButton(
                onClick = onDismissRequest,
            ) {
                Text(stringResource(Res.string.close))
            }
        },
    )
}

@Preview
@Composable
fun InsuranceDialog_Generic_Preview() {
    val documents = listOf(Uuid.random(), Uuid.random())
    InsuranceDialog(
        insurance = UserInsurance(
            id = Uuid.random(),
            userSub = "user-sub",
            insuranceCompany = "Insurance Co.",
            policyNumber = "POL123456789",
            validFrom = LocalDate(2023, 1, 1),
            validTo = LocalDate(2024, 1, 1),
            documentId = documents.first(),
            documents = documents,
        ),
        loadingProgress = MutableStateFlow(null),
        onShareFile = {},
        onOpenFile = {},
        onDismissRequest = {}
    )
}

@Preview
@Composable
fun InsuranceDialog_FEMECV2026_Preview() {
    InsuranceDialog(
        insurance = UserInsurance(
            id = Uuid.random(),
            userSub = "user-sub",
            insuranceCompany = "FEMECV",
            policyNumber = "POL123456789",
            validFrom = LocalDate(2026, 1, 1),
            validTo = LocalDate(2026, 12, 31),
            documentId = Uuid.random(),
        ),
        loadingProgress = MutableStateFlow(null),
        onShareFile = {},
        onOpenFile = {},
        onDismissRequest = {}
    )
}

@Preview
@Composable
fun InsuranceDialog_Cancelled_Preview() {
    InsuranceDialog(
        insurance = UserInsurance(
            id = Uuid.random(),
            userSub = "user-sub",
            insuranceCompany = "GENERALI",
            policyNumber = "POL123456789",
            validFrom = LocalDate(2026, 1, 1),
            validTo = LocalDate(2026, 12, 31),
            documentId = null,
            cancelled = true,
        ),
        loadingProgress = MutableStateFlow(null),
        onShareFile = {},
        onOpenFile = {},
        onDismissRequest = {}
    )
}
