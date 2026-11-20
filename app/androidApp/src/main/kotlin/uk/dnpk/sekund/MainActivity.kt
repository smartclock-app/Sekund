package uk.dnpk.sekund

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** The one and only screen. Shows the shared [App] using the graph owned by [SekundApplication]. */
class MainActivity : ComponentActivity() {
    private val app: SekundApplication
        get() = application as SekundApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        hideSystemBars()

        val graph = app.graph
        setContent {
            App(graph = graph, setWindowBrightness = ::setWindowBrightness)
        }
        // Started by a sekund:// link (not when Android re-creates the screen, e.g. after rotating).
        if (savedInstanceState == null) openLinkFrom(intent)
    }

    /** A sekund:// link opened while Sekund is already showing (singleTask: same screen, new intent). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openLinkFrom(intent)
    }

    /** Hands a `sekund://` link to the app, which asks on screen before doing anything (docs/deep-links.md). */
    private fun openLinkFrom(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val link = intent.dataString ?: return
        app.graph.openLink(link)
    }

    /**
     * Night dimming: overrides the screen's brightness while Sekund is showing (0.05–1.0), or gives it
     * back to the system's own setting (null). Only this window is affected, so no permission is needed.
     */
    private fun setWindowBrightness(level: Float?) {
        val attributes = window.attributes
        attributes.screenBrightness = level ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = attributes
    }

    override fun onResume() {
        super.onResume()
        // As device owner, lock the device to Sekund (unless someone chose "Exit kiosk").
        app.kiosk?.enterIfWanted(this)
    }

    /**
     * Immersive full screen: no status or navigation bar. Swiping in from the edge shows them for a
     * moment (so Settings and Back stay reachable), then they hide again.
     */
    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
