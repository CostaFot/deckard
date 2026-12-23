package com.costafotiadis.deckard.looks

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.costafotiadis.deckard.looks.feed.FeedScreen
import com.costafotiadis.design.theme.AppTheme

/**
 * The stage for the redesign spikes (COS-452): a made-up feed app that a [Look] is played over, or the
 * setup or settings screen of that look. Everything is chosen by intent extras, so a script can ask for
 * any moment of any look; opened by hand it plays when the edge tab is double tapped.
 *
 * - `look`: one of [Look.key]
 * - `screen`: `feed`, `setup` or `settings`
 * - `post`: `ai`, `mixed` or `human`, the one in the middle of the screen
 * - `app`: `light` or `dark`, how the feed app is dressed, whatever the phone is
 * - `play`: start at once, with `speed`, `hold`, `open`, `close` in milliseconds and `stamp`
 */
class LooksActivity : ComponentActivity() {

    private var ask by mutableStateOf(Ask())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val chosen = Stage.current.look
        take(intent)
        if (savedInstanceState != null) Stage.current.look = chosen
        setContent {
            AppTheme {
                key(ask.serial) {
                    when (ask.screen) {
                        "setup" -> Stage.current.look.ui.Setup(ask.model)
                        "settings" -> Stage.current.look.ui.Settings(ask.model)
                        else -> FeedScreen(
                            stage = Stage.current,
                            byHand = !ask.play && !ask.quiet,
                            onPlaced = ::play,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent) {
        val stage = Stage.current
        stage.look = Look.of(intent.getStringExtra("look"))
        stage.post = FakePosts.of(intent.getStringExtra("post"))
        stage.appDark = intent.getStringExtra("app") == "dark"
        ask = Ask(
            serial = ask.serial + 1,
            screen = intent.getStringExtra("screen") ?: "feed",
            play = intent.getBooleanExtra("play", false),
            quiet = intent.getBooleanExtra("quiet", false),
            speed = intent.getStringExtra("speed")?.toFloatOrNull() ?: 1f,
            holdAt = intent.getStringExtra("hold")?.toFloatOrNull() ?: Stage.NEVER,
            openAt = intent.getStringExtra("open")?.toFloatOrNull() ?: Stage.NEVER,
            closeAt = intent.getStringExtra("close")?.toFloatOrNull() ?: Stage.NEVER,
            stamped = intent.getBooleanExtra("stamp", false),
            model = AppScreensModel(
                canRead = intent.getBooleanExtra("read", true),
                canDraw = intent.getBooleanExtra("draw", true),
                running = intent.getBooleanExtra("on", false),
            ),
        )
        if (ask.screen == "feed") {
            LooksOverlayService.idle(this)
        } else {
            LooksOverlayService.stop(this)
        }
    }

    private fun play() {
        if (!ask.play) return
        LooksOverlayService.run(
            context = this,
            speed = ask.speed,
            holdAt = ask.holdAt,
            openAt = ask.openAt,
            closeAt = ask.closeAt,
            stamped = ask.stamped,
        )
    }

    override fun onDestroy() {
        LooksOverlayService.stop(this)
        super.onDestroy()
    }

    private data class Ask(
        val serial: Int = 0,
        val screen: String = "feed",
        val play: Boolean = false,
        val quiet: Boolean = false,
        val speed: Float = 1f,
        val holdAt: Float = Stage.NEVER,
        val openAt: Float = Stage.NEVER,
        val closeAt: Float = Stage.NEVER,
        val stamped: Boolean = false,
        val model: AppScreensModel = AppScreensModel(),
    )
}
