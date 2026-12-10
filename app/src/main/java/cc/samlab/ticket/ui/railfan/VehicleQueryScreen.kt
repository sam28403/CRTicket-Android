package cc.samlab.ticket.ui.railfan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import cc.samlab.ticket.ui.trainlist.TrainListRow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.home.homeColorScheme
import cc.samlab.ticket.ui.home.projectTitleFont
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import cc.samlab.ticket.ui.trainlist.NativeTrainListController

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun VehicleQueryScreen(
    timetable: NativeTrainListController,
    dark: Boolean,
    pureBlack: Boolean,
    embedded: Boolean,
    active: Boolean,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    initialTrain: String = "",
    initialVehicle: String = "",
    initialSource: VehicleQuerySource = VehicleQuerySource.LiHugang,
) {
    val context = LocalContext.current.applicationContext
    val historyStore = remember(context) { VehicleSearchHistory(context) }
    var history by remember { mutableStateOf(historyStore.read()) }
    var input by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var submittedByTrain by rememberSaveable { mutableStateOf(false) }
    var source by rememberSaveable { mutableStateOf(initialSource) }
    var revision by remember { mutableIntStateOf(0) }
    val pages = remember { mutableStateListOf<VehicleQueryPage>() }
    val pageState = rememberSaveableStateHolder()
    var restoredTrainRows by remember { mutableStateOf<Map<String, TrainListRow>?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf<VehicleSearch?>(null) }
    var rows by remember { mutableStateOf<List<VehicleHistory>>(emptyList()) }
    var continuation by remember { mutableStateOf<LiHugangVehicleHistory.Continuation?>(null) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun search(
        value: String,
        forceTrain: Boolean = false,
        refresh: Boolean = false,
        rememberPrevious: Boolean = true,
        searchSource: VehicleQuerySource = source,
    ) {
        val parsed = when {
            forceTrain -> VehicleSearch(value, true)
            searchSource == VehicleQuerySource.LiHugang ->
                VehicleSearch.forTrain(value) ?: VehicleSearch.parse(value)
            else -> VehicleSearch.parse(value)
        }
        invalid = parsed == null
        if (parsed == null) return
        if (!refresh && rememberPrevious && (parsed != query || source != searchSource)) {
            pages.add(VehicleQueryPage(
                revision, query, source, rows, continuation,
                restoredTrainRows ?: timetable.vehicleRows.toMap(), error, loading,
            ))
        }
        job?.cancel()
        if (!refresh) restoredTrainRows = null
        input = parsed.keyword
        submitted = parsed.keyword
        submittedByTrain = parsed.byTrain
        source = searchSource
        query = parsed
        if (!refresh) history = historyStore.add(parsed.keyword)
        loading = true
        loadingMore = false
        refreshing = refresh
        error = false
        if (!refresh) {
            rows = emptyList()
            continuation = null
            revision++
        }
        val token = ++generation
        job = scope.launch {
            try {
                val result = VehicleQueryRepository.firstPage(parsed, searchSource)
                if (token == generation) {
                    rows = result.rows
                    continuation = result.continuation
                    restoredTrainRows = null
                    if (!parsed.byTrain) timetable.requestVehicleRows(result.rows, keepExisting = refresh)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (token == generation) error = true
            } finally {
                if (token == generation) {
                    loading = false
                    refreshing = false
                }
            }
        }
    }

    fun loadMore() {
        val page = continuation ?: return
        if (loading || loadingMore) return
        val token = ++generation
        loadingMore = true
        error = false
        job = scope.launch {
            try {
                val next = VehicleQueryRepository.loadMore(page)
                if (token == generation) {
                    val existing = rows.toHashSet()
                    val added = next.rows.filterNot { it in existing }
                    rows = rows + added
                    continuation = next.continuation
                    if (!page.byTrain && added.isNotEmpty()) {
                        timetable.appendVehicleRows(added, restoredTrainRows)
                        restoredTrainRows = null
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (token == generation) error = true
            } finally {
                if (token == generation) loadingMore = false
            }
        }
    }

    fun returnToPrevious() {
        if (pages.isEmpty()) {
            onBack()
            return
        }
        generation++
        job?.cancel()
        pageState.removeState(revision)
        val previous = pages.removeAt(pages.lastIndex)
        revision = previous.id
        query = previous.query
        source = previous.source
        input = previous.query?.keyword.orEmpty()
        submitted = input
        submittedByTrain = previous.query?.byTrain ?: false
        rows = previous.rows
        continuation = previous.continuation
        restoredTrainRows = previous.trainRows
        error = previous.error
        loading = false
        loadingMore = false
        refreshing = false
        invalid = false
        if (previous.loading && previous.query != null) {
            search(input, submittedByTrain, refresh = true, rememberPrevious = false)
        }
    }

    BackHandler(enabled = active && pages.isNotEmpty()) { returnToPrevious() }

    fun clearSearch() {
        pages.clear()
        restoredTrainRows = null
        revision++
        generation++
        job?.cancel()
        input = ""
        submitted = ""
        submittedByTrain = false
        query = null
        rows = emptyList()
        continuation = null
        loading = false
        loadingMore = false
        refreshing = false
        error = false
        invalid = false
    }

    LaunchedEffect(initialTrain, initialVehicle, initialSource) {
        val initial = VehicleSearch.forTrainRoute(initialTrain)
        if (submitted.isNotEmpty() && query == null) {
            search(submitted, submittedByTrain, rememberPrevious = false)
        } else if (initial != null) {
            search(initial.keyword, forceTrain = true, searchSource = initialSource)
        } else if (VehicleSearch.parse(initialVehicle) != null) {
            search(initialVehicle, searchSource = initialSource)
        }
    }
    MaterialExpressiveTheme(colorScheme = homeColorScheme(LocalContext.current, dark, pureBlack)) {
        val colors = MaterialTheme.colorScheme
        Surface(Modifier.fillMaxSize(), color = colors.surfaceContainer) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text(stringResource(R.string.railfan_vehicle), fontFamily = projectTitleFont) },
                    navigationIcon = {
                        if (!embedded) FilledTonalIconButton(
                            onClick = ::returnToPrevious,
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.about_back))
                        }
                    },
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceContainer),
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VehicleSearchField(
                        input, invalid,
                        onEdit = { input = it; invalid = false },
                        onClear = ::clearSearch,
                        onSearch = {
                            val sameTrain = submittedByTrain && input.trim().equals(submitted, ignoreCase = true)
                            search(input, forceTrain = sameTrain)
                        },
                        modifier = Modifier.weight(1f),
                        compact = true,
                        showCompactClear = submitted.isNotEmpty() && input == submitted,
                        placeholder = "G1",
                    )
                    VehicleQuerySourcePicker(
                        source,
                        onSourceChange = { selected ->
                            if (selected != source) {
                                if (query != null) {
                                    val draft = input
                                    val sameInput = draft.trim().equals(submitted, ignoreCase = true)
                                    search(submitted, forceTrain = submittedByTrain, searchSource = selected)
                                    if (!sameInput) input = draft
                                } else {
                                    source = selected
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                pageState.SaveableStateProvider(revision) {
                    if (query == null) VehicleQueryWelcome(
                            history, active, Modifier.weight(1f),
                            onClearHistory = { historyStore.clear(); history = emptyList() },
                            onSearch = { search(it) },
                        )
                    else key(revision) {
                        VehicleQueryResults(
                            query!!, rows, restoredTrainRows ?: timetable.vehicleRows, loading, refreshing, error,
                            Modifier.weight(1f),
                            onRefresh = { search(submitted, submittedByTrain, refresh = true) },
                            onRetry = { search(submitted, submittedByTrain, refresh = rows.isNotEmpty()) },
                            onVehicle = { search(it) },
                            onNavigate = onNavigate,
                            active = active,
                            onLoadMore = if (continuation == null) null else ::loadMore,
                            loadingMore = loadingMore,
                        )
                    }
                }
            }
        }
    }
}
