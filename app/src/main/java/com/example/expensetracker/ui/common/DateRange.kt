@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.expensetracker.ui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.expensetracker.R

/**
 * Picks a range of whole days. [from] and [toExclusive] are local times; the result is the start
 * of the first day and the start of the day after the last one, so the range is [from, to).
 */
@Composable
fun DateRangeDialog(from: Long, toExclusive: Long, onPick: (Long, Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = Dates.toPickerMillis(from),
        initialSelectedEndDateMillis = Dates.toPickerMillis(toExclusive - 1),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val start = state.selectedStartDateMillis
                    if (start != null) {
                        val end = state.selectedEndDateMillis ?: start
                        val first = Dates.dayStart(Dates.withPickedDate(from, start))
                        val last = Dates.dayStart(Dates.withPickedDate(from, end))
                        onPick(first, Dates.addDays(last, 1))
                    }
                    onDismiss()
                },
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DateRangePicker(state = state, modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp))
    }
}

/** "1 Oct – 31 Oct 2026" for a range [from, toExclusive). */
fun rangeLabel(from: Long, toExclusive: Long): String {
    val last = toExclusive - 1
    val sameYear = Dates.format(from, "yyyy") == Dates.format(last, "yyyy")
    return Dates.format(from, if (sameYear) "d MMM" else "d MMM yyyy") + " – " + Dates.format(last, "d MMM yyyy")
}
