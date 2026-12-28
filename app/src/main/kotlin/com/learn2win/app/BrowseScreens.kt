package com.learn2win.app

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.learn2win.core.DAY
import com.learn2win.core.Level
import com.learn2win.core.Mode
import com.learn2win.core.Skill
import com.learn2win.core.SkillState
import com.learn2win.core.StudyTopic

private val type @Composable get() = MaterialTheme.typography
private val colors @Composable get() = MaterialTheme.colorScheme

@Composable
private fun Heading(text: String) = Text(text, Modifier.padding(top = 8.dp).semantics { heading() }, style = type.titleMedium)

@Composable
fun HomeScreen(state: UiState, model: AppViewModel) = Page {
    val p = state.progress
    val next = remember(p) { p.next() }
    val alone = p.skills.count { it.level == Level.INDEPENDENT }
    Text(if (p.problemsDone == 0) "Start with one problem" else "You can solve $alone of ${p.skills.size} topics alone", Modifier.semantics { heading() }, style = type.headlineMedium)
    if (p.problemsDone == 0) Text("Try it before you look anything up. Hints are there if you get stuck, and then you solve a new one without them.", style = type.bodyLarge, color = colors.onSurfaceVariant)
    else LinearProgressIndicator({ alone.toFloat() / p.skills.size }, Modifier.fillMaxWidth())

    Card(colors = CardDefaults.cardColors(colors.primaryContainer, colors.onPrimaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), Arrangement.spacedBy(6.dp)) {
            Text(next.skill.title, style = type.titleLarge)
            Text(next.reason, style = type.bodyMedium)
            Button({ model.start(next) }, Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 52.dp)) {
                Text(if (next.mode == Mode.SOLO) "Solve one without help" else "Try a problem", style = type.titleMedium, textAlign = TextAlign.Center)
            }
        }
    }
    if (p.due.size > 1) Text("${p.due.size} topics are due for revision.", style = type.bodyMedium)

    if (p.weak.isNotEmpty()) {
        Heading("Still needs work")
        Column { p.weak.take(3).forEach { SkillRow(it) { model.open(Screen.Topic(it.skill.id)) } } }
    }
    HorizontalDivider(Modifier.padding(top = 8.dp))
    Text("Studying something else? Add your notes, a past paper or just a topic name, for any subject.", style = type.bodyMedium)
    OutlinedButton({ model.open(Screen.Add) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Add your material") }
    TextButton({ model.open(Screen.Settings) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Settings") }
}

@Composable
private fun SkillRow(s: SkillState, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Text(s.skill.title, Modifier.weight(1f), style = type.bodyLarge)
    val (text, color) = when {
        !s.skill.ready -> "No problems yet" to colors.onSurfaceVariant
        s.level == Level.INDEPENDENT -> s.level.title to colors.primary
        s.level == Level.NEW -> s.level.title to colors.onSurfaceVariant
        else -> s.level.title to colors.tertiary
    }
    Text(text, style = type.bodySmall, color = color)
}

@Composable
fun TopicsScreen(state: UiState, model: AppViewModel) = Page {
    Text("Topics", Modifier.semantics { heading() }, style = type.headlineMedium)
    OutlinedButton({ model.open(Screen.Add) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Add your material") }
    // The student's own subjects come first.
    state.progress.skills.groupBy { it.skill.subject }.entries.sortedBy { e -> e.value.none { it.skill is StudyTopic } }.forEach { (subject, skills) ->
        Column {
            Heading(subject)
            skills.forEach { SkillRow(it) { model.open(Screen.Topic(it.skill.id)) } }
        }
    }
}

@Composable
fun TopicScreen(skill: Skill, state: UiState, model: AppViewModel) = Page {
    val s = state.progress.state(skill.id)
    val own = skill as? StudyTopic
    Column {
        Text(skill.title, Modifier.semantics { heading() }, style = type.headlineMedium)
        Text(skill.subject + if (s.attempts == 0) "" else " · ${s.level.title}", style = type.bodyMedium, color = colors.onSurfaceVariant)
        s.dueAt?.let { due ->
            val days = ((due - System.currentTimeMillis() + DAY - 1) / DAY).toInt()
            Text(when { days <= 0 -> "Revision is due now"; days == 1 -> "Next revision within a day"; else -> "Next revision in $days days" }, style = type.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
    var depth by rememberSaveable { mutableIntStateOf(0) }
    if (own != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Simple", "Technical", "Exam answer").forEachIndexed { i, label -> FilterChip(depth == i, { depth = i }, { Text(label) }) }
        }
    }
    Text(when { own == null || depth == 0 -> skill.idea; depth == 1 -> own.technical; else -> own.examAnswer }, style = type.bodyLarge)
    if (own != null) Text("From ${own.source}", style = type.bodySmall, color = colors.onSurfaceVariant)
    Heading("How to solve it")
    Steps(skill.method)

    val unseen = own?.unseen(state.log)
    if (skill.ready) {
        Button({ model.start(skill.id, Mode.GUIDED) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Practise with hints") }
        OutlinedButton({ model.start(skill.id, Mode.SOLO) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Solve one without help") }
    }
    if (own != null) {
        val label = if (skill.ready) "Write 5 more problems" else "Write 5 problems"
        val write = { model.writeProblems(skill.id) }
        if (skill.ready) {
            Text(if (unseen == 0) "You've seen every problem here." else "$unseen new ${if (unseen == 1) "problem" else "problems"} left", style = type.bodyMedium)
            TextButton(write, enabled = state.busy == null) { Text(label) }
        } else Button(write, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = state.busy == null) { Text(label) }
        Text("The AI solves each new problem a second time without seeing the answer. Problems where the two answers differ are dropped.", style = type.bodySmall, color = colors.onSurfaceVariant)
        var confirm by remember { mutableStateOf(false) }
        TextButton({ confirm = true }) { Text("Delete topic", color = colors.error) }
        if (confirm) AlertDialog({ confirm = false },
            confirmButton = { TextButton({ confirm = false; model.deleteTopic(skill.id) }) { Text("Delete topic", color = colors.error) } },
            dismissButton = { TextButton({ confirm = false }) { Text("Keep it") } },
            title = { Text("Delete ${skill.title}?") }, text = { Text("Its problems and your progress on it will be gone.") })
    }
}

@Composable
fun Steps(steps: List<String>) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    steps.forEachIndexed { i, step ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${i + 1}.", style = type.bodyLarge, color = colors.onSurfaceVariant)
            Text(step, style = type.bodyLarge)
        }
    }
}

@Composable
fun ResultsScreen(state: UiState) = Page {
    val p = state.progress
    Text("Progress", Modifier.semantics { heading() }, style = type.headlineMedium)
    if (p.problemsDone == 0) { Text("Solve a problem and your results will show up here.", style = type.bodyLarge); return@Page }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Measure("Solved with no help available", p.soloAccuracy, "Try a problem without help to measure this")
        Measure("Right first time in practice, with no hints", p.guidedUnaided, "Nothing to measure yet")
        Measure("Still solved at revision", p.retention, "Shows after your first revision")
        p.hintsPerProblem?.let { Text("You use ${"%.1f".format(it)} hints per practice problem.", style = type.bodyMedium, color = colors.onSurfaceVariant) }
    }
    if (p.recurringMistakes.isNotEmpty()) {
        Heading("Mistakes you repeat")
        p.recurringMistakes.take(6).forEach { m ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) { Text(m.label, style = type.bodyLarge); Text(m.skill.title, style = type.bodySmall, color = colors.onSurfaceVariant) }
                Text("${m.count} times", style = type.bodyMedium, color = colors.tertiary)
            }
        }
    }
    if (p.mistakeKinds.isNotEmpty()) {
        Heading("Why answers go wrong")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            p.mistakeKinds.forEach { (kind, n) -> Row { Text(kind.title, Modifier.weight(1f), style = type.bodyLarge); Text("$n", style = type.bodyLarge) } }
        }
    }
}

@Composable
private fun Measure(label: String, percent: Int?, empty: String) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = type.bodyLarge)
        if (percent != null) Text("$percent%", style = type.titleLarge)
    }
    if (percent != null) LinearProgressIndicator({ percent / 100f }, Modifier.fillMaxWidth()) else Text(empty, style = type.bodySmall, color = colors.onSurfaceVariant)
}

@Composable
fun AddScreen(state: UiState, model: AppViewModel) = Page {
    var subject by rememberSaveable { mutableStateOf("") }
    var topic by rememberSaveable { mutableStateOf("") }
    var file by rememberSaveable { mutableStateOf<Uri?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) file = it }
    if (!state.hasKey) {
        Text("Making topics from your own material uses AI, so it needs an API key.", style = type.bodyLarge)
        Button({ model.open(Screen.Settings) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Add your API key") }
        return@Page
    }
    Text("Give the app something to work from. It finds the skills in it and writes problems for you to solve.", style = type.bodyLarge)
    OutlinedTextField(subject, { subject = it }, Modifier.fillMaxWidth(), label = { Text("Subject") }, placeholder = { Text("Computer Networks") }, singleLine = true)
    OutlinedButton({ pick.launch(arrayOf("application/pdf", "image/*", "text/*")) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(file?.let { "File: ${model.fileName(it)}" } ?: "Choose notes or a past paper")
    }
    OutlinedTextField(topic, { topic = it }, Modifier.fillMaxWidth(), label = { Text(if (file == null) "Or name a topic" else "Only this part (optional)") }, placeholder = { Text("Subnetting") })
    Button({ model.addMaterial(subject, topic, file) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = subject.isNotBlank() && (file != null || topic.isNotBlank()) && state.busy == null) { Text("Find what to practise") }
    Text("Your file is sent to Anthropic, the AI provider, and the cost is charged to your API key. Results stay on this phone.", style = type.bodySmall, color = colors.onSurfaceVariant)
}

@Composable
fun SettingsScreen(state: UiState, model: AppViewModel) = Page {
    val context = LocalContext.current
    var key by remember { mutableStateOf("") }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-ndjson")) { if (it != null) model.export(it) }
    Heading("Claude API key")
    Text(if (state.hasKey) "A key is saved on this phone, encrypted." else "The built-in topics work without a key. You need one to use your own material and to have your working checked.", style = type.bodyLarge)
    OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), label = { Text(if (state.hasKey) "Replace the key" else "API key") }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
    Button({ model.saveKey(key); key = "" }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = key.isNotBlank()) { Text("Save key") }
    if (state.hasKey) TextButton(model::removeKey) { Text("Remove key", color = colors.error) }
    else TextButton({ context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://platform.claude.com/settings/keys"))) }) { Text("Get a key from Anthropic") }
    HorizontalDivider()
    Heading("Your data")
    Text("Every attempt is kept on this phone: your answer, working, hints used and result. Export it to analyse it yourself.", style = type.bodyLarge)
    OutlinedButton({ export.launch("learn2win-attempts.jsonl") }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = state.log.isNotEmpty()) { Text("Export attempts") }
}
