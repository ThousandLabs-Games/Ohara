package com.thousandlabs.ohara.translate

import java.util.Locale

/**
 * Contrôle d'une traduction faite par une intelligence artificielle. Au moindre doute elle est refusée,
 * et la traduction ordinaire reste affichée : un nom perdu, un nombre changé, une phrase ajoutée ou sautée,
 * ou une mise en page différente de l'original (tirets, guillemets, parenthèses, étoiles, puces).
 *
 * Aucune dépendance à Android : ce fichier se teste seul.
 */
object Fidelity {
    private val LEAD_DASH = Regex("^\\s*[—–-]\\s*")
    private val RX_DASH = Regex("[—–]|--|(?<=\\s)-(?=\\s)")
    private val RX_NUM = Regex("\\d+(?:[.,\\u00A0\\u202F ]\\d{3})*")
    private const val ORNAMENTS = "*_#~`[]{}<>|•●◦▪→=^"

    private fun dashes(s: String) = RX_DASH.findAll(s).count()
    private fun quotes(s: String) = s.count { it in "\"“”„«»" }
    private fun numbers(s: String) = RX_NUM.findAll(s).map { m -> m.value.filter { it.isDigit() } }.toList().sorted()
    private fun letters(s: String) = s.count { it.isLetter() }

    private fun shout(s: String): Boolean {
        val l = s.filter { it.isLetter() }
        return l.length >= 4 && l.none { it.isLowerCase() }
    }

    /** Pourquoi [tr] est refusée, ou null si elle est fidèle. [names] : noms qui doivent se retrouver tels quels. */
    internal fun problem(src: String, tr: String, names: List<String>): String? {
        val a = Marks.strip(src); val b = Marks.strip(tr)
        // longueur : une phrase ajoutée ou sautée se voit ici
        val la = letters(a); val lb = letters(b)
        if (la >= 80 && (lb < la * 0.7 || lb > la * 1.7)) return "longueur"
        if (la in 25..79 && (lb < la * 0.5 || lb > la * 2.1)) return "longueur"
        for (n in names) if (Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(n) + "(?![\\p{L}\\p{N}])").containsMatchIn(a) && !b.contains(n, ignoreCase = true)) return "nom : $n"
        if (numbers(a) != numbers(b)) return "nombre"
        // mise en page : rien de plus que dans l'original
        if (dashes(b) > dashes(a)) return "tiret"
        val single = a.trimStart().let { it.startsWith("'") || it.startsWith("‘") }
        if (!single && quotes(a) != quotes(b)) return "guillemets"
        if (b.count { it == '(' } != a.count { it == '(' }) return "parenthèses"
        for (c in ORNAMENTS) if (b.count { it == c } > a.count { it == c }) return "signe $c"
        if (b.any { Character.getType(it) == Character.SURROGATE.toInt() } && a.none { Character.getType(it) == Character.SURROGATE.toInt() }) return "symbole"
        for (m in charArrayOf(Marks.IO, Marks.IC, Marks.BO, Marks.BC)) if (src.count { it == m } != tr.count { it == m }) return "italique ou gras"
        return null
    }

    /**
     * Traduction prête à afficher, ou null si elle est refusée. Deux écarts sans danger sont réparés d'abord :
     * un tiret de dialogue ajouté en tête, et une phrase criée remise en minuscules.
     */
    fun check(src: String, tr: String, names: List<String>): String? = repair(src, tr).takeIf { it.isNotEmpty() && problem(src, it, names) == null }

    /** Ce qui ne va pas, après les petites réparations ; null si la traduction est bonne. */
    fun why(src: String, tr: String, names: List<String>): String? = repair(src, tr).let { if (it.isEmpty()) "vide" else problem(src, it, names) }

    private fun repair(src: String, tr: String): String {
        var t = tr.trim()
        if (!LEAD_DASH.containsMatchIn(Marks.strip(src))) t = t.replace(LEAD_DASH, "")
        if (shout(Marks.strip(src)) && !shout(Marks.strip(t))) t = t.uppercase(Locale.FRENCH)
        return t
    }
}
