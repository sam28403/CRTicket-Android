package cc.samlab.ticket.ui.station

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.rememberAppText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StationSearchField(
    station: String,
    suggestions: List<String>,
    onEdit: (String) -> Unit,
    onSelect: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tag: String = "station-query",
) {
    val textResources = rememberAppText()
    var expanded by remember(enabled) { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded && suggestions.isNotEmpty(),
        { expanded = it },
        modifier,
    ) {
        OutlinedTextField(
            value = station,
            onValueChange = { onEdit(it); expanded = true },
            placeholder = { Text(textResources(R.string.station_search_hint)) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            enabled = enabled,
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { expanded = false; onSubmit() }),
            modifier = Modifier.fillMaxWidth().testTag(tag)
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded && suggestions.isNotEmpty(), { expanded = false }) {
            suggestions.forEach { name ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = { onSelect(name); expanded = false },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StationBoardSearch(
    controller: StationBoardState,
    modifier: Modifier = Modifier,
) {
    val textResources = rememberAppText()
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = {
        keyboard?.hide()
        controller.request()
    }
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StationSearchField(
            controller.station, controller.suggestions, controller::editStation,
            controller::selectStation, submit, Modifier.weight(1f),
            enabled = !controller.loading,
        )
        Button(
            onClick = { submit() },
            enabled = !controller.loading,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.height(48.dp).testTag("station-submit"),
        ) { Text(textResources(R.string.action_query)) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StationBoardTabs(
    selected: StationTab,
    modifier: Modifier = Modifier,
    onMapSettings: () -> Unit = {},
    onSelect: (StationTab) -> Unit,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .horizontalScroll(rememberScrollState()).height(44.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StationTab.entries.forEachIndexed { index, tab ->
            ToggleButton(
                checked = tab == selected,
                enabled = tab != StationTab.MAP || cc.samlab.ticket.network.NetworkFeatures.enabled,
                onCheckedChange = { onSelect(tab) },
                modifier = Modifier.height(36.dp).testTag("station-tab-${tab.key}")
                    .semantics { role = Role.Tab; this.selected = tab == selected },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    StationTab.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) { Text(tab.title, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
            if (tab == StationTab.MAP) {
                IconButton(
                    onClick = onMapSettings,
                    enabled = cc.samlab.ticket.network.NetworkFeatures.enabled,
                    modifier = Modifier.size(36.dp).testTag("station-map-settings"),
                ) {
                    Icon(
                        Icons.Default.Settings,
                        androidx.compose.ui.res.stringResource(R.string.settings_map),
                        Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
