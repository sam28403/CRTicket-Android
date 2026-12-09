package cc.samlab.ticket.ui.comparison

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.QueryErrorState
import cc.samlab.ticket.ui.home.homeColorScheme
import cc.samlab.ticket.ui.home.projectTitleFont
import cc.samlab.ticket.ui.railfan.RailfanPreferences
import cc.samlab.ticket.ui.trainlist.BindTrainListScroll
import cc.samlab.ticket.ui.trainlist.TrainListItem
import cc.samlab.ticket.ui.trainlist.TrainListScrollView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZoneId
import java.time.Instant

private val comparisonTimetableZones = listOf(ZoneId.of("Asia/Shanghai"), ZoneId.of("Asia/Vientiane"))

@Composable
internal fun TrainComparisonScreen(
    dark: Boolean,
    pureBlack: Boolean,
    embedded: Boolean,
    active: Boolean,
    lookup: TrainComparisonLookup,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val back by rememberUpdatedState(onBack)
    val navigate by rememberUpdatedState(onNavigate)
    val list = rememberLazyGridState()
    val input = rememberSaveable { mutableStateOf("") }
    val selected = rememberSaveable { mutableStateOf("") }
    val filter = rememberSaveable { mutableStateOf(TrainComparisonFilter.ALL) }
    AndroidView(
        factory = { TrainListScrollView(it).apply { id = R.id.expressive_train_comparison_view } },
        modifier = Modifier.fillMaxSize(),
        onRelease = { it.disposeContent() },
        update = { scroll ->
            scroll.setContent {
                TrainComparisonContent(
                    dark, pureBlack, embedded, active, scroll, lookup, list, input, selected, filter,
                    back, navigate,
                )
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TrainComparisonContent(
    dark: Boolean,
    pureBlack: Boolean,
    embedded: Boolean,
    active: Boolean,
    scroll: TrainListScrollView,
    lookup: TrainComparisonLookup,
    list: LazyGridState,
    inputState: MutableState<String>,
    selectedState: MutableState<String>,
    filterState: MutableState<TrainComparisonFilter>,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    BindTrainListScroll(scroll.adapter, list)
    var input by inputState
    var selected by selectedState
    var data by remember { mutableStateOf<TrainComparisonIndex?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var scrollJob by remember { mutableStateOf<Job?>(null) }
    val highlighted = remember(data, selected) { data?.find(selected).orEmpty().toSet() }
    var statuses by remember { mutableStateOf(lookup.latest) }
    val railfanEnabled by RailfanPreferences.rememberEnabled()
    val filter = filterState.value.takeUnless {
        it == TrainComparisonFilter.STOPPED && !railfanEnabled
    } ?: TrainComparisonFilter.ALL
    val visibleIndices = remember(data, filter, statuses) {
        data?.rows.orEmpty().mapIndexedNotNull { index, row ->
            index.takeIf { filter.includes(statuses[row.new]) }
        }
    }

    LaunchedEffect(filter, railfanEnabled) {
        if (filterState.value != filter) {
            filterState.value = filter
            list.requestScrollToItem(0)
        }
    }

    LaunchedEffect(retry) {
        failed = false
        try {
            data = loadTrainComparison(context.applicationContext)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    LaunchedEffect(data, active) {
        val rows = data?.rows ?: return@LaunchedEffect
        if (!active) return@LaunchedEffect
        val trains = rows.map { it.new }.distinct()
        var snapshotDays = emptyList<java.time.LocalDate>()
        while (true) {
            val now = Instant.now()
            val dates = comparisonTimetableZones.map { now.atZone(it).toLocalDate() }
            if (snapshotDays.isNotEmpty() && dates != snapshotDays) statuses = emptyMap()
            snapshotDays = dates
            val result = lookup.load(trains)
            if (result != null) statuses = result
            val nextMidnight = comparisonTimetableZones.zip(dates).minOf { (zone, date) ->
                date.plusDays(1).atStartOfDay(zone).toInstant()
            }
            val untilMidnight = Duration.between(Instant.now(), nextMidnight).toMillis()
            delay(untilMidnight.coerceAtLeast(1).let { if (result == null) minOf(it, 15_000) else it })
        }
    }
    fun search() {
        val number = normalizeComparisonNumber(input)
        val matches = data?.find(number).orEmpty()
        val position = visibleIndices.indexOfFirst { it in matches }
        val error = if (!validComparisonNumber(number)) R.string.train_comparison_invalid
            else if (position < 0) R.string.train_comparison_missing
            else null
        if (error != null) {
            Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
            return
        }
        input = number
        selected = number
        keyboard?.hide()
        scrollJob?.cancel()
        scrollJob = scope.launch {
            list.animateScrollToItem(position)
        }
    }

    MaterialExpressiveTheme(colorScheme = homeColorScheme(context, dark, pureBlack)) {
        val colors = MaterialTheme.colorScheme
        SideEffect {
            scroll.updateColor(colors.primary.toArgb(), colors.onSurfaceVariant.toArgb())
        }
        Surface(Modifier.fillMaxSize(), color = colors.surfaceContainer) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Text(stringResource(R.string.train_comparison_title), fontFamily = projectTitleFont)
                    },
                    navigationIcon = {
                        if (!embedded) FilledTonalIconButton(
                            onClick = onBack, modifier = Modifier.padding(start = 8.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.about_back))
                        }
                    },
                    actions = {
                        TrainComparisonFilterMenu(filter, railfanEnabled) { choice ->
                            if (choice != filter) {
                                scrollJob?.cancel()
                                filterState.value = choice
                                list.requestScrollToItem(0)
                            }
                        }
                    },
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceContainer),
                )
                TrainComparisonSearch(input, { input = it }, data != null, ::search)
                when {
                    failed -> QueryErrorState(
                        stringResource(R.string.train_comparison_error), active,
                        Modifier.weight(1f).testTag("train-comparison-error"),
                        onRetry = { retry++ },
                    )
                    data == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    visibleIndices.isEmpty() -> Text(
                        stringResource(R.string.train_comparison_missing),
                        modifier = Modifier.padding(16.dp),
                    )
                    else -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 320.dp),
                        state = list,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                            .testTag("train-comparison-list")
                            .onGloballyPositioned { scroll.updateBounds(it.boundsInRoot()) },
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(visibleIndices, key = { it }, contentType = { "train" }) { index ->
                            val row = data!!.rows[index]
                            val status = statuses[row.new]
                            val route = status?.queryRoute(row.new)
                            TrainListItem(
                                row.card,
                                highlighted = index in highlighted,
                                enabled = route != null,
                                error = status?.missing == true,
                                strikeTrainNumber = status?.inactive == true,
                                showMetrics = false,
                                stationCountLabel = row.old,
                                onClick = { route?.let(onNavigate) },
                            )
                        }
                    }
                }
            }
        }
    }
}
