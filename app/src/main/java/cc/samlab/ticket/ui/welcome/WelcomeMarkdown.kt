package cc.samlab.ticket.ui.welcome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import cc.samlab.ticket.ui.components.MarkdownText
import cc.samlab.ticket.ui.components.rememberMarkdownRenderer
import cc.samlab.ticket.ui.travel.TravelArticleState
import cc.samlab.ticket.ui.travel.TravelBlock
import cc.samlab.ticket.ui.travel.TravelPicture
import cc.samlab.ticket.ui.travel.travelBlocks
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
internal fun WelcomeMarkdown(body: String) {
    val renderer = rememberMarkdownRenderer()
    val state = remember { TravelArticleState() }
    val blocks = remember(renderer, body) {
        val markdown = body.replace("<mark>", "").replace("</mark>", "")
        travelBlocks(renderer.parse(markdown), allowCards = false)
    }
    for (block in blocks) {
        when (block) {
            is TravelBlock.Markdown -> MarkdownText(block.document, renderer)
            is TravelBlock.Picture -> {
                val url = block.destination.toHttpUrlOrNull()?.takeIf { it.isHttps }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TravelPicture(
                        url, block, null, state,
                        modifier = Modifier.sizeIn(maxWidth = 400.dp, maxHeight = 240.dp),
                    )
                }
            }
            else -> Unit
        }
    }
}
