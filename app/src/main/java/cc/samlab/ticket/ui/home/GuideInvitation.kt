package cc.samlab.ticket.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.help.rememberGuideProgress

@Composable
internal fun GuideInvitation(onNavigate: (String) -> Unit) {
    val progress = rememberGuideProgress()
    val pending = progress.pending()
    AnimatedVisibility(
        visible = pending,
        enter = fadeIn(tween(220)) + expandVertically(tween(320, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(180)) + shrinkVertically(tween(320, easing = FastOutSlowInEasing)),
    ) {
        InvitationCard(
            enabled = pending,
            onStart = { onNavigate("/help/guide") },
            onDismiss = progress::clear,
        )
    }
}

@Composable
private fun InvitationCard(enabled: Boolean, onStart: () -> Unit, onDismiss: () -> Unit) {
    Surface(
        onClick = onStart,
        enabled = enabled,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).testTag("guide-invitation"),
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.guide_title),
                modifier = Modifier.weight(1f).padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            IconButton(
                onClick = onDismiss,
                enabled = enabled,
                modifier = Modifier.align(Alignment.Top).testTag("guide-dismiss"),
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.vehicle_photo_close),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}
