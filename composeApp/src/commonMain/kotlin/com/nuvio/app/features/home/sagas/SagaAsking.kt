package com.nuvio.app.features.home.sagas

import com.nuvio.app.core.sync.AppForegroundMonitor
import com.nuvio.app.core.sync.AppVisibility
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** A question to Gemini for the saga [sagaId] (empty for a new one). It is running until there is an [answer] or a [problem]. */
internal data class SagaQuestion(
    val profileId: Int,
    val sagaId: String,
    val title: String,
    val wish: String = "",
    /** The title whose page it came from. */
    val from: String = "",
    val answer: MySaga? = null,
    val problem: SagaAiProblem? = null,
    val detail: String? = null,
) {
    val running: Boolean get() = answer == null && problem == null
}

/** Asks Gemini apart from any screen, so leaving the page or the app doesn't end it. */
internal object SagaAsking {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val _question = MutableStateFlow<SagaQuestion?>(null)
    val question: StateFlow<SagaQuestion?> = _question.asStateFlow()

    /** Set by the platform: keeps the app going behind other apps while a question runs. */
    var keepGoing: () -> Unit = {}

    fun start(profileId: Int, sagaId: String, title: String, wish: String, from: String = "", line: List<SagaStop> = emptyList()) {
        job?.cancel()
        val asked = SagaQuestion(profileId, sagaId, title, wish, from)
        _question.value = asked
        runCatching { keepGoing() }
        job = scope.launch {
            val done = try {
                asked.copy(answer = askAgainAfterLeaving(AppForegroundMonitor.events()) {
                    SagaAi.ask(title, wish, told = findToldEpisodes(title, line), profileId = profileId)
                })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: SagaAiException) {
                asked.copy(problem = error.problem, detail = error.detail)
            } catch (error: Exception) {
                asked.copy(problem = SagaAiProblem.Answer, detail = error::class.simpleName)
            }
            _question.compareAndSet(asked, done)
        }
    }

    /** Stopped by the user, or its answer was taken over. */
    fun clear() {
        job?.cancel()
        job = null
        _question.value = null
    }
}

private const val MOST_TRIES = 3

/** Android can cut the connection of an app that isn't on screen. Then [ask] is repeated once the app is back. */
internal suspend fun <T> askAgainAfterLeaving(visibility: Flow<AppVisibility>, ask: suspend () -> T): T = coroutineScope {
    val left = MutableStateFlow(false)
    val watching = launch { visibility.collect { if (it == AppVisibility.Background) left.value = true } }
    try {
        askUntilDone(visibility, left, ask)
    } finally {
        watching.cancel()
    }
}

private suspend fun <T> askUntilDone(visibility: Flow<AppVisibility>, left: MutableStateFlow<Boolean>, ask: suspend () -> T): T {
    var tries = 1
    while (true) {
        try {
            return ask()
        } catch (error: SagaAiException) {
            if (error.problem != SagaAiProblem.Unreachable || !left.value || tries++ >= MOST_TRIES) throw error
        }
        visibility.first { it == AppVisibility.Foreground }
        left.value = false
        // The connection needs a moment, too.
        delay(1_000)
    }
}
