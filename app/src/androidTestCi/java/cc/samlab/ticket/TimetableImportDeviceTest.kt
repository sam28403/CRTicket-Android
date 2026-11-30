package cc.samlab.ticket

import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.network.NetworkFeatures
import cc.samlab.ticket.ui.settings.NativeSettingsController
import cc.samlab.ticket.ui.settings.timetable
import cc.samlab.ticket.ui.trainquery.NativeTrainQueryController
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TimetableImportDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun importDatabasePreservesVersionAcrossCleaningAndRestart() {
        var fixture = TabletPageFixture(compose)
        val context = fixture.activity
        val prefs = context.getSharedPreferences("developer-options", 0)
        val versions = context.getSharedPreferences("data-versions", 0)
        val originalVersion = versions.getString("llt", null)
        val originalNetwork = NetworkFeatures.isAllowed()
        val originalAuto = prefs.getBoolean("lltAutoUpdate", true)
        val assets = fixture.instrumentation.context.assets
        val script = assets.open("non-running-store-fixture.js").bufferedReader().use { it.readText() }
        val source = File(context.cacheDir, "import-test.db")
        assets.open("non-running-trains.db").use { input ->
            source.outputStream().use { output -> input.copyTo(output) }
        }
        source.appendBytes(java.util.UUID.randomUUID().toString().toByteArray())
        var controller = controller(fixture.activity)
        try {
            fixture.instrumentation.runOnMainSync {
                NetworkFeatures.setEnabled(context, true)
                controller.timetable.changeAutoUpdate(false)
            }
            fixture.evaluate("window.crticketTimetable.configure().then(() => window.importPaused = true)")
            compose.waitUntil(20_000) { fixture.evaluate("window.importPaused") == "true" }
            fixture.evaluate(script)
            store(fixture, "persist")
            fixture.instrumentation.runOnMainSync { controller.timetable.changeAutoUpdate(true) }
            fixture.navigate("/settings/developer")
            compose.onNodeWithText(context.getString(R.string.llt_import_title)).performScrollTo()
                .assertIsNotEnabled()
            compose.onNodeWithText(context.getString(R.string.llt_auto_update)).performScrollTo().performClick()
            compose.onNodeWithText(context.getString(R.string.llt_import_title)).performScrollTo()
                .assertIsEnabled().performClick()
            compose.onNodeWithTag("llt-import-button").assertIsEnabled()
            val existing = controller.timetable.catalog.map { it.id }.toSet()
            fixture.instrumentation.runOnMainSync { controller.timetable.importFile(Uri.fromFile(source)) }
            compose.waitUntil(30_000) {
                !controller.timetable.busy && controller.timetable.catalog.any { it.date == "20000101" && it.id !in existing }
            }
            val imported = controller.timetable.catalog.first { it.date == "20000101" && it.id !in existing }
            assertFalse(controller.timetable.autoUpdate)
            if (controller.timetable.activeId != imported.id) {
                fixture.instrumentation.runOnMainSync { controller.timetable.select(imported.id) }
            }
            compose.waitUntil(30_000) { controller.timetable.activeId == imported.id }
            assertEquals("20000101", controller.timetable.version)
            val versionRow = scrollToVersion(imported.id)
            versionRow.assertIsDisplayed().performTouchInput { swipeLeft() }
            val deleted = compose.onAllNodesWithText(context.getString(R.string.speed_deleted))
            compose.waitUntil(15_000) {
                controller.timetable.catalog.none { it.id == imported.id } &&
                    deleted.fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(context.getString(R.string.speed_undo)).performClick()
            compose.waitUntil(30_000) { controller.timetable.activeId == imported.id }
            val invalid = File(context.cacheDir, "invalid-import.db").apply { writeText("invalid") }
            try {
                fixture.instrumentation.runOnMainSync { controller.timetable.importFile(Uri.fromFile(invalid)) }
                compose.waitUntil(30_000) { !controller.timetable.busy }
                assertEquals("20000101", controller.timetable.version)
            } finally {
                invalid.delete()
            }
            fixture.navigate("/about")
            compose.onNodeWithText(context.getString(R.string.about_llt_version, "20000101"))
                .performScrollTo().assertIsDisplayed()
            fixture.navigate("/train")
            compose.waitUntil(20_000) { fixture.evaluate("location.hash.includes('source=llt')") == "true" }
            assertImportedTrainQuery(fixture)
            fixture.evaluate("window.crticketStorage('timetable-test', 'clear').then(() => window.lltCleanDone = true)")
            compose.waitUntil(20_000) { fixture.evaluate("window.lltCleanDone") == "true" }
            fixture.close()
            fixture = TabletPageFixture(compose)
            controller = controller(fixture.activity)
            fixture.navigate("/settings/developer/timetable")
            fixture.evaluate("window.crticketTimetable.snapshot().then(v => window.reopenedLltVersion = v)")
            compose.waitUntil(20_000) { fixture.evaluate("window.reopenedLltVersion") == "\"20000101\"" }
            scrollToVersion(imported.id).assertIsDisplayed()
            source.appendBytes(byteArrayOf(1))
            fixture.instrumentation.runOnMainSync { controller.timetable.importFile(Uri.fromFile(source)) }
            compose.waitUntil(30_000) {
                !controller.timetable.busy && controller.timetable.catalog.any {
                    it.id !in existing && it.id != imported.id
                }
            }
            val added = controller.timetable.catalog.filter { it.id !in existing }
            assertEquals(2, added.size)
            compose.onNodeWithTag("llt-import-content").performScrollToKey("saved-versions-title")
            compose.onNodeWithText(context.getString(R.string.llt_delete_multiple)).performClick()
            val selectAll = compose.onNodeWithTag("llt-batch-select-all")
            selectAll.assertIsOff().performClick()
            selectAll.assertIsOn()
            for (entry in added) {
                compose.onNodeWithTag("llt-batch-list").performScrollToKey(entry.id)
                compose.onNodeWithTag("llt-batch:${entry.id}").assertIsOn()
            }
            selectAll.performClick()
            selectAll.assertIsOff()
            compose.onNodeWithText(context.getString(R.string.action_delete)).assertIsNotEnabled()
            for (entry in added) {
                compose.onNodeWithTag("llt-batch-list").performScrollToKey(entry.id)
                compose.onNodeWithTag("llt-batch:${entry.id}").performTouchInput { click() }
            }
            fixture.capture("llt-batch-delete")
            compose.onNodeWithText(context.getString(R.string.action_delete)).performClick()
            compose.onNodeWithText(context.getString(R.string.llt_delete_warning, 2)).assertIsDisplayed()
            compose.onNodeWithText(context.getString(R.string.action_cancel)).performClick()
            for (entry in added) {
                compose.onNodeWithTag("llt-batch-list").performScrollToKey(entry.id)
                compose.onNodeWithTag("llt-batch:${entry.id}").assertIsOn()
            }
            compose.onNodeWithText(context.getString(R.string.action_delete)).performClick()
            compose.onNodeWithText(context.getString(R.string.action_confirm)).performClick()
            compose.waitUntil(30_000) {
                controller.timetable.activeId.isEmpty() &&
                    controller.timetable.catalog.map { it.id }.toSet() == existing
            }
            compose.onNodeWithText(context.getString(R.string.speed_undo)).performClick()
            compose.waitUntil(30_000) {
                controller.timetable.activeId == imported.id &&
                    controller.timetable.catalog.map { it.id }.toSet() == existing + added.map { it.id }
            }
        } finally {
            if (fixture.activity.isDestroyed) fixture = TabletPageFixture(compose)
            fixture.evaluate(script)
            store(fixture, "recover")
            fixture.instrumentation.runOnMainSync {
                NetworkFeatures.setEnabled(fixture.activity, originalNetwork)
                prefs.edit().putBoolean("lltAutoUpdate", originalAuto).commit()
                versions.edit().apply {
                    if (originalVersion == null) remove("llt") else putString("llt", originalVersion)
                }.commit()
            }
            source.delete()
            fixture.close()
        }
    }

    private fun scrollToVersion(id: String): SemanticsNodeInteraction {
        val content = "llt-import-content"
        compose.waitUntil(15_000) { compose.onAllNodesWithTag(content).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(content).performScrollToKey(id)
        return compose.onNodeWithTag("llt-version:$id")
    }

    private fun assertImportedTrainQuery(fixture: TabletPageFixture) {
        lateinit var query: NativeTrainQueryController
        fixture.instrumentation.runOnMainSync {
            query = fixture.activity.testController<NativeTrainQueryController>()
            query.edit(code = "G2", day = "2000-01-01")
            query.dispatch("query")
        }
        compose.waitUntil(20_000) {
            query.state.optJSONObject("result")?.optJSONArray("stops")?.length() == 2
        }
        val result = query.state.getJSONObject("result")
        assertEquals("G2", result.getString("train"))
        assertEquals("2000-01-01", result.getString("date"))
        assertEquals("20000101", result.getString("mileageVersion"))
    }

    private fun store(fixture: TabletPageFixture, action: String) {
        fixture.evaluate("window.nonRunningStore('$action')")
        compose.waitUntil(20_000) { fixture.evaluate("window.nonRunningStoreResult") == "\"done\"" }
    }

    private fun controller(activity: MainActivity): NativeSettingsController {
        val field = MainActivity::class.java.getDeclaredField("settings\$delegate")
        field.isAccessible = true
        return (field.get(activity) as Lazy<*>).value as NativeSettingsController
    }
}
