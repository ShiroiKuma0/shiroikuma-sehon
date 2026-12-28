package shiroikuma.sehon.store

import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import shiroikuma.sehon.core.meta.Vocabulary

/**
 * The tags and the authors the form offers. Once the Library directory is set and has been
 * listed, they are those of the library's own names ([LibraryIndex]), counted afresh at every
 * listing. Until then the tags that come with the app stand in — the asset "tags.txt", written
 * on the PC from the names of the library's books by the Gradle task ":core:updateTags". To
 * either come the tags and the authors of the books this app has made and saved elsewhere, read
 * from their names: a tag that is new is offered from the next book on.
 */
object Library {
    private const val ASSET = "tags.txt"

    private var carried by mutableStateOf(Vocabulary.EMPTY)

    /** The carried tags and what the books made add, counted together. */
    val vocabulary: Vocabulary by derivedStateOf {
        val library = LibraryIndex.vocabulary
        if (library.books > 0) library + Vocabulary.of(MadeBooks.all.asSequence().filter { it.place != Place.LIBRARY.key }.map { it.name }, Settings.languages)
        else carried + Vocabulary.of(MadeBooks.all.asSequence().map { it.name }, Settings.languages)
    }

    fun init(context: Context) {
        runCatching { context.applicationContext.assets.open(ASSET).use { it.readBytes().decodeToString() } }.getOrNull()?.let { carried = Vocabulary.decode(it) }
    }
}
