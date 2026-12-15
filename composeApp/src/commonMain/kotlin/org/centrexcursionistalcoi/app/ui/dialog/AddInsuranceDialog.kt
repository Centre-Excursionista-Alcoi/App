package org.centrexcursionistalcoi.app.ui.dialog

import org.centrexcursionistalcoi.app.ui.reusable.form.AppTextField
import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppTextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cea_app.composeapp.generated.resources.*
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitType
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.datetime.LocalDate
import org.centrexcursionistalcoi.app.ui.reusable.form.DatePickerFormField
import org.centrexcursionistalcoi.app.ui.reusable.form.FormFilesPicker
import org.centrexcursionistalcoi.app.ui.utils.optional
import org.jetbrains.compose.resources.stringResource

/** Completes with `true` once the insurance has been stored, or with `false`/`null` if that failed. */
typealias CreateInsuranceRequest = (company: String, policyNumber: String, validFrom: LocalDate, validTo: LocalDate, documents: List<PlatformFile>) -> Deferred<Boolean?>

@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class)
@Composable
fun AddInsuranceDialog(
    onCreate: CreateInsuranceRequest,
    onDismissRequest: () -> Unit,
) {
    var insuranceCompany by remember { mutableStateOf("") }
    var policyNumber by remember { mutableStateOf("") }
    var validFrom by remember { mutableStateOf<LocalDate?>(null) }
    var validTo by remember { mutableStateOf<LocalDate?>(null) }
    var documents by remember { mutableStateOf<List<PlatformFile>>(emptyList()) }

    val isValid = insuranceCompany.isNotBlank() && policyNumber.isNotBlank() && validFrom != null && validTo != null
    var isLoading by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(Res.string.insurance_add_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                var showingCompanySuggestions by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = showingCompanySuggestions && !isLoading,
                    onExpandedChange = { showingCompanySuggestions = it }
                ) {
                    AppTextField(
                        value = insuranceCompany,
                        onValueChange = { insuranceCompany = it },
                        label = { Text(stringResource(Res.string.insurance_company)) },
                        maxLines = 1,
                        singleLine = true,
                        enabled = !isLoading,
                        modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = showingCompanySuggestions && !isLoading,
                        onDismissRequest = { showingCompanySuggestions = false }
                    ) {
                        listOf("FEMECV", "Rocalsub").forEach { company ->
                            if (company.contains(insuranceCompany, ignoreCase = true)) {
                                DropdownMenuItem(
                                    enabled = !isLoading,
                                    text = { Text(company) },
                                    onClick = {
                                        insuranceCompany = company
                                        showingCompanySuggestions = false
                                    }
                                )
                            }
                        }
                    }
                }

                AppTextField(
                    value = policyNumber,
                    onValueChange = { policyNumber = it },
                    label = { Text(stringResource(Res.string.insurance_policy_number)) },
                    maxLines = 1,
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
                DatePickerFormField(
                    value = validFrom,
                    onValueChange = { validFrom = it },
                    label = stringResource(Res.string.insurance_start_date),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading,
                )
                DatePickerFormField(
                    value = validTo,
                    onValueChange = { validTo = it },
                    label = stringResource(Res.string.insurance_end_date),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading,
                )

                FormFilesPicker(
                    label = stringResource(Res.string.insurance_documents).optional(),
                    files = documents,
                    onFilesChange = { documents = it },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth(),
                    pickerType = FileKitType.File("pdf"),
                )

                Text(
                    text = stringResource(Res.string.insurance_add_info),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
        },
        confirmButton = {
            AppTextButton(
                onClick = {
                    isLoading = true
                    val request = onCreate(
                        insuranceCompany,
                        policyNumber,
                        validFrom!!,
                        validTo!!,
                        documents,
                    )
                    request.invokeOnCompletion { cause ->
                        isLoading = false
                        // On failure, keep the dialog (and everything typed into it) open so it can be retried
                        if (cause == null && request.getCompleted() == true) onDismissRequest()
                    }
                },
                enabled = !isLoading && isValid
            ) {
                Text(stringResource(Res.string.submit))
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismissRequest) {
                Text(stringResource(Res.string.cancel))
            }
        },
    )
}
