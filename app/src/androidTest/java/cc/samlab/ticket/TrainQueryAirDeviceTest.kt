package cc.samlab.ticket

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.trainquery.NativeTrainQueryController
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TrainQueryAirDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun checkLiveTrainAndOfflineRecord() {
        // 车底和开行日期会变化，由实测时指定已核实的车次与日期。
        val args = InstrumentationRegistry.getArguments()
        val train = args.getString("nonAcTrain")
        val day = args.getString("trainDay")
        assumeNotNull(train, day)
        val fixture = TabletPageFixture(compose)
        try {
            val controller = fixture.activity.testController<NativeTrainQueryController>()
            val label = fixture.activity.getString(R.string.fare_air_none)
            fun checkTrain(code: String, offline: Boolean, marked: Boolean) {
                val source = if (offline) "&source=llt" else ""
                fixture.navigate("/train?train=$code&date=$day$source")
                compose.waitUntil(45_000) {
                    val state = controller.state
                    val result = state.optJSONObject("result")
                    !state.optBoolean("loading") && state.optBoolean("offline") == offline &&
                        result?.optString("train") == code && result.optString("date") == day &&
                        result.optString("source").startsWith(if (offline) "路路通" else "12306")
                }
                val summary = compose.onNodeWithTag("train-query-summary")
                compose.onNodeWithTag("train-query-content")
                    .performScrollToNode(hasTestTag("train-query-summary"))
                val icon = compose.onNodeWithContentDescription(label)
                if (!marked) {
                    icon.assertDoesNotExist()
                    return
                }
                icon.assertIsDisplayed()
                val number = compose.onNode(hasText(code) and hasAnyAncestor(hasTestTag("train-query-summary")))
                assertTrue(icon.fetchSemanticsNode().boundsInRoot.left >= number.fetchSemanticsNode().boundsInRoot.right)
                icon.assertHasClickAction().performClick()
                val dialog = compose.onNodeWithTag("train-air-dialog")
                dialog.assertIsDisplayed()
                compose.onNodeWithText(fixture.activity.getString(R.string.train_air_coach)).assertExists()
                compose.onNodeWithText(fixture.activity.getString(R.string.train_air_heating)).assertExists()
                compose.onNodeWithText(fixture.activity.getString(R.string.train_air_price)).assertExists()
                compose.waitForIdle()
                val dialogFile = File(fixture.activity.getExternalFilesDir(null), "train-air-dialog.png")
                dialogFile.outputStream().use {
                    dialog.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                if (offline) {
                    androidx.test.espresso.Espresso.pressBack()
                } else {
                    compose.onNodeWithText(fixture.activity.getString(R.string.action_confirm)).performClick()
                }
                dialog.assertDoesNotExist()
                icon.assertIsDisplayed()
                val name = if (offline) "query-offline.png" else "query-online.png"
                File(fixture.activity.getExternalFilesDir(null), name).outputStream().use {
                    summary.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            checkTrain(requireNotNull(train), false, true)
            checkTrain("G1", false, false)
            checkTrain(train, true, true)
        } finally {
            fixture.close()
        }
    }
}
