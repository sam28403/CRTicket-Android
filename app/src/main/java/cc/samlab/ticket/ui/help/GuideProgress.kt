package cc.samlab.ticket.ui.help

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import cc.samlab.ticket.ui.welcome.WelcomeState

internal class GuideProgress(context: Context) {
    private val prefs = context.getSharedPreferences("welcome", Context.MODE_PRIVATE)
    private val pageKey = "guidePage"

    fun page() = prefs.getInt(pageKey, 0)

    fun start() {
        if (!prefs.getBoolean(WelcomeState.GUIDE_PENDING, false)) save(page())
    }

    fun save(page: Int) {
        prefs.edit()
            .putBoolean(WelcomeState.GUIDE_PENDING, true)
            .putInt(pageKey, page)
            .apply()
    }

    fun clear() {
        prefs.edit().remove(WelcomeState.GUIDE_PENDING).remove(pageKey).apply()
    }

    // The wide layout keeps the home menu alive while the detail page changes.
    @Composable
    fun pending(): Boolean {
        fun read() = prefs.getBoolean(WelcomeState.GUIDE_PENDING, false)
        var pending by remember(this) { mutableStateOf(read()) }
        DisposableEffect(this) {
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == WelcomeState.GUIDE_PENDING || key == null) pending = read()
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            pending = read()
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        return pending
    }
}

@Composable
internal fun rememberGuideProgress(): GuideProgress {
    val context = LocalContext.current.applicationContext
    return remember(context) { GuideProgress(context) }
}
