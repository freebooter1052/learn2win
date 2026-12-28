package com.learn2win.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.max

/** How a wrong answer went wrong. Progress is reported by kind as well as by the specific label. */
enum class MistakeKind(val title: String) {
    MISREAD("Misread the question"),
    WRONG_METHOD("Picked the wrong method"),
    MISSED_STEP("Missed a step"),
    CALCULATION("Calculation or unrecognised slip"),
}

@Serializable
data class Mistake(val label: String, val kind: MistakeKind, val feedback: String)

@Serializable
sealed interface Answer {
    @Serializable @SerialName("number")
    data class Number(val value: Double, val unit: String, val known: List<Pair<Double, Mistake>>) : Answer
    /** Each wrong option carries the mistake that leads to it; the correct one carries null. */
    @Serializable @SerialName("choice")
    data class Choice(val options: List<Pair<String, Mistake?>>) : Answer
    /** A set of attribute letters, such as a closure. [given] is the set the closure starts from. */
    @Serializable @SerialName("letters")
    data class Letters(val value: Set<Char>, val given: Set<Char>) : Answer
}

@Serializable
data class Problem(
    val skillId: String,
    val seed: Long,
    val prompt: String,
    /** Rows of a small table or list shown under the prompt; the first row is the header when [tabular]. */
    val data: List<List<String>> = emptyList(),
    val tabular: Boolean = false,
    val answer: Answer,
    val hints: List<String>,
    val solution: List<String>,
)

sealed interface Grade {
    data object Correct : Grade
    data class Wrong(val mistake: Mistake) : Grade
    data class Unreadable(val message: String) : Grade
}

fun Answer.display(): String = when (this) {
    is Answer.Number -> (fmt(value) + " " + unit).trim()
    is Answer.Choice -> options.first { it.second == null }.first
    is Answer.Letters -> value.sorted().joinToString("")
}

/** [input] is typed text, or the option index for a choice. */
fun grade(answer: Answer, input: String): Grade = when (answer) {
    is Answer.Number -> gradeNumber(answer, input)
    is Answer.Choice -> {
        val option = input.toIntOrNull()?.let(answer.options::getOrNull)
        when {
            option == null -> Grade.Unreadable("Pick one of the options.")
            option.second == null -> Grade.Correct
            else -> Grade.Wrong(option.second!!)
        }
    }
    is Answer.Letters -> gradeLetters(answer, input)
}

private val numberPattern = Regex("""^([+-]?(?:\d{1,3}(?:,\d{3})+|\d*)(?:\.\d*)?)\s*([a-zA-Z%]*)$""")

internal fun parseNumber(input: String): Double? =
    numberPattern.find(input.trim())?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()

private fun gradeNumber(answer: Answer.Number, input: String): Grade {
    val given = parseNumber(input) ?: return Grade.Unreadable("Type a number, such as 12.5.")
    if (matches(given, answer.value)) return Grade.Correct
    answer.known.firstOrNull { matches(given, it.first) }?.let { return Grade.Wrong(it.second) }
    val near = abs(given - answer.value) <= 0.03 * abs(answer.value)
    return Grade.Wrong(
        Mistake(
            if (near) "Calculation slip" else "Not the right answer", MistakeKind.CALCULATION,
            if (near) "Very close. The method looks right, so recheck the arithmetic and rounding."
            else "This doesn't match a mistake I recognise. Write out your first step and check it against the question.",
        )
    )
}

/** Accepts an answer rounded to two decimal places. */
internal fun matches(given: Double, expected: Double) = abs(given - expected) <= max(0.0051, 1e-9 * abs(expected))

private fun gradeLetters(answer: Answer.Letters, input: String): Grade {
    val cleaned = input.uppercase().filterNot { it in " ,{}+" }
    if (cleaned.isEmpty() || cleaned.any { it !in 'A'..'Z' }) return Grade.Unreadable("Type the attribute letters, such as ABD.")
    val given = cleaned.toSet()
    val extra = given - answer.value
    val missing = answer.value - given
    return when {
        extra.isNotEmpty() -> Grade.Wrong(Mistake("Used a dependency too early", MistakeKind.WRONG_METHOD,
            "At least one attribute in your answer can't be reached. Only fire a dependency when its whole left side is already in your set."))
        missing.any { it in answer.given } -> Grade.Wrong(Mistake("Left out the starting attributes", MistakeKind.MISSED_STEP,
            "A set always determines itself, so the starting attributes belong in the closure."))
        missing.isNotEmpty() -> Grade.Wrong(Mistake("Stopped the closure early", MistakeKind.MISSED_STEP,
            "Everything you listed is right, but there is more. Go through the dependencies again with your bigger set."))
        else -> Grade.Correct
    }
}

/** At most two decimals, without trailing zeros. */
fun fmt(value: Double): String =
    BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().let { if (it == "-0") "0" else it }
