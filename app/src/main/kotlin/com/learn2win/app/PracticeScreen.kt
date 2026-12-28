package com.learn2win.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.learn2win.core.Answer
import com.learn2win.core.Mode
import com.learn2win.core.Problem
import com.learn2win.core.Session
import com.learn2win.core.StudyTopic
import com.learn2win.core.display

private val type @Composable get() = MaterialTheme.typography
private val colors @Composable get() = MaterialTheme.colorScheme

@Composable
fun PracticeScreen(session: Session, state: UiState, model: AppViewModel) {
    val problem = session.problem
    val skill = state.library[problem.skillId]
    val solo = session.mode == Mode.SOLO
    val focus = LocalFocusManager.current
    var answer by rememberSaveable { mutableStateOf("") }
    var working by rememberSaveable { mutableStateOf("") }
    var showIdea by rememberSaveable { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val leave = { if (session.outcome == null && session.started) leaving = true else model.finish() }
    BackHandler(onBack = leave)
    if (leaving) AlertDialog({ leaving = false },
        confirmButton = { TextButton({ leaving = false; model.finish() }) { Text("Leave") } },
        dismissButton = { TextButton({ leaving = false }) { Text("Keep trying") } },
        title = { Text("Leave this problem?") }, text = { Text("You've already used a hint or a try, so it will count as not solved.") })

    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(skill?.title.orEmpty(), Modifier.semantics { heading() }, style = type.titleMedium)
                Text(if (solo) "On your own: one try, no hints" else "Practice with hints", style = type.bodySmall, color = colors.onSurfaceVariant)
            }
            TextButton(leave) { Text("Close") }
        }
        Text(problem.prompt, style = type.bodyLarge)
        ProblemData(problem)

        if (session.outcome == null) {
            AnswerInput(problem.answer, answer, numbersOnly = skill !is StudyTopic) { answer = it }
            if (state.hasKey) OutlinedTextField(working, { working = it }, Modifier.fillMaxWidth(), label = { Text("Your working (optional)") }, minLines = 2,
                supportingText = { Text("If the answer is wrong, the AI looks for the step that likely went wrong.") })
            session.feedback?.let { Feedback(it, session, state.checkingAnswer) }
            Button({ focus.clearFocus(); model.submit(answer, working) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = answer.isNotBlank() && !state.checkingAnswer) { Text("Check answer", style = type.titleMedium) }

            if (!solo) {
                problem.hints.take(session.hintsUsed).forEachIndexed { i, hint -> Note("Hint ${i + 1}", hint, colors.tertiaryContainer, colors.onTertiaryContainer) }
                if (session.hintsUsed < problem.hints.size) OutlinedButton({ model.hint() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(if (session.hintsUsed == 0) "Give me a hint" else "Give me another hint")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ showIdea = !showIdea }) { Text(if (showIdea) "Hide the idea" else "Remind me of the idea") }
                    if (session.hintsUsed == problem.hints.size) TextButton({ model.giveUp() }) { Text("Show the working") }
                }
                if (showIdea && skill != null) Text(skill.idea, style = type.bodyLarge)
            } else TextButton({ model.giveUp() }) { Text("I can't solve this yet") }
        } else Result(session, state, model)
    }
}

@Composable
private fun Result(session: Session, state: UiState, model: AppViewModel) {
    val solved = session.outcome == Session.Outcome.SOLVED
    val solo = session.mode == Mode.SOLO
    val clean = session.mistakes.isEmpty() && session.hintsUsed == 0
    val title = when { solved && solo -> "Solved on your own"; solved && clean -> "Right first time"; solved -> "Solved, with some help"; else -> "Not this time" }
    val detail = when {
        solved && solo -> "This topic will come back later, to check you still remember it."
        solved -> "Now see if you can solve a new one with no hints."
        else -> "Go through the working, then try another."
    }
    if (solved) Note(title, detail, colors.primaryContainer, colors.onPrimaryContainer) else Note(title, detail, colors.surfaceVariant, colors.onSurface)
    if (!solved) session.feedback?.let { Feedback(it, session, state.checkingAnswer) }
    Text("Answer: ${session.problem.answer.display()}", style = type.titleMedium)
    Text("Working", Modifier.semantics { heading() }, style = type.titleMedium)
    Steps(session.problem.solution)

    val main = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    if (solved && solo) Button({ model.finishAndStart(null) }, main) { Text("Next problem", style = type.titleMedium) }
    else {
        Button({ model.finishAndStart(if (solved) Mode.SOLO else Mode.GUIDED) }, main) { Text(if (solved) "Solve a new one without help" else "Try another with hints", style = type.titleMedium) }
        OutlinedButton({ model.finishAndStart(null) }, main) { Text("Go to a different problem") }
    }
}

@Composable
private fun Feedback(text: String, session: Session, checking: Boolean) = Surface(
    Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, RoundedCornerShape(12.dp), colors.errorContainer, colors.onErrorContainer,
) {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
        val last = session.mistakes.lastOrNull()
        if (last != null) Text(last.label, style = type.titleMedium)
        last?.wrongStep?.let { Text("Likely where it went wrong: $it", style = type.bodyMedium, fontWeight = FontWeight.Medium) }
        Text(text, style = type.bodyMedium)
        if (checking) Text("Looking for the step that went wrong…", style = type.bodySmall)
    }
}

@Composable
private fun Note(title: String, text: String, background: Color, foreground: Color) = Surface(Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), background, foreground) {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) { Text(title, style = type.titleMedium); Text(text, style = type.bodyMedium) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProblemData(problem: Problem) {
    val rows = problem.data
    when {
        rows.isEmpty() -> Unit
        problem.tabular -> Column(Modifier.fillMaxWidth().border(BorderStroke(1.dp, colors.outlineVariant), RoundedCornerShape(12.dp)).padding(16.dp, 8.dp)) {
            rows.forEachIndexed { i, row ->
                if (i > 0) HorizontalDivider()
                Row(Modifier.padding(vertical = 8.dp)) { row.forEach { Text(it, Modifier.weight(1f), style = type.bodyMedium, fontWeight = if (i == 0) FontWeight.SemiBold else null) } }
            }
        }
        rows.size == 1 -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows[0].forEach { Surface(shape = RoundedCornerShape(8.dp), color = colors.surfaceVariant) { Text(it, Modifier.padding(12.dp, 8.dp), style = type.titleMedium) } }
        }
        else -> Surface(Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), colors.surfaceVariant) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) { rows.forEach { Text(it.joinToString("  "), style = type.titleMedium) } }
        }
    }
}

@Composable
private fun AnswerInput(answer: Answer, value: String, numbersOnly: Boolean, onChange: (String) -> Unit) = when (answer) {
    is Answer.Choice -> Column(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
        answer.options.forEachIndexed { i, (text, _) ->
            val selected = value == "$i"
            Row(
                Modifier.fillMaxWidth().border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant, RoundedCornerShape(12.dp))
                    .selectable(selected, role = Role.RadioButton) { onChange("$i") }.heightIn(min = 52.dp).padding(16.dp, 10.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) { RadioButton(selected, null); Text(text, style = type.bodyLarge) }
        }
    }
    is Answer.Number -> OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(if (answer.unit.isEmpty()) "Your answer" else "Your answer (${answer.unit})") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (numbersOnly) KeyboardType.Decimal else KeyboardType.Text))
    is Answer.Letters -> OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text("Your answer") }, placeholder = { Text("Attribute letters, in any order") }, singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false))
}
