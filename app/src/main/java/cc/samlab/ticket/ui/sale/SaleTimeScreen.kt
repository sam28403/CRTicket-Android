package cc.samlab.ticket.ui.sale

import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.QueryErrorState
import cc.samlab.ticket.i18n.rememberAppText
import cc.samlab.ticket.ui.ExpressiveEmptyState
import cc.samlab.ticket.ui.home.homeColorScheme
import cc.samlab.ticket.ui.home.projectTitleFont
import cc.samlab.ticket.ui.station.NativeStationBoardController
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import org.json.JSONArray
import java.time.Instant
import cc.samlab.ticket.sale.SaleReminder
import cc.samlab.ticket.sale.SaleReminderPreferences
import cc.samlab.ticket.sale.reminderBookingAt
import cc.samlab.ticket.sale.reservationDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SaleTimeScreen(
    controller: NativeStationBoardController,
    dark: Boolean, pureBlack: Boolean, embedded: Boolean, active: Boolean, onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    page: SaleTimePageState = viewModel(),
) {
    val context = LocalContext.current
    val text = rememberAppText()
    val repository = controller.saleTimes
    var input by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var sameCity by remember { mutableStateOf(repository.sameCity) }
    var history by remember { mutableStateOf(repository.history()) }
    val switching = page.resultStation != submitted
    val rows = if (switching) emptyList() else page.rows
    val loading = page.loading || (switching && !page.error)
    val leadMinutes = SaleReminderPreferences.leadMinutes(context)
    val error = page.error
    var now by remember { mutableStateOf(Instant.now()) }
    val schedule = page.schedule
    val reminders = rememberSaleReminderActions(now)
    val date = now.atZone(saleZone).toLocalDate()
    val dayComplete = submitted.isEmpty() && saleDayComplete(now)
    val recommendationSlot = nextSaleSlot(now)
    val resultDate = if (submitted.isEmpty()) recommendationSlot.toLocalDate() else reservationDate(now)
    val recommendationKey = if (submitted.isEmpty()) recommendationSlot else null
    val catalog = controller.saleCatalog
    val directory = remember(catalog) {
        val names = catalog.optJSONArray("names") ?: JSONArray()
        List(names.length()) { index ->
            val row = names.getJSONObject(index)
            SaleStation(row.getString("name"), row.optString("abbr"), row.optString("en"),
                row.optString("bureau"), row.optString("city"))
        }
    }
    val stations = remember(directory, schedule) {
        supplementSaleStations(directory, schedule.keys)
    }
    val stationMap = remember(stations) { stations.associateBy { it.name } }
    fun search(name: String) {
        if (name !in stationMap) return
        now = Instant.now()
        input = name
        submitted = name
        history = repository.record(name)
        page.revision++
    }
    LaunchedEffect(active, date) {
        if (active) page.prepare(date, controller.saleSchedule, controller::requestSaleCatalog)
    }
    LaunchedEffect(active) {
        while (active) {
            now = Instant.now()
            delay(1000)
        }
    }
    val request = SaleResultsRequest(
        submitted, page.revision, date, recommendationKey, dayComplete, catalog, schedule,
    )
    LaunchedEffect(active, request) {
        if (active) page.update(request, repository, stations, stationMap, now)
    }
    MaterialExpressiveTheme(colorScheme = homeColorScheme(context, dark, pureBlack)) {
        val colors = MaterialTheme.colorScheme
        Surface(Modifier.fillMaxSize(), color = colors.surfaceContainer) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text(text(R.string.sale_title), fontFamily = projectTitleFont) },
                    navigationIcon = {
                        if (!embedded) FilledTonalIconButton(onBack, Modifier.padding(start = 8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, text(R.string.about_back))
                        }
                    },
                    actions = {
                        FilledTonalIconButton(
                            onClick = { onNavigate("/sale-time/reminders") },
                            modifier = Modifier.padding(end = 8.dp).testTag("sale-reminders-open"),
                        ) { Icon(Icons.Default.NotificationsActive, text(R.string.sale_reminders)) }
                    },
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceContainer),
                )
                SaleTimeControls(input, stations, sameCity, { input = it }, {
                    sameCity = it
                    repository.sameCity = it
                }) {
                    search(input.trim())
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(320.dp),
                    modifier = Modifier.weight(1f).testTag("sale-results"),
                    contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "history", span = { GridItemSpan(maxLineSpan) }) {
                        SaleHistory(history, stationMap.keys, ::search) {
                            repository.clearHistory()
                            history = emptyList()
                        }
                    }
                    if (!dayComplete) item(key = "heading", span = { GridItemSpan(maxLineSpan) }) {
                        Row(Modifier.fillMaxWidth().animateItem(
                            placementSpec = tween(360, easing = FastOutSlowInEasing),
                        )) {
                            Text(text(if (submitted.isEmpty()) R.string.sale_upcoming else R.string.sale_results),
                                Modifier.weight(1f).padding(vertical = 8.dp),
                                style = MaterialTheme.typography.titleLarge, fontFamily = projectTitleFont)
                            if (submitted.isNotEmpty()) TextButton(onClick = { input = ""; submitted = "" }) {
                                Text(text(R.string.sale_reset))
                            }
                        }
                    }
                    if (dayComplete) item(key = "day-complete", span = { GridItemSpan(maxLineSpan) }) {
                        SaleDayCompleteState(active, Modifier.fillMaxWidth().heightIn(min = 360.dp)
                            .animateItem(fadeInSpec = tween(260), fadeOutSpec = tween(220)))
                    }
                    if (loading && !dayComplete) item(span = { GridItemSpan(maxLineSpan) }) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    if (error && !dayComplete) item(span = { GridItemSpan(maxLineSpan) }) {
                        QueryErrorState(
                            text(R.string.sale_retry), active,
                            Modifier.testTag("sale-load-error"),
                            onRetry = {
                                controller.requestSaleCatalog()
                                page.revision++
                            },
                        )
                    }
                    val visible = if (dayComplete) emptyList() else if (submitted.isEmpty()) rows.filter {
                        it.time == recommendationSlot.toLocalTime()
                    }
                        else rows.filter { sameCity || it.name == submitted }
                    if (!dayComplete && !loading && !error && visible.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                        ExpressiveEmptyState(
                            message = text(if (submitted.isEmpty()) R.string.sale_no_upcoming else R.string.sale_empty),
                            visible = active,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp)
                                .testTag("sale-empty"),
                            artworkModifier = Modifier.testTag("sale-empty-artwork"),
                        )
                    }
                    items(visible, key = { "$resultDate:${it.time}:${it.name}" }) { row ->
                        val bureau = stationMap[row.name]?.bureau.orEmpty()
                        val reminder = reminderBookingAt(row.time, now, leadMinutes)
                            ?.takeUnless(reminders.wasDelivered)
                            ?.let { SaleReminder(row.name, it, bureau) }
                        SaleTimeCard(
                            row, bureau, now, resultDate,
                            subscribed = reminder != null && reminders.rows.any { it.id == reminder.id },
                            emphasizeStation = row.name == submitted,
                            onSubscribe = reminder?.let { { reminders.toggle(it) } },
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(260),
                                placementSpec = tween(360, easing = FastOutSlowInEasing),
                                fadeOutSpec = null,
                            ),
                        )
                    }
                }
            }
        }
    }
}
