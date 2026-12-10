package com.urik.keyboard.unicode

import android.content.Context
import android.icu.lang.UScript
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/**
 * The Japanese names of characters, from the three tables `tools/unicode_ja/build_names.py` writes into
 * `assets/unicode/`. Unicode has no Japanese names of its own, so the tables hold what exists — CLDR's
 * names for symbols and emoji, the names Japanese text uses, names composed by rule for letters with marks, kana
 * and the width and shape variants, and for kanji their on and kun readings. A character with no entry simply
 * has no Japanese name; the card then shows the English one alone.
 *
 * Read lazily and off the main thread: the keyboard never waits for it. The first card may therefore appear
 * without its Japanese line and gain it a moment later.
 */
class UnicodeJa(context: Context) {
    private val assets = context.applicationContext.assets
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "unicode-ja").apply { isDaemon = true } }

    @Volatile private var names: Map<String, String>? = null
    @Volatile private var blocks: Map<String, Array<String>>? = null
    @Volatile private var lookalikeSets: Map<Int, IntArray>? = null
    private val kanji = HashMap<Int, String>()

    /** Kanji readings: [on] in katakana, [kun] in hiragana; either may be empty. */
    data class Readings(val on: List<String>, val kun: List<String>)

    /**
     * [lookalikes]: characters that look like this one without being variants of it (Latin "a" and Cyrillic
     * "а"), from Unicode's own table of confusables — the nearest scripts first.
     */
    data class Entry(val name: String?, val readings: Readings?, val lookalikes: List<Int> = emptyList())

    /** The Japanese name of [text] (one code point or a sequence), delivered on the main thread. */
    fun lookup(text: String, onReady: (Entry) -> Unit) {
        val ready = names
        val single = text.codePointCount(0, text.length) == 1
        val han = single && UScript.getScript(text.codePointAt(0)) == UScript.HAN
        if (ready != null && !han) {
            onReady(Entry(ready[text], null, if (single) lookalikes(text.codePointAt(0)) else emptyList()))
            return
        }
        worker.execute {
            val entry = runCatching {
                val map = loadNames()
                Entry(
                    map[text],
                    if (han) readings(text.codePointAt(0)) else null,
                    if (single) lookalikes(text.codePointAt(0)) else emptyList()
                )
            }.getOrElse { Entry(null, null) }
            main.post { onReady(entry) }
        }
    }

    /** The block's proper English name and its Japanese one ("" where there is none); null until loaded. */
    fun block(key: String): Array<String>? = blocks?.get(key)

    /** Start reading the tables now, so the first card is complete. */
    fun warmUp() {
        if (names == null) worker.execute { runCatching { loadNames() } }
    }

    private fun loadNames(): Map<String, String> {
        names?.let { return it }
        val map = HashMap<String, String>(12000)
        assets.open("unicode/names_ja.tsv").bufferedReader().useLines { lines ->
            for (line in lines) {
                val tab = line.indexOf('\t')
                if (tab <= 0) continue
                var key = line.substring(0, tab)
                if (key.length == 6 && key.startsWith("\\u")) {
                    key = key.substring(2).toIntOrNull(16)?.toChar()?.toString() ?: continue
                }
                map[key] = line.substring(tab + 1)
            }
        }
        val blockMap = HashMap<String, Array<String>>(400)
        assets.open("unicode/blocks_ja.tsv").bufferedReader().useLines { lines ->
            for (line in lines) {
                val f = line.split('\t')
                if (f.size >= 3) blockMap[f[0]] = arrayOf(f[1], f[2])
            }
        }
        val sets = HashMap<Int, IntArray>(8000)
        assets.open("unicode/lookalikes.tsv").bufferedReader().useLines { lines ->
            for (line in lines) {
                val set = line.split(' ').mapNotNull { it.toIntOrNull(16) }.toIntArray()
                if (set.size > 1) for (cp in set) sets[cp] = set
            }
        }
        lookalikeSets = sets
        blocks = blockMap
        names = map
        return map
    }

    /**
     * The lookalikes of [codePoint]: its set without itself and without what is merely a compatibility variant
     * of it or of the same base (those are the card's "variants"). Latin, Greek, Cyrillic and script-less
     * characters lead; the rest follow in code order.
     */
    private fun lookalikes(codePoint: Int): List<Int> {
        val set = lookalikeSets?.get(codePoint) ?: return emptyList()
        val base = UnicodeInfo.compatibilityBase(codePoint) ?: codePoint
        return set.filter { it != codePoint && it != base && (UnicodeInfo.compatibilityBase(it) ?: it) != base }
            .sortedBy {
                when (UScript.getScript(it)) {
                    UScript.LATIN, UScript.GREEK, UScript.CYRILLIC, UScript.COMMON -> 0
                    else -> 1
                }
            }
    }

    /** One pass over the reading table (about a megabyte) — on the worker thread only; answers are kept. */
    private fun readings(codePoint: Int): Readings? {
        synchronized(kanji) { kanji[codePoint]?.let { return parse(it) } }
        val key = Integer.toHexString(codePoint).uppercase() + "\t"
        var found: String? = null
        assets.open("unicode/kanji_ja.tsv").bufferedReader().useLines { lines ->
            found = lines.firstOrNull { it.startsWith(key) }?.substring(key.length)
        }
        val value = found ?: return null
        synchronized(kanji) { kanji[codePoint] = value }
        return parse(value)
    }

    companion object {
        /** "イチ イツ ひと ひとつ" → on [イチ, イツ], kun [ひと, ひとつ]. */
        fun parse(value: String): Readings {
            val on = ArrayList<String>()
            val kun = ArrayList<String>()
            for (word in value.split(' ')) {
                if (word.isEmpty()) continue
                if (word[0] in '゠'..'ヿ') on.add(word) else kun.add(word)
            }
            return Readings(on, kun)
        }
    }
}
