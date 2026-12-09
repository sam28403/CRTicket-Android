package cc.samlab.ticket.ui.components

import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import cc.samlab.ticket.ui.settings.unrestrictedDateSelectionEnabled
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
internal fun DateSelectionDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedRange<LocalDate>? = null,
    defaultYears: IntRange = DatePickerDefaults.YearRange,
) {
    val context = LocalContext.current
    val unrestricted = remember(context) { unrestrictedDateSelectionEnabled(context) }
    val limit = range.takeUnless { unrestricted }
    val years = if (unrestricted) 1..9999 else defaultYears
    val bounds = limit ?: (LocalDate.of(years.first, 1, 1)..LocalDate.of(years.last, 12, 31))
    val selected = initial.coerceIn(bounds.start, bounds.endInclusive)
    val selectable = remember(limit) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                limit == null || utcTimeMillis.toPickerDate() in limit

            override fun isSelectableYear(year: Int): Boolean =
                limit == null || year in limit.start.year..limit.endInclusive.year
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = selected.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        yearRange = years,
        selectableDates = selectable,
    )
    ExpressiveDatePickerDialog(
        state = state,
        modifier = modifier,
        wheelRange = limit,
        onDismiss = onDismiss,
        onSelect = { onSelect(it.toPickerDate()) },
    )
}

private fun Long.toPickerDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
