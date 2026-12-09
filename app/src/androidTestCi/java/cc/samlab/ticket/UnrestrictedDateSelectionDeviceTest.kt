package cc.samlab.ticket

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.settings.DEVELOPER_OPTIONS_PREFERENCES
import cc.samlab.ticket.ui.settings.UNRESTRICTED_DATE_SELECTION
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UnrestrictedDateSelectionDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun switchControlsTrainQueryAndMonitorDatePickers() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences(DEVELOPER_OPTIONS_PREFERENCES, 0)
        val original = preferences.all
        preferences.edit().remove(UNRESTRICTED_DATE_SELECTION)
            .putBoolean("networkEnabled", true)
            .putBoolean("lltAutoUpdate", false)
            .commit()
        var fixture: TabletPageFixture? = null
        try {
            val page = TabletPageFixture(compose)
            fixture = page
            val today = LocalDate.now(ZoneId.of("Asia/Shanghai"))
            val number = NumberFormat.getIntegerInstance(page.activity.resources.configuration.locales[0])
            val title = page.activity.getString(R.string.developer_unrestricted_date_selection)
            val setting = compose.onNodeWithContentDescription(title)
            val confirm = compose.onNodeWithText(page.activity.getString(R.string.action_confirm))
            val cancel = compose.onNodeWithText(page.activity.getString(R.string.action_cancel))
            val wheelToggle = compose.onNodeWithTag("date-picker-wheel-toggle")
            val yearWheel = compose.onNodeWithTag("date-wheel-year")

            page.navigate("/settings/developer")
            compose.onNodeWithText(page.activity.getString(R.string.developer_remove_restrictions)).assertExists()
            setting.performScrollTo().assertIsOff()
            setting.performClick().assertIsOn()
            assertTrue(preferences.getBoolean(UNRESTRICTED_DATE_SELECTION, false))

            for ((route, tag, targetYear) in listOf(
                Triple("/train", "train-query-date", today.year - 3),
                Triple("/monitor", "monitor-date", today.year + 3),
            )) {
                page.navigate(route)
                compose.waitUntil(20_000) {
                    compose.onAllNodesWithTag(tag).fetchSemanticsNodes()
                        .any { SemanticsProperties.Disabled !in it.config }
                }
                val dateField = compose.onNodeWithTag(tag)
                dateField.performClick()
                wheelToggle.performClick()
                val config = yearWheel.fetchSemanticsNode().config
                val selectedYear = number.parse(config[SemanticsProperties.StateDescription])!!.toInt()
                val position = config[SemanticsProperties.ProgressBarRangeInfo].current
                yearWheel.performSemanticsAction(SemanticsActions.SetProgress) {
                    assertTrue(it(position + targetYear - selectedYear))
                }
                compose.waitForIdle()
                wheelToggle.performClick()
                confirm.performClick()

                dateField.performClick()
                wheelToggle.performClick()
                assertEquals(targetYear, number.parse(
                    yearWheel.fetchSemanticsNode().config[SemanticsProperties.StateDescription],
                )!!.toInt())
                cancel.performClick()
            }

            page.navigate("/settings/developer")
            setting.performScrollTo().assertIsOn().performClick().assertIsOff()
            assertFalse(preferences.getBoolean(UNRESTRICTED_DATE_SELECTION, true))
            page.navigate("/monitor")
            compose.onNodeWithTag("monitor-date").performClick()
            wheelToggle.performClick()
            val boundedYear = number.parse(
                yearWheel.fetchSemanticsNode().config[SemanticsProperties.StateDescription],
            )!!.toInt()
            assertTrue(boundedYear in today.year..today.plusDays(14).year)
            cancel.performClick()
        } finally {
            val restore = preferences.edit()
            for (key in listOf(UNRESTRICTED_DATE_SELECTION, "visible", "networkEnabled", "lltAutoUpdate")) {
                val value = original[key] as? Boolean
                if (value == null) restore.remove(key) else restore.putBoolean(key, value)
            }
            restore.commit()
            fixture?.close()
        }
    }
}
