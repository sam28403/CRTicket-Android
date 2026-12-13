package cc.samlab.ticket.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import cc.samlab.ticket.BuildConfig
import cc.samlab.ticket.MainActivity
import cc.samlab.ticket.R

@Composable
internal fun SettingsDiagnostics() {
    if (!BuildConfig.CI_BUILD) return
    val context = LocalContext.current
    var pending by remember { mutableStateOf<Int?>(null) }
    val options = listOf(R.string.failure_test_main, R.string.failure_test_worker, R.string.failure_test_anr)
    SettingsGroup(stringResource(R.string.failure_debug)) {
        val count = options.size + 1
        SettingsRow(
            stringResource(R.string.debug_rerun_setup_wizard), "", 0, count, true,
            onClick = { restartSetupWizard(context) },
        )
        options.forEachIndexed { index, title ->
            SettingsRow(stringResource(title), "", index + 1, count, true, { pending = index })
        }
    }
    pending?.let { selected ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(options[selected])) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    when (selected) {
                        0 -> Handler(Looper.getMainLooper()).postDelayed({
                            error("CI simulated main thread crash")
                        }, 300)
                        1 -> Thread({ error("CI simulated background thread crash") }, "CI crash test").start()
                        2 -> Handler(Looper.getMainLooper()).postDelayed({ Thread.sleep(20_000) }, 300)
                    }
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

private fun restartSetupWizard(context: Context) {
    context.getSharedPreferences("welcome", Context.MODE_PRIVATE).edit()
        .remove("terms")
        .apply()
    val main = ComponentName(context, MainActivity::class.java)
    context.startActivity(Intent.makeRestartActivityTask(main))
}
