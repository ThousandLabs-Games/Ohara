package com.thousandlabs.ohara.translate

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max

/**
 * Repères de mise en forme dans un texte à traduire.
 * La page envoie « Il a dit ⟦non⟧ à voix haute » ; ⟦ ⟧ entourent un passage en italique (seul ou combiné),
 * ⟪ ⟫ un passage en gras, souligné ou barré. La page sait quel style exact porte le premier passage, le deuxième, etc.
 *
 * Au retour, chaque repère ouvrant est suivi d'un caractère invisible ([NUM] + n) qui dit de quel passage il s'agit :
 * la page remet le bon style même si les passages ont changé d'ordre. Un repère abîmé ne gâche que son passage,
 * et ce passage est recherché dans la phrase française ; dans le doute, il reste en texte simple.
 *
 * Aucune dépendance à Android : ce fichier se teste seul.
 */
object Marks {
    const val IO = '⟦'
    const val IC = '⟧'
    const val BO = '⟪'
    const val BC = '⟫'
    /** Numéro du passage, juste après le repère ouvrant. */
    const val NUM = '\uE000'
    private const val NUM_LAST = '\uF8FF'

    private fun isOpen(c: Char) = c == IO || c == BO
    private fun isClose(c: Char) = c == IC || c == BC
    private fun isMark(c: Char) = isOpen(c) || isClose(c)

    fun has(s: String): Boolean = s.any { isMark(it) }

    fun strip(s: String): String = if (has(s)) s.filterNot { isMark(it) || it in NUM..NUM_LAST } else s

    /** Passage mis en forme : [open] son repère, de [start] à [end] (exclu) dans le texte sans repères. */
    class Run(val open: Char, val start: Int, val end: Int)

    class Parsed(val plain: String, val runs: List<Run>)

    /** Espace glissée après une apostrophe d'élision : « l' ⟦île⟧ ». */
    private val ELISION = Regex("(?<![\\p{L}])((?:[ldnsjmtcLDNSJMTC]|[Qq]u)['’])\\s+(?=[⟦⟪])")

    /** Sépare le texte et ses passages. Un repère orphelin est ignoré, les espaces doublées par les repères sont réduites. */
    fun parse(s: String): Parsed {
        val b = StringBuilder()
        val runs = ArrayList<Run>()
        var open = '\u0000'; var from = 0
        for (c in s) when {
            isOpen(c) -> { open = c; from = b.length }
            isClose(c) -> {
                if (open != '\u0000') {
                    var a = from; var z = b.length
                    while (a < z && b[a].isWhitespace()) a++
                    while (z > a && b[z - 1].isWhitespace()) z--
                    if ((a until z).any { b[it].isLetterOrDigit() }) runs += Run(open, a, z)
                }
                open = '\u0000'
            }
            c in NUM..NUM_LAST -> {}
            c == ' ' && (b.isEmpty() || b.last() == ' ') -> {}
            else -> b.append(c)
        }
        return Parsed(b.toString(), runs)
    }

    /** Le service remplace parfois les repères par des signes voisins. */
    private fun normalize(src: String, tr: String): String {
        var t = tr
        fun swap(a: String, b: Char) { if (a in t && a !in src) t = t.replace(a, b.toString()) }
        swap("[[", IO); swap("]]", IC); swap("〚", IO); swap("〛", IC)
        swap("《", BO); swap("》", BC); swap("≪", BO); swap("≫", BC)
        return ELISION.replace(t) { it.groupValues[1] }
    }

    // ---------- Morceaux ----------

    /** Un morceau de paragraphe, avec ses repères bien fermés. [first] : numéro, dans le paragraphe, de son premier passage. */
    class Part(val text: String, val first: Int) {
        private val src = parse(text)
        val plain get() = src.plain
        val runs get() = src.runs

        /** Un seul passage couvre tout le morceau (pensée, flash-back…) : inutile de confier les repères au traducteur. */
        val whole: Boolean = runs.size == 1 && plain.indices.none { (it < runs[0].start || it >= runs[0].end) && plain[it].isLetterOrDigit() }

        /** Passage collé à des lettres (« ⟦un⟧believable ») : un repère au milieu d'un mot empêcherait de le traduire. */
        fun glued(k: Int): Boolean = runs[k].let {
            (it.start > 0 && plain[it.start - 1].isLetterOrDigit() && plain[it.start].isLetterOrDigit()) ||
                (it.end < plain.length && plain[it.end].isLetterOrDigit() && plain[it.end - 1].isLetterOrDigit())
        }

        /** Ce qu'il faut envoyer au traducteur. */
        val send: String get() = when {
            whole -> plain
            runs.indices.none { glued(it) } -> text
            else -> {
                val b = StringBuilder(); var p = 0
                runs.forEachIndexed { k, r ->
                    if (glued(k)) return@forEachIndexed
                    b.append(plain, p, r.start).append(r.open).append(plain, r.start, r.end).append(if (r.open == IO) IC else BC); p = r.end
                }
                b.append(plain, p, plain.length).toString()
            }
        }

        fun fragment(k: Int) = plain.substring(runs[k].start, runs[k].end)
    }

    /** Referme et rouvre les repères coupés entre deux morceaux, et numérote les passages. */
    fun parts(pieces: List<String>): List<Part> {
        var count = 0; var carry = '\u0000'
        return pieces.map { p ->
            val first = if (carry != '\u0000') count - 1 else count
            val b = StringBuilder()
            if (carry != '\u0000') b.append(carry)
            for (c in p) {
                if (isOpen(c)) { carry = c; count++ } else if (isClose(c)) carry = '\u0000'
                b.append(c)
            }
            if (carry != '\u0000') b.append(if (carry == IO) IC else BC)
            Part(b.toString(), first)
        }
    }

    // ---------- Retour de traduction ----------

    /** Traduction d'un morceau en cours de remise en forme : [found] donne la place de chaque passage déjà retrouvé. */
    class Work(val part: Part, tr: String) {
        private val parsed = parse(normalize(part.text, tr))
        val plain: String = parsed.plain.trim()
        private val found = arrayOfNulls<IntRange>(part.runs.size)

        /** Passages pas encore retrouvés (un bout de mot n'a pas d'équivalent à chercher). */
        val missing: List<Int> get() = found.indices.filter { found[it] == null && !part.glued(it) }

        /**
         * Passages que le traducteur a laissés en anglais : il recopie parfois tel quel ce qui est entre deux repères.
         * Ce sont des soupçons : un nom propre ou un mot commun aux deux langues (« impossible ») se recopie aussi.
         * [english] : ce bout de texte est-il clairement en anglais ? (passage traduit à moitié)
         */
        fun leftover(english: (String) -> Boolean): List<Int> {
            if (part.whole) return emptyList()
            val all = words(plain).map { it.key }
            return part.runs.indices.filter { k ->
                if (part.glued(k)) return@filter false
                val src = words(part.fragment(k)).map { it.key }
                val r = found[k]
                if (r != null) {
                    val t = plain.substring(r.first, r.last + 1)
                    words(t).map { it.key } == src || english(t)
                } else (src.size > 1 || src.sumOf { it.length } >= 4) && all.windowed(src.size).any { it == src }
            }
        }

        init {
            if (part.whole) whole() else if (part.runs.isNotEmpty()) { fromMarks(); fromSentences() }
        }

        private fun whole() {
            val r = part.runs[0]
            // guillemets ou ponctuation restés hors du passage dans l'original
            var skip = part.plain.substring(0, r.start).count { !it.isWhitespace() }
            var drop = part.plain.substring(r.end).count { !it.isWhitespace() }
            var a = 0; var z = plain.length
            while (a < z && !plain[a].isLetterOrDigit() && (skip > 0 || plain[a].isWhitespace())) { if (!plain[a].isWhitespace()) skip--; a++ }
            while (skip == 0 && a > 0 && a < z && plain[a].isWhitespace()) a++
            while (z > a && !plain[z - 1].isLetterOrDigit() && (drop > 0 || plain[z - 1].isWhitespace())) { if (!plain[z - 1].isWhitespace()) drop--; z-- }
            if (a < z) found[0] = a until z
        }

        private fun mid(a: Int, z: Int, len: Int) = (a + z) / 2.0 / max(1, len)

        private fun cost(run: Run, a: Int, z: Int): Double {
            val lr = (run.end - run.start).toDouble() / max(1, part.plain.length)
            val lt = (z - a).toDouble() / max(1, plain.length)
            return abs(mid(run.start, run.end, part.plain.length) - mid(a, z, plain.length)) + abs(lr - lt)
        }

        /** Repères revenus entiers : chacun est rendu à son passage, dans l'ordre et au plus proche s'il en manque. */
        private fun fromMarks() {
            for (o in charArrayOf(IO, BO)) {
                val want = part.runs.indices.filter { part.runs[it].open == o && !part.glued(it) }
                val got = parsed.runs.filter { it.open == o && it.end <= plain.length }
                var w = 0
                got.forEachIndexed { g, s ->
                    val left = got.size - g - 1
                    val last = max(w, want.size - 1 - left)
                    if (w >= want.size) return@forEachIndexed
                    val k = (w..minOf(last, want.size - 1)).minByOrNull { cost(part.runs[want[it]], s.start, s.end) } ?: return@forEachIndexed
                    val run = part.runs[want[k]]
                    // un repère fermé beaucoup trop loin mettrait toute la phrase en forme
                    val len = s.end - s.start; val ref = run.end - run.start
                    if (len <= ref * 2.5 + 8) found[want[k]] = s.start until s.end
                    w = k + 1
                }
            }
        }

        /** Passage fait de phrases entières : même nombre de phrases des deux côtés, on prend les mêmes. */
        private fun fromSentences() {
            if (missing.isEmpty()) return
            val a = sentences(part.plain); val b = sentences(plain)
            if (a.size != b.size || a.size < 2) return
            for (k in missing) {
                val r = part.runs[k]
                val i = a.indexOfFirst { r.start <= firstLetter(part.plain, it) && firstLetter(part.plain, it) < r.end }
                val j = a.indexOfLast { r.end > lastLetter(part.plain, it) && lastLetter(part.plain, it) >= r.start }
                if (i < 0 || j < i) continue
                // le passage ne doit pas déborder sur une phrase voisine
                if (i > 0 && r.start <= lastLetter(part.plain, a[i - 1])) continue
                if (j < a.size - 1 && r.end > firstLetter(part.plain, a[j + 1])) continue
                place(k, b[i].first, b[j].last + 1)
            }
        }

        private fun place(k: Int, from: Int, to: Int): Boolean {
            var a = from; var z = to
            while (a < z && plain[a].isWhitespace()) a++
            while (z > a && plain[z - 1].isWhitespace()) z--
            if (a >= z || found.any { it != null && it.first < z && a <= it.last }) return false
            found[k] = a until z
            return true
        }

        /** Cherche dans la phrase française le passage [k], connaissant sa traduction à part ([alone], ou null). */
        fun search(k: Int, alone: String?) {
            if (found[k] != null) return
            val src = part.fragment(k)
            val tries = ArrayList<List<String>>()
            alone?.let { tries += words(it).map { w -> w.key } }
            val sw = words(src)
            if (sw.size == 1) ALT[sw[0].key]?.forEach { tries += listOf(it) }
            // recopié tel quel : nom propre, titre, suite de mots
            if (sw.isNotEmpty() && (sw.size > 1 || src.first { it.isLetterOrDigit() }.isUpperCase() || alone?.trim().equals(src, true))) tries += sw.map { it.key }
            for (t in tries) {
                val hit = locate(t, mid(part.runs[k].start, part.runs[k].end, part.plain.length)) ?: continue
                var z = hit.last + 1
                // « ⟦Stop !⟧ » : la ponctuation du passage le suit
                if (!src.last().isLetterOrDigit()) while (z < plain.length && (plain[z] in "!?….," || (plain[z].isWhitespace() && z + 1 < plain.length && plain[z + 1] in "!?"))) z++
                if (place(k, hit.first, z)) return
            }
        }

        private fun locate(want: List<String>, at: Double): IntRange? {
            if (want.isEmpty()) return null
            val ws = words(plain)
            val n = want.size
            class Hit(val a: Int, val z: Int, val score: Double)
            val hits = ArrayList<Hit>()
            for (m in (if (n < 3) n..n else n - 1..n + 2)) for (i in 0..ws.size - m) {
                val win = ws.subList(i, i + m)
                if (same(win.first().key, want.first()) == 0.0 && same(win.last().key, want.last()) == 0.0) continue
                val s = likeness(want, win.map { it.key })
                if (s < (if (n == 1) 0.8 else 0.7)) continue
                val a = win.first().start; val z = win.last().end
                if (found.any { it != null && it.first < z && a <= it.last }) continue
                val d = abs(mid(a, z, plain.length) - at)
                // un mot seul loin de sa place d'origine est sans doute un autre
                if (n == 1 && want[0].length <= 3 && d > 0.3) continue
                hits += Hit(a, z, s - 0.35 * d)
            }
            val best = hits.maxByOrNull { it.score } ?: return null
            // deux endroits aussi plausibles : on ne choisit pas au hasard
            if (hits.any { (it.z <= best.a || it.a >= best.z) && best.score - it.score < 0.05 }) return null
            return best.a until best.z
        }

        /** Le texte français, chaque passage retrouvé entouré de ses repères et numéroté. */
        fun render(): String {
            if (part.runs.isEmpty()) return plain
            val b = StringBuilder(); var p = 0
            for (k in found.indices.filter { found[it] != null }.sortedBy { found[it]!!.first }) {
                val r = found[k]!!
                if (r.first < p) continue
                val o = part.runs[k].open
                b.append(plain, p, r.first).append(o).append(NUM + (part.first + k)).append(plain, r.first, r.last + 1).append(if (o == IO) IC else BC)
                p = r.last + 1
            }
            return b.append(plain, p, plain.length).toString()
        }
    }

    // ---------- Comparaison de mots ----------

    private class Word(val key: String, val start: Int, val end: Int)

    private val WORD = Regex("[\\p{L}\\p{N}]+")
    private val ACCENTS = Regex("\\p{Mn}+")
    private fun words(s: String) = WORD.findAll(s).map {
        Word(ACCENTS.replace(Normalizer.normalize(it.value.lowercase().replace("œ", "oe"), Normalizer.Form.NFD), ""), it.range.first, it.range.last + 1)
    }.toList()

    /** Mêmes mots, sans tenir compte des majuscules, des accents ni de la ponctuation. */
    fun sameWords(a: String, b: String): Boolean = words(a).map { it.key } == words(b).map { it.key }

    /** 1 : même mot ; 0,85 : même racine (« courait » et « courir ») ; 0 sinon. */
    private fun same(a: String, b: String): Double {
        if (a == b) return 1.0
        val p = a.commonPrefixWith(b).length
        return if (p >= 4 && p >= max(a.length, b.length) * 0.6) 0.85 else 0.0
    }

    /** Ressemblance de deux suites de mots, dans l'ordre ; les mots longs comptent davantage. */
    private fun likeness(a: List<String>, b: List<String>): Double {
        val t = Array(a.size + 1) { DoubleArray(b.size + 1) }
        for (i in a.indices) for (j in b.indices) {
            val s = same(a[i], b[j])
            val w = if (s > 0) s * (minOf(a[i].length, 6) + minOf(b[j].length, 6)) else 0.0
            t[i + 1][j + 1] = maxOf(t[i][j + 1], t[i + 1][j], t[i][j] + w)
        }
        return t[a.size][b.size] / (a.sumOf { minOf(it.length, 6) } + b.sumOf { minOf(it.length, 6) })
    }

    /** Petits mots souvent accentués à l'oral, que le traducteur rend autrement quand ils sont seuls. */
    private val ALT = mapOf(
        "not" to listOf("pas", "non"), "you" to listOf("toi", "vous", "tu", "te"), "me" to listOf("moi", "me"), "i" to listOf("moi", "je"),
        "him" to listOf("lui", "le"), "he" to listOf("lui", "il"), "she" to listOf("elle"), "her" to listOf("elle", "la", "lui"),
        "they" to listOf("eux", "ils", "elles"), "them" to listOf("eux", "les"), "we" to listOf("nous", "on"), "us" to listOf("nous"),
        "is" to listOf("est"), "are" to listOf("sont", "es", "etes"), "was" to listOf("etait"), "were" to listOf("etaient", "etait"), "am" to listOf("suis"),
        "do" to listOf("fais", "faites", "font"), "did" to listOf("fait"), "can" to listOf("peux", "peut", "pouvez"), "will" to listOf("vais", "va"),
        "that" to listOf("ca", "cela", "cette", "ce"), "this" to listOf("ceci", "ca", "cette", "ce"), "your" to listOf("ton", "ta", "tes", "votre", "vos"),
        "my" to listOf("mon", "ma", "mes"), "his" to listOf("son", "sa", "ses"), "one" to listOf("un", "une", "seul", "seule"),
        "never" to listOf("jamais"), "all" to listOf("tous", "tout", "toutes"), "what" to listOf("quoi", "que"), "why" to listOf("pourquoi"),
        "so" to listOf("si", "tellement"), "very" to listOf("tres"), "really" to listOf("vraiment"), "only" to listOf("seulement", "que"),
        "now" to listOf("maintenant"), "know" to listOf("sais", "sait", "savez", "connais"), "had" to listOf("avait", "avais"), "have" to listOf("ai", "avez", "dois")
    )

    // ---------- Phrases ----------

    private val END = Regex("[.!?…]+[\"'”’»)\\]]*\\s+|[\\u00A0\\u202F][!?]+[\"'”’»)\\]]*\\s+")
    private fun sentences(s: String): List<IntRange> {
        val out = ArrayList<IntRange>(); var a = 0
        for (m in END.findAll(s)) {
            val e = m.range.last + 1
            val next = s.substring(e).firstOrNull { it.isLetterOrDigit() } ?: break
            if (next.isLowerCase()) continue
            if (s.substring(a, e).any { it.isLetterOrDigit() }) { out += a until e; a = e }
        }
        if (s.substring(a).any { it.isLetterOrDigit() }) out += a until s.length
        return out
    }
    private fun firstLetter(s: String, r: IntRange) = r.first { s[it].isLetterOrDigit() }
    private fun lastLetter(s: String, r: IntRange) = r.last { s[it].isLetterOrDigit() }
}
