package cc.samlab.ticket.ui.help

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.home.homeColorScheme
import cc.samlab.ticket.ui.settings.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveHelpScreen(
    location: String,
    dark: Boolean,
    pureBlack: Boolean,
    embedded: Boolean,
    active: Boolean,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val topic = helpTopics.firstOrNull { it.route == location.substringBefore('?') }
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        state = rememberTopAppBarState(),
        canScroll = { active },
    )
    MaterialExpressiveTheme(colorScheme = homeColorScheme(LocalContext.current, dark, pureBlack)) {
        Surface(
            modifier = Modifier.fillMaxSize().then(
                if (topic == null) Modifier.nestedScroll(behavior.nestedScrollConnection)
                else Modifier,
            ),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(Modifier.testTag(if (topic == null) "help-index" else "help-${topic.id}")) {
                if (topic == null) {
                    SettingsHeader(
                        behavior, onBack, embedded,
                        title = stringResource(R.string.home_help),
                    )
                } else {
                    HelpTopicHeader(stringResource(topic.title), onBack)
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    SettingsPanel(rememberScrollState(), "help-content", embedded) {
                        if (topic == null) {
                            SettingsGroup(stringResource(R.string.home_help_description), first = true) {
                                helpTopics.forEachIndexed { index, item ->
                                    SettingsRow(
                                        stringResource(item.title), "", index, helpTopics.size, true,
                                        onClick = { onNavigate(item.route) },
                                    )
                                }
                            }
                        } else {
                            SettingsGroup(stringResource(R.string.help_questions), first = true) {
                                HelpTextCard(stringResource(topic.question), stringResource(topic.answer))
                                if (topic.id == "general") {
                                    HelpTextCard(null, stringResource(R.string.help_failure_reports))
                                }
                            }
                            if (topic.id == "query") {
                                SettingsGroup(stringResource(R.string.train_comparison_title)) {
                                    HelpTextCard(null, stringResource(R.string.help_comparison_answer))
                                }
                                SettingsGroup(stringResource(R.string.travel_title)) {
                                    HelpTextCard(null, stringResource(R.string.help_travel_answer))
                                }
                            }
                            SettingsGroup(stringResource(R.string.help_rules)) {
                                if (topic.id == "vehicle") {
                                    HelpTextCard(null, stringResource(R.string.vehicle_query_source_rules))
                                }
                                HelpTextCard(null, stringResource(topic.rules))
                                if (cc.samlab.ticket.BuildConfig.CI_BUILD && topic.id == "backup") {
                                    HelpTextCard(null, stringResource(R.string.help_developer_timetables))
                                }
                            }
                        }
                        androidx.compose.foundation.layout.Spacer(
                            Modifier.fillMaxWidth().height(24.dp).testTag("help-content-end"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpTextCard(title: String?, body: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(Modifier.padding(20.dp)) {
            if (title != null) Text(
                title,
                modifier = Modifier.padding(bottom = 12.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(body, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
