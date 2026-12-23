package com.thousandlabs.ohara.export

import android.content.Context
import com.thousandlabs.ohara.data.Fic
import com.thousandlabs.ohara.data.FicStatus
import com.thousandlabs.ohara.data.Highlight
import com.thousandlabs.ohara.data.Library
import com.thousandlabs.ohara.data.Prefs
import com.thousandlabs.ohara.data.Site
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Ce qui part vers Claude. Plus l'envoi est court, moins il consomme d'utilisation. */
enum class SendMode(val id: String, val label: String, val help: String) {
    SMART("econome", "Économe", "Les derniers chapitres en entier ; pour tout ce qui précède, la mémoire de la fic et une ligne de repère par chapitre."),
    NEW("nouveaux", "Nouveaux chapitres", "Seulement les chapitres pas encore envoyés. À utiliser dans la même conversation que l'envoi précédent."),
    STYLE("style", "Extraits de style", "Six passages pris du début à la fin : assez pour imiter un ton, sans envoyer l'histoire."),
    NOTES("notes", "Mes remarques", "Vos passages annotés et vos envies, sans aucun chapitre. L'envoi le plus léger."),
    FULL("complet", "Texte complet", "Tous les chapitres choisis, en entier.");

    companion object { fun of(id: String) = entries.firstOrNull { it.id == id } ?: SMART }
}

/** Un envoi : chapitres (à partir de 0, bornes comprises), forme, et nombre de derniers chapitres gardés en entier. */
data class SendPlan(val range: Exporter.Range, val mode: SendMode, val lastFull: Int = 3, val onlyKept: Boolean = false, val remarks: Boolean = true)

/** Prépare un envoi à Claude le plus léger possible : un seul fichier, sans répétition ni information inutile. */
object ClaudePack {
    class Built(val files: List<File>, val missing: Int)

    /** Environ 3,8 caractères par token dans un texte anglais : une estimation, pas un compte exact. */
    fun tokens(chars: Long): Long = (chars / 3.8).toLong()

    /** Chapitres envoyés en entier. */
    fun fullChapters(f: Fic, p: SendPlan): List<Int> = when (p.mode) {
        SendMode.FULL -> (p.range.from..p.range.to).toList()
        SendMode.NEW -> (maxOf(p.range.from, f.claudeUpTo)..p.range.to).toList()
        SendMode.SMART -> (maxOf(p.range.from, p.range.to - p.lastFull + 1)..p.range.to).toList()
        SendMode.STYLE, SendMode.NOTES -> emptyList()
    }

    private fun styleChapters(p: SendPlan): List<Int> {
        val n = p.range.to - p.range.from + 1
        return if (n <= 6) (p.range.from..p.range.to).toList() else List(6) { p.range.from + it * (n - 1) / 5 }
    }

    /** Chapitres résumés en une ligne (forme économe), à partir de la fin de la mémoire. */
    private fun markerChapters(f: Fic, p: SendPlan): List<Int> {
        if (p.mode != SendMode.SMART) return emptyList()
        val first = if (f.memory.isNotBlank()) maxOf(p.range.from, f.memoryUpTo) else p.range.from
        return (first until p.range.to - p.lastFull + 1).toList()
    }

    /** Chapitres dont le texte doit être sur le téléphone pour cet envoi. */
    fun needed(f: Fic, p: SendPlan): List<Int> =
        (fullChapters(f, p) + (if (p.mode == SendMode.STYLE) styleChapters(p) else emptyList())).filter { it in 0 until f.totalChapters }

    fun newNotes(f: Fic): List<Highlight> = f.highlights.filter { it.createdAt > f.notesSentAt }.sortedWith(compareBy({ it.chapter }, { it.createdAt }))

    /** Taille approximative de l'envoi, en caractères, sans charger les chapitres. */
    fun estimate(f: Fic, p: SendPlan): Long {
        val known = HashMap<Int, Int>()
        fun chars(i: Int): Long {
            known[i]?.let { return it.toLong() }
            val s = TextCache.size(f, i)?.second ?: f.chapters.getOrNull(i)?.words?.takeIf { it > 0 }?.let { it * 57 / 10 }
                ?: if (f.words > 0 && f.totalChapters > 0) (f.words * 57 / 10 / f.totalChapters).toInt() else 20_000
            known[i] = s
            return s.toLong()
        }
        var n = 600L + minOf(f.summary.length, 900)
        if (p.mode == SendMode.SMART) n += f.memory.length
        if (p.mode != SendMode.STYLE) n += f.characterNotes.sumOf { it.name.length + it.note.length + 6 } + newNotes(f).sumOf { minOf(it.text.length, 400) + it.note.length + 30 } + f.ideas.length
        n += markerChapters(f, p).size * 150L
        n += if (p.mode == SendMode.STYLE) styleChapters(p).sumOf { minOf(chars(it), 4200L) } else fullChapters(f, p).sumOf { chars(it) }
        return n
    }

    // ---------- Contenu ----------

    private fun head(f: Fic): String = buildString {
        append(f.title)
        if (f.author.isNotBlank()) append(" — ").append(f.author)
        append('\n').append(f.fandomLabel).append(" | ").append(f.status.label).append(" | ").append(f.totalChapters).append(" chapitres")
        if (f.words > 0) append(", ").append(f.words).append(" mots")
        append('\n')
        if (f.genres.isNotEmpty()) append("Genres : ").append(f.genres.joinToString(", ")).append('\n')
        if (f.characters.isNotEmpty()) append("Personnages : ").append(f.characters.take(12).joinToString(", ")).append('\n')
        if (f.summary.isNotBlank()) append("Résumé : ").append(f.summary.replace(Regex("\\s+"), " ").take(900)).append('\n')
        append("Lu jusqu'au chapitre ").append((f.maxChapterRead + 1).coerceAtLeast(0)).append('\n')
    }

    /** Remarques et envies du lecteur, prêtes à lire (vide s'il n'y en a pas de nouvelles). */
    fun remarks(f: Fic): String = buildString {
        val notes = newNotes(f)
        if (notes.isNotEmpty()) {
            append("Mes remarques, passage par passage :\n")
            notes.forEach { h ->
                append("- Ch. ").append(h.chapter + 1).append(" : « ").append(h.text.replace(Regex("\\s+"), " ").trim().let { if (it.length > 400) it.take(400) + "…" else it }).append(" »")
                if (h.note.isNotBlank()) append(" → ").append(h.note.trim())
                append('\n')
            }
        }
        if (f.ideas.isNotBlank()) {
            if (isNotEmpty()) append('\n')
            append("Mes envies pour la suite :\n").append(f.ideas.trim()).append('\n')
        }
    }

    private val RX_NAME = Regex("(?<=[\\p{Ll},;] )\\p{Lu}[\\p{Ll}'’-]{2,}")
    private val NOT_NAMES = setOf("Chapter", "Chapitre", "Mr", "Mrs", "Miss", "Sir", "God", "Oh", "Yeah", "Well", "But", "And", "The", "You", "English", "Japanese")

    /** Une ligne de repère : titre, personnages les plus présents, dernière phrase du chapitre. */
    internal fun marker(f: Fic, i: Int, withEnd: Boolean): String {
        val c = TextCache.get(f, i)
        val names = c?.let { ch ->
            RX_NAME.findAll(ch.text).map { it.value.removeSuffix("'s").removeSuffix("’s") }.filter { it !in NOT_NAMES }
                .groupingBy { it }.eachCount().filter { it.value >= 2 }.entries.sortedByDescending { it.value }.take(4).joinToString(", ") { it.key }
        }.orEmpty()
        val end = if (withEnd && c != null) c.text.trimEnd().lines().lastOrNull { l -> l.count { it.isLetter() } > 12 }?.let { if (it.length > 110) "…" + it.takeLast(110).substringAfter(' ') else it }.orEmpty() else ""
        return "${i + 1}. ${Exporter.chapterTitle(f, i)}" + (if (names.isNotEmpty()) " [$names]" else "") + (if (end.isNotEmpty()) " … $end" else "")
    }

    /** Un passage d'environ 4 000 caractères, coupé entre deux paragraphes : début du premier chapitre, fin du dernier, milieu des autres. */
    private fun excerpt(text: String, first: Boolean, last: Boolean): String {
        val lines = text.lines()
        val room = 4000
        var i = if (first) 0 else {
            val target = if (last) text.length - room else (text.length - room) / 2
            var n = 0
            lines.indexOfFirst { n += it.length + 1; n > target }.coerceAtLeast(0)
        }
        val b = StringBuilder()
        while (i < lines.size && (b.isEmpty() || b.length + lines[i].length < room)) { b.append(lines[i]).append('\n'); i++ }
        return b.toString().trim()
    }

    /**
     * Fichiers de l'envoi. La forme complète d'une très longue fic est découpée en parties ; les autres tiennent dans un seul fichier.
     * « Mes remarques » ne crée aucun fichier : tout est dans la consigne.
     */
    suspend fun build(context: Context, f0: Fic, p: SendPlan, onProgress: (String, Int, Int) -> Unit = { _, _, _ -> }): Built = withContext(Dispatchers.Default) {
        if (p.mode == SendMode.NOTES) return@withContext Built(emptyList(), 0)
        TextCache.yieldToSend()
        val need0 = needed(f0, p)
        if (!p.onlyKept) {
            val missing = need0.filter { !Library.hasChapter(f0.id, it) }
            if (missing.isNotEmpty()) Exporter.ensureList(f0, missing) { d, t -> if (t > 0) onProgress("Téléchargement des chapitres manquants : $d sur $t", d, t) }
        }
        val f = Library.get(f0.id) ?: f0
        val markers = markerChapters(f, p)
        TextCache.prepare(f, needed(f, p) + markers) { d, t -> onProgress("Préparation du texte : $d sur $t", d, t) }
        onProgress("Création du fichier…", 0, 0)
        val dir = File(context.cacheDir, "claude").apply { deleteRecursively(); mkdirs() }
        val base = Exporter.fileName(f, Exporter.Format.TXT).removeSuffix(".txt").take(50).trim()

        val intro = buildString {
            append(head(f))
            if (p.mode != SendMode.STYLE && f.characterNotes.isNotEmpty()) {
                append("\n## Fiches personnages\n")
                f.characterNotes.forEach { append("- ").append(it.name).append(" : ").append(it.note.replace('\n', ' ')).append('\n') }
            }
            if (p.mode == SendMode.SMART && f.memory.isNotBlank()) append("\n## Mémoire (chapitres 1 à ").append(f.memoryUpTo).append(")\n").append(f.memory.trim()).append('\n')
            if (markers.isNotEmpty()) {
                append("\n## Repères : titre, [personnages les plus présents], … dernière phrase\n")
                markers.forEach { append(marker(f, it, markers.size <= 150)).append('\n') }
            }
            if (p.mode != SendMode.STYLE && p.remarks) remarks(f).takeIf { it.isNotBlank() }?.let { append("\n## Remarques du lecteur\n").append(it) }
        }

        val out = ArrayList<File>()
        fun put(name: String, text: String) { out += File(dir, name).apply { writeText(text) } }
        var missing = 0
        val sb = StringBuilder(intro)
        if (p.mode == SendMode.STYLE) {
            val list = styleChapters(p)
            list.forEachIndexed { k, i ->
                val c = TextCache.get(f, i) ?: run { missing++; return@forEachIndexed }
                sb.append("\n=== Extrait du chapitre ").append(i + 1).append(" ===\n").append(excerpt(c.text, k == 0, k == list.lastIndex)).append('\n')
            }
        } else {
            val limit = Prefs.packWordsPerPart.coerceAtLeast(5000)
            var words = 0
            for (i in fullChapters(f, p)) {
                val c = TextCache.get(f, i) ?: run { missing++; null } ?: continue
                if (words > 0 && words + c.words > limit) { put("$base - ${out.size + 1}.txt", sb.toString()); sb.clear(); words = 0 }
                sb.append("\n=== Chapitre ").append(i + 1).append(" : ").append(Exporter.chapterTitle(f, i)).append(" ===\n").append(c.text).append('\n')
                words += c.words
            }
        }
        put(if (out.isEmpty()) "$base - ${p.mode.label.lowercase()}.txt" else "$base - ${out.size + 1}.txt", sb.toString())
        Built(out, missing)
    }

    // ---------- Consignes ----------

    /** Demander à Claude le résultat seul, sans récapitulatif ni commentaire : la réponse coûte aussi de l'utilisation. */
    var direct: Boolean get() = Prefs.getBool("claude_direct", true); set(v) = Prefs.putBool("claude_direct", v)

    private fun sent(p: SendPlan): String = when (p.mode) {
        SendMode.FULL -> "Le fichier joint contient la fiche et le texte des chapitres ${p.range.from + 1} à ${p.range.to + 1}."
        SendMode.NEW -> "Le fichier joint contient seulement les chapitres que vous n'avez pas encore, jusqu'au chapitre ${p.range.to + 1}."
        SendMode.SMART -> "Le fichier joint est condensé exprès : fiche, mémoire ou repères pour les anciens chapitres, puis les ${p.lastFull} derniers en entier (jusqu'au chapitre ${p.range.to + 1}). Appuyez-vous dessus ; s'il manque un fait indispensable, demandez-le au lieu de l'inventer."
        SendMode.STYLE -> "Le fichier joint contient des extraits choisis du début à la fin, pour le style seulement."
        SendMode.NOTES -> ""
    }

    /** Longueur maximale conseillée d'une mémoire : environ 1 500 tokens. */
    private const val MEMORY_WORDS = 900

    private fun memoryAsk(what: String) = "$what : $MEMORY_WORDS mots au plus, en français, phrases courtes. Rubriques : Personnages (état actuel, pouvoirs, relations), " +
        "Événements dans l'ordre, Fils ouverts, Règles d'univers, Style. Aucun fait inventé. Répondez seulement par la mémoire, prête à être collée dans Ohara."

    /** Consignes auxquelles les remarques et les envies du lecteur sont utiles. */
    val WITH_REMARKS = setOf("continuer", "pistes", "suite", "corriger", "discuter")

    fun prompts(f: Fic, p: SendPlan): List<Exporter.Prompt> {
        val by = if (f.author.isNotBlank() && f.site != Site.LOCAL) " de ${f.author}" else ""
        val open = "« ${f.title} »$by, fanfiction ${f.fandomLabel}${if (f.status == FicStatus.COMPLETE) " terminée" else ""}. ${sent(p)}".trim()
        val end = if (direct) "\nDonnez directement le résultat : pas de résumé de ce que vous avez lu, pas de commentaire sur votre travail." else ""
        val l = ArrayList<Exporter.Prompt>()
        fun add(id: String, label: String, text: String) { l += Exporter.Prompt(id, label, "$open\n$text$end") }
        if (p.mode == SendMode.NOTES) {
            val r = remarks(f).trim().ifEmpty { "[vos remarques]" }
            add("suite", "Demander la suite", "J'ai lu jusqu'au chapitre ${(f.maxChapterRead + 1).coerceAtLeast(1)} sur ${f.totalChapters}. Écrivez la suite selon les règles déjà fixées pour cette fic, en tenant compte de ceci :\n\n$r")
            add("corriger", "Corriger ces passages", "Corrigez seulement les passages ci-dessous, sans réécrire les chapitres en entier :\n\n$r")
            if (f.site == Site.LOCAL) add("memoire", "Créer la mémoire", memoryAsk("Écrivez la mémoire de cette fic, telle que nous l'avons écrite jusqu'au chapitre ${f.totalChapters}"))
            add("discuter", "En discuter", "Voici mes retours. Dites-moi ce que vous proposez de changer, en quelques lignes, avant d'écrire :\n\n$r")
            return l
        }
        if (p.mode != SendMode.STYLE) add("continuer", "Continuer la fic",
            "Écrivez le chapitre suivant en anglais, dans le même ton, le même rythme et la même façon de faire parler les personnages. Gardez la cohérence avec les événements et les pouvoirs établis. Longueur : [environ 4 000 mots].\nCe que j'aimerais : [vos idées, ou « à vous de choisir »]")
        add("nouvelle", "Nouvelle fic, même ton",
            "Inspirez-vous du style (voix du narrateur, humour, longueur des scènes, combats, dialogues), pas de l'intrigue, et écrivez le premier chapitre d'une nouvelle fic en anglais : [fandom, idée de départ, personnage principal]")
        if (p.mode != SendMode.STYLE) {
            add("memoire", "Créer la mémoire", memoryAsk(if (f.memory.isNotBlank()) "Mettez à jour la mémoire fournie avec les nouveaux chapitres" else "Écrivez la mémoire de cette fic"))
            add("pistes", "Trois pistes pour la suite", "Proposez trois directions vraiment différentes pour la suite, trois phrases chacune, avec ce que chacune exploite dans l'histoire.")
            add("resumer", "Résumer l'histoire", "Résumez en français l'intrigue jusqu'au dernier chapitre envoyé : personnages, arcs en cours, mystères non résolus. 400 mots au plus.")
        }
        add("analyse", "Analyser le style", "Décrivez en français ce qui fait le style de cette fic (narration, dialogues, rythme, vocabulaire, humour, défauts), en une fiche de 300 mots réutilisable pour l'imiter.")
        return l
    }
}
