package cc.samlab.ticket

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.ui.sale.nextSaleSlot
import cc.samlab.ticket.sale.SaleReminderPreferences
import java.time.Instant
import android.os.SystemClock
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaleTimeRecommendationDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun closedReminderStaysHiddenWhenSearchingRecommendedStation() {
        val fixture = TabletPageFixture(compose)
        val context = fixture.activity
        val prefs = context.getSharedPreferences("sale-time-query", 0)
        val original = SaleReminderPreferences.leadMinutes(context)
        val history = prefs.getString("history", null)
        val city = prefs.getBoolean("sameCity", true)
        try {
            val now = Instant.now()
            val slot = nextSaleSlot(now)
            org.junit.Assume.assumeTrue(slot.minusMinutes(30).toInstant() <= now)
            org.junit.Assume.assumeTrue(cc.samlab.ticket.sale.SaleReminderStore(context).read().isEmpty())
            SaleReminderPreferences.setLeadMinutes(context, 30)
            prefs.edit().putBoolean("sameCity", false).commit()
            fixture.navigate("/sale-time")
            val cards = compose.onAllNodes(SemanticsMatcher("Sale card") {
                it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("sale-card:") == true
            })
            compose.waitUntil(45_000) { cards.fetchSemanticsNodes().isNotEmpty() }
            val tag = cards.fetchSemanticsNodes().first().config[SemanticsProperties.TestTag]
            val station = tag.removePrefix("sale-card:")
            val bell = compose.onNodeWithTag("sale-subscribe:$station")
            bell.assertDoesNotExist()
            compose.onNodeWithTag("sale-query").performTextReplacement(station)
            compose.onAllNodes(hasText(station) and hasClickAction()).onLast().performClick()
            compose.mainClock.autoAdvance = false
            compose.onNodeWithTag("sale-search").performClick()
            repeat(24) {
                compose.mainClock.advanceTimeByFrame()
                bell.assertDoesNotExist()
            }
            compose.mainClock.autoAdvance = true
            compose.onNodeWithText("查询结果").assertIsDisplayed()
            compose.onNodeWithTag(tag).assertIsDisplayed()
            bell.assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
            SaleReminderPreferences.setLeadMinutes(context, original)
            prefs.edit().putString("history", history).putBoolean("sameCity", city).commit()
            fixture.close()
        }
    }

    @Test fun defaultCardsUseTheNextSaleSlot() {
        val fixture = TabletPageFixture(compose)
        val card = SemanticsMatcher("Sale time card") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("sale-card:") == true
        }
        try {
            val started = SystemClock.elapsedRealtime()
            fixture.evaluate("window.crticketNavigate('/sale-time')")
            compose.waitUntil(60_000) {
                compose.onAllNodes(card).fetchSemanticsNodes().isNotEmpty()
            }
            println("SALE_RECOMMENDATION_READY_MS=${SystemClock.elapsedRealtime() - started}")
            val slot = nextSaleSlot(Instant.now())
            val expected = slot.toLocalTime().toString()
            val lead = SaleReminderPreferences.leadMinutes(fixture.activity)
            val cutoff = slot.minusMinutes(lead.toLong()).toInstant()
            val tags = compose.onAllNodes(card).fetchSemanticsNodes().map {
                it.config[SemanticsProperties.TestTag]
            }
            tags.forEach { tag ->
                val station = tag.removePrefix("sale-card:")
                val bell = compose.onNodeWithTag("sale-subscribe:$station")
                if (Instant.now().isBefore(cutoff)) bell.assertIsEnabled()
                else bell.assertDoesNotExist()
                compose.onAllNodes(hasText(expected) and hasAnyAncestor(hasTestTag(tag)))
                    .assertCountEquals(1)
            }
            compose.onNodeWithText("起售时间", substring = false).assertDoesNotExist()
            fixture.capture("sale-time-next-slot")
        } catch (failure: Throwable) {
            fixture.capture("sale-time-next-slot-failure")
            throw failure
        } finally {
            fixture.close()
        }
    }
}
