package shiroikuma.sehon

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import shiroikuma.sehon.sk.SkRole
import shiroikuma.sehon.sk.SkTheme
import shiroikuma.sehon.sk.SkLanguage
import shiroikuma.sehon.sk.SkToastHost
import shiroikuma.sehon.sk.SkUi
import shiroikuma.sehon.sk.SkUiScreen
import shiroikuma.sehon.store.MadeBooks
import shiroikuma.sehon.store.Settings
import shiroikuma.sehon.ui.BookFormScreen
import shiroikuma.sehon.ui.HomeScreen
import shiroikuma.sehon.ui.SettingsScreen

/**
 * The app's one window. It paints the window's ground and the strips under the status and
 * navigation bars from their roles, and hosts the screens between them: home with its two tabs,
 * the book form, the settings, and the UI page.
 */
class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(SkLanguage.wrap(newBase))

    override fun onResume() { super.onResume(); inFront = true }

    override fun onPause() { inFront = false; super.onPause() }

    /** A book shared to the app, or opened with it, goes to its form. Taken once: it is not offered again when the screen is made anew. */
    private fun shared(intent: Intent?) {
        if (!Incoming.take(this, intent)) return
        intent?.action = Intent.ACTION_MAIN
        intent?.data = null
        intent?.removeExtra(Intent.EXTRA_STREAM)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); shared(intent) }

    companion object {
        /** This process has shown the screen before. Opened from the recent apps after the process has ended, the app starts anew. */
        private var running = false

        /** Whether the app's own window is the one in front, where its own toast shows. */
        @Volatile
        var inFront = false
            private set
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SkUi.init(this)
        Settings.init(this)
        MadeBooks.init(this)
        // read before a shared book is taken, which leaves the intent as one of an ordinary start
        val byHand = intent?.action == Intent.ACTION_MAIN && (savedInstanceState == null || !running)
        running = true
        if (savedInstanceState == null) shared(intent)
        // The theme can only say black before any code runs; from here on the role decides.
        window.setBackgroundDrawable(ColorDrawable(SkUi.argb(SkRole.GROUND)))
        setContent {
            SkTheme {
                val ground = SkUi.color(SkRole.GROUND)
                val status = SkUi.color(SkRole.BAR_STATUS)
                val navigation = SkUi.color(SkRole.BAR_NAVIGATION)
                // Where the app is: "home", "form", "settings" or "ui".
                var screen by rememberSaveable { mutableStateOf("home") }
                // Where the settings and the UI page were opened from, and lead back to.
                var settingsFrom by rememberSaveable { mutableStateOf("home") }
                var uiFrom by rememberSaveable { mutableStateOf("home") }
                // A book that came in is shown in its form, wherever the app stands.
                val opened = Incoming.book
                // Home is as it was left when the form, the settings or the UI page give way to it again: the tab, the search, the chips and the place in the list.
                val kept = rememberSaveableStateHolder()
                LaunchedEffect(opened) { if (opened != null) screen = "form" else if (screen == "form") screen = "home" }
                // Several books that came in together are shown as a batch.
                val batch = shiroikuma.sehon.store.Batch.open
                LaunchedEffect(batch) { if (batch) screen = "batch" else if (screen == "batch") screen = "home" }
                // The system draws its bars' marks light or dark; which one is read off the role behind them.
                SideEffect {
                    window.setBackgroundDrawable(ColorDrawable(SkUi.argb(SkRole.GROUND)))
                    enableEdgeToEdge(statusBarStyle = barStyle(status.luminance() > 0.5f), navigationBarStyle = barStyle(navigation.luminance() > 0.5f))
                }
                Box(Modifier.fillMaxSize().background(ground)) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(status))
                        Box(Modifier.fillMaxWidth().weight(1f).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                            when (screen) {
                                "ui" -> SkUiScreen(onBack = { screen = uiFrom }, onOpenAppSettings = { settingsFrom = "ui"; screen = "settings" })
                                "settings" -> SettingsScreen(onBack = { screen = settingsFrom })
                                "form" -> if (opened != null) BookFormScreen(opened, onBack = { Incoming.clear() })
                                "batch" -> shiroikuma.sehon.ui.BatchScreen()
                                else -> kept.SaveableStateProvider("home") { HomeScreen(onOpenSettings = { settingsFrom = "home"; screen = "settings" }, onOpenUi = { uiFrom = "home"; screen = "ui" }) }
                            }
                        }
                        // The keyboard, where it is up, takes the place of the navigation bar's strip.
                        Box(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars.union(WindowInsets.ime)).background(navigation))
                    }
                    shiroikuma.sehon.sk.SkShareHost()
                    // only a start by hand asks: not one with a book from another app, not a screen that is made anew
                    shiroikuma.sehon.sk.SkAccessAtStart(byHand)
                    SkToastHost(Modifier.windowInsetsPadding(WindowInsets.safeDrawing))
                }
            }
        }
    }

    /** A bar the window draws behind itself: nothing of the system's own over it, only its marks. */
    private fun barStyle(lightGround: Boolean): SystemBarStyle =
        if (lightGround) SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        else SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
}
