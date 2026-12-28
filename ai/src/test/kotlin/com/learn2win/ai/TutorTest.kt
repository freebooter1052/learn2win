package com.learn2win.ai

import com.learn2win.core.*
import kotlin.random.Random
import kotlin.test.*

class TutorTest {
    private val topic = StudyTopic("t", "Networks", "Subnet sizes", "", "", "", listOf("Count host bits"), "Usable hosts = 2^h - 2", "notes.pdf")
    private val prompts = mutableListOf<String>()
    private fun tutor(vararg replies: String) = ArrayDeque(replies.toList()).let { q ->
        Tutor({ _, _, prompt, _, _ -> prompts += prompt; q.removeFirst() }, Random(1))
    }

    private fun number(value: Double, hint: String = "Count the host bits") = """{"prompt":"How many usable hosts does a /26 have?","type":"number","value":$value,"unit":"hosts",
        "wrong_values":[{"value":64,"label":"Forgot reserved addresses","kind":"missed_step","feedback":"Two addresses are reserved."},{"value":$value,"label":"x","kind":"misread","feedback":"x"}],
        "options":[],"hints":["Think about bits","Use 2^h - 2","$hint"],"solution":["32 - 26 = 6","62"]}"""
    private fun choice(correct: Int = 1) = """{"prompt":"Which mask is a /24?","type":"choice","value":null,"unit":"","wrong_values":[],"options":[${
        listOf("255.255.0.0", "255.255.255.0", "255.0.0.0", "255.255.255.128").mapIndexed { i, s -> """{"text":"$s","correct":${i == correct},"label":"Miscounted octets","kind":"calculation","feedback":"Count again."}""" }.joinToString()
    }],"hints":["a","b","c"],"solution":["done"]}"""
    private fun problems(vararg p: String) = """{"problems":[${p.joinToString()}]}"""

    @Test fun keepsOnlyProblemsTheSecondSolveAgreesWith() {
        val written = tutor(
            problems(number(62.0), number(60.0), number(62.0), choice()),
            """{"answers":[{"index":0,"number":62,"option":null,"sound":true},{"index":1,"number":62,"option":null,"sound":true},{"index":2,"number":62,"option":null,"sound":false}]}""",
        ).writeProblems(topic)
        assertEquals(1, written.problems.size); assertEquals(3, written.rejected)
        val a = written.problems.single().answer
        assertEquals("Forgot reserved addresses", assertIs<Grade.Wrong>(grade(a, "64")).mistake.label)
        assertEquals(1, (a as Answer.Number).known.size, "a wrong value equal to the answer is dropped")
        assertFalse(Regex("\\b60\\b|Forgot reserved").containsMatchIn(prompts[1]), "the checker must not see answers")
    }

    @Test fun choiceIsCheckedAfterShuffling() {
        for (picked in 0..3) {
            val t = tutor(problems(choice()), """{"answers":[{"index":0,"number":null,"option":$picked,"sound":true}]}""")
            val kept = runCatching { t.writeProblems(topic).problems.single() }.getOrNull()
            val shown = Regex("option $picked: (\\S+)").find(prompts.last())!!.groupValues[1]
            assertEquals(shown == "255.255.255.0", kept != null)
        }
    }

    @Test fun hintsThatGiveTheAnswerAreRejected() {
        assertFailsWith<AiException> { tutor(problems(number(62.0, hint = "so it is 62."))).writeProblems(topic) }
        val p = Problem("t", 0, "Convert 5 bits", answer = Answer.Number(6.0, "", emptyList()), hints = emptyList(), solution = emptyList())
        assertTrue(Tutor.reveals(p, "it is 6.")); assertFalse(Tutor.reveals(p, "about 6.5, 16 or 60"))
        assertFalse(Tutor.reveals(p.copy(prompt = "Use 6 bits"), "you have 6 bits"))
    }

    @Test fun diagnosisQuotesOnlyRealStepsAndNeverTheAnswer() {
        val p = topic.plus(tutor(problems(number(62.0)), """{"answers":[{"index":0,"number":62,"option":null,"sound":true}]}""").writeProblems(topic).problems).problems.single()
        fun reply(step: String, feedback: String, certain: Boolean = true) = """{"wrong_step":"$step","label":"Wrong host bits","kind":"calculation","feedback":"$feedback","certain":$certain}"""
        val good = tutor(reply("32-26=5", "Check the subtraction.")).diagnose(p, "30", "32-26=5\n2^5-2=30", emptyList())!!
        assertEquals("32-26=5", good.wrongStep)
        assertNull(tutor(reply("made up", "Check it.")).diagnose(p, "30", "32-26=5", emptyList())!!.wrongStep)
        assertNull(tutor(reply("32-26=5", "It should be 62.")).diagnose(p, "30", "32-26=5", emptyList()))
        assertNull(tutor(reply("32-26=5", "Maybe.", false)).diagnose(p, "30", "32-26=5", emptyList()))
    }

    @Test fun outlineBecomesTopics() {
        val t = tutor("""{"skills":[{"title":"Subnet sizes","idea":"i","technical":"t","exam_answer":"e","method":["m"],"notes":"n","pages":"p. 3"}]}""")
            .outline("Networks", Material.Pdf("notes.pdf", ByteArray(0)), "").single()
        assertEquals("notes.pdf, p. 3", t.source); assertFalse(t.ready)
        assertFailsWith<AiException> { tutor("not json").outline("Networks", null, "Subnets") }
    }
}
