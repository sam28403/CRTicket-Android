package cc.samlab.ticket.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TrainAirInfoButton(train: String, date: String) {
    var open by rememberSaveable(train, date) { mutableStateOf(false) }
    NoAirConditioningIcon(
        Modifier.size(18.dp).clickable(role = Role.Button) { open = true },
    )
    if (!open) return
    AlertDialog(
        modifier = Modifier.testTag("train-air-dialog"),
        onDismissRequest = { open = false },
        shape = MaterialTheme.shapes.extraLarge,
        icon = {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Icon(
                    painterResource(R.drawable.ic_ac_off),
                    contentDescription = null,
                    modifier = Modifier.padding(12.dp).size(28.dp),
                )
            }
        },
        title = { Text(stringResource(R.string.train_air_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AirInfoRow(Icons.Outlined.Train, stringResource(R.string.train_air_coach))
                AirInfoRow(Icons.Outlined.Air, stringResource(R.string.train_air_heating))
                AirInfoRow(Icons.Outlined.ConfirmationNumber, stringResource(R.string.train_air_price))
            }
        },
        confirmButton = {
            Button(onClick = { open = false }, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.action_confirm))
            }
        },
    )
}

@Composable
private fun AirInfoRow(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
