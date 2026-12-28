package com.learn2win.core

const val DAY = 24 * 60 * 60 * 1000L

enum class Level(val title: String) {
    NEW("Not started"),
    LEARNING("Learning"),
    NEARLY("Nearly there"),
    INDEPENDENT("Can solve alone"),
}

data class SkillState(
    val skill: Skill,
    /** Estimated probability that the student has the skill, from 0 to 1. */
    val mastery: Double = START,
    val attempts: Int = 0,
    val lastSoloSolved: Boolean = false,
    /** How many revisions in a row have been passed; sets the gap to the next one. */
    val streak: Int = 0,
    val dueAt: Long? = null,
    val lastAt: Long = 0,
) {
    val level get() = when {
        attempts == 0 -> Level.NEW
        lastSoloSolved && mastery >= 0.8 -> Level.INDEPENDENT
        mastery >= SOLO_READY -> Level.NEARLY
        else -> Level.LEARNING
    }

    /** Bayesian knowledge tracing, with help counted as partial evidence instead of a pass or a fail. */
    fun after(a: Attempt): SkillState {
        val guess = if (skill.isChoice(a.seed)) 0.25 else 0.08
        val ifRight = mastery * (1 - SLIP) / (mastery * (1 - SLIP) + (1 - mastery) * guess)
        val ifWrong = mastery * SLIP / (mastery * SLIP + (1 - mastery) * (1 - guess))
        val credit = if (!a.solved) 0.0 else (1 - 0.3 * a.hintsUsed - 0.25 * a.wrongTries).coerceAtLeast(0.1)
        val seen = credit * ifRight + (1 - credit) * ifWrong
        val solo = a.mode == Mode.SOLO
        val passed = solo && a.solved
        // An early extra check must not stretch the gap, so only a due revision or a first pass moves it on.
        val advances = passed && (dueAt == null || a.at >= dueAt)
        val newStreak = when { advances -> streak + 1; solo && !a.solved -> 0; else -> streak }
        return copy(
            mastery = (seen + (1 - seen) * LEARN).coerceIn(0.02, 0.98),
            attempts = attempts + 1,
            lastSoloSolved = if (solo) a.solved else lastSoloSolved,
            streak = newStreak,
            dueAt = when {
                advances -> a.at + GAPS[(newStreak - 1).coerceAtMost(GAPS.lastIndex)] * DAY
                solo && !a.solved -> null
                else -> dueAt
            },
            lastAt = a.at,
        )
    }

    companion object {
        const val START = 0.3
        const val SOLO_READY = 0.6
        private const val SLIP = 0.1
        private const val LEARN = 0.1
        private val GAPS = listOf(1, 3, 7, 14, 30)
    }
}

data class Recommendation(val skill: Skill, val mode: Mode, val review: Boolean, val reason: String)
data class RecurringMistake(val skill: Skill, val label: String, val count: Int)

/** Everything the app shows about the student, computed by replaying the attempt log. */
class Progress(private val log: List<Attempt>, private val now: Long, library: Library = Library()) {
    val skills: List<SkillState> = run {
        val states = library.skills.associateTo(linkedMapOf()) { it.id to SkillState(it) }
        for (a in log) states.computeIfPresent(a.skillId) { _, s -> s.after(a) }
        states.values.toList()
    }

    fun state(skillId: String) = skills.first { it.skill.id == skillId }

    val due = skills.filter { it.skill.ready && it.dueAt != null && it.dueAt <= now }.sortedBy { it.dueAt }

    /** Started but not yet solved alone, weakest first. */
    val weak = skills.filter { it.level == Level.LEARNING || it.level == Level.NEARLY }.sortedBy { it.mastery }

    fun next(): Recommendation {
        due.firstOrNull()?.let { return Recommendation(it.skill, Mode.SOLO, true, "Time to check you still remember this.") }
        val last = log.lastOrNull()?.skillId
        val fresh = skills.filter { it.level == Level.NEW && it.skill.ready }
        val open = weak.filter { it.skill.ready }
        val target = open.firstOrNull { it.skill.id != last } ?: open.firstOrNull()
        if (fresh.isNotEmpty() && (open.size < 3 || target == null)) {
            // Visit subjects in turn, so weak areas show up early.
            val tried = skills.filter { it.attempts > 0 }.groupingBy { it.skill.subject }.eachCount()
            // The student's own material comes first within a tie.
            val pick = fresh.minWith(compareBy({ tried[it.skill.subject] ?: 0 }, { it.skill !is StudyTopic }))
            return Recommendation(pick.skill, Mode.GUIDED, false, "You haven't tried this one yet.")
        }
        if (target != null) return forSkill(target.skill.id)
        val soonest = skills.filter { it.skill.ready }.minBy { it.dueAt ?: Long.MAX_VALUE }
        return Recommendation(soonest.skill, Mode.SOLO, false, "Nothing is due. This keeps you sharp.")
    }

    /** The right kind of problem for a skill the student chose. */
    fun forSkill(skillId: String): Recommendation {
        val s = state(skillId)
        return when {
            s in due -> Recommendation(s.skill, Mode.SOLO, true, "Time to check you still remember this.")
            s.level == Level.INDEPENDENT -> Recommendation(s.skill, Mode.SOLO, false, "You can already solve this alone.")
            s.level == Level.NEARLY -> Recommendation(s.skill, Mode.SOLO, false, "You're ready to try one without help.")
            s.level == Level.NEW -> Recommendation(s.skill, Mode.GUIDED, false, "You haven't tried this one yet.")
            else -> Recommendation(s.skill, Mode.GUIDED, false, "This is one of your weaker topics.")
        }
    }

    /** Mistakes seen at least twice in the last 30 days, most frequent first. */
    val recurringMistakes: List<RecurringMistake> = log.filter { it.at >= now - 30 * DAY }
        .flatMap { a -> a.mistakes.filter { it.kind != MistakeKind.CALCULATION }.map { a.skillId to it.label } }
        .groupingBy { it }.eachCount().filter { it.value >= 2 }
        .mapNotNull { (key, n) -> library[key.first]?.let { RecurringMistake(it, key.second, n) } }
        .sortedByDescending { it.count }

    val mistakeKinds: List<Pair<MistakeKind, Int>> = log.flatMap { it.mistakes }.groupingBy { it.kind }.eachCount().toList().sortedByDescending { it.second }

    private fun share(of: List<Attempt>, good: (Attempt) -> Boolean) = if (of.isEmpty()) null else 100 * of.count(good) / of.size

    /** Percentages, or null when there is nothing to measure yet. */
    val guidedUnaided = share(log.filter { it.mode == Mode.GUIDED }) { it.unaided }
    val soloAccuracy = share(log.filter { it.mode == Mode.SOLO }) { it.solved }
    val retention = share(log.filter { it.review }) { it.solved }
    val hintsPerProblem = log.filter { it.mode == Mode.GUIDED }.takeIf { it.isNotEmpty() }?.map { it.hintsUsed }?.average()
    val problemsDone = log.size
}
