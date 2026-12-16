package cc.samlab.ticket.ui.settings

import android.graphics.Bitmap
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.samlab.ticket.R
import cc.samlab.ticket.backup.backupTextChunk
import java.util.concurrent.ExecutorService
import org.json.JSONArray
import org.json.JSONObject

data class SettingsState(
    val username: String = "",
    val avatar: String = "",
    val arrivalEnabled: Boolean = false,
    val arrivalActive: Boolean = false,
    val arrivalStarting: Boolean = false,
    val arrivalSupported: Boolean = false,
    val arrivalMessage: String = "",
    val loaded: Boolean = false,
    val themeMode: String = "system",
    val pureBlack: Boolean = false,
)

class NativeSettingsController(
    internal val activity: ComponentActivity,
    internal val webView: WebView,
    private val worker: ExecutorService,
) {
    internal var onTheme: (String) -> Unit = {}
    internal var readArrival: () -> JSONObject = { JSONObject() }
    internal var onArrival: (Boolean) -> Unit = {}
    internal val preferences = activity.getSharedPreferences("android", 0)
    internal fun receiveArrival(value: JSONObject) {
        state = state.copy(
            arrivalEnabled = value.optBoolean("enabled"),
            arrivalActive = value.optBoolean("active"),
            arrivalStarting = value.optBoolean("starting"),
            arrivalSupported = value.optBoolean("supported"),
            arrivalMessage = value.optString("message"),
        )
    }

    internal var onMonitorSettings: () -> Unit = {}

    fun openMonitorSettings() = onMonitorSettings()

    internal val storage = StorageController(activity, webView, worker)
    internal val extras = SettingsExtras(activity, webView)
    internal val ui = SettingsUiState()
    internal val backupSecurity = BackupSecurityState()
    internal val importResults by lazy {
        androidx.lifecycle.ViewModelProvider(activity)[BackupResultModel::class.java]
    }
    internal val permissions = PermissionSettingsController(activity)
    var state by mutableStateOf(SettingsState(
        username = preferences.getString("profile_username", null)
            ?: activity.getString(R.string.settings_default_user),
        avatar = preferences.getString("profile_avatar", "") ?: "",
        themeMode = preferences.getString("themePreference", "classic-system")!!.substringAfterLast('-'),
        pureBlack = cc.samlab.ticket.ui.ThemePreference.isPureBlack(activity),
        arrivalMessage = activity.getString(R.string.arrival_loading),
    ))
        internal set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
        private set
    var failed by mutableStateOf(false)
        private set
    var cropBitmap by mutableStateOf<Bitmap?>(null)
        private set
    var importText by mutableStateOf<String?>(null)
        private set
    var importCount by mutableStateOf(0)
        private set
    var importIncludesSettings by mutableStateOf(false)
        private set
    internal var exportSelection by mutableStateOf(false)
        private set
    internal var backupAvailable by mutableStateOf(BackupContent.entries.toSet())
        private set
    internal var backupSelected by mutableStateOf(BackupContent.entries.toSet())
        private set
    private var requestId = 0
    private var pendingAction = "snapshot"
    private val unlockTimeout = Runnable {
        requestId++
        fail(activity.getString(R.string.settings_operation_failed))
    }
    private var pickingFile = false
    private var welcomeBackup: android.net.Uri? = null
    @Volatile private var backupInput: Pair<String, String>? = null

    private val avatarPicker = activity.registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        pickingFile = false
        if (uri != null) worker.execute {
            try {
                val bytes = readSettingsFile(activity, uri, 10 * 1024 * 1024)
                val bitmap = decodeSettingsAvatar(activity, bytes)
                activity.runOnUiThread { cropBitmap = bitmap }
            } catch (error: Exception) {
                activity.runOnUiThread { Toast.makeText(activity,
                    activity.getString(R.string.settings_image_picker_failed), Toast.LENGTH_LONG).show() }
            }
        }
    }
    private val backupPicker = activity.registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        pickingFile = false
        if (uri != null) importBackup(uri)
    }

    fun restoreWelcomeBackup(uri: android.net.Uri) {
        welcomeBackup = uri
        refresh()
    }

    private var fromWelcome = false

    internal fun importingWelcomeBackup() = fromWelcome && pendingAction == "import" && busy

    private fun importBackup(uri: android.net.Uri, welcome: Boolean = false) {
        fromWelcome = welcome
        readFile {
            val text = activity.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { activity.getString(R.string.settings_file_unreadable) }
                    .bufferedReader(Charsets.UTF_8).readText()
            }
            val value = org.json.JSONTokener(text).nextValue()
            if ((value as? JSONObject)?.optString("format") == "CRTicketEncryptedBackup") {
                activity.runOnUiThread {
                    if (!activity.isDestroyed) {
                        backupSecurity.clear()
                        backupSecurity.encryptedText = text
                    }
                }
            } else previewBackup(text, value)
        }
    }

    private fun previewBackup(text: String, value: Any = org.json.JSONTokener(text).nextValue()) {
        val records = if (value is JSONArray) value else (value as? JSONObject)?.optJSONArray("tickets")
        requireNotNull(records) { activity.getString(R.string.settings_backup_no_tickets) }
        require(records.length() <= 10000) { activity.getString(R.string.settings_backup_limit) }
        if (value is JSONObject && value.has("schemaVersion") &&
            value.optInt("schemaVersion") !in 1..2) {
            error(activity.getString(R.string.backup_update_required))
        }
        val available = availableBackupContents(value)
        require(available.isNotEmpty()) { activity.getString(R.string.settings_backup_no_tickets) }
        val count = records.length()
        val includesSettings = (value as? JSONObject)?.optInt("schemaVersion") == 2
        activity.runOnUiThread {
            if (activity.isDestroyed) return@runOnUiThread
            backupSecurity.clear()
            backupAvailable = available
            backupSelected = available
            importText = text
            importCount = count
            importIncludesSettings = includesSettings
        }
    }

    fun refresh() {
        permissions.refresh()
        receiveArrival(readArrival())
        if (!busy && !pickingFile && !exportSelection && !backupSecurity.visible &&
            cropBitmap == null && importText == null) request("snapshot")
    }

    fun request(action: String, payload: JSONObject = JSONObject()) {
        if (nativeAction(action, payload)) return
        if (busy) return
        busy = true
        failed = false
        pendingAction = action
        if (action != "snapshot") message = activity.getString(R.string.status_processing)
        val id = (++requestId).toString()
        if (action == "import" || action == "unlockBackup") {
            val text = payload.remove("text") as? String
            backupInput = text?.let { id to it }
        }
        if (action == "unlockBackup") webView.postDelayed(unlockTimeout, 60_000)
        val quotedId = JSONObject.quote(id)
        val unavailable = JSONObject.quote(activity.getString(R.string.settings_not_ready))
        webView.evaluateJavascript(
            "if (window.crticketSettings) {" +
                "window.crticketSettings($quotedId,${JSONObject.quote(action)},$payload)" +
                "} else { CRTicketAndroid.settingsResult(JSON.stringify({id:$quotedId," +
                "success:false,message:$unavailable})) }",
            null,
        )
    }

    internal fun readBackupInput(id: String, offset: Int): String {
        val (request, text) = backupInput ?: return ""
        return if (request == id) backupTextChunk(text, offset) else ""
    }

    fun receive(result: JSONObject) {
        if (extras.receive(result)) return
        if (result.optString("id").startsWith("storage:")) {
            storage.receive(result)
            return
        }
        if (result.optString("id") != requestId.toString()) return
        backupInput = null
        webView.removeCallbacks(unlockTimeout)
        result.optJSONObject("state")?.let { value ->
            val arrival = readArrival()

            state = SettingsState(
                username = preferences.getString("profile_username", null)
                    ?: value.optString("username", activity.getString(R.string.settings_default_user)),
                avatar = preferences.getString("profile_avatar", null)
                    ?: value.optString("avatar").takeUnless { it == "null" } ?: "",
                arrivalEnabled = arrival.optBoolean("enabled"),
                arrivalActive = arrival.optBoolean("active"),
                arrivalStarting = arrival.optBoolean("starting"),
                arrivalSupported = arrival.optBoolean("supported"),
                arrivalMessage = arrival.optString("message"),
                loaded = true,
                themeMode = preferences.getString("themePreference", "classic-system")!!.substringAfterLast('-'),
                pureBlack = cc.samlab.ticket.ui.ThemePreference.isPureBlack(activity),
            )
        }
        if (state.loaded) {
            preferences.edit().putString("profile_username", state.username)
                .putString("profile_avatar", state.avatar).apply()
        }
        busy = false
        failed = !result.optBoolean("success")
        message = result.optString("message")
        if (pendingAction == "import") {
            val report = result.optJSONObject("importReport")?.takeUnless { failed }
                ?.let(::backupResult)
            if (report == null || report.allFailed) {
                val failure = activity.getString(R.string.backup_all_failed)
                val detail = if (failed && message == activity.getString(R.string.backup_update_required)) {
                    "\n$message"
                } else ""
                failed = true
                message = failure + detail
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
            } else {
                importResults.result = report
            }
            return
        }
        if (pendingAction == "unlockBackup") {
            if (failed) backupSecurity.error = message
            else readFile { previewBackup(result.getString("backupText")) }
            return
        }
        val alreadyNotified = pendingAction.startsWith("export") &&
            message == activity.getString(R.string.settings_file_saved)
        if ((pendingAction != "snapshot" || failed) && message.isNotBlank() &&
            message != activity.getString(R.string.settings_file_cancelled) && !alreadyNotified) {
            Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
        }
        welcomeBackup?.let { uri ->
            welcomeBackup = null
            importBackup(uri, welcome = true)
        }
    }

    fun chooseAvatar() {
        try {
            pickingFile = true
            avatarPicker.launch("image/*")
        } catch (_: Exception) {
            pickingFile = false
            fail(activity.getString(R.string.settings_image_picker_failed))
        }
    }

    fun chooseBackup() {
        if (!busy) try {
            pickingFile = true
            backupPicker.launch("application/json")
        } catch (_: Exception) {
            pickingFile = false
            fail(activity.getString(R.string.settings_file_picker_failed))
        }
    }

    fun dismissCrop() { cropBitmap = null }
    fun dismissImport() { importText = null }

    fun chooseExportBackup() {
        if (busy) return
        backupAvailable = BackupContent.entries.toSet()
        backupSelected = backupAvailable
        exportSelection = true
    }

    internal fun toggleBackupContent(item: BackupContent) {
        backupSelected = if (item in backupSelected) backupSelected - item else backupSelected + item
    }

    fun dismissBackup() {
        if (busy) return
        backupSecurity.clear()
        exportSelection = false
        dismissImport()
    }

    fun confirmBackup() {
        if (backupSelected.isEmpty()) return
        if (!exportSelection) {
            confirmImport()
            return
        }
        exportSelection = false
        backupSecurity.clear()
        backupSecurity.exporting = true
    }

    internal fun confirmBackupPassword() {
        if (busy) return
        val submission = backupSecurity.submit(activity, backupSelected.map { it.id }) ?: return
        request(submission.first, submission.second)
    }

    fun saveAvatar(zoom: Float, x: Float, y: Float) {
        val bitmap = cropBitmap ?: return
        worker.execute {
            try {
                val avatar = cropSettingsAvatar(bitmap, zoom, x, y)
                activity.runOnUiThread {
                    if (!activity.isDestroyed) {
                        cropBitmap = null
                        request("avatar", JSONObject().put("avatar", avatar))
                    }
                }
            } catch (error: Exception) {
                activity.runOnUiThread {
                    Toast.makeText(activity, activity.getString(R.string.settings_avatar_save_failed),
                        Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun confirmImport() {
        val text = importText ?: return
        importText = null
        request("import", JSONObject().put("text", text)
            .put("contents", JSONArray(backupSelected.map { it.id })))
    }

    private fun readFile(action: () -> Unit) {
        busy = true
        worker.execute {
            try {
                action()
                activity.runOnUiThread { busy = false }
            } catch (error: Exception) {
                activity.runOnUiThread { fail(error.message ?: activity.getString(R.string.settings_file_read_failed)) }
            }
        }
    }

    private fun fail(text: String) {
        backupInput = null
        webView.removeCallbacks(unlockTimeout)
        if (activity.isDestroyed) return
        busy = false
        failed = true
        message = text
        if (backupSecurity.visible) backupSecurity.error = text
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
    }

    fun close() {
        backupInput = null
        extras.close()
        storage.close()
        webView.removeCallbacks(unlockTimeout)
        backupSecurity.clear()
        importText = null
    }
}
