package com.costafotiadis.deckard.mascot

import android.annotation.SuppressLint
import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import com.costafotiadis.deckard.R
import com.costafotiadis.design.theme.AppTheme
import kotlinx.coroutines.delay

/**
 * His hat, which waits at the left edge of the screen in a small window of its own. A **double tap** on it
 * calls him ([onCalled]), with a haptic tick. **Holding** it ([onHeld]) opens a page to show him on which text is meant, and
 * the finger that holds it can go on and do that without being lifted.
 *
 * The gestures are on the hat and not on the post because Android gives an overlay no way to notice a
 * tap in the app beneath without also taking it away from that app. The hat does not claim its patch
 * of the edge from the system back gesture: a tap never moves, and what moves after it was held for as long as
 * a long press takes is no longer that gesture. A swipe across the hat is, like anywhere else on the edge.
 */
@SuppressLint("ViewConstructor")
internal class HatView(
    context: Context,
    private val onCalled: () -> Unit,
    private val onHeld: () -> CircleOnScreen?,
) : AbstractComposeView(context) {

    /** Whether he has it on. Then there is nothing here to see, and nothing that takes a touch from an app. */
    var isWorn by mutableStateOf(false)

    @Composable
    override fun Content() = AppTheme {
        val name = stringResource(R.string.tap_hat)
        val action = stringResource(R.string.tap_hat_action)
        LaunchedEffect(isWorn) {
            if (isWorn) delay(TUCKED_IN_MILLIS)
            visibility = if (isWorn) INVISIBLE else VISIBLE
        }
        HatTab(
            isOut = isWorn,
            modifier = Modifier
                .semantics {
                    contentDescription = name
                    onClick(action) {
                        onCalled()
                        true
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            onCalled()
                        },
                    )
                }
                .pointerInput(Unit) {
                    var circle: CircleOnScreen? = null
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            circle = onHeld()?.apply { holdHat(onScreen(it)) }
                        },
                        onDragEnd = { circle?.letGo(isCutShort = false) },
                        onDragCancel = { circle?.letGo(isCutShort = true) },
                    ) { change, _ ->
                        change.historical.forEach { circle?.goOnTo(onScreen(it.position)) }
                        circle?.goOnTo(onScreen(change.position))
                    }
                },
        )
    }

    private fun onScreen(at: Offset): Offset {
        val corner = IntArray(2).also(::getLocationOnScreen)
        return at + Offset(corner[0].toFloat(), corner[1].toFloat())
    }

    private companion object {
        const val TUCKED_IN_MILLIS = 200L
    }
}
