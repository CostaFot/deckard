package com.costafotiadis.deckard.accessibility

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Windows over every app that Android trusts to let touches through, which only an accessibility service can
 * have. A window of any other kind that lies over an app either swallows them after all or is faded by
 * Android. The [host] to open them with is there for as long as the service is on, and they go when it does.
 */
@Singleton
class TrustedWindows @Inject constructor() {

    private val service = MutableStateFlow<DeckardAccessibilityService?>(null)

    val host: StateFlow<DeckardAccessibilityService?> = service.asStateFlow()

    fun setHost(host: DeckardAccessibilityService?) {
        service.value = host
    }
}
