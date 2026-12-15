package cc.samlab.ticket

import android.app.Activity
import android.app.Instrumentation.ActivityMonitor
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.provider.Settings
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import cc.samlab.ticket.backup.BackupPermissionAccess
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.welcome.WelcomeActivity
import cc.samlab.ticket.ui.welcome.WelcomeScreen
import cc.samlab.ticket.ui.home.homeColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.Before
import org.junit.After
import cc.samlab.ticket.backup.BackupPermissionReview
import cc.samlab.ticket.ui.notice.IMPORTANT_NOTICE_SUPPRESSED
import org.junit.runner.RunWith
import java.io.File
import org.json.JSONObject

@RunWith(AndroidJUnit4::class)
class WelcomeBackupDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private var notice: Boolean? = null
    private var review: Set<String>? = null

    @Before fun isolateStartupDialogs() {
        val android = context.getSharedPreferences("android", Context.MODE_PRIVATE)
        notice = android.all[IMPORTANT_NOTICE_SUPPRESSED] as? Boolean
        android.edit().putBoolean(IMPORTANT_NOTICE_SUPPRESSED, true).commit()
        val preferences = BackupPermissionReview.preferences(context)
        review = preferences.getStringSet("features", null)?.toSet()
        preferences.edit().clear().commit()
    }

    @After fun restoreStartupDialogs() {
        context.getSharedPreferences("android", Context.MODE_PRIVATE).edit().apply {
            notice?.let { putBoolean(IMPORTANT_NOTICE_SUPPRESSED, it) }
                ?: remove(IMPORTANT_NOTICE_SUPPRESSED)
        }.commit()
        BackupPermissionReview.preferences(context).edit().apply {
            review?.let { putStringSet("features", it) } ?: remove("features")
        }.commit()
    }

    @Test fun selectedWelcomeBackupOpensRestoreSelectionAfterStartup() {
        initialImport("[]")
    }

    @Test fun encryptedWelcomeBackupUnlocksBeforeOfferingRestore() {
        val vector = JSONObject(instrumentation.context.assets
            .open("backup-encryption-v1.json").bufferedReader().use { it.readText() })
        initialImport(vector.getJSONObject("encrypted").toString(), vector.getString("password"))
    }

    @Test fun welcomeImportKeepsDeniedAlarmSettingAndRestoresSearchPreference() {
        org.junit.Assume.assumeFalse(BackupPermissionAccess.read(context).saleAlarm)
        val sale = context.getSharedPreferences("sale-reminder-settings", Context.MODE_PRIVATE)
        val query = context.getSharedPreferences("sale-time-query", Context.MODE_PRIVATE)
        val alarm = sale.all["alarm"] as? Boolean
        val sameCity = query.all["sameCity"] as? Boolean
        try {
            sale.edit().remove("alarm").commit()
            query.edit().putBoolean("sameCity", true).commit()
            initialImport(
                """{"app":"CRTicket","schemaVersion":2,"contents":["settings"],"tickets":[],
                    "settings":{"native":{"saleAlarmEnabled":true,"saleSameCity":false}}}""",
            ) {
                compose.onNodeWithText(context.getString(R.string.settings_start_import)).performClick()
                compose.waitUntil(15_000) { !query.getBoolean("sameCity", true) }
                val review = BackupPermissionReview.preferences(context)
                // Wait for WebView confirmation and the native completion callback before teardown.
                compose.waitUntil(15_000) { review.contains("features") }
                assertTrue(!sale.contains("alarm"))
                assertTrue(review.getStringSet("features", emptySet()).orEmpty().isEmpty())
            }
        } finally {
            sale.edit().apply {
                if (alarm == null) remove("alarm") else putBoolean("alarm", alarm)
            }.commit()
            query.edit().apply {
                if (sameCity == null) remove("sameCity") else putBoolean("sameCity", sameCity)
            }.commit()
        }
    }

    private fun initialImport(text: String, password: String? = null, confirm: (() -> Unit)? = null) {
        WelcomeTestState(context).use {
            val backup = File(context.cacheDir, "welcome-backup-test.json").apply {
                writeText(text)
            }
            val monitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
            var activity: MainActivity? = null
            try {
                context.startActivity(Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_WELCOME_BACKUP, Uri.fromFile(backup).toString())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                activity = checkNotNull(instrumentation.waitForMonitorWithTimeout(monitor, 15_000))
                    as MainActivity
                instrumentation.runOnMainSync {
                    activity.setShowWhenLocked(true)
                    activity.setTurnScreenOn(true)
                }
                val fixture = BackupDeviceFixture(compose, activity)
                try {
                    compose.waitUntil(10_000) { fixture.evaluate("location.hash === '#/settings'") == "true" }
                } catch (error: androidx.compose.ui.test.ComposeTimeoutException) {
                    val route = fixture.evaluate("JSON.stringify([location.hash, document.readyState])")
                    val passwordVisible = compose.onAllNodesWithTag("backup-password").fetchSemanticsNodes().size
                    throw AssertionError("Restore route $route, password fields $passwordVisible", error)
                }
                if (password != null) {
                    compose.waitUntil(20_000) {
                        runCatching {
                            compose.onAllNodesWithTag("backup-password").fetchSemanticsNodes().isNotEmpty()
                        }.getOrDefault(false)
                    }
                    compose.onNodeWithText(context.getString(R.string.settings_start_import))
                        .assertDoesNotExist()
                    capture("backup-password.png")
                    compose.onNodeWithTag("backup-password").performTextInput(password)
                    compose.onNodeWithTag("backup-password-submit").performClick()
                }
                compose.waitUntil(20_000) {
                    runCatching {
                        compose.onAllNodesWithText(context.getString(R.string.settings_start_import))
                            .fetchSemanticsNodes().isNotEmpty()
                    }.getOrDefault(false)
                }
                if (confirm != null) {
                    confirm()
                    return
                }
                val category = if (password == null) R.string.backup_content_tickets
                    else R.string.backup_content_profile
                compose.onNode(hasText(context.getString(category)) and isToggleable())
                    .assertIsOn()
                compose.onNodeWithText(context.getString(R.string.action_cancel)).performClick()
                compose.onNodeWithText(context.getString(R.string.settings_start_import)).assertDoesNotExist()
            } finally {
                instrumentation.removeMonitor(monitor)
                instrumentation.runOnMainSync { activity?.finish() }
                activity?.let { closing -> compose.waitUntil(10_000) { closing.isDestroyed } }
                backup.delete()
            }
        }
    }

    @Test fun termsLeadToPermissionsThenBackupAndOnlySkipCompletesWelcome() {
        val monitor = instrumentation.addMonitor(WelcomeActivity::class.java.name, null, false)
        context.startActivity(WelcomeActivity.releaseNotesIntent(context)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val activity = checkNotNull(instrumentation.waitForMonitorWithTimeout(monitor, 10_000))
            as WelcomeActivity
        instrumentation.removeMonitor(monitor)
        var imported = 0
        var completed = 0
        try {
            instrumentation.runOnMainSync {
                activity.setShowWhenLocked(true)
                activity.setTurnScreenOn(true)
                activity.setContent {
                    MaterialTheme(colorScheme = homeColorScheme(context, isSystemInDarkTheme())) {
                        WelcomeScreen(
                            firstUse = true,
                            changes = "",
                            onExit = {},
                            onImportBackup = { imported++ },
                            onComplete = { completed++ },
                        )
                    }
                }
            }
            compose.waitUntil(10_000) {
                runCatching {
                    compose.onAllNodesWithTag("welcome-next").fetchSemanticsNodes().isNotEmpty()
                }.getOrDefault(false)
            }
            compose.onNodeWithTag("welcome-import-backup").assertDoesNotExist()
            compose.onNodeWithTag("welcome-next").performClick()
            compose.onNodeWithText(context.getString(R.string.welcome_read_all)).assertIsNotEnabled()
            compose.onNodeWithText(context.getString(R.string.welcome_terms_end)).performScrollTo()
            compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            if (context.resources.configuration.screenWidthDp >= 840) {
                val agree = compose.onNodeWithText(context.getString(R.string.welcome_agree))
                    .fetchSemanticsNode().boundsInRoot
                val decline = compose.onNodeWithText(context.getString(R.string.welcome_decline))
                    .fetchSemanticsNode().boundsInRoot
                assertEquals(agree.top, decline.top, 1f)
                assertTrue(decline.left > agree.right)
                val actions = compose.onNodeWithTag("welcome-terms-actions")
                    .fetchSemanticsNode().boundsInRoot
                val content = compose.onNodeWithTag("welcome-content")
                    .fetchSemanticsNode().boundsInRoot
                assertTrue(content.bottom - actions.bottom < 64 * context.resources.displayMetrics.density)
            }
            capture("welcome-terms.png")
            compose.onNodeWithText(context.getString(R.string.welcome_agree)).performClick()
            compose.onNodeWithText(context.getString(R.string.welcome_permissions_title)).assertIsDisplayed()
            compose.onNodeWithTag("welcome-import-backup").assertDoesNotExist()
            if (Build.VERSION.SDK_INT >= 36) {
                val manager = context.getSystemService(android.app.NotificationManager::class.java)
                val allowed = manager.areNotificationsEnabled() && manager.canPostPromotedNotifications()
                val status = if (allowed) R.string.permissions_allowed else R.string.permissions_not_allowed
                compose.onNode(
                    hasText(context.getString(R.string.permissions_live_updates)) and
                        hasText(context.getString(status)),
                ).assertExists()
            }
            capture("welcome-permissions.png")
            buildList {
                add(R.string.permissions_notifications)
                if (Build.VERSION.SDK_INT >= 36) add(R.string.permissions_live_updates)
                add(R.string.permissions_location)
                if (Build.VERSION.SDK_INT >= 29) add(R.string.permissions_background_location)
                if (Build.VERSION.SDK_INT >= 31) add(R.string.permissions_exact_alarms)
                if (Build.VERSION.SDK_INT >= 34) add(R.string.sale_mode_alarm)
                add(R.string.permissions_dnd)
                add(R.string.permissions_battery)
                add(R.string.welcome_install_updates)
            }.forEach { label ->
                compose.onNodeWithText(context.getString(label)).performScrollTo()
                    .assertIsDisplayed().assertHasClickAction()
            }
            verifySystemSettings()
            compose.onNodeWithTag("welcome-permissions-next").performClick()
            androidx.test.espresso.Espresso.pressBack()
            compose.onNodeWithTag("welcome-permissions-next").assertIsDisplayed().performClick()
            compose.onNodeWithText(context.getString(R.string.welcome_backup_message)).assertIsDisplayed()
            capture("welcome-backup.png")
            compose.onNodeWithTag("welcome-import-backup").performClick()
            compose.runOnIdle {
                assertEquals(1, imported)
                assertEquals(0, completed)
            }
            compose.onNodeWithTag("welcome-skip-backup").assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals(1, completed) }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private fun verifySystemSettings() {
        val opened = java.util.concurrent.atomic.AtomicReference<Intent>()
        val monitor = object : ActivityMonitor() {
            override fun onStartActivity(intent: Intent): ActivityResult {
                opened.set(intent)
                return ActivityResult(Activity.RESULT_CANCELED, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            val entries = buildMap {
                put(R.string.welcome_install_updates, Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                put(R.string.permissions_dnd, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                put(R.string.permissions_battery, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                if (Build.VERSION.SDK_INT >= 31) {
                    put(R.string.permissions_exact_alarms, Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                }
                if (Build.VERSION.SDK_INT >= 34) {
                    put(R.string.sale_mode_alarm, Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                }
                if (Build.VERSION.SDK_INT >= 36) {
                    val enabled = context.getSystemService(android.app.NotificationManager::class.java)
                        .areNotificationsEnabled()
                    put(R.string.permissions_live_updates, if (enabled) {
                        Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS
                    } else Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                }
            }
            entries.forEach { (label, action) ->
                compose.onNodeWithText(context.getString(label)).performScrollTo().performClick()
                compose.waitUntil(5_000) { opened.get()?.action == action }
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    private fun capture(name: String) {
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            File(context.getExternalFilesDir(null), name).outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        }
    }
}
