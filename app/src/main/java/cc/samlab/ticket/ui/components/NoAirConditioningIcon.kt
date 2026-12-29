package cc.samlab.ticket.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import cc.samlab.ticket.R

@Composable
internal fun NoAirConditioningIcon(
    modifier: Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Icon(
        painter = painterResource(R.drawable.ic_ac_off),
        contentDescription = stringResource(R.string.fare_air_none),
        modifier = modifier,
        tint = tint,
    )
}
