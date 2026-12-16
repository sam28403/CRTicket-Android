package cc.samlab.ticket.web

import android.app.Activity
import android.net.Uri
import android.webkit.JavascriptInterface
import cc.samlab.ticket.R
import cc.samlab.ticket.arrival.StationArrivalBridge
import cc.samlab.ticket.backup.BackupPreferences
import cc.samlab.ticket.backup.backupTextChunk
import cc.samlab.ticket.files.DocumentFiles
import cc.samlab.ticket.monitor.TicketMonitorBridge
import cc.samlab.ticket.network.PhoneHttp
import cc.samlab.ticket.notifications.MonitorNotifications
import cc.samlab.ticket.tracking.TrainTrackingBridge
import cc.samlab.ticket.ui.AppearanceController
import cc.samlab.ticket.ui.ExpressiveRefreshHost
import cc.samlab.ticket.ui.settings.settingsTextResources
import org.json.JSONObject

class AndroidBridge(
    private val activity: Activity,
    private val phoneHttp: PhoneHttp,
    private val appearance: AppearanceController,
    private val notifications: MonitorNotifications,
    private val trainTracking: TrainTrackingBridge,
    private val stationArrival: StationArrivalBridge,
    private val files: DocumentFiles,
    private val openExternal: (Uri) -> Unit,
    private val refresh: ExpressiveRefreshHost,
    private val ticketMonitor: TicketMonitorBridge,
    private val showNativePage: (String, Boolean) -> Unit,
    private val receiveSettings: (JSONObject) -> Unit,
    private val readBackupInput: (String, Int) -> String,
    private val importingWelcomeBackup: () -> Boolean,
    private val receiveTrainList: (String) -> Unit,
    private val receiveHistory: (String) -> Unit,
    private val receiveHistoryOperation: (String) -> Unit,
    private val receiveGenerator: (String) -> Unit,
    private val readGeneratorDraft: () -> String,
    private val receiveStationBoard: (String) -> Unit,
    private val receiveTicketMonitorPage: (String) -> Unit,
    private val receiveTrainQuery: (String) -> Unit,
    private val receiveStatisticsState: (Boolean, Boolean) -> Unit,
    private val chooseStatisticsMonth: (String) -> Unit,
    private val updateBackTarget: (String) -> Unit,
    private val receiveSearch: (String) -> Unit,
    private val backupCallback: (String, String, JSONObject) -> Unit,
) {
    @JavascriptInterface
    fun lltVersion(version: String) {
        val versions = activity.getSharedPreferences("data-versions", 0)
        if (version.matches(Regex("\\d{8}"))) {
            versions.edit().putString("llt", version).apply()
        } else if (cc.samlab.ticket.BuildConfig.CI_BUILD && version.isEmpty()) {
            versions.edit().remove("llt").apply()
        }
    }

    @JavascriptInterface
    fun backupAppVersion(): String = cc.samlab.ticket.BuildConfig.VERSION_NAME

    private val backupPreferences = BackupPreferences(activity)
    private fun onUi(action: () -> Unit) = activity.runOnUiThread(action)

    @JavascriptInterface
    fun backupSettings(): String = backupPreferences.snapshot().toString()

    private var backupSnapshot: String? = null

    @JavascriptInterface
    fun backupSettingsChunk(offset: Int): String {
        val text = if (offset == 0) backupSettings().also { backupSnapshot = it } else backupSnapshot ?: return ""
        val chunk = backupTextChunk(text, offset)
        if (chunk.length == text.length - offset) backupSnapshot = null
        return chunk
    }

    @JavascriptInterface
    fun validateBackupSettings(payload: String): String = runCatching {
        backupPreferences.validate(JSONObject(payload))
        ""
    }.getOrElse { it.message ?: "Invalid backup settings" }

    @JavascriptInterface
    fun restoreBackupSettings(id: String, payload: String) = onUi {
        val result = runCatching {
            val report = backupPreferences.restore(JSONObject(payload), welcome = importingWelcomeBackup())
            JSONObject().put("success", true).put("report", report)
        }.getOrElse {
            JSONObject().put("success", false).put("message", it.message ?: "Invalid backup settings")
        }
        backupCallback("crticketBackupResult", id, result)
    }

    @JavascriptInterface
    fun setHomeVisible(visible: Boolean) = onUi { showNativePage(if (visible) "/home" else "", false) }

    @JavascriptInterface
    fun setNativePage(route: String) = onUi { showNativePage(route, false) }

    @JavascriptInterface
    fun setNativeRoute(route: String, replace: Boolean) = onUi { showNativePage(route, replace) }

    @JavascriptInterface
    fun setNativeBackTarget(route: String) = onUi { updateBackTarget(route) }

    @JavascriptInterface
    fun supportsStatisticsPage(): Boolean = true

    @JavascriptInterface
    fun statisticsState(empty: Boolean, loading: Boolean) = onUi {
        receiveStatisticsState(empty, loading)
    }

    @JavascriptInterface
    fun chooseStatisticsMonth(month: String) = onUi {
        chooseStatisticsMonth.invoke(month)
    }

    @JavascriptInterface
    fun trainListResult(payload: String) = receiveTrainList(payload)

    @JavascriptInterface
    fun searchResult(payload: String) = receiveSearch(payload)

    @JavascriptInterface
    fun stationBoardResult(payload: String) = receiveStationBoard(payload)

    @JavascriptInterface
    fun ticketMonitorPageResult(payload: String) = receiveTicketMonitorPage(payload)

    @JavascriptInterface
    fun resetTicketMonitor(id: String) = onUi { ticketMonitor.reset(id) }

    @JavascriptInterface
    fun refreshTicketMonitor(id: String) = onUi { ticketMonitor.refresh(id) }

    @JavascriptInterface
    fun queryTrainDelay(id: String, payload: String) = trainTracking.queryDelay(id, payload)

    @JavascriptInterface
    fun queryStationDelay(id: String, payload: String) = trainTracking.queryStationDelay(id, payload)

    @JavascriptInterface
    fun trainQueryResult(payload: String) = receiveTrainQuery(payload)

    @JavascriptInterface
    fun trainQueryToast(message: String) = onUi {
        android.widget.Toast.makeText(activity, message.take(500), android.widget.Toast.LENGTH_SHORT).show()
    }

    @JavascriptInterface
    fun historyResult(payload: String) = receiveHistory(payload)

    @JavascriptInterface
    fun generatorResult(payload: String) = receiveGenerator(payload)

    @JavascriptInterface
    fun generatorDraft(): String = readGeneratorDraft()

    @JavascriptInterface
    fun historyOperationResult(payload: String) {
        if (payload.length <= 64_000) receiveHistoryOperation(payload)
    }

    @JavascriptInterface
    fun settingsStrings(): String = settingsTextResources(activity)

    @JavascriptInterface
    fun backupInputChunk(id: String, offset: Int): String = readBackupInput(id, offset)

    private var unlockedBackupBuffer: Pair<String, StringBuilder>? = null

    @JavascriptInterface
    fun unlockedBackup(id: String, chunk: String, last: Boolean) {
        val buffer = unlockedBackupBuffer?.takeIf { it.first == id }?.second ?: StringBuilder()
        buffer.append(chunk)
        if (!last) {
            unlockedBackupBuffer = id to buffer
            return
        }
        unlockedBackupBuffer = null
        val result = JSONObject().put("id", id).put("success", true).put("backupText", buffer.toString())
        onUi { receiveSettings(result) }
    }

    @JavascriptInterface
    fun settingsResult(payload: String) {
        if (payload.length > 500_000) return
        val result = runCatching { JSONObject(payload) }.getOrNull() ?: return
        onUi {
            receiveSettings(result)
            if (result.optBoolean("success") && result.optBoolean("backupRestored")) {
                backupPreferences.complete()
            }
        }
    }

    @JavascriptInterface
    fun setPullRefreshProgress(progress: Double) = onUi { refresh.update(progress.toFloat()) }

    @JavascriptInterface
    fun refreshPage() = onUi { refresh.refresh() }

    @JavascriptInterface
    fun stationArrivalState(id: String) = onUi { stationArrival.state(id) }

    @JavascriptInterface
    fun enableStationArrival(id: String) = onUi { stationArrival.enable(id) }

    @JavascriptInterface
    fun disableStationArrival(id: String) = onUi { stationArrival.disable(id) }

    @JavascriptInterface
    fun requestTrainTrackingPermission(id: String) = onUi { trainTracking.requestPermission(id) }

    @JavascriptInterface
    fun trainTrackingState(id: String) = onUi { trainTracking.state(id) }

    @JavascriptInterface
    fun startTrainTracking(id: String, payload: String) = onUi { trainTracking.start(id, payload) }

    @JavascriptInterface
    fun stopTrainTracking(id: String) = onUi { trainTracking.stop(id) }

    @JavascriptInterface
    fun ticketMonitorStatus(id: String) = onUi { ticketMonitor.state(id) }

    @JavascriptInterface
    fun startTicketMonitor(id: String, payload: String) =
        onUi { ticketMonitor.start(id, payload) }

    @JavascriptInterface
    fun updateTicketMonitor(id: String, payload: String) =
        onUi { ticketMonitor.update(id, payload) }

    @JavascriptInterface
    fun stopTicketMonitor(id: String) = onUi { ticketMonitor.stop(id) }

    @JavascriptInterface
    fun requestNotificationPermission(id: String) = onUi { notifications.requestPermission(id) }

    @JavascriptInterface
    fun notifyTicketAvailability(id: String, title: String, body: String) =
        onUi { notifications.publish(id, title, body) }

    @JavascriptInterface
    fun themePreference(): String = activity.getSharedPreferences("android", 0)
        .getString("themePreference", "") ?: ""

    @JavascriptInterface
    fun restoreNativeProfile(text: String) {
        val value = JSONObject(text)
        val editor = activity.getSharedPreferences("android", 0).edit()
        for (key in listOf("username", "avatar")) {
            if (value.has(key)) editor.putString("profile_$key", value.optString(key)
                .takeUnless { it == "null" } ?: "")
        }
        editor.apply()
    }

    @JavascriptInterface
    fun nativeProfile(): String {
        val prefs = activity.getSharedPreferences("android", 0)
        val value = JSONObject()
        for (key in listOf("username", "avatar")) {
            if (prefs.contains("profile_$key")) value.put(key, prefs.getString("profile_$key", ""))
        }
        return value.toString()
    }

    @JavascriptInterface
    fun systemDarkMode(): Boolean = appearance.isSystemDark()

    @JavascriptInterface
    fun setThemePreference(preference: String) = onUi { appearance.setThemePreference(preference) }

    @JavascriptInterface
    fun setAppearance(dark: Boolean) = onUi { appearance.apply(dark) }

    @JavascriptInterface
    fun setThemeAppearance(dark: Boolean, pureBlack: Boolean) = onUi { appearance.apply(dark, pureBlack) }

    @JavascriptInterface
    fun configuration(): String = JSONObject()
        .put("backend", "phone")
        .put(
            "invalidOnlineTrain",
            activity.getString(R.string.train_error_invalid) +
                " (" + activity.getString(R.string.train_query_online_hint) + ")",
        )
        .put("locale", activity.resources.configuration.locales[0].toLanguageTag())
        .put(
            "internationalText",
            JSONObject()
                .put("reference", activity.getString(R.string.train_query_international_reference))
                .put("hanoi", activity.getString(R.string.train_query_hanoi_time))
                .put("pyongyang", activity.getString(R.string.train_query_pyongyang_time)),
        )
        .toString()

    @JavascriptInterface
    fun external(url: String) {
        val uri = Uri.parse(url)
        if (uri.scheme in setOf("http", "https")) onUi { openExternal(uri) }
    }

    @JavascriptInterface
    fun cancel(id: String) = phoneHttp.cancel(id)

    @JavascriptInterface
    fun request(id: String, method: String, path: String, body: String) {
        phoneHttp.enqueue(id, method, path, body)
    }

    @JavascriptInterface
    fun save(id: String, filename: String, mime: String, data: String) =
        onUi { files.save(id, filename, mime, data) }

    @JavascriptInterface
    fun appendBackupExport(id: String, data: String): Boolean = files.appendBackupExport(id, data)

    @JavascriptInterface
    fun abortBackupExport(id: String) = files.abortBackupExport(id)

    @JavascriptInterface
    fun finishBackupExport(transferId: String, requestId: String, filename: String) =
        onUi { files.finishBackupExport(transferId, requestId, filename) }
}
