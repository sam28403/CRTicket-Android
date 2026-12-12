package cc.samlab.ticket

import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.ui.settings.SettingsPanel
import cc.samlab.ticket.ui.settings.StorageKind
import cc.samlab.ticket.ui.settings.StorageSnapshot
import cc.samlab.ticket.ui.settings.StorageUsageContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StorageUsageDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun showsOnlyNonzeroCategoriesAndSwitchesToEmptyAfterCleanup() {
        val fixture = TabletPageFixture(compose)
        val activity = fixture.activity
        val snapshot = mutableStateOf<StorageSnapshot?>(null)
        val mixed = StorageSnapshot(
            sizes = mapOf(StorageKind.SHARES to 8192L, StorageKind.TEST_ARTIFACTS to 0L),
            savedBytes = 4096L,
        )
        try {
            fixture.instrumentation.runOnMainSync {
                activity.findViewById<ComposeView>(R.id.expressive_navigation_view).setContent {
                    MaterialTheme {
                        SettingsPanel(rememberScrollState(), "settings-storage") {
                            StorageUsageContent(
                                snapshot = snapshot.value,
                                busy = false,
                                visible = true,
                                onClearAll = {},
                                onClearCategory = {},
                            )
                        }
                    }
                }
            }
            compose.onNodeWithText(activity.getString(R.string.status_loading)).assertIsDisplayed()
            compose.onNodeWithTag("storage-empty").assertDoesNotExist()
            compose.runOnIdle { snapshot.value = mixed }
            compose.onNodeWithTag("storage-category:SHARES").assertIsDisplayed()
            compose.onNodeWithTag("storage-category:TEST_ARTIFACTS").assertDoesNotExist()
            compose.onNodeWithTag("storage-clear-all").assertIsEnabled()
            compose.runOnIdle { snapshot.value = mixed.copy(sizes = mixed.sizes.mapValues { 0L }) }
            compose.onNodeWithText(activity.getString(R.string.storage_empty)).assertIsDisplayed()
            compose.onNodeWithTag("storage-category:SHARES").assertDoesNotExist()
            compose.onNodeWithTag("storage-clear-all").assertDoesNotExist()
        } finally {
            fixture.close()
        }
    }
}
