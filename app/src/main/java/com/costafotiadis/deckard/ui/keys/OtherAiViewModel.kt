package com.costafotiadis.deckard.ui.keys

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.common.result.attempt
import com.costafotiadis.common.result.fold
import com.costafotiadis.deckard.keys.AiAddress
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.keys.OtherAiStore
import com.costafotiadis.deckard.keys.SavedAi
import com.costafotiadis.deckard.slop.FinderStore
import com.costafotiadis.deckard.slop.OtherAiCheck
import com.costafotiadis.deckard.slop.OtherAiChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** How it goes with setting up another AI: the last [trial] of one, and the [models] there are to pick from. */
data class OtherAiProgress(val trial: Trial? = null, val models: ModelList? = null)

/** Who was asked for something: a [model], or the ones there are when there is none, and whether that was with a key. */
data class Asked(val address: AiAddress, val model: String?, val hasKey: Boolean)

/** How it goes with trying one out. */
sealed interface Trial {
    data object Trying : Trial

    /** [isSaved] goes by [check], unless the phone would not store it. */
    data class Done(val asked: Asked, val check: OtherAiCheck, val isSaved: Boolean) : Trial
}

/** What is known about the models at an address. */
sealed interface ModelList {
    data object Looking : ModelList

    /** The [names] of the ones at [address], which mean nothing anywhere else. */
    data class Found(val address: AiAddress, val names: List<String>) : ModelList

    data class None(val asked: Asked, val why: OtherAiCheck) : ModelList
}

/**
 * Tries out the AI somebody wants in place of Claude, and has one that is up to it kept and asked from then on.
 * It is apart from the screen for the reason [KeysViewModel] is.
 */
@HiltViewModel
class OtherAiViewModel @Inject constructor(
    private val otherAiStore: OtherAiStore,
    private val checker: OtherAiChecker,
    private val finderStore: FinderStore,
    private val dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val current = MutableStateFlow(OtherAiProgress())

    val saved: StateFlow<SavedAi?> = otherAiStore.saved

    /** The last things that were tried, until [forgetProgress]. */
    val progress: StateFlow<OtherAiProgress> = current.asStateFlow()

    fun findModels(typedAddress: String, pastedKey: String) {
        val address = AiAddress.from(typedAddress) ?: return
        if (current.value.models == ModelList.Looking) return
        current.update { it.copy(models = ModelList.Looking) }
        viewModelScope.launch {
            val key = keyFor(address, pastedKey)
            val models = checker.modelsAt(address, key).fold(
                ifError = { ModelList.None(Asked(address, model = null, hasKey = key != null), it) },
                ifSuccess = { ModelList.Found(address, it) },
            )
            current.update { it.copy(models = models) }
        }
    }

    fun tryOut(typedAddress: String, typedModel: String, pastedKey: String) {
        val address = AiAddress.from(typedAddress) ?: return
        val model = typedModel.trim().ifEmpty { return }
        if (current.value.trial == Trial.Trying) return
        current.update { it.copy(trial = Trial.Trying) }
        viewModelScope.launch {
            val key = keyFor(address, pastedKey)
            val check = checker.check(address, model, key)
            val isSaved = check is OtherAiCheck.Works && withContext(dispatcherProvider.io) { otherAiStore.save(check.ai) }
            if (isSaved) finderStore.selectOther(true)
            current.update { it.copy(trial = Trial.Done(Asked(address, model, hasKey = key != null), check, isSaved)) }
        }
    }

    fun remove() {
        current.value = OtherAiProgress()
        viewModelScope.launch { withContext(dispatcherProvider.io) { otherAiStore.remove() } }
    }

    /** Lets go of everything that is done, so that the screen has nothing old to say about something new. */
    fun forgetProgress() = current.update { progress ->
        OtherAiProgress(progress.trial.takeIf { it == Trial.Trying }, progress.models.takeIf { it == ModelList.Looking })
    }

    /** The key that was pasted in, or else the saved one, and that only for the service it was saved for. */
    private suspend fun keyFor(address: AiAddress, pasted: String): ApiKey? = ApiKey.from(pasted) ?: withContext(dispatcherProvider.io) {
        attempt { otherAiStore.load() }.fold(ifError = { null }, ifSuccess = { it })?.takeIf { it.address.isSameServiceAs(address) }?.key
    }
}
