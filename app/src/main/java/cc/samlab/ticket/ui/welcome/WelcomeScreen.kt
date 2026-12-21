package cc.samlab.ticket.ui.welcome

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.ui.components.StepPageTransition

@Composable
internal fun WelcomeScreen(
    firstUse: Boolean,
    changes: String,
    onExit: () -> Unit,
    releaseNotesOnly: Boolean = false,
    onDownload: (() -> Unit)? = null,
    onImportBackup: () -> Unit = {},
    permissionScroll: Int? = null,
    savePermissionPage: (Int) -> Unit = {},
    leavePermissionPage: () -> Unit = {},
    announcement: cc.samlab.ticket.announcement.Announcement? = null,
    onComplete: () -> Unit,
) {
    var page by rememberSaveable {
        mutableIntStateOf(when {
            releaseNotesOnly -> 1
            firstUse && permissionScroll != null -> 2
            else -> 0
        })
    }
    val scroll = rememberScrollState()
    val permissions = rememberScrollState(permissionScroll ?: 0)
    fun move(delta: Int) {
        if (firstUse && page == 2) leavePermissionPage()
        page += delta
    }
    BackHandler { if (page > 0 && !releaseNotesOnly) move(-1) else onExit() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val wide = maxWidth >= 840.dp
            StepPageTransition(page, Modifier.fillMaxSize(), label = "welcome-page") { shown ->
                WelcomePage(
                    shown, firstUse, wide, changes, scroll,
                    permissionScroll = permissions,
                    beforePermissionRequest = { savePermissionPage(permissions.value) },
                    onNext = { if (page == shown) move(1) },
                    onExit = { if (page == shown) onExit() },
                    onDownload = onDownload?.let { action -> { if (page == shown) action() } },
                    onImportBackup = { if (page == shown) onImportBackup() },
                    announcement = announcement,
                    onComplete = { if (page == shown) onComplete() },
                )
            }
        }
    }
}
