package com.thousandlabs.ohara.export

import com.thousandlabs.ohara.data.Fic
import com.thousandlabs.ohara.data.Library
import com.thousandlabs.ohara.data.Prefs
import com.thousandlabs.ohara.data.SafeFile
import com.thousandlabs.ohara.sources.Cleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Texte des chapitres téléchargés, déjà nettoyé et prêt à partir vers Claude.
 * Nettoyer un chapitre (balises, promos, notes d'auteur) est long ; le résultat est donc gardé dans le cache du téléphone
 * et refait seulement si le chapitre ou les règles de masquage changent. Première ligne du fichier : signature, mots, caractères.
 */
object TextCache {
    class Chapter(val index: Int, val text: String, val words: Int)

    private lateinit var root: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var warming: Pair<String, Job>? = null

    fun init(cacheDir: File) { root = File(cacheDir, "textes") }

    private fun file(id: String, i: Int) = File(root, id.replace(Regex("[^A-Za-z0-9._-]"), "_") + "/$i.txt")

    /** Change dès qu'une règle de masquage est ajoutée ou retirée. */
    private fun rulesSig(): String {
        val v = Prefs.version.value
        cached.let { if (it.first == v) return it.second }
        val s = Prefs.exportAll().filterKeys { it.startsWith("mask_") }.toSortedMap().toString().hashCode().toString(36)
        cached = v to s
        return s
    }
    @Volatile private var cached: Pair<Int, String> = -1 to ""

    private fun sig(f: Fic, i: Int) = "v1." + Library.chapterStamp(f.id, i).toString(36) + "." + rulesSig()

    /** Mots et caractères d'un chapitre déjà préparé, sans le charger. */
    fun size(f: Fic, i: Int): Pair<Int, Int>? = runCatching {
        val c = file(f.id, i)
        if (!c.exists()) return null
        val h = c.bufferedReader().use { it.readLine() }.split('|')
        if (h.size == 3 && h[0] == sig(f, i)) h[1].toInt() to h[2].toInt() else null
    }.getOrNull()

    /** Texte d'un chapitre, préparé au besoin ; null s'il n'est pas sur le téléphone. */
    fun get(f: Fic, i: Int): Chapter? {
        if (!Library.hasChapter(f.id, i)) return null
        val s = sig(f, i)
        val c = file(f.id, i)
        runCatching {
            if (c.exists()) {
                val t = c.readText()
                val nl = t.indexOf('\n')
                val h = t.substring(0, nl).split('|')
                if (h.size == 3 && h[0] == s) return Chapter(i, t.substring(nl + 1), h[1].toInt())
            }
        }
        val html = Exporter.chapterHtml(f, i) ?: return null
        val text = compact(Cleaner.toText(html))
        val words = Library.countWords(text)
        runCatching { c.parentFile?.mkdirs(); SafeFile.write(c, "$s|$words|${text.length}\n$text") }
        return Chapter(i, text, words)
    }

    /** Prépare plusieurs chapitres en même temps, sur tous les cœurs du téléphone. */
    suspend fun prepare(f: Fic, indices: List<Int>, workers: Int = 6, onProgress: (Int, Int) -> Unit = { _, _ -> }) = coroutineScope {
        val todo = indices.filter { Library.hasChapter(f.id, it) && size(f, it) == null }
        if (todo.isEmpty()) return@coroutineScope
        val next = AtomicInteger(0); val done = AtomicInteger(0)
        List(Runtime.getRuntime().availableProcessors().coerceIn(2, 6).coerceAtMost(workers)) {
            async(Dispatchers.Default) {
                while (true) {
                    ensureActive()
                    val k = next.getAndIncrement()
                    if (k >= todo.size) break
                    get(f, todo[k])
                    onProgress(done.incrementAndGet(), todo.size)
                }
            }
        }.awaitAll()
    }

    /** Prépare toute la fic en arrière-plan (après un téléchargement, ou à l'ouverture de la fenêtre d'envoi). */
    @Synchronized
    fun warm(ficId: String): Job? {
        warming?.let { (id, job) -> if (id == ficId && job.isActive) return job else job.cancel() }
        val f = Library.get(ficId) ?: return null
        val job = scope.launch { runCatching { prepare(f, Library.downloadedSet(ficId).sortedDescending(), workers = 2) } }
        warming = ficId to job
        return job
    }

    /** Un envoi part : la préparation de fond lui laisse la place (ce qui est déjà prêt reste). */
    @Synchronized
    fun yieldToSend() { warming?.second?.cancel(); warming = null }

    private val RX_SPACES = Regex("[ \\t\\u00A0]{2,}")
    private val RX_ORNAMENT = Regex("^[\\s*~=_.xXoO+#<>|/\\\\•◇◆○●—–-]{3,}$")
    private val RX_BREAKS = Regex("(\\*\\*\\*\n+){2,}")

    /** Même texte, sans ce qui coûte sans rien dire : lignes de décoration, espaces en trop, séparateurs répétés. */
    internal fun compact(s: String): String =
        s.lineSequence().map { it.replace(RX_SPACES, " ").trim() }
            .map { if (it.length >= 3 && RX_ORNAMENT.matches(it)) "***" else it }
            .filter { it.isNotEmpty() }.joinToString("\n").replace(RX_BREAKS, "***\n").trim()
}
