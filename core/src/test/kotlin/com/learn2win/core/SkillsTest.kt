package com.learn2win.core

import kotlin.test.*

class SkillsTest {
    @Test fun everyProblemIsSound() {
        for (skill in Skills.all) {
            val prompts = mutableSetOf<String>()
            for (seed in 0L until 400) {
                val p = skill.problem(seed); val where = "${skill.id} #$seed"
                prompts += p.prompt + p.data
                assertEquals(3, p.hints.size, where)
                assertEquals(p, skill.problem(seed), where)
                val shown = when (val a = p.answer) {
                    is Answer.Choice -> {
                        assertEquals(1, a.options.count { it.second == null }, where)
                        assertEquals(a.options.size, a.options.map { it.first }.toSet().size, where)
                        a.options.forEachIndexed { i, o -> assertEquals(o.second == null, grade(a, "$i") == Grade.Correct, where) }
                        null
                    }
                    is Answer.Number -> {
                        assertTrue(a.value.isFinite() && a.value > 0, where)
                        for ((v, _) in a.known) assertIs<Grade.Wrong>(grade(a, "$v".let { if ('E' in it) v.toBigDecimal().toPlainString() else it }), where)
                        fmt(a.value)
                    }
                    is Answer.Letters -> a.display()
                }
                if (shown != null) {
                    assertEquals(Grade.Correct, grade(p.answer, shown), where)
                    assertTrue(p.solution.any { shown in it }, "$where: working never reaches $shown")
                }
            }
            assertTrue(prompts.size > 40, "${skill.id} has only ${prompts.size} distinct problems")
        }
    }

    @Test fun readsNumbersTheWayPeopleTypeThem() {
        val a = Answer.Number(1250.5, "ns", emptyList())
        for (s in listOf("1250.5", " 1,250.50 ", "1250.5ns", "1250.5 ns")) assertEquals(Grade.Correct, grade(a, s), s)
        for (s in listOf("", "ns", "1.2.3", ".", "12 50")) assertIs<Grade.Unreadable>(grade(a, s), s)
        assertEquals(Grade.Correct, grade(Answer.Number(2 / 3.0, "", emptyList()), "0.67"))
    }

    @Test fun namesTheClosureMistake() {
        val a = Answer.Letters("ABD".toSet(), "A".toSet())
        assertEquals(Grade.Correct, grade(a, "{d, b, a}"))
        fun label(s: String) = assertIs<Grade.Wrong>(grade(a, s)).mistake.label
        assertEquals("Stopped the closure early", label("AB"))
        assertEquals("Left out the starting attributes", label("BD"))
        assertEquals("Used a dependency too early", label("ABCD"))
    }

    @Test fun printsSamples() { // Readable samples in the test report, for proofreading.
        for (s in Skills.all) for (seed in 1L..2L) s.problem(seed).run { println("\n[${s.id}] $prompt\n$data\n= ${answer.display()}\n? ${hints.joinToString("\n? ")}\n> ${solution.joinToString("\n> ")}") }
    }
}
