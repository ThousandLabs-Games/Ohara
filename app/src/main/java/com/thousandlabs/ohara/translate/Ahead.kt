package com.thousandlabs.ohara.translate

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.thousandlabs.ohara.data.Fic
import com.thousandlabs.ohara.data.Library
import com.thousandlabs.ohara.data.Prefs
import com.thousandlabs.ohara.sources.Sources
import com.thousandlabs.ohara.ui.AppScope
import com.thousandlabs.ohara.ui.Toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * Traduction à l'avance des chapitres gardés sur le téléphone. Le texte est découpé exactement comme le fait la page
 * (voir PageTranslator.JS) : quand le chapitre s'ouvre, chaque paragraphe est déjà connu et s'affiche aussitôt en français.
 */
object Ahead {
    /** Traduire le chapitre suivant pendant la lecture. */
    var enabled: Boolean get() = Prefs.getBool("tr_ahead", true); set(v) = Prefs.putBool("tr_ahead", v)

    private val INLINE = ("a,abbr,b,bdi,bdo,cite,dfn,em,font,i,kbd,mark,q,s,samp,small,span,strike,strong,sub,sup,time,u,var,label,ins,del,nobr,wbr").split(',').toSet()
    private val SKIP = setOf("script", "style", "noscript", "textarea", "code", "pre", "select", "option", "button", "input")
    private val WS = "[\\s\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]"
    private val RX_WS = Regex("$WS+")
    private val RX_LEAD = Regex("^$WS*")
    private val RX_TRAIL = Regex("$WS*$")
    private val RX_MARKS = Regex("[⟦⟧⟪⟫\\uE000-\\uF8FF]")
    private val RX_WORD = Regex("[A-Za-z]{2}")
    private fun blank(s: String) = s.replace(RX_WS, "").isEmpty()

    /** Paragraphes d'un chapitre, avec leurs repères d'italique et de gras, dans l'ordre du texte. */
    internal fun units(html: String): List<String> {
        val out = ArrayList<String>()
        val cur = ArrayList<Pair<String, Set<Char>>>()
        fun flush() {
            if (cur.isEmpty()) return
            val b = StringBuilder(); var k = 0
            while (k < cur.size) {
                val f = cur[k].second; val t0 = StringBuilder()
                while (k < cur.size && cur[k].second == f) { t0.append(cur[k].first); k++ }
                val t = t0.toString().replace(RX_MARKS, "")
                if (f.isNotEmpty() && t.any { it.isLetterOrDigit() }) {
                    val core = t.replace(RX_LEAD, "").replace(RX_TRAIL, "")
                    b.append(RX_LEAD.find(t)?.value.orEmpty()).append(if ('i' in f) Marks.IO else Marks.BO).append(core)
                        .append(if ('i' in f) Marks.IC else Marks.BC).append(RX_TRAIL.find(t)?.value.orEmpty())
                } else b.append(t)
            }
            cur.clear()
            val s = b.toString().replace(RX_WS, " ").trim()
            if (s.length >= 2 && RX_WORD.containsMatchIn(s)) out += s
        }
        fun walk(n: Node, f: Set<Char>) {
            for (c in n.childNodes()) when (c) {
                is TextNode -> if (!blank(c.wholeText) || cur.isNotEmpty()) cur += c.wholeText to f
                is Element -> {
                    val tag = c.tagName().lowercase()
                    when {
                        tag in SKIP -> {}
                        tag == "br" -> flush()
                        tag in INLINE -> walk(c, when (tag) {
                            "i", "em", "cite", "dfn", "var" -> f + 'i'
                            "b", "strong" -> f + 'b'
                            "u", "ins" -> f + 'u'
                            "s", "strike", "del" -> f + 's'
                            else -> f
                        })
                        else -> { flush(); walk(c, emptySet()); flush() }
                    }
                }
                else -> {}
            }
        }
        walk(Jsoup.parseBodyFragment(html).body(), emptySet())
        flush()
        return out
    }

    /** Traduit un chapitre et garde le résultat ; rend le nombre de paragraphes. */
    private suspend fun chapter(ficId: String, index: Int): Int {
        val html = withContext(Dispatchers.IO) { Library.readChapter(ficId, index) } ?: return 0
        val list = withContext(Dispatchers.Default) { units(html) }
        // l'ordinaire d'abord : elle sert de filet si la version littéraire s'arrête en route
        for (part in list.chunked(40)) Translate.textsEx(part)
        if (Literary.active) {
            var before = emptyList<String>()
            for (g in Literary.groups(list)) {
                // petite pause (limite par minute) : on attend ; longue pause (limite du jour) : la traduction ordinaire suffit
                if (!Literary.available) { if (Literary.pausedFor > 70_000L) break; delay(Literary.pausedFor + 500L) }
                val r = Translate.literary(g.map { list[it] }, before)
                before = r.filterNotNull().takeLast(4)
            }
        }
        return list.size
    }

    private var nextJob: Job? = null
    private var nextKey = ""

    /** La page [url] vient de s'ouvrir : prépare le chapitre qui suit. */
    fun next(url: String) {
        if (!enabled || !Translate.online) return
        val info = Sources.resolve(url)?.second ?: return
        val f = Library.get(info.ficId) ?: return
        val i = info.chapterIndex ?: info.chapterKey?.let { k -> f.chapters.indexOfFirst { it.key == k }.takeIf { it >= 0 } } ?: return
        if (!Library.hasChapter(f.id, i + 1)) return
        val key = "${f.id}/${i + 1}"
        if (key == nextKey && nextJob?.isActive == true) return
        nextJob?.cancel(); nextKey = key
        nextJob = AppScope.launch {
            // la page ouverte passe d'abord
            delay(12_000)
            try { chapter(f.id, i + 1) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
    }

    // ---------- Toute une fic ----------

    data class Progress(val ficId: String, val done: Int, val total: Int)
    var progress by mutableStateOf<Progress?>(null)
        private set
    private var whole: Job? = null

    /** Traduit les chapitres gardés à partir de la progression, pour les lire sans connexion. Limité à [MAX_CHAPTERS] à la fois. */
    const val MAX_CHAPTERS = 60

    fun fic(f: Fic) {
        val list = Library.downloadedSet(f.id).filter { it > f.maxChapterRead }.sorted().take(MAX_CHAPTERS)
        if (list.isEmpty()) { Toast.show("Téléchargez d'abord les chapitres à lire : seuls ceux du téléphone peuvent être traduits à l'avance."); return }
        whole?.cancel()
        progress = Progress(f.id, 0, list.size)
        whole = AppScope.launch {
            var done = 0
            try {
                for (i in list) {
                    chapter(f.id, i)
                    if (!Online.available) { Toast.show("Le service de traduction demande une pause : $done chapitres prêts, relancez plus tard."); return@launch }
                    done++
                    progress = Progress(f.id, done, list.size)
                    delay(1200)
                }
                Toast.show("« ${f.title} » : $done chapitres traduits à l'avance.")
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                Toast.show("Traduction à l'avance arrêtée après $done chapitres : ${e.message ?: "pas de connexion"}.")
            } finally { progress = null }
        }
    }

    fun stop() { whole?.cancel(); progress = null }
}
