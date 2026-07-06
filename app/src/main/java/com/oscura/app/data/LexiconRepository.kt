package com.oscura.app.data

import android.content.Context
import com.oscura.app.domain.pii.Lexicon
import com.oscura.app.domain.pii.Lexicons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads the detection lexicons from `assets/lexicons/` once, off the main thread, and
 * caches them for the process lifetime. The asset files are the app's updatable
 * knowledge base — curated from open datasets (see DATA_SOURCES.md) and replaceable
 * without touching code.
 */
class LexiconRepository(private val context: Context) {

    @Volatile
    private var cached: Lexicons? = null

    suspend fun get(): Lexicons = cached ?: withContext(Dispatchers.IO) {
        // A benign race: concurrent first calls load the same immutable data.
        load().also { cached = it }
    }

    private fun load(): Lexicons = Lexicons(
        firstNames = read("first_names"),
        surnames = read("surnames"),
        places = read("places"),
        ambiguous = read("ambiguous"),
    )

    private fun read(name: String): Lexicon =
        context.assets.open("lexicons/$name.txt").bufferedReader().useLines { Lexicon.of(it) }
}
