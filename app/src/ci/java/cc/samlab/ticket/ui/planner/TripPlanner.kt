package cc.samlab.ticket.ui.planner

import android.webkit.WebView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.network.NetworkFeatures
import cc.samlab.ticket.ui.components.StepPageTransition
import cc.samlab.ticket.ui.home.projectTitleFont
import cc.samlab.ticket.ui.monitor.MonitorDatePicker
import cc.samlab.ticket.ui.quiz.QuizNavigation
import cc.samlab.ticket.ui.quiz.QuizProgress
import cc.samlab.ticket.ui.quiz.QuizQuestionLayout
import cc.samlab.ticket.ui.station.StationSearchField
import kotlinx.coroutines.launch

@Composable
internal fun TripPlanner(web: WebView, visible: Boolean) {
    val state = remember { TripPlannerState() }
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val next = {
        if (visible && state.ready) {
            focus.clearFocus()
            state.error = 0
            if (state.page == 2) scope.launch { state.search(context) }
            else state.next()
        }
    }
    val previous = {
        focus.clearFocus()
        state.error = 0
        state.previous()
    }
    val finished = state.page == QUESTIONS
    Column(
        Modifier.fillMaxSize().testTag("settings-trip-planner"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = if (finished) 1120.dp else 720.dp).fillMaxSize()) {
            if (!finished) Box(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                QuizProgress(state.page, List(QUESTIONS) { if (it < state.page) 0 else -1 })
            }
            StepPageTransition(state.page, Modifier.weight(1f).fillMaxWidth(), "trip-question") { page ->
                if (page == QUESTIONS) TripResults(state, visible, previous)
                else TripQuestion(page, state, web, next)
            }
            if (!finished) QuizNavigation(
                previousEnabled = state.page > 0 && !state.loading,
                nextEnabled = state.ready && visible,
                nextLabel = stringResource(when {
                    state.loading -> R.string.status_querying
                    state.error != 0 -> R.string.action_retry
                    state.page == QUESTIONS - 1 -> R.string.sale_results
                    else -> R.string.quiz_next
                }),
                onPrevious = previous,
                onNext = next,
            )
        }
    }
}

@Composable
private fun TripQuestion(page: Int, state: TripPlannerState, web: WebView, next: () -> Unit) {
    val title = when (page) {
        0 -> R.string.ticket_from
        1 -> R.string.ticket_to
        2 -> R.string.ticket_departure_date
        3 -> R.string.monitor_departure_filter
        4 -> R.string.monitor_arrival_filter
        5 -> R.string.trip_type_filter
        else -> R.string.trip_night
    }
    QuizQuestionLayout(stringResource(title), page, QUESTIONS) {
        when (page) {
            0, 1 -> {
                val focus = LocalFocusManager.current
                val field = if (page == 0) state.from else state.to
                StationSearchField(
                    field.name, field.suggestions,
                    onEdit = { field.edit(web, it) },
                    onSelect = {
                        field.edit(web, it, selected = true)
                        focus.clearFocus()
                    },
                    onSubmit = { if (state.page == page) next() },
                    modifier = Modifier.fillMaxWidth(),
                    tag = "planner-station-$page",
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = hintColor,
                    )
                    Text(
                        stringResource(R.string.trip_exact_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = hintColor,
                    )
                }
                if (page == 1 && field.code.isNotEmpty() && field.code == state.from.code) {
                    Text(stringResource(R.string.monitor_error_stations), color = MaterialTheme.colorScheme.error)
                }
            }
            2 -> TripDate(state)
            3 -> PlannerChoices(
                state.departureOptions, state.departures, station = true, change = state::chooseDepartures,
            )
            4 -> PlannerChoices(
                state.arrivalOptions, state.arrivals, station = true, change = state::chooseArrivals,
            )
            5 -> PlannerChoices(
                options = state.typeOptions,
                selected = state.types,
                label = { stringResource(it.label) },
                hint = { stringResource(it.hint) },
            ) { state.types = it }
            6 -> NightQuestion(state.night, state.acceptNight) { state.acceptNight = it }
        }
    }
}

@Composable
private fun TripDate(state: TripPlannerState) {
    var picking by remember { mutableStateOf(false) }
    Text("${state.from.name} → ${state.to.name}", style = MaterialTheme.typography.titleMedium)
    OutlinedButton(
        onClick = { picking = true },
        enabled = !state.loading,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("planner-date"),
    ) { Text(state.date, style = MaterialTheme.typography.titleLarge) }
    if (picking) MonitorDatePicker(state.date, { picking = false }) {
        state.date = it
        state.error = 0
    }
    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    val error = if (NetworkFeatures.enabled) state.error else R.string.network_features_disabled
    if (error != 0) Text(
        stringResource(error), Modifier.testTag("planner-error"), color = MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun <T> PlannerChoices(
    options: List<T>,
    selected: Set<T>,
    station: Boolean = false,
    label: @Composable (T) -> String = { it.toString() },
    hint: (@Composable (T) -> String)? = null,
    change: (Set<T>) -> Unit,
) {
    options.forEach { option ->
        val name = label(option)
        val checked = option in selected
        PlannerChoiceCard(
            name, checked,
            Modifier.testTag("planner-choice-$name")
                .toggleable(checked, role = Role.Checkbox) {
                    change(if (it) selected + option else selected - option)
                },
            station = station,
            hint = hint?.invoke(option),
        )
    }
}

@Composable
internal fun PlannerChoiceCard(
    name: String,
    checked: Boolean,
    modifier: Modifier,
    station: Boolean = false,
    hint: String? = null,
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = if (checked) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
            if (station) {
                Text(
                    name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = projectTitleFont,
                    fontWeight = FontWeight.Bold,
                    color = if (checked) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.primary,
                )
            } else {
                Text(name, style = MaterialTheme.typography.titleLarge)
            }
            if (hint != null) {
                Row(
                    Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.Info, null, Modifier.size(18.dp))
                    Text(hint, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
