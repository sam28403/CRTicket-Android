package cc.samlab.ticket

import android.content.ClipboardManager
import android.view.ViewGroup.LayoutParams
import androidx.compose.ui.platform.ComposeView
import cc.samlab.ticket.ui.navigation.ExpressiveNavHost
import cc.samlab.ticket.ui.navigation.ExpressiveNavigator
import cc.samlab.ticket.ui.navigation.ExpressiveRoutes
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.notice.IMPORTANT_NOTICE_SUPPRESSED
import cc.samlab.ticket.ui.quiz.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class QuizReportDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var welcome: WelcomeTestState
    private lateinit var session: QuizSession
    private lateinit var sessionFile: File
    private var previous: ByteArray? = null
    private var previousNotice: Boolean? = null

    @Before fun prepare() {
        welcome = WelcomeTestState(context)
        val prefs = context.getSharedPreferences("android", 0)
        previousNotice = prefs.all[IMPORTANT_NOTICE_SUPPRESSED] as? Boolean
        prefs.edit().putBoolean(IMPORTANT_NOTICE_SUPPRESSED, true).commit()
        val date = quizToday()
        sessionFile = File(context.filesDir, "daily-quiz/$date.json")
        previous = sessionFile.takeIf { it.exists() }?.readBytes()
        val question = QuizQuestion("report-fixture", 1,
            QuizText(R.string.quiz_q_extreme, listOf("@quiz_north")),
            listOf("北京南", "上海虹桥", "广州南", "杭州东").map { QuizChoice(it, QuizOptionKind.STATION) },
            0, QuizText(R.string.quiz_f_extreme, listOf("北京南", "@quiz_north")))
        val time = date.atTime(12, 34, 56).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()
        session = QuizSession(date, "fixture", List(20) { question.copy(id = "report-fixture-$it") },
            listOf(1, 0) + List(18) { 0 }, 20, true,
            listOf(time, time + 1000) + List(18) { null })
        runBlocking { DailyQuizRepository(context).save(session) }
    }

    @After fun restore() {
        previous?.let { sessionFile.writeBytes(it) } ?: sessionFile.delete()
        welcome.close()
        context.getSharedPreferences("android", 0).edit().apply {
            previousNotice?.let { putBoolean(IMPORTANT_NOTICE_SUPPRESSED, it) }
                ?: remove(IMPORTANT_NOTICE_SUPPRESSED)
        }.commit()
    }

    @Test fun feedbackReturnReusesSessionWithLocalData() {
        val date = quizToday()
        val sources = QuizSourceReader.load(context)
        val live = QuizLiveData(date, sources, quizStationCounts(sources.trains, date))
        val repository = DailyQuizRepository(context) { live }
        runBlocking {
            val current = repository.load(date)
            repository.save(current.copy(
                answers = current.questions.mapIndexed { index, question ->
                    if (index == 0) (question.correctIndex + 1) % question.options.size
                    else question.correctIndex
                },
                current = current.questions.size,
                completed = true,
            ))
        }
        val page = TabletPageFixture(compose)
        val navigator = ExpressiveNavigator()
        var requests = 0
        try {
            page.instrumentation.runOnMainSync {
                val host = ComposeView(page.activity)
                page.activity.addContentView(host, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                host.setContent {
                    ExpressiveNavHost(navigator, false, { _, _, _ -> }) { location, active ->
                        when (ExpressiveRoutes.path(location)) {
                            "/railfan/quiz" -> QuizScreen(
                                false, false, false, { navigator.pop() }, active,
                                liveData = {
                                    requests++
                                    live
                                },
                                onReport = { _, index ->
                                    navigator.navigate("/railfan/quiz/report?question=$index")
                                },
                            )
                            "/railfan/quiz/report" -> QuizReportScreen(
                                false, false, { navigator.pop() }, {}, date.toString(),
                                location.substringAfter("question="),
                            )
                        }
                    }
                }
            }
            compose.runOnIdle { navigator.navigate("/railfan/quiz") }
            await("quiz-summary")
            compose.onNodeWithTag("quiz-report-0").performScrollTo().performClick()
            await("quiz-report-reason")
            compose.onNodeWithContentDescription(page.activity.getString(R.string.about_back)).performClick()
            await("quiz-summary")
            assertEquals(1, requests)
        } finally { page.close() }
    }

    @Test fun summaryOpensThirdLevelReportAndCopiesCompleteTemplate() {
        val bootstrap = TabletPageFixture(compose)
        try {
            bootstrap.evaluate("window.crticketNavigate('/railfan/quiz')")
            await("quiz-question-0")
            val current = QuizSessionCodec.decode(sessionFile.readText(), quizToday())
            val time = session.answerTimes[0]!!
            session = current.copy(
                answers = current.questions.mapIndexed { index, question ->
                    if (index == 0) (question.correctIndex + 1) % question.options.size
                    else question.correctIndex
                },
                current = 20,
                completed = true,
                answerTimes = List(20) { time + it * 1000L },
            )
        } finally {
            bootstrap.close()
        }
        runBlocking { DailyQuizRepository(context).save(session) }
        val page = TabletPageFixture(compose)
        try {
            page.evaluate("window.crticketNavigate('/railfan/quiz')")
            await("quiz-summary")
            compose.onNodeWithTag("quiz-report-1").assertDoesNotExist()
            page.capture("quiz-report-summary")
            page.evaluate(
                "window.quizRequests=0;window.addEventListener('crticket-visited-stations-request'," +
                    "event=>{if(event.detail.quizDate) window.quizRequests++})",
            )
            compose.onNodeWithTag("quiz-report-0").performScrollTo().performClick()
            await("quiz-report-reason")
            compose.onNodeWithTag("quiz-report-open").assertIsNotEnabled()
            compose.onNodeWithTag("quiz-report-copy").performClick()
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            fun clip() = clipboard.primaryClip!!.getItemAt(0).text.toString()
            assertTrue(clip().contains("A. ${session.questions[0].options[0].label}"))
            assertTrue(clip().contains("B. ${session.questions[0].options[1].label}"))
            assertTrue(clip().contains(quizReportTime(session.answerTimes[0]!!)))
            assertTrue(clip().contains(context.getString(R.string.quiz_report_reason_hint)))
            compose.onNodeWithTag("quiz-report-reason").performScrollTo().performTextInput("需要核对站点坐标。")
            closeSoftKeyboard()
            compose.onNodeWithTag("quiz-report-open").assertIsEnabled()
            compose.onNodeWithTag("quiz-report-copy").performClick()
            assertTrue(clip().contains("需要核对站点坐标。"))
            page.capture("quiz-report-form")
            val lastSave = sessionFile.lastModified()
            compose.onNodeWithContentDescription(page.activity.getString(R.string.about_back)).performClick()
            await("quiz-summary")
            compose.onNodeWithTag("quiz-summary-list").performScrollToNode(hasTestTag("quiz-done"))
            compose.onNodeWithTag("quiz-done").assertIsDisplayed()
            assertEquals(lastSave, sessionFile.lastModified())
            assertEquals("0", page.evaluate("window.quizRequests"))
            page.evaluate("window.crticketNavigate('/railfan/quiz/report?date=${session.date}&question=1')")
            compose.onNodeWithText(page.activity.getString(R.string.quiz_report_unavailable)).assertIsDisplayed()
            compose.onNodeWithTag("quiz-report-copy").assertDoesNotExist()
        } finally { page.close() }
    }

    @Test fun timestampRoundTripAndLegacyProgressRemainReadable() {
        val encoded = QuizSessionCodec.encode(session)
        assertEquals(session, QuizSessionCodec.decode(encoded, session.date))
        val legacy = JSONObject(encoded).apply { remove("answerTimes") }.toString()
        val old = QuizSessionCodec.decode(legacy, session.date)
        assertEquals(session.answers, old.answers)
        assertTrue(old.answerTimes.all { it == null })
        val report = quizIssueReport(context, old, 0, "需要核对。")
        assertEquals(context.getString(R.string.quiz_report_time_unknown, session.date.toString()), report.answeredAt)
    }

    private fun await(tag: String) {
        val timeout = if (tag == "quiz-question-0" || tag == "quiz-summary") 110_000L else 30_000L
        compose.waitUntil(timeout) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }
}
