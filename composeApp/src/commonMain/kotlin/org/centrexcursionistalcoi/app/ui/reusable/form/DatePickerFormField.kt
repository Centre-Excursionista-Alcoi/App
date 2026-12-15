package org.centrexcursionistalcoi.app.ui.reusable.form

import com.mohamedrejeb.calf.ui.datepicker.rememberAdaptiveDateRangePickerState
import com.mohamedrejeb.calf.ui.datepicker.rememberAdaptiveDatePickerState
import com.mohamedrejeb.calf.ui.datepicker.AdaptiveDateRangePicker
import com.mohamedrejeb.calf.ui.datepicker.AdaptiveDatePicker
import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppTextButton
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import cea_app.composeapp.generated.resources.*
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format.DateTimeFormat
import org.centrexcursionistalcoi.app.ui.reusable.clickInteractionSource
import org.jetbrains.compose.resources.stringResource

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun DatePickerFormField(
    value: LocalDate?,
    onValueChange: (LocalDate) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    noValueString: String = "----/--/--",
    selectableDates: SelectableDates = DatePickerDefaults.AllDates,
    formatter: DateTimeFormat<LocalDate> = LocalDate.Formats.ISO,
    /**
     * If provided, allows selecting a date range when no date is selected.
     */
    onRangeSelected: ((ClosedRange<LocalDate>) -> Unit)? = null,
) {
    var showingDialog by remember { mutableStateOf(false) }
    val showingRange = showingDialog && onRangeSelected != null && value == null
    val showingPicker = showingDialog && !showingRange

    LaunchedEffect(enabled) {
        if (!enabled) {
            showingDialog = false
        }
    }

    if (showingPicker) {
        val state = rememberAdaptiveDatePickerState(
            initialSelectedDateMillis = value?.toEpochDays()?.times(24 * 60 * 60 * 1000),
            selectableDates = selectableDates,
        )

        DatePickerDialog(
            onDismissRequest = { showingDialog = false },
            confirmButton = {
                AppTextButton(
                    enabled = state.selectedDateMillis != null,
                    onClick = {
                        val selectedDate = LocalDate.fromEpochDays(state.selectedDateMillis!! / (24 * 60 * 60 * 1000))
                        onValueChange(selectedDate)
                        showingDialog = false
                    }
                ) {
                    Text(stringResource(Res.string.confirm))
                }
            }
        ) {
            AdaptiveDatePicker(
                state = state
            )
        }
    }

    if (showingRange) {
        val state = rememberAdaptiveDateRangePickerState(
            selectableDates = selectableDates,
        )

        DatePickerDialog(
            onDismissRequest = { showingDialog = false },
            confirmButton = {
                AppTextButton(
                    enabled = state.selectedStartDateMillis != null && state.selectedEndDateMillis != null,
                    onClick = {
                        val selectedStartDate = LocalDate.fromEpochDays(state.selectedStartDateMillis!! / (24 * 60 * 60 * 1000))
                        val selectedEndDate = LocalDate.fromEpochDays(state.selectedEndDateMillis!! / (24 * 60 * 60 * 1000))
                        onRangeSelected(selectedStartDate..selectedEndDate)
                        showingDialog = false
                    }
                ) {
                    Text(stringResource(Res.string.confirm))
                }
            }
        ) {
            AdaptiveDateRangePicker(
                state = state
            )
        }
    }

    OutlinedTextField(
        value = value?.let { formatter.format(it) } ?: noValueString,
        onValueChange = {},
        readOnly = true,
        enabled = enabled,
        modifier = modifier,
        label = { Text(label) },
        interactionSource = clickInteractionSource {
            showingDialog = true
        },
    )
}
