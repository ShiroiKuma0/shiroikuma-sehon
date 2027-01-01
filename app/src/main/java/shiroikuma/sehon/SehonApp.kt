package shiroikuma.sehon

import android.app.Application
import android.content.Context
import kotlin.concurrent.thread
import shiroikuma.sehon.diag.Diag
import shiroikuma.sehon.sk.SkLanguage
import shiroikuma.sehon.sk.SkUi
import shiroikuma.sehon.store.Library
import shiroikuma.sehon.store.LibraryIndex
import shiroikuma.sehon.store.MadeBooks
import shiroikuma.sehon.store.Settings

class SehonApp : Application() {
    // Below Android 13 the chosen language does not reach the application context by itself, and
    // what is built off it (a notification) would come out in the system's language.
    override fun attachBaseContext(base: Context) = super.attachBaseContext(SkLanguage.wrap(base))

    override fun onCreate() {
        super.onCreate()
        SkUi.init(this)
        shiroikuma.sehon.sk.SkTagStore.load(this)
        Settings.init(this)
        MadeBooks.init(this)
        Library.init(this)
        LibraryIndex.init(this)
        Diag.init(this)
        // Asserted at every start: the system forgets the per-app language over a sideloaded update.
        SkLanguage.reassert(this)
        val keepDays = SkUi.diagKeepDays
        thread(name = "diag-clean-up") { Diag.cleanUp(this, keepDays) }
    }
}
