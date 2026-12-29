package cc.samlab.ticket.ui.travel

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.components.MarkdownText
import cc.samlab.ticket.ui.components.rememberMarkdownRenderer
import cc.samlab.ticket.ui.station.StationDiscoveryCard
import cc.samlab.ticket.ui.trainlist.TrainListItem
import cc.samlab.ticket.ui.trainlist.parseTrainListRow
import org.json.JSONObject

internal val travelPagePadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp)

@Composable
internal fun TravelArticleBody(
    article: TravelArticle,
    markdown: String,
    readingWidth: Dp,
    cardLookup: TravelCardLookup,
    refresh: Int,
    onNavigate: (String) -> Unit,
    articleState: TravelArticleState = remember { TravelArticleState() },
    imageRefresh: TravelImageRefresh? = null,
) {
    val context = LocalContext.current
    val renderer = rememberMarkdownRenderer()
    val blocks = remember(renderer, markdown) { travelBlocks(renderer.parse(markdown)) }
    LaunchedEffect(blocks, refresh, articleState) {
        if (articleState.cardsRevision != refresh) {
            articleState.cards = cardLookup.load(context, blocks)
            articleState.cardsRevision = refresh
        }
    }
    LaunchedEffect(blocks, article, imageRefresh) {
        if (imageRefresh != null) {
            blocks.filterIsInstance<TravelBlock.Picture>()
                .mapNotNull { travelImageUrl(article, it.destination) }.distinct().forEach { url ->
                    loadTravelImage(context, url, imageRefresh, articleState.downloadImage, onlyCached = true)
                }
        }
    }
    val cards = articleState.cards
    LazyColumn(
        modifier = Modifier.widthIn(max = readingWidth).fillMaxSize().testTag("travel-article"),
        contentPadding = travelPagePadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(blocks) { block ->
            when (block) {
                is TravelBlock.Markdown -> MarkdownText(block.document, renderer)
                is TravelBlock.Train -> TravelTrainCard(block, cards, onNavigate)
                is TravelBlock.Station -> {
                    val row = cards.stations[block.name]
                    StationDiscoveryCard(
                        row = row ?: remember(block.name) { JSONObject().put("station", block.name) },
                        tag = "travel-station:${block.name}",
                        status = if (row == null) stringResource(R.string.display_unavailable) else null,
                    ) { onNavigate("/station?station=${Uri.encode(block.name)}") }
                }
                is TravelBlock.Picture -> {
                    val url = remember(article, block.destination) { travelImageUrl(article, block.destination) }
                    key(url) { TravelPicture(url, block, imageRefresh, articleState) }
                }
            }
        }
    }
}

@Composable
private fun TravelTrainCard(block: TravelBlock.Train, cards: TravelCardData, onNavigate: (String) -> Unit) {
    val context = LocalContext.current
    val found = cards.trains[block]
    val articleRow = remember(block, context) {
        val data = JSONObject().put("train", block.code).put("from", block.from).put("to", block.to)
        block.metrics?.let { metrics ->
            val hours = (metrics.minutes / 60).toString().padStart(2, '0')
            val minutes = (metrics.minutes % 60).toString().padStart(2, '0')
            data.put("stationCount", metrics.stations).put("duration", "$hours:$minutes")
                .put("mileage", metrics.mileage)
                .put("noAirConditioning", metrics.noAirConditioning)
        }
        parseTrainListRow(context, data)
    }
    val row = if (block.metrics != null) articleRow else found ?: articleRow
    TrainListItem(row = row, showNoAcIcon = row.noAirConditioning) {
        onNavigate("/train?train=${Uri.encode(block.code)}&source=online")
    }
}
