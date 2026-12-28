package com.learn2win.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.learn2win.ai.Model
import com.learn2win.core.*
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import javax.crypto.spec.SecretKeySpec
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class AppTest {
    @get:Rule val ui = createComposeRule()
    private val replies = ArrayDeque<String>()
    private val storage = Storage(ApplicationProvider.getApplicationContext()) { SecretKeySpec(ByteArray(32), "AES") }
    private var now = 1_000_000_000_000
    private fun model() = AppViewModel(storage, Dispatchers.Unconfined, { now }, { Model { _, _, _, _, _ -> replies.removeFirst() } })
    private fun show(m: AppViewModel) = ui.setContent { Learn2WinTheme { AppScreen(m) } }
    private fun shot(name: String) { ui.waitForIdle(); ui.onRoot().captureRoboImage("build/shots/$name.png") }
    private fun tap(text: String) = ui.onNode(hasText(text) and hasClickAction()).run { runCatching { performScrollTo() }; performClick() }
    private fun answer(p: Problem, right: Boolean) = when (val a = p.answer) {
        is Answer.Choice -> ui.onNodeWithText(a.options.first { (it.second == null) == right }.first).performScrollTo().performClick()
        else -> ui.onNode(hasSetTextAction() and hasText("Your answer", substring = true)).performScrollTo().performTextInput(if (right) a.display().substringBefore(' ') else "99999".takeIf { a is Answer.Number } ?: "Z")
    }

    @Test fun offlineLoopFromHintToSolvingAlone() {
        val m = model(); show(m); shot("01-home")
        tap("Try a problem"); shot("02-problem")
        var p = m.state.value.session!!.problem
        answer(p, right = false); tap("Check answer"); shot("03-wrong")
        tap("Give me a hint"); tap("Give me another hint"); ui.onNodeWithText("Hint 2").performScrollTo(); shot("04-hints")
        val restored = model().state.value
        assertEquals(m.state.value.session, restored.session, "closing the app must not lose the problem"); assertEquals(Screen.Practice, restored.screen)
        ui.onNode(hasSetTextAction() and hasText("Your answer", substring = true)).performTextClearance()
        answer(p, right = true); tap("Check answer"); shot("05-solved")
        tap("Solve a new one without help")
        p = m.state.value.session!!.problem
        ui.onNodeWithText("Give me a hint").assertDoesNotExist(); shot("06-solo")
        answer(p, right = true); tap("Check answer"); ui.onNodeWithText("Solved on your own").assertExists(); shot("07-alone")
        tap("Next problem")
        val log = storage.attempts.read()
        assertEquals(listOf(Mode.GUIDED to 2, Mode.SOLO to 0), log.map { it.mode to it.hintsUsed }); assertEquals("99999", log[0].mistakes.single().answer)
        assertTrue(m.state.value.session!!.problem.skillId != p.skillId)
    }

    @Test fun leavingAfterAHintCountsAsNotSolved() {
        val m = model(); show(m); tap("Try a problem"); tap("Close"); assertEquals(0, storage.attempts.read().size)
        tap("Try a problem"); tap("Give me a hint"); tap("Close"); tap("Leave")
        assertEquals(listOf(false), storage.attempts.read().map { it.solved }); assertNull(storage.session)
    }

    private val outline = """{"skills":[{"title":"Subnet sizes","idea":"A subnet mask splits an address into a network part and a host part. The host bits decide how many devices fit.","technical":"A /n prefix leaves h = 32 − n host bits, giving 2^h addresses.","exam_answer":"State the prefix, find the host bits, then subtract the two reserved addresses.","method":["Find the host bits: 32 − n.","Usable hosts = 2^h − 2."],"notes":"n","pages":"p. 3"}]}"""
    private fun problem(q: String, v: Int) = """{"prompt":"$q","type":"number","value":$v,"unit":"hosts","wrong_values":[{"value":${v + 2},"label":"Forgot reserved addresses","kind":"missed_step","feedback":"Two addresses can't be given to devices."}],"options":[],"hints":["Think about the host bits.","Usable hosts = 2^h − 2.","Subtract the prefix from 32 first."],"solution":["Host bits found","Answer: $v"]}"""

    @Test fun ownMaterialBecomesCheckedProblems() {
        val m = model(); m.open(Screen.Settings); show(m); shot("10-settings")
        ui.onNode(hasSetTextAction()).performTextInput(" secret-key "); tap("Save key")
        assertEquals("secret-key", storage.apiKey)
        ApplicationProvider.getApplicationContext<android.app.Application>().getSharedPreferences("secrets", 0).all.values.forEach { assertTrue("secret-key" !in it.toString()) }
        m.open(Screen.Add); ui.waitForIdle(); shot("11-add")
        replies += outline
        ui.onNode(hasSetTextAction() and hasText("Subject")).performTextInput("Computer Networks")
        ui.onNode(hasSetTextAction() and hasText("Or name a topic")).performTextInput("Subnetting"); tap("Find what to practise")
        ui.waitForIdle(); shot("12-topics"); tap("Subnet sizes")
        replies += """{"problems":[${problem("How many usable hosts fit in a /26 network?", 62)},${problem("How many usable hosts fit in a /25 network?", 126)}]}"""
        replies += """{"answers":[{"index":0,"number":62,"option":null,"sound":true},{"index":1,"number":128,"option":null,"sound":true}]}"""
        tap("Write 5 problems"); ui.waitForIdle(); shot("13-own-topic")
        val topic = m.state.value.library.topics.single(); assertEquals(1, topic.problems.size)
        assertEquals(topic, model().state.value.library.topics.single(), "topics are saved")
        tap("Practise with hints")
        ui.onNode(hasSetTextAction() and hasText("Your answer", substring = true)).performTextInput("30")
        ui.onNode(hasSetTextAction() and hasText("Your working (optional)")).performTextInput("32-26=5")
        replies += """{"wrong_step":"32-26=5","label":"Subtraction slip","kind":"calculation","feedback":"Work out the host bits again.","certain":true}"""
        tap("Check answer"); ui.waitForIdle(); shot("14-diagnosis")
        ui.onNodeWithText("Subtraction slip").assertExists()
        tap("Close"); tap("Leave")
        // Solving alone needs an unseen problem.
        m.start(topic.id, Mode.SOLO); assertNull(m.state.value.session)
    }

    private fun history() {
        val ids = listOf("amat", "attribute-closure", "cpu-scheduling", "avl-rotations", "bayes-posterior")
        ids.forEachIndexed { i, id ->
            val miss = LoggedMistake(listOf("Left out the hit time", "Stopped the closure early", "Gave turnaround time", "Missed that the path bends", "Ignored the prior")[i], MistakeKind.entries[i % 3])
            repeat(3) { storage.attempts.append(Attempt(id, it.toLong(), now - DAY * 2, Mode.GUIDED, it > 0, if (it == 0) 1 else 0, 1 - it.coerceAtMost(1), mistakes = if (it <= i % 2) listOf(miss) else emptyList())) }
            if (i < 3) storage.attempts.append(Attempt(id, 9, now - DAY * 2, Mode.SOLO, i != 1, 0, 0))
        }
    }

    @Test fun historyScreens() {
        history(); val m = model(); show(m); shot("20-home"); tap("Topics"); shot("21-topics"); tap("Progress"); shot("22-progress")
        m.open(Screen.Topic("normal-forms")); ui.waitForIdle(); shot("23-topic")
    }

    @Test @Config(qualifiers = "w360dp-h640dp-night-xhdpi", fontScale = 1.5f) fun darkSmallLargeText() {
        history(); val m = model(); show(m); shot("30-home-dark"); m.start("cpu-scheduling", Mode.GUIDED); ui.waitForIdle(); shot("31-table-dark")
        m.finish(); m.start("page-replacement", Mode.GUIDED); ui.waitForIdle(); shot("32-sequence-dark"); m.finish(); m.start("normal-forms", Mode.GUIDED); ui.waitForIdle(); shot("33-choice-dark")
    }
}
