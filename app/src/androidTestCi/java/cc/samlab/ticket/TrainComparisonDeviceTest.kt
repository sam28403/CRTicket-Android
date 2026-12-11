package cc.samlab.ticket

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.network.NetworkFeatures
import cc.samlab.ticket.ui.railfan.RailfanPreferences
import cc.samlab.ticket.ui.comparison.loadTrainComparison
import cc.samlab.ticket.ui.settings.TRAIN_COMPARISON_ROUTE
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrainComparisonDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun comparisonFiltersRedCardsAndPreservesCrossedOutTrains() {
        assumeTrue(BuildConfig.BUILD_TYPE == "ciOffline")
        val fixture = TabletPageFixture(compose)
        val savedRailfan = RailfanPreferences.enabled(fixture.activity)
        val preferences = fixture.activity.getSharedPreferences("developer-options", 0)
        val savedAutoUpdate = preferences.getBoolean("lltAutoUpdate", true)
        try {
            RailfanPreferences.setEnabled(fixture.activity, false)
            preferences.edit().putBoolean("lltAutoUpdate", false).apply()
            fixture.evaluate("""
                const open = indexedDB.open.bind(indexedDB);
                indexedDB.open = (name, version) => open(
                    name === 'crticket-phone-timetable' ? 'train-comparison-filter-test' : name, version);
                Date.now = () => Date.parse('2026-12-03T04:00:00Z');
                null
            """.trimIndent())
            if (compose.onAllNodesWithTag("important-notice-confirm").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("important-notice-confirm").performClick()
            }
            fixture.navigate(TRAIN_COMPARISON_ROUTE)
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag("train-card:Z3") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            fun openFilter() = compose.onNodeWithTag("train-comparison-filter").performClick()
            fun pick(name: String) = compose.onNodeWithTag("train-comparison-filter-$name").performClick()
            fun search(train: String) {
                compose.onNodeWithTag("train-comparison-query").performTextReplacement(train)
                compose.onNodeWithTag("train-comparison-search").performClick()
            }
            search("V1122")
            compose.onNodeWithTag("train-card:V1122").assertIsDisplayed().assertIsNotEnabled()
            openFilter()
            compose.onNodeWithTag("train-comparison-filter-STOPPED").assertDoesNotExist()
            pick("OPERATING")
            search("V3")
            compose.onNodeWithTag("train-card:V3").assertIsDisplayed().assertIsEnabled()
            search("V1122")
            compose.onNodeWithTag("train-card:V1122").assertDoesNotExist()
            RailfanPreferences.setEnabled(fixture.activity, true)
            openFilter()
            pick("STOPPED")
            search("V1122")
            compose.onNodeWithTag("train-card:V1122").assertIsDisplayed().assertIsNotEnabled()
            search("V3")
            compose.onNodeWithTag("train-card:V3").assertDoesNotExist()
            RailfanPreferences.setEnabled(fixture.activity, false)
            search("N396")
            compose.onNodeWithTag("train-card:N396").assertIsDisplayed().assertIsEnabled().performClick()
            compose.waitUntil(20_000) { fixture.evaluate("location.hash.includes('train=N397')") == "true" }
        } finally {
            fixture.evaluate("indexedDB.deleteDatabase('train-comparison-filter-test'); null")
            preferences.edit().putBoolean("lltAutoUpdate", savedAutoUpdate).apply()
            RailfanPreferences.setEnabled(fixture.activity, savedRailfan)
            fixture.close()
        }
    }

    @Test fun comparisonOpensLaosTrainsAndTheShortenedV209Timetable() {
        assumeTrue(BuildConfig.BUILD_TYPE == "ciOffline")
        val fixture = TabletPageFixture(compose)
        val preferences = fixture.activity.getSharedPreferences("developer-options", 0)
        val savedAutoUpdate = preferences.getBoolean("lltAutoUpdate", true)
        val savedNetwork = NetworkFeatures.isAllowed()
        try {
            fixture.instrumentation.runOnMainSync { NetworkFeatures.setEnabled(fixture.activity, false) }
            fixture.evaluate("""
                const open = indexedDB.open.bind(indexedDB);
                indexedDB.open = (name, version) => open(
                    name === 'crticket-phone-timetable' ? 'train-comparison-lcr-test' : name, version);
                Date.now = () => Date.parse('2026-12-02T16:30:00Z');
                null
            """.trimIndent())
            if (compose.onAllNodesWithTag("important-notice-confirm").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("important-notice-confirm").performClick()
            }
            val field = compose.onNodeWithTag("train-comparison-query")
            val search = hasTestTag("train-comparison-search") and isEnabled()
            for ((card, target) in listOf("V159" to "V159", "V160" to "V160", "V212" to "V209")) {
                fixture.navigate(TRAIN_COMPARISON_ROUTE)
                compose.waitUntil(20_000) { compose.onAllNodes(search).fetchSemanticsNodes().isNotEmpty() }
                field.performTextReplacement(card)
                compose.onNode(search).performClick()
                val enabledCard = hasTestTag("train-card:$card") and isEnabled()
                compose.waitUntil(20_000) { compose.onAllNodes(enabledCard).fetchSemanticsNodes().isNotEmpty() }
                compose.onNode(enabledCard).performClick()
                val laos = card == target
                val date = if (laos) "2026-12-02" else "2026-12-03"
                val matchesRoute = """
                    (() => {
                        const parameters = new URLSearchParams(location.hash.split('?')[1]);
                        const train = parameters.get('train');
                        const matchesTrain = train === '$target' || (
                            '$card' === 'V212' && train === 'V212' && parameters.get('record') === 'V209/V212'
                        );
                        return matchesTrain && parameters.get('date') === '$date'
                            && parameters.get('source') === 'llt' && (parameters.get('dataset') === 'lcr') === $laos;
                    })()
                """.trimIndent()
                try {
                    compose.waitUntil(20_000) {
                        fixture.evaluate(matchesRoute) == "true" &&
                            compose.onAllNodesWithTag("train-query-summary").fetchSemanticsNodes().isNotEmpty()
                    }
                } catch (error: ComposeTimeoutException) {
                    val route = fixture.evaluate("location.hash")
                    throw AssertionError("Expected $card to open $target on $date, got $route", error)
                }
                compose.onNodeWithTag("train-query-summary").assertIsDisplayed()
            }
        } finally {
            fixture.evaluate("indexedDB.deleteDatabase('train-comparison-lcr-test'); null")
            fixture.instrumentation.runOnMainSync { NetworkFeatures.setEnabled(fixture.activity, savedNetwork) }
            preferences.edit().putBoolean("lltAutoUpdate", savedAutoUpdate).apply()
            fixture.close()
        }
    }

    @Test fun comparisonOpensAvailableTimetablesAndDisablesMissingTrain() {
        assumeTrue(BuildConfig.BUILD_TYPE == "ciOffline")
        val fixture = TabletPageFixture(compose)
        val preferences = fixture.activity.getSharedPreferences("developer-options", 0)
        val savedAutoUpdate = preferences.getBoolean("lltAutoUpdate", true)
        try {
            preferences.edit().putBoolean("lltAutoUpdate", false).apply()
            fixture.evaluate("""
                const open = indexedDB.open.bind(indexedDB);
                indexedDB.open = (name, version) => open(
                    name === 'crticket-phone-timetable' ? 'train-comparison-test' : name, version);
                window.comparisonOriginalNow = Date.now;
                Date.now = () => Date.parse('2026-12-03T04:00:00Z');
                null
            """.trimIndent())
            if (compose.onAllNodesWithTag("important-notice-confirm").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("important-notice-confirm").performClick()
            }
            fixture.navigate(TRAIN_COMPARISON_ROUTE)
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag("train-card:Z3") and isEnabled())
                    .fetchSemanticsNodes().isNotEmpty()
            }
            fun search(train: String): SemanticsNodeInteraction {
                compose.onNodeWithTag("train-comparison-query").performTextReplacement(train)
                compose.onNodeWithTag("train-comparison-search").performClick()
                return compose.onNodeWithTag("train-card:$train").assertIsDisplayed()
            }
            search("V1122").assertIsNotEnabled()
            val v3 = search("V3").assertIsEnabled()
            val position = v3.fetchSemanticsNode().boundsInRoot
            v3.performClick()
            compose.waitUntil(30_000) {
                compose.onAllNodesWithTag("train-query-summary").fetchSemanticsNodes().isNotEmpty()
            }
            assertTrue(fixture.evaluate("""
                location.hash.includes('train=V3') && location.hash.includes('date=2026-12-09')
                    && location.hash.includes('source=online')
            """.trimIndent()) == "true")
            fixture.shell("input keyevent KEYCODE_BACK")
            compose.waitUntil(20_000) {
                compose.onAllNodesWithTag("train-card:V3").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("train-comparison-query").assertTextEquals("V3")
            v3.assertIsDisplayed().assertIsSelected()
            assertTrue(kotlin.math.abs(v3.fetchSemanticsNode().boundsInRoot.top - position.top) < 2f)
            search("Z290").assertIsEnabled().performClick()
            compose.waitUntil(20_000) {
                fixture.evaluate("location.hash.includes('train=Z287') && location.hash.includes('date=2026-12-03')") ==
                    "true"
            }
        } finally {
            fixture.evaluate("indexedDB.deleteDatabase('train-comparison-test'); null")
            preferences.edit().putBoolean("lltAutoUpdate", savedAutoUpdate).apply()
            fixture.close()
        }
    }

    @Test fun rightRailDragsToMiddleBottomAndTop() {
        val fixture = TabletPageFixture(compose)
        try {
            val rows = runBlocking { loadTrainComparison(fixture.activity) }.rows
            val indices = rows.mapIndexed { index, row -> "train-card:${row.new}" to index }.toMap()
            val firstTag = "train-card:${rows.first().new}"
            val lastTag = "train-card:${rows.last().new}"
            fixture.navigate(TRAIN_COMPARISON_ROUTE)
            compose.waitUntil(20_000) {
                compose.onAllNodesWithTag(firstTag).fetchSemanticsNodes().isNotEmpty()
            }
            val list = compose.onNodeWithTag("train-comparison-list")

            dragRail(fixture, list, 0f, 0.5f)
            compose.waitForIdle()
            val middle = list.onChildren().fetchSemanticsNodes().mapNotNull {
                indices[it.config.getOrElse(SemanticsProperties.TestTag) { "" }]
            }.minOrNull()
            assertTrue(
                "Expected a position near the middle, got $middle of ${rows.size}",
                middle != null && middle in (rows.size * 45 / 100)..(rows.size * 55 / 100),
            )
            compose.onNodeWithTag("train-comparison-query").assertIsDisplayed()

            dragRail(fixture, list, 0.5f, 1f)
            compose.waitForIdle()
            compose.onNodeWithTag(lastTag).assertIsDisplayed()

            dragRail(fixture, list, 0.98f, 0f)
            compose.waitForIdle()
            compose.onNodeWithTag(firstTag).assertIsDisplayed()
        } finally {
            fixture.close()
        }
    }

    private fun dragRail(
        fixture: TabletPageFixture,
        list: SemanticsNodeInteraction,
        from: Float,
        to: Float,
    ) {
        val bounds = list.fetchSemanticsNode().boundsInRoot
        val view = fixture.activity.findViewById<View>(R.id.expressive_train_comparison_view)
        val x = view.width - 4f * view.resources.displayMetrics.density
        val top = bounds.top + 1f
        val height = bounds.height - 2f
        val downTime = SystemClock.uptimeMillis()
        fun touch(action: Int, fraction: Float) {
            fixture.instrumentation.runOnMainSync {
                val event = MotionEvent.obtain(
                    downTime, SystemClock.uptimeMillis(), action, x, top + fraction * height, 0,
                )
                try {
                    view.dispatchTouchEvent(event)
                } finally {
                    event.recycle()
                }
            }
        }
        touch(MotionEvent.ACTION_DOWN, from)
        repeat(12) { step ->
            SystemClock.sleep(16)
            touch(MotionEvent.ACTION_MOVE, from + (to - from) * (step + 1) / 12)
        }
        touch(MotionEvent.ACTION_UP, to)
    }

    @Test fun searchesOldAndNewNumbersAndKeepsListLazy() {
        val fixture = TabletPageFixture(compose)
        try {
            fixture.navigate(TRAIN_COMPARISON_ROUTE)
            compose.waitUntil(20_000) {
                compose.onAllNodesWithTag("train-comparison-search")
                    .fetchSemanticsNodes().any {
                        !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)
                    }
            }
            val field = compose.onNodeWithTag("train-comparison-query")
            field.performTextReplacement("K117")
            compose.onNodeWithTag("train-comparison-search").performClick()
            compose.waitForIdle()
            val updatedCard = hasTestTag("train-card:V7")
            compose.onNode(updatedCard).assertIsDisplayed().assertIsSelected()
            compose.onNode(
                hasText("K117") and hasAnyAncestor(updatedCard),
                useUnmergedTree = true,
            ).assertIsDisplayed()
            compose.onNode(
                hasText("成都龙泉驿") and hasAnyAncestor(updatedCard),
                useUnmergedTree = true,
            ).assertIsDisplayed()
            fixture.capture("train-comparison-old-query")
            field.performTextReplacement("Z3")
            compose.onNodeWithTag("train-comparison-search").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("train-card:Z3").assertIsDisplayed().assertIsSelected()
            compose.onNode(updatedCard).assertDoesNotExist()
            field.performTextReplacement("V7")
            compose.onNodeWithTag("train-comparison-search").performClick()
            compose.waitForIdle()
            compose.onNode(updatedCard).assertIsDisplayed().assertIsSelected()
            field.performTextReplacement("G12345")
            field.assertTextEquals("V7")
            fixture.capture("train-comparison-new-query")
        } finally {
            fixture.close()
        }
    }
}
