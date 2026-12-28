package com.learn2win.core

import java.io.File
import kotlin.test.*

class ProgressTest {
    private fun solved(id: String, at: Long, mode: Mode = Mode.GUIDED, hints: Int = 0) = Attempt(id, 1, at, mode, true, 0, hints)
    private fun failed(id: String, at: Long, mode: Mode = Mode.GUIDED) = Attempt(id, 1, at, mode, false, 1, 0, mistakes = listOf(LoggedMistake("Left out the hit time", MistakeKind.MISSED_STEP)))

    @Test fun helpEarnsLessThanSolvingAlone() {
        fun m(a: Attempt) = Progress(listOf(a), 1).state("amat").mastery
        val values = listOf(failed("amat", 0), solved("amat", 0, hints = 3), solved("amat", 0, hints = 1), solved("amat", 0)).map(::m)
        assertEquals(values.sorted().distinct(), values)
    }

    @Test fun guidedWorkAloneNeverCountsAsIndependent() {
        val s = Progress(List(20) { solved("amat", it.toLong()) }, 100).state("amat")
        assertEquals(Level.NEARLY, s.level); assertNull(s.dueAt)
    }

    @Test fun revisionGapsGrowAndResetOnAMiss() {
        val log = mutableListOf(solved("amat", 0), solved("amat", 0), solved("amat", 0, Mode.SOLO))
        fun s(now: Long = 0) = Progress(log, now).state("amat")
        assertEquals(Level.INDEPENDENT, s().level); assertEquals(DAY, s().dueAt)
        log += solved("amat", DAY / 2, Mode.SOLO); assertEquals(DAY, s().dueAt, "an early check must not move the date")
        log += solved("amat", DAY, Mode.SOLO); assertEquals(4 * DAY, s().dueAt)
        assertTrue(Progress(log, 3 * DAY).due.isEmpty())
        Progress(log, 4 * DAY).next().let { assertEquals("amat", it.skill.id); assertTrue(it.review); assertEquals(Mode.SOLO, it.mode) }
        log += failed("amat", 4 * DAY, Mode.SOLO); assertNull(s().dueAt); assertNotEquals(Level.INDEPENDENT, s().level)
    }

    @Test fun startsAcrossSubjectsThenReturnsToTheWeakest() {
        val log = mutableListOf<Attempt>()
        val subjects = List(3) { i -> Progress(log, 0).next().skill.also { log += if (i == 0) failed(it.id, 0) else solved(it.id, 0, hints = 1) }.subject }
        assertEquals(3, subjects.toSet().size)
        assertEquals(log.first().skillId, Progress(log, 0).next().skill.id)
    }

    /** A student who always succeeds should reach independence on everything, and never get stuck. */
    @Test fun strongStudentFinishesEverything() {
        val log = mutableListOf<Attempt>()
        repeat(80) { i -> Progress(log, i.toLong()).next().let { log += solved(it.skill.id, i.toLong(), it.mode) } }
        assertTrue(Progress(log, 80).skills.all { it.level == Level.INDEPENDENT })
    }

    @Test fun reportsRecurringMistakes() {
        val p = Progress(List(3) { failed("amat", it.toLong()) }, 10)
        assertEquals(listOf("Left out the hit time" to 3), p.recurringMistakes.map { it.label to it.count })
        assertNull(p.soloAccuracy)
    }

    @Test fun sessionRules() {
        val problem = Library()["amat"]!!.problem(7); val right = problem.answer.display()
        val guided = Session(problem, Mode.GUIDED)
        val done = guided.submit("99999").hint().submit("oops!").submit(right)
        assertEquals(Attempt("amat", 7, 5, Mode.GUIDED, true, 1, 1, false, done.mistakes), done.toAttempt(5))
        val solo = guided.copy(mode = Mode.SOLO)
        assertEquals(0, solo.hint().hintsUsed)
        assertNull(solo.submit("").outcome, "an unreadable answer must not use up the only try")
        assertEquals(Session.Outcome.NOT_SOLVED, solo.submit("99999").submit(right).outcome)
    }

    @Test fun ownTopicsJoinInAndAvoidRepeats() {
        val p = Library()["amat"]!!.problem(1)
        val empty = StudyTopic("t1", "Networks", "Subnets", "", "", "", emptyList(), "", "notes.pdf")
        val full = empty.plus(listOf(p, p)).plus(listOf(p))
        assertEquals(listOf(0L, 1L, 2L), full.problems.map { it.seed })
        assertTrue(Progress(emptyList(), 0, Library(listOf(empty))).next().skill.id != "t1", "a topic without problems can't be recommended")
        val library = Library(listOf(full))
        assertEquals("t1", Progress(emptyList(), 0, library).next().skill.id)
        val log = mutableListOf<Attempt>()
        repeat(4) { log += library.start("t1", Mode.GUIDED, false, log).giveUp().toAttempt(it.toLong()) }
        assertEquals(listOf(0L, 1L, 2L, 0L), log.map { it.seed })
        assertEquals(0, full.unseen(log))
        val back = kotlinx.serialization.json.Json.let { it.decodeFromString<StudyTopic>(it.encodeToString(full)) }
        assertEquals(full, back)
    }

    @Test fun logSurvivesATruncatedLine() {
        val file = File.createTempFile("log", ".jsonl").apply { deleteOnExit() }
        val log = AttemptLog(file)
        log.append(solved("amat", 1)); file.appendText("\n{\"skillId\":\"am"); log.append(failed("amat", 2))
        assertEquals(listOf(solved("amat", 1), failed("amat", 2)), log.read())
    }
}
