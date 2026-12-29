package cc.samlab.ticket

import android.graphics.Bitmap
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.railfan.RoutingTrain
import cc.samlab.ticket.ui.railfan.RoutingTrainCard
import cc.samlab.ticket.ui.trainlist.NativeTrainListController
import cc.samlab.ticket.ui.trainlist.parseTrainListRow
import cc.samlab.ticket.ui.trainquery.NativeTrainQueryController
import cc.samlab.ticket.ui.trainquery.TrainQueryNextRouting
import cc.samlab.ticket.ui.trainquery.trainQueryDiscovery
import cc.samlab.ticket.ui.travel.TravelArticle
import cc.samlab.ticket.ui.travel.TravelArticleBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TrainCardAirDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun onlySelectedCardsShowAirMarker() {
        val train = InstrumentationRegistry.getArguments().getString("nonAcTrain")
        assumeNotNull(train)
        val code = requireNotNull(train)
        val fixture = TabletPageFixture(compose)
        val activity = fixture.activity
        val label = activity.getString(R.string.fare_air_none)
        val tag = "train-card:$code"
        val marked = hasTestTag(tag) and hasContentDescription(label)
        fun checkCard(name: String) {
            compose.waitUntil(30_000) { compose.onAllNodes(marked).fetchSemanticsNodes().isNotEmpty() }
            val card = compose.onNode(marked).assertIsDisplayed().assertHasClickAction()
            File(activity.getExternalFilesDir(null), "air-$name.png").outputStream().use {
                card.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        fun render(content: @Composable () -> Unit) {
            fixture.instrumentation.runOnMainSync {
                activity.findViewById<ComposeView>(R.id.expressive_navigation_view).setContent {
                    MaterialTheme { content() }
                }
            }
            compose.waitForIdle()
        }
        try {
            fixture.navigate("/search")
            compose.onNodeWithTag("global-search-field").performTextReplacement(code)
            checkCard("search")
            compose.onAllNodes(hasTestTag("search-routing-card") and hasAnyDescendant(marked))
                .assertCountEquals(0)
            val row = JSONObject().put("train", code).put("noAirConditioning", true)
                .put("from", "淄博").put("to", "泰山").put("duration", "04:14")
                .put("stationCount", 17).put("mileage", 182)
                .put("queryTrain", code).put("detailTrain", code).put("clickable", true)
            val date = "2027-01-02"
            val state = JSONObject().put("recommendations", JSONArray().put(row))
                .put("recommendationDate", date)
            val query = activity.testController<NativeTrainQueryController>()
            render {
                LazyVerticalGrid(columns = GridCells.Fixed(1)) {
                    trainQueryDiscovery(query, state, {}, true)
                }
            }
            checkCard("discovery")
            render { TrainQueryNextRouting(row, date) {} }
            checkCard("next")
            val routing = RoutingTrain(parseTrainListRow(activity, row), code, false, true)
            render { RoutingTrainCard(routing, date, {}) }
            compose.onNodeWithTag(tag).assertIsDisplayed()
            compose.onNodeWithContentDescription(label).assertDoesNotExist()
            // v0.13.0 将卡片之后的注释和正文一起交给 Markdown 渲染器。
            render {
                val renderer = cc.samlab.ticket.ui.components.rememberMarkdownRenderer()
                val quote = "> 2026.02.07\n> ￥25"
                val annotated = "<!-- no-ac:1 -->\n\n$quote"
                check(renderer.toMarkdown(annotated).toString() == renderer.toMarkdown(quote).toString())
            }
            val lookup = activity.testController<NativeTrainListController>().travelCards
            fun article(marker: String) = render {
                TravelArticleBody(
                    TravelArticle("test.md"), marker, 420.dp, lookup, 0, {},
                )
            }
            article("{$code}")
            checkCard("travel")
            for (flag in listOf("", ",0")) {
                article("{$code,淄博,泰山,5,60,123$flag}")
                compose.onNodeWithTag(tag)
                    .assertTextContains(activity.getString(R.string.train_list_station_count, "5"))
                compose.onNodeWithContentDescription(label).assertDoesNotExist()
            }
            article("{K4280,九江,杭州,7,490,609,1}")
            val manual = compose.onNodeWithTag("train-card:K4280")
            manual.assertContentDescriptionEquals(label)
            article("{K4280,九江,杭州,7,490,609}\n\n<!-- no-ac:1 -->")
            manual.assertContentDescriptionEquals(label)
                .assertTextContains(activity.getString(R.string.train_list_station_count, "7"))
            File(activity.getExternalFilesDir(null), "air-manual.png").outputStream().use {
                manual.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally {
            fixture.close()
        }
    }
}
