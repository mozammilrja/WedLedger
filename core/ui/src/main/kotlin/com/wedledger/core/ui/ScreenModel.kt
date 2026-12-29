package com.wedledger.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.Problem
import com.wedledger.core.data.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Carries out what the user does on a screen. It outlives turning the phone, so a save that has begun is finished and
 * reported exactly once.
 */
@HiltViewModel
class ScreenModel
@Inject
constructor(val hub: Hub, val ledger: Ledger, val pantry: Pantry, val registry: Registry, val setup: Setup) :
    ViewModel() {
    var busy by mutableStateOf(false)
        private set

    /** Why the last action without a form was refused. */
    var refused by mutableStateOf<List<Issue>>(emptyList())

    /** Counts the refusals, so that the page can answer each of them with a touch that is felt. */
    var refusals by mutableIntStateOf(0)
        private set

    /**
     * Runs [action] for the current wedding. With a [form], refusals appear at its fields and its operation id makes a
     * double tap harmless.
     */
    fun send(
        form: Form? = null,
        onDone: (String) -> Unit = {},
        action: suspend (w: String, op: String) -> Outcome<String>,
    ) {
        if (busy) return
        busy = true
        refused = emptyList()
        viewModelScope.launch {
            val r =
                try {
                    hub.weddingId.first()?.let { action(it, form?.op ?: newId()) } ?: Outcome.Refused(Problem.NOT_FOUND)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ArithmeticException) {
                    Outcome.Refused(Problem.TOO_LARGE)
                } catch (e: Exception) {
                    Outcome.Refused(Problem.FAILED, detail = e.javaClass.simpleName)
                } finally {
                    busy = false
                }
            when (r) {
                is Outcome.Done -> {
                    form?.issues = emptyList()
                    form?.saved()
                    onDone(r.value)
                }
                is Outcome.Refused -> {
                    if (form != null) form.issues = r.issues else refused = r.issues
                    refusals++
                }
            }
        }
    }

    fun run(action: suspend () -> Unit) {
        viewModelScope.launch { action() }
    }

    fun choose(change: (Prefs) -> Prefs) = run { hub.preferences.change(change) }
}

/** Tests that draw screens without the whole app put their own model here. */
val LocalScreenModel = androidx.compose.runtime.staticCompositionLocalOf<ScreenModel?> { null }

@Composable fun model(): ScreenModel = LocalScreenModel.current ?: hiltViewModel()

/** Says why an action that has no form was refused. */
@Composable
fun ScreenModel.Refusal() {
    refused.forEach {
        com.wedledger.core.designsystem.Note(
            it.sentence(),
            com.wedledger.core.designsystem.Sym.Error,
            com.wedledger.core.designsystem.Tone.BAD,
        )
    }
}
