package cc.samlab.ticket.ui.trainquery

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.QueryResultEmptyState
import cc.samlab.ticket.ui.QueryFailureToast
import cc.samlab.ticket.ui.components.AppSwitch
import cc.samlab.ticket.ui.components.TrainAirInfoButton
import cc.samlab.ticket.ui.components.timetableScrollCacheWindow
import cc.samlab.ticket.i18n.rememberAppText
import cc.samlab.ticket.ui.home.homeColorScheme
import cc.samlab.ticket.ui.home.projectTitleFont
import cc.samlab.ticket.ui.railfan.RailfanPreferences
import cc.samlab.ticket.ui.railfan.VehicleSearch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveTrainQueryScreen(
    controller: NativeTrainQueryController,
    dark: Boolean,
    pureBlack: Boolean,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    embedded: Boolean = false,
    active: Boolean = true,
    location: String = "/train",
) {
    val textResources = rememberAppText()
    val online = cc.samlab.ticket.network.NetworkFeatures.enabled
    val railfanEnabled by RailfanPreferences.rememberEnabled()
    val state = controller.stateFor(location)
    val discoveryEntry = remember(location) {
        android.net.Uri.parse(location).getQueryParameter("train").isNullOrBlank()
    }
    val current = controller.state.optString("location") == location
    val train = if (current) controller.train else state.optString("train")
    val loading = state.optBoolean("loading")
    val refreshing = state.optBoolean("refreshing")
    val canQuery = active && !loading && train.isNotBlank()
    val offline = !online || state.optBoolean("offline")
    val canRefresh = canQuery && !offline && !refreshing
    val result = state.optJSONObject("result")
    val stops = result?.optJSONArray("stops")
    val count = stops?.length() ?: 0
    val error = state.optString("error")
    QueryFailureToast(error.takeIf { count > 0 && !loading }.orEmpty(), active)
    val assignmentQuery = if (railfanEnabled && online && count > 0 &&
        !loading && !refreshing && error.isEmpty()
    ) {
        VehicleSearch.forTrainRoute(result?.optString("train").orEmpty().substringBefore('/'))
    } else null
    val recentAssignment = assignmentQuery?.let {
        rememberRecentTrainVehicle(it, result?.optString("date").orEmpty(), active)
    }
    val timing by rememberQueryTiming(state.optJSONObject("timing"), active)
    val operatingDays = state.optJSONArray("operatingDays")
    val international = result?.optString("dataset") == "international"
    val bundledDays = remember(operatingDays) { bundledOperatingDays(operatingDays) }
    val onlineCalendar by rememberOperatingCalendar(
        train = if (bundledDays == null && online && count > 0 && !state.optBoolean("imported") &&
            result?.optString("timeZone") != "vientiane" &&
            result?.optString("dataset") != "lcr" && !international
        ) result!!.optString("train") else "",
        date = result?.optString("date").orEmpty(),
    )
    val operatingCalendar = bundledDays?.let { OperatingCalendarState(it, loading = false) }
        ?: onlineCalendar
    var datePicker by remember { mutableStateOf(false) }
    MaterialExpressiveTheme(colorScheme = homeColorScheme(LocalContext.current, dark, pureBlack)) {
        val colors = MaterialTheme.colorScheme
        Surface(Modifier.fillMaxSize().testTag("train-query-screen"), color = colors.surfaceContainer) {
            TrainQueryRefreshBox(
                offline = offline,
                enabled = canRefresh,
                refreshing = refreshing,
                onRefresh = { if (canRefresh) controller.dispatch("refresh") },
            ) {
                Column {
                    TopAppBar(
                        title = { Text(textResources(R.string.home_train), fontFamily = projectTitleFont) },
                        navigationIcon = {
                            if (!embedded) FilledTonalIconButton(onBack, Modifier.padding(start = 8.dp)) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, textResources(R.string.about_back))
                            }
                        },
                        actions = {
                            if (!offline) TrainQueryRefreshButton(
                                enabled = canRefresh && count > 0,
                                onRefresh = { controller.dispatch("refresh") },
                            )
                        },
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceContainer),
                    )
                    TrainQueryControls(
                        controller = controller,
                        state = state,
                        train = train,
                        date = if (current) controller.date else state.optString("date"),
                        canQuery = canQuery,
                        onDate = { datePicker = true },
                    )
                    if (!loading && count == 0 && bundledDays == null && (error.isNotEmpty() || result != null)) {
                        QueryResultEmptyState(
                            message = if (error.isNotEmpty()) error
                                else textResources(R.string.train_query_empty),
                            active = active,
                            modifier = Modifier.weight(1f).testTag("train-query-empty"),
                            onRetry = if (error.isNotEmpty()) {
                                { controller.dispatch("query") }
                            } else null,
                        )
                    } else LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 320.dp),
                        cacheWindow = timetableScrollCacheWindow,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize().testTag("train-query-content"),
                    ) {
                        if (loading) item(span = { GridItemSpan(maxLineSpan) }) {
                            LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
                        }
                        if (count > 0 && ((state.optJSONArray("routeOptions")?.length() ?: 0) > 1 ||
                            (state.optJSONArray("timeZoneOptions")?.length() ?: 0) > 0)
                        ) item(span = { GridItemSpan(maxLineSpan) }) {
                            TrainQueryScheduleOptions(state, controller)
                        }
                        if (count > 0) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)
                                        .testTag("train-query-summary"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        val summary = checkNotNull(result)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                summary.optString("train"),
                                                modifier = Modifier.weight(1f, fill = false),
                                                style = MaterialTheme.typography.titleLarge,
                                                fontFamily = projectTitleFont,
                                            )
                                            if (summary.optBoolean("noAirConditioning")) {
                                                TrainAirInfoButton(
                                                    summary.optString("train"),
                                                    summary.optString("date"),
                                                )
                                            }
                                        }
                                        Text(
                                            "${summary.optString("from")} → ${summary.optString("to")}",
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        if (international) Text(
                                            textResources(R.string.train_query_international_reference),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                    if (online && state.optBoolean("delayAvailable")) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            textResources(R.string.train_query_delay),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                        AppSwitch(
                                            checked = state.optBoolean("delayEnabled", true),
                                            onCheckedChange = { controller.dispatch("delay") },
                                            modifier = Modifier.testTag("train-query-delay"),
                                        )
                                    }
                                    if (!international) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            textResources(R.string.tracking_action_start),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                        AppSwitch(
                                            checked = state.optBoolean("tracking"),
                                            onCheckedChange = { controller.dispatch("tracking") },
                                            enabled = state.optBoolean("trackingReady"),
                                            modifier = Modifier.testTag("train-query-tracking"),
                                        )
                                    }
                                }
                            }
                            items(count, key = { it }, contentType = { "stop" }) { index ->
                                TrainQueryStopCard(
                                    stops!!.getJSONObject(index), index, count,
                                    timing.highlight(index), dark, onNavigate,
                                    showDepartureDay = !international &&
                                        result.optString("displayTimeZone").isNotEmpty(),
                                )
                            }
                        }
                        if (count > 0 || !loading || (result != null && operatingCalendar.days != null)) {
                            item(key = "train-query-footer", span = { GridItemSpan(maxLineSpan) }) {
                                Column {
                                    if (count > 0) {
                                        Button(
                                            onClick = { controller.dispatch("export") },
                                            shapes = ButtonDefaults.shapes(),
                                            enabled = !state.optBoolean("exporting"),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                                .testTag("train-query-export"),
                                        ) { Text(textResources(R.string.train_query_export)) }
                                    } else if (!loading) {
                                        Text(
                                            textResources(if (result != null) R.string.train_query_empty
                                                else R.string.train_query_hint),
                                            Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                    TrainQuerySupplementalSections(
                                        train = result?.optString("train").orEmpty(),
                                        date = result?.optString("date"),
                                        dark = dark,
                                        calendar = operatingCalendar,
                                        route = if (count > 0) state.optJSONObject("route") else null,
                                        recentAssignment = recentAssignment,
                                        nextRouting = if (count > 0 && railfanEnabled) {
                                            state.optJSONObject("nextRouting")
                                        } else null,
                                        onVehicle = { source ->
                                            assignmentQuery?.let { onNavigate(it.route(source)) }
                                        },
                                        onNavigate = onNavigate,
                                    )
                                }
                            }
                        }
                        if (discoveryEntry && result == null && !loading) {
                            trainQueryDiscovery(controller, state, onNavigate, active)
                        }
                    }
                }
            }
        }
        if (datePicker) TrainQueryDatePicker(
            date = controller.date,
            offline = offline,
            onDismiss = { datePicker = false },
            onSelect = { controller.edit(day = it) },
        )
    }
}
