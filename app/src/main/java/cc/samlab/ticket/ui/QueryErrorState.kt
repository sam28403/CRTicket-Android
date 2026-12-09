package cc.samlab.ticket.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.rememberAppText

@Composable
internal fun QueryErrorState(
    message: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onRetry: (() -> Unit)? = null,
) {
    val text = rememberAppText()
    Column(
        modifier.fillMaxWidth().padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ExpressiveEmptyState(
            message, active,
            artworkModifier = if (compact) Modifier.size(96.dp) else Modifier,
            artworkIcon = Icons.Outlined.ErrorOutline,
        )
        if (onRetry != null) {
            FilledTonalButton(onClick = onRetry) { Text(text(R.string.action_retry)) }
        }
    }
}
