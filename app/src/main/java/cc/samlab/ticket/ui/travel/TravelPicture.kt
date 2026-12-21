package cc.samlab.ticket.ui.travel

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import okhttp3.HttpUrl

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TravelPicture(
    url: HttpUrl?,
    block: TravelBlock.Picture,
    imageRefresh: TravelImageRefresh?,
    articleState: TravelArticleState,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    val context = LocalContext.current
    var attempt by remember(url) { mutableIntStateOf(0) }
    var photo by remember(url) { mutableStateOf(cachedTravelImage(url)?.let { Result.success(it) }) }
    LaunchedEffect(url, imageRefresh, attempt) {
        if (photo?.isFailure == true) photo = null
        val result = loadTravelImage(context, url, imageRefresh, articleState.downloadImage)
        result.getOrNull()?.let { image ->
            articleState.imageRatios[block.destination] = image.width.toFloat() / image.height
        }
        photo = result
    }

    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = photo,
        contentKey = { it?.isSuccess },
        contentAlignment = Alignment.Center,
        modifier = modifier.clip(RoundedCornerShape(20.dp)),
        transitionSpec = {
            (fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()))
                .using(SizeTransform { _, _ -> motion.defaultSpatialSpec() })
        },
        label = "TravelPicture",
    ) { result ->
        val bitmap = result?.getOrNull()
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = block.description.ifBlank { null },
                modifier = Modifier.aspectRatio(bitmap.width.toFloat() / bitmap.height)
                    .testTag("travel-image"),
            )
        } else {
            TravelPicturePlaceholder(
                description = block.description,
                ratio = articleState.imageRatios[block.destination],
                loading = result == null,
                canRetry = url != null && photo?.isFailure == true,
            ) {
                if (photo?.isFailure == true) {
                    photo = null
                    attempt++
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TravelPicturePlaceholder(
    description: String,
    ratio: Float?,
    loading: Boolean,
    canRetry: Boolean,
    retry: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp)
            .then(if (ratio != null) Modifier.aspectRatio(ratio) else Modifier),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            if (loading) {
                val status = stringResource(R.string.status_loading)
                ContainedLoadingIndicator(
                    modifier = Modifier.testTag("travel-image-loading")
                        .semantics { contentDescription = status },
                )
            } else {
                if (description.isNotBlank()) Text(description, style = MaterialTheme.typography.bodyMedium)
                FilledTonalButton(
                    onClick = retry,
                    enabled = canRetry,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag("travel-image-retry"),
                ) {
                    Text(stringResource(R.string.action_retry))
                }
            }
        }
    }
}
