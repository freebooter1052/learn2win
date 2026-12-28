package com.learn2win.core

import kotlinx.serialization.Serializable

/** GUIDED allows retries and hints. SOLO gives one try and no help. */
enum class Mode { GUIDED, SOLO }

/** One finished problem. The log of these is the only thing stored; all progress is computed from it. */
@Serializable
data class Attempt(
    val skillId: String,
    val at: Long,
    val mode: Mode,
    val solved: Boolean,
    val wrongTries: Int,
    val hintsUsed: Int,
    /** True when this was a scheduled revision, so it measures what was retained. */
    val review: Boolean = false,
    val mistakes: List<LoggedMistake> = emptyList(),
) {
    val unaided get() = solved && wrongTries == 0 && hintsUsed == 0
}

@Serializable
data class LoggedMistake(val label: String, val kind: MistakeKind)

/** A problem being worked on. Small enough to save and restore, because the seed rebuilds the problem. */
@Serializable
data class Session(
    val skillId: String,
    val seed: Long,
    val mode: Mode,
    val review: Boolean = false,
    val hintsUsed: Int = 0,
    val mistakes: List<LoggedMistake> = emptyList(),
    val feedback: String? = null,
    val outcome: Outcome? = null,
) {
    enum class Outcome { SOLVED, NOT_SOLVED }

    val problem: Problem get() = Skills[skillId]!!.problem(seed)
    val started get() = hintsUsed > 0 || mistakes.isNotEmpty()

    fun submit(input: String): Session {
        if (outcome != null) return this
        return when (val grade = grade(problem.answer, input)) {
            Grade.Correct -> copy(feedback = null, outcome = Outcome.SOLVED)
            is Grade.Unreadable -> copy(feedback = grade.message)
            is Grade.Wrong -> copy(
                feedback = grade.mistake.feedback,
                mistakes = mistakes + LoggedMistake(grade.mistake.label, grade.mistake.kind),
                outcome = if (mode == Mode.SOLO) Outcome.NOT_SOLVED else null,
            )
        }
    }

    fun hint(): Session = if (mode == Mode.GUIDED && outcome == null && hintsUsed < problem.hints.size) copy(hintsUsed = hintsUsed + 1) else this

    fun giveUp(): Session = if (outcome == null) copy(outcome = Outcome.NOT_SOLVED) else this

    fun toAttempt(at: Long) = Attempt(skillId, at, mode, outcome == Outcome.SOLVED, mistakes.size, hintsUsed, review, mistakes)
}
