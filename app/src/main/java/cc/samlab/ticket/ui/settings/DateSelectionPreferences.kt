package cc.samlab.ticket.ui.settings

import android.content.Context
import cc.samlab.ticket.BuildConfig

internal const val DEVELOPER_OPTIONS_PREFERENCES = "developer-options"
internal const val UNRESTRICTED_DATE_SELECTION = "unrestrictedDateSelection"

internal fun unrestrictedDateSelectionEnabled(context: Context): Boolean =
    BuildConfig.CI_BUILD && context
        .getSharedPreferences(DEVELOPER_OPTIONS_PREFERENCES, Context.MODE_PRIVATE)
        .getBoolean(UNRESTRICTED_DATE_SELECTION, false)
