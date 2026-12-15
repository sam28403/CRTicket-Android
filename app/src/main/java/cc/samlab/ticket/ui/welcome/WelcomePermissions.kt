package cc.samlab.ticket.ui.welcome

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.settings.SettingsChevron
import cc.samlab.ticket.ui.settings.settingsRowShape

@Composable
internal fun WelcomePermissions(
    wide: Boolean,
    modifier: Modifier,
    scroll: ScrollState,
    beforeRequest: () -> Unit,
) {
    val items = welcomePermissions()
    val allowed = items.count { it.granted }
    Column(
        modifier.verticalScroll(scroll).testTag("welcome-permissions"),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                stringResource(R.string.welcome_permissions_title),
                Modifier.weight(1f),
                style = MaterialTheme.typography.headlineLarge,
            )
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Check, stringResource(R.string.permissions_allowed), Modifier.size(20.dp))
                    Text("$allowed / ${items.size}", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (wide) {
            val split = (items.size + 1) / 2
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                PermissionGroup(items.take(split), Modifier.weight(1f), beforeRequest)
                PermissionGroup(items.drop(split), Modifier.weight(1f), beforeRequest)
            }
        } else PermissionGroup(items, Modifier.fillMaxWidth(), beforeRequest)
    }
}

@Composable
private fun PermissionGroup(
    items: List<WelcomePermission>,
    modifier: Modifier,
    beforeRequest: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        items.forEachIndexed { index, item ->
            val tint by animateColorAsState(
                if (item.granted) colors.primary else colors.surfaceContainerHighest,
                label = "permission-icon",
            )
            Surface(
                onClick = {
                    beforeRequest()
                    item.open()
                },
                shape = settingsRowShape(index, items.size),
                color = colors.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = if (item.granted) CircleShape else MaterialTheme.shapes.medium,
                        color = tint,
                        contentColor = if (item.granted) colors.onPrimary else colors.onSurfaceVariant,
                    ) {
                        Icon(item.icon, null, Modifier.padding(10.dp).size(22.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(item.title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(item.status),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (item.granted) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                    if (item.granted) Icon(Icons.Rounded.Check, null, tint = colors.primary)
                    else SettingsChevron()
                }
            }
        }
    }
}
