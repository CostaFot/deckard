package com.costafotiadis.deckard.mascot

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.KeyEvent
import android.view.MotionEvent
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.AbstractComposeView
import com.costafotiadis.design.theme.AppTheme

/**
 * A composition in a window of its own over other apps, in the app's colours. [onBack] is called when somebody goes
 * back while the window has the focus, and [onTouchedElsewhere] when they touch something outside of it, if it
 * asks to be told.
 */
@SuppressLint("ViewConstructor")
internal class OverlayView(
    context: Context,
    private val onBack: (() -> Unit)? = null,
    private val onTouchedElsewhere: () -> Unit = {},
    private val body: @Composable () -> Unit,
) : AbstractComposeView(context) {

    /** The way back from Android 13 on, where the app has opted in to being told like this and not with a key. */
    private var backCallback: OnBackInvokedCallback? = null

    @Composable
    override fun Content() = AppTheme(content = body)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerBackCallback()
    }

    override fun onDetachedFromWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) unregisterBackCallback()
        super.onDetachedFromWindow()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun registerBackCallback() {
        val goBack = onBack ?: return
        val callback = OnBackInvokedCallback { goBack() }
        findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
        backCallback = callback
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun unregisterBackCallback() {
        backCallback?.let { findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(it) }
        backCallback = null
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (onBack == null || event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_UP) onBack.invoke()
        return true
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_OUTSIDE) return super.dispatchTouchEvent(event)
        onTouchedElsewhere()
        return true
    }
}
