package cc.samlab.ticket.ui.welcome

import android.content.Context
import cc.samlab.ticket.BuildConfig

internal object WelcomeState {
    private const val TERMS_VERSION = 2
    val version: String get() = BuildConfig.VERSION_NAME.substringBefore('-')

    fun needsTerms(context: Context): Boolean =
        context.getSharedPreferences("welcome", Context.MODE_PRIVATE)
            .getInt("terms", 0) != TERMS_VERSION

    fun required(context: Context): Boolean = needsTerms(context) ||
        context.getSharedPreferences("welcome", Context.MODE_PRIVATE)
            .getInt("versionCode", -1) != BuildConfig.VERSION_CODE

    // Revocation can kill the process before Android has saved the activity bundle.
    // Scope the fallback to this task and terms revision. It never records consent.
    private fun permissionKey(taskId: Int) = "$taskId:$TERMS_VERSION"

    fun savePermissionPage(context: Context, taskId: Int, scroll: Int) {
        context.getSharedPreferences("welcome", Context.MODE_PRIVATE).edit()
            .putString("permissionTask", permissionKey(taskId))
            .putInt("permissionScroll", scroll)
            .commit()
    }

    fun permissionScroll(context: Context, taskId: Int): Int? {
        val prefs = context.getSharedPreferences("welcome", Context.MODE_PRIVATE)
        if (prefs.getString("permissionTask", null) != permissionKey(taskId)) return null
        return prefs.getInt("permissionScroll", 0)
    }

    fun leavePermissionPage(context: Context) {
        context.getSharedPreferences("welcome", Context.MODE_PRIVATE).edit()
            .remove("permissionTask")
            .remove("permissionScroll")
            .apply()
    }

    const val GUIDE_PENDING = "guidePending"

    fun complete(context: Context, offerGuide: Boolean = false) {
        val prefs = context.getSharedPreferences("welcome", Context.MODE_PRIVATE)
        prefs.edit()
            .apply {
                if (!prefs.contains("terms") && offerGuide) putBoolean(GUIDE_PENDING, true)
            }
            .remove("permissionTask")
            .remove("permissionScroll")
            .putInt("terms", TERMS_VERSION)
            .putString("version", version)
            .putInt("versionCode", BuildConfig.VERSION_CODE)
            .apply()
    }
}
