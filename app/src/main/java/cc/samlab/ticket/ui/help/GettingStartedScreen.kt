package cc.samlab.ticket.ui.help

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import cc.samlab.ticket.ui.components.StepPageTransition
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.home.*

private class GuideStep(val message: Int, vararg val routes: String)

private val steps = listOf(
    GuideStep(R.string.guide_search, "/train", "/station", "/list"),
    GuideStep(R.string.guide_sale, "/sale-time", "/monitor"),
    GuideStep(R.string.guide_ticket, "/", "/history", "/user"),
    GuideStep(R.string.guide_more, "/travel"),
    GuideStep(R.string.guide_fan),
)

@Composable
internal fun GettingStartedScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val progress = rememberGuideProgress()
    var index by remember(progress) { mutableIntStateOf(progress.page().coerceIn(steps.indices)) }

    // Replaying from Help also creates a resumable visit. Do not change the
    // outgoing menu layout in the click handler before navigation starts.
    LaunchedEffect(progress) { progress.start() }

    fun move(page: Int) {
        index = page
        progress.save(page)
    }

    fun finish() {
        progress.clear()
        onBack()
    }

    val last = index == steps.lastIndex
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HelpTopicHeader(stringResource(R.string.guide_title), onBack)
        StepPageTransition(
            page = index,
            modifier = Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth(),
            label = "guide-step",
        ) { page ->
            val step = steps[page]
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp).testTag("guide-$page"),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                GuideCard(page, stringResource(step.message))
                if (page == 0) HomeSearchField { onNavigate("/search") }
                val entries = step.routes.map { route -> ticketDestinations.single { it.route == route } }
                if (entries.isNotEmpty()) HomeDestinations(entries, 0, onNavigate)
                if (step.message == R.string.guide_more) HomeUtilities(onNavigate)
                if (step.message == R.string.guide_fan) {
                    Box(Modifier.widthIn(max = 320.dp).align(Alignment.CenterHorizontally)) {
                        cc.samlab.ticket.ui.settings.ArrivalIllustration(visible = true)
                    }
                    cc.samlab.ticket.ui.settings.RailfanToolsRow()
                    FilledTonalButton(
                        onClick = { onNavigate("/settings") },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) { Text(stringResource(R.string.guide_more_settings)) }
                }
            }
        }
        FlowRow(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            if (!last) {
                TextButton(onClick = ::finish) { Text(stringResource(R.string.welcome_backup_skip)) }
            }
            if (index > 0) {
                FilledTonalIconButton(
                    onClick = { if (index > 0) move(index - 1) },
                    modifier = Modifier.testTag("guide-prev"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.about_back))
                }
            }
            Button(
                onClick = { if (index == steps.lastIndex) finish() else move(index + 1) },
                modifier = Modifier.testTag("guide-next"),
            ) { Text(stringResource(if (last) R.string.quiz_done else R.string.welcome_next)) }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun GuideCard(page: Int, message: String) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.primaryContainer) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("${page + 1} / ${steps.size}", style = MaterialTheme.typography.labelLarge)
                LinearWavyProgressIndicator(
                    progress = { (page + 1f) / steps.size },
                    modifier = Modifier.weight(1f),
                    color = colors.onPrimaryContainer,
                    trackColor = colors.onPrimaryContainer.copy(alpha = 0.18f),
                )
            }
            Text(
                message, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
