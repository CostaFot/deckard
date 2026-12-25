package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.accessibility.ScreenText
import javax.inject.Inject
import javax.inject.Singleton

/** [PostPicker] that leaves it to the one that is in force ([FinderStore]). */
@Singleton
class ChosenPostPicker @Inject constructor(
    private val claude: ClaudePostPicker,
    private val other: OtherPostPicker,
    private val finderStore: FinderStore,
) : PostPicker {

    private val inForce: PostPicker
        get() = when (finderStore.now.inForce) {
            Finder.Claude -> claude
            is Finder.Other -> other
        }

    override val finder: Finder get() = inForce.finder

    override val isReady: Boolean get() = inForce.isReady

    override suspend fun pick(screen: ScreenText, isHard: Boolean): Result<Throwable, PickedText?> = inForce.pick(screen, isHard)

    override suspend fun findExtras(pieces: List<String>): Result<Throwable, Set<Int>> = inForce.findExtras(pieces)
}
