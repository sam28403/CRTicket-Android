package cc.samlab.ticket.ui

import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun QueryFailureToast(message: String, active: Boolean) {
    val context = LocalContext.current
    var lastShown by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(message, active) {
        if (message.isBlank()) {
            lastShown = ""
        } else if (active && message != lastShown) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            lastShown = message
        }
    }
}
