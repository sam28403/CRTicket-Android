package cc.samlab.ticket.ui.welcome

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.announcement.Announcement
import cc.samlab.ticket.announcement.Announcements

@Composable
internal fun AnnouncementScreen(close: () -> Unit) {
    val notice = Announcements.current
    if (notice.body.isBlank()) {
        LaunchedEffect(Unit) { close() }
        return
    }
    key(notice.body) {
        WelcomeScreen(
            firstUse = false,
            changes = notice.body,
            announcement = notice,
            releaseNotesOnly = true,
            onExit = close,
            onComplete = close,
        )
    }
}

@Composable
internal fun AnnouncementActions(notice: Announcement, close: () -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).toggleable(notice.muted, role = Role.Checkbox) {
                Announcements.mute(context, notice, it)
            }.padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = notice.muted, onCheckedChange = null)
            Text(stringResource(R.string.announcement_mute), Modifier.padding(horizontal = 10.dp))
        }
        Button(onClick = close, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.announcement_close))
        }
    }
}
