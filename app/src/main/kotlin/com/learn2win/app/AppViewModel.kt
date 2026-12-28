package com.learn2win.app

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.learn2win.ai.AiException
import com.learn2win.ai.ClaudeModel
import com.learn2win.ai.Model
import com.learn2win.ai.Tutor
import com.learn2win.core.Attempt
import com.learn2win.core.Library
import com.learn2win.core.Mode
import com.learn2win.core.Progress
import com.learn2win.core.Recommendation
import com.learn2win.core.Session
import com.learn2win.core.StudyTopic
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Home : Screen
    data object Topics : Screen
    data object Results : Screen
    data class Topic(val id: String) : Screen
    data object Practice : Screen
    data object Add : Screen
    data object Settings : Screen
}

data class UiState(
    val screen: Screen = Screen.Home,
    val library: Library = Library(),
    val log: List<Attempt> = emptyList(),
    val progress: Progress = Progress(emptyList(), 0),
    val session: Session? = null,
    val hasKey: Boolean = false,
    /** What the AI is doing now, or null. The student can keep using the app meanwhile. */
    val busy: String? = null,
    val checkingAnswer: Boolean = false,
    val message: String? = null,
)

class AppViewModel(
    private val storage: Storage,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val connect: (String) -> Model = { ClaudeModel(it) },
) : ViewModel() {
    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    init {
        val session = storage.session
        val library = Library(storage.topics)
        val log = storage.attempts.read()
        _state.value = UiState(if (session != null) Screen.Practice else Screen.Home, library, log, Progress(log, clock(), library), session, storage.apiKey != null)
    }

    fun refresh() = _state.update { it.copy(progress = Progress(it.log, clock(), it.library)) }
    fun open(screen: Screen) = _state.update { it.copy(screen = screen) }
    fun dismissMessage() = _state.update { it.copy(message = null) }
    private fun say(message: String) = _state.update { it.copy(message = message) }

    fun start(r: Recommendation) = start(r.skill.id, r.mode, r.review)

    fun start(skillId: String, mode: Mode, review: Boolean = false) {
        val s = _state.value
        val topic = s.library[skillId] as? StudyTopic
        if (topic != null && (!topic.ready || mode == Mode.SOLO && topic.unseen(s.log) == 0)) {
            _state.update { it.copy(screen = Screen.Topic(skillId), message = if (topic.ready) "Solving alone needs a problem you haven't seen. Write new ones first." else null) }
            return
        }
        // A chosen check still counts as revision when one is due.
        val due = mode == Mode.SOLO && s.progress.due.any { it.skill.id == skillId }
        show(s.library.start(skillId, mode, review || due, s.log))
        open(Screen.Practice)
    }

    private fun show(session: Session?) {
        storage.session = session
        _state.update { it.copy(session = session) }
    }

    fun hint() = _state.value.session?.let { show(it.hint()) }
    fun giveUp() = _state.value.session?.let { show(it.giveUp()) }

    fun submit(answer: String, working: String) {
        val before = _state.value.session ?: return
        val after = before.submit(answer, working)
        show(after)
        val wrong = after.mistakes.size > before.mistakes.size
        val key = storage.apiKey
        if (!wrong || key == null || !(after.unexplained || working.isNotBlank())) return
        _state.update { it.copy(checkingAnswer = true) }
        viewModelScope.launch {
            // Marking already worked without this, so a failure here only means no extra detail.
            val labels = _state.value.log.filter { it.skillId == after.problem.skillId }.flatMap { a -> a.mistakes.map { it.label } }
            val diagnosis = withContext(io) { try { Tutor(connect(key)).diagnose(after.problem, answer, working, labels) } catch (_: AiException) { null } }
            _state.update { it.copy(checkingAnswer = false) }
            // Ignore a late reply if the student has moved on.
            if (diagnosis != null && _state.value.session?.let { it.problem == after.problem && it.mistakes == after.mistakes } == true) {
                show(_state.value.session!!.diagnosed(diagnosis.mistake, diagnosis.wrongStep))
            }
        }
    }

    /** Records the problem and leaves it. A problem left after a wrong try or a hint counts as not solved. */
    fun finish(then: Screen = Screen.Home) {
        val s = _state.value
        val session = s.session
        if (session != null && (session.outcome != null || session.started)) {
            val attempt = session.toAttempt(clock())
            storage.attempts.append(attempt)
            _state.update { it.copy(log = it.log + attempt) }
        }
        show(null)
        refresh()
        open(then)
    }

    fun finishAndStart(mode: Mode?) {
        val skillId = _state.value.session?.problem?.skillId ?: return
        finish()
        if (mode == null) start(_state.value.progress.next()) else start(skillId, mode)
    }

    fun saveKey(key: String) {
        storage.apiKey = key.trim()
        _state.update { it.copy(hasKey = true, message = "Key saved") }
    }

    fun removeKey() {
        storage.apiKey = null
        _state.update { it.copy(hasKey = false, message = "Key removed") }
    }

    private fun ai(doing: String, work: suspend (Tutor) -> Unit) {
        val key = storage.apiKey
        if (key == null) { open(Screen.Settings); return }
        if (_state.value.busy != null) { say("The AI is still working on the last thing."); return }
        _state.update { it.copy(busy = doing) }
        viewModelScope.launch {
            try { work(Tutor(connect(key))) } catch (e: AiException) { say(e.message!!) } finally { _state.update { it.copy(busy = null) } }
        }
    }

    private fun setTopics(change: (List<StudyTopic>) -> List<StudyTopic>) {
        val library = Library(change(_state.value.library.topics))
        storage.topics = library.topics
        _state.update { it.copy(library = library, progress = Progress(it.log, clock(), library)) }
    }

    fun addMaterial(subject: String, topic: String, file: Uri?) = ai("Reading your material and finding what to practise") { tutor ->
        val found = withContext(io) { tutor.outline(subject, file?.let(storage::material), topic) }
        if (found.isEmpty()) throw AiException("There was nothing to practise in this material.")
        setTopics { it + found }
        _state.update { it.copy(screen = if (it.screen == Screen.Add) Screen.Topics else it.screen, message = if (found.size == 1) "1 topic added" else "${found.size} topics added") }
    }

    fun writeProblems(topicId: String) {
        val topic = _state.value.library[topicId] as? StudyTopic ?: return
        ai("Writing problems for ${topic.title} and checking every answer") { tutor ->
            val written = withContext(io) { tutor.writeProblems(topic) }
            setTopics { all -> all.map { if (it.id == topicId) it.plus(written.problems) else it } }
            val n = written.problems.size
            say((if (n == 1) "1 problem ready" else "$n problems ready") + if (written.rejected == 0) "" else ". ${written.rejected} didn't pass the check and ${if (written.rejected == 1) "was" else "were"} dropped.")
        }
    }

    fun deleteTopic(topicId: String) {
        setTopics { all -> all.filter { it.id != topicId } }
        open(Screen.Topics)
    }

    fun export(to: Uri) {
        viewModelScope.launch {
            say(withContext(io) { try { storage.exportAttempts(to); "Attempts exported" } catch (_: java.io.IOException) { "Couldn't save the file." } })
        }
    }

    fun fileName(uri: Uri) = storage.fileName(uri)

    class Factory(private val storage: Storage) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>) = AppViewModel(storage) as T
    }
}
