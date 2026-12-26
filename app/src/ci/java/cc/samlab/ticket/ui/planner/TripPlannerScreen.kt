package cc.samlab.ticket.ui.planner

import android.webkit.WebView
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.home.homeColorScheme
import cc.samlab.ticket.ui.home.projectTitleFont

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TripPlannerScreen(
    web: WebView,
    dark: Boolean,
    pureBlack: Boolean,
    active: Boolean,
    onBack: () -> Unit,
) {
    MaterialExpressiveTheme(colorScheme = homeColorScheme(LocalContext.current, dark, pureBlack)) {
        val background = MaterialTheme.colorScheme.surfaceContainer
        Surface(Modifier.fillMaxSize(), color = background) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    modifier = Modifier.testTag("planner-header"),
                    title = { Text(stringResource(R.string.trip_planner_title), fontFamily = projectTitleFont) },
                    navigationIcon = {
                        FilledTonalIconButton(onClick = onBack, modifier = Modifier.padding(start = 8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.about_back))
                        }
                    },
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = background),
                )
                TripPlanner(web, active)
            }
        }
    }
}
