package cc.samlab.ticket

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.notice.IMPORTANT_NOTICE_SUPPRESSED
import cc.samlab.ticket.ui.welcome.WelcomeActivity
import cc.samlab.ticket.ui.welcome.WelcomeState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SetupWizardDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun missingActivityBundleRestoresOnlyTheMatchingPermissionTask() {
        WelcomeTestState(context).use {
            context.getSharedPreferences("welcome", Context.MODE_PRIVATE).edit().remove("terms").commit()
            val monitor = instrumentation.addMonitor(WelcomeActivity::class.java.name, null, false)
            var first: WelcomeActivity? = null
            var restored: WelcomeActivity? = null
            try {
                context.startActivity(Intent(context, WelcomeActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                first = monitor.waitForActivityWithTimeout(10_000) as WelcomeActivity
                val task = first.taskId
                WelcomeState.savePermissionPage(context, task, 120)
                assertNull(WelcomeState.permissionScroll(context, task + 1))
                assertTrue(WelcomeState.needsTerms(context))
                instrumentation.runOnMainSync {
                    first.startActivity(Intent(first, WelcomeActivity::class.java))
                }
                restored = monitor.waitForActivityWithTimeout(10_000) as WelcomeActivity
                assertEquals(task, restored.taskId)
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithTag("welcome-permissions-next").fetchSemanticsNodes().isNotEmpty()
                }
                pressBack()
                compose.onNodeWithText(context.getString(R.string.welcome_terms_title)).assertIsDisplayed()
                assertNull(WelcomeState.permissionScroll(context, task))
                assertTrue(WelcomeState.needsTerms(context))
            } finally {
                instrumentation.removeMonitor(monitor)
                instrumentation.runOnMainSync {
                    restored?.finish()
                    first?.finish()
                }
            }
        }
    }

    @Test fun declineExitsAndNextLaunchRequiresSetupUntilBackupIsSkipped() {
        val developer = context.getSharedPreferences("developer-options", Context.MODE_PRIVATE)
        val android = context.getSharedPreferences("android", Context.MODE_PRIVATE)
        val visible = developer.all["visible"] as? Boolean
        val notice = android.all[IMPORTANT_NOTICE_SUPPRESSED] as? Boolean
        WelcomeTestState(context).use {
            developer.edit().putBoolean("visible", true).commit()
            android.edit().putBoolean(IMPORTANT_NOTICE_SUPPRESSED, true).commit()
            val monitor = instrumentation.addMonitor(WelcomeActivity::class.java.name, null, false)
            var fixture: TabletPageFixture? = null
            var main: MainActivity? = null
            try {
                fixture = TabletPageFixture(compose)
                fixture.navigate("/settings/developer")
                val wizard = compose.onNodeWithText(context.getString(R.string.debug_rerun_setup_wizard))
                val crash = compose.onNodeWithText(context.getString(R.string.failure_test_main))
                crash.performScrollTo().assertIsDisplayed()
                wizard.assertIsDisplayed()
                assertTrue(wizard.fetchSemanticsNode().boundsInRoot.top < crash.fetchSemanticsNode().boundsInRoot.top)
                wizard.performClick()
                val first = checkNotNull(monitor.waitForActivityWithTimeout(15_000))
                openTerms()
                compose.waitUntil(10_000) { fixture.activity.isDestroyed }
                assertTrue(first.isTaskRoot)
                compose.onNodeWithText(context.getString(R.string.welcome_decline)).performClick()
                compose.waitUntil(10_000) { first.isDestroyed }
                assertTrue(WelcomeState.needsTerms(context))

                val relaunch = instrumentation.addMonitor(WelcomeActivity::class.java.name, null, false)
                val second = try {
                    context.startActivity(Intent(context, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    checkNotNull(relaunch.waitForActivityWithTimeout(15_000))
                } finally {
                    instrumentation.removeMonitor(relaunch)
                }
                assertNotSame(first, second)
                openTerms()
                pressBack()
                openTerms()
                compose.onNodeWithText(context.getString(R.string.welcome_terms_end)).performScrollTo()
                compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
                compose.onNodeWithText(context.getString(R.string.welcome_agree)).performClick()
                compose.onNodeWithTag("welcome-permissions-next").assertIsDisplayed().performClick()
                compose.onNodeWithTag("welcome-import-backup").assertIsDisplayed()
                val home = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
                try {
                    compose.onNodeWithTag("welcome-skip-backup").performClick()
                    main = home.waitForActivityWithTimeout(15_000) as? MainActivity
                    val activity = checkNotNull(main)
                    compose.waitUntil(15_000) {
                        second.isDestroyed && compose.onAllNodesWithText(context.getString(R.string.home_title))
                            .fetchSemanticsNodes().isNotEmpty()
                    }
                    assertTrue(activity.isTaskRoot)
                    assertFalse(WelcomeState.required(context))
                    assertTrue(developer.getBoolean("visible", false))
                    compose.onNodeWithTag("settings-developer").assertDoesNotExist()
                } finally {
                    instrumentation.removeMonitor(home)
                }
            } finally {
                instrumentation.removeMonitor(monitor)
                instrumentation.runOnMainSync { main?.finish() }
                if (fixture?.activity?.isDestroyed == false) fixture.close()
                developer.edit().apply {
                    if (visible == null) remove("visible") else putBoolean("visible", visible)
                }.commit()
                android.edit().apply {
                    if (notice == null) remove(IMPORTANT_NOTICE_SUPPRESSED)
                    else putBoolean(IMPORTANT_NOTICE_SUPPRESSED, notice)
                }.commit()
            }
        }
    }

    private fun openTerms() {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("welcome-next").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("welcome-next").performClick()
        compose.onNodeWithText(context.getString(R.string.welcome_terms_title)).assertIsDisplayed()
    }
}
