package com.thousandlabs.ohara.translate

/**
 * Repère les phrases restées en anglais au milieu d'une traduction : un paragraphe presque entièrement traduit
 * paraît juste si on ne le regarde qu'en entier.
 *
 * Aucune dépendance à Android : ce fichier se teste seul.
 */
object English {
    /** Petits mots propres à l'anglais (« on », « as », « but », « me », « son »… existent aussi en français : absents). */
    private val EN = hashSetOf("the", "and", "of", "to", "in", "that", "is", "was", "he", "she", "it", "with", "for", "you", "your", "his", "her", "my", "we",
        "they", "had", "have", "has", "this", "not", "be", "are", "at", "from", "what", "said", "were", "would", "could", "should", "there", "their", "been",
        "him", "who", "them", "if", "when", "how", "why", "where", "just", "did", "does", "will", "know", "an", "or", "all", "than", "then", "like", "get", "got", "i", "don't", "can")
    private val FR = hashSetOf("le", "la", "les", "des", "de", "est", "une", "que", "qui", "dans", "pour", "pas", "vous", "nous", "je", "il", "elle", "et", "un",
        "du", "au", "aux", "sur", "avec", "mais", "ce", "ne", "se", "sont", "ont", "fait", "très", "ils", "elles", "mon", "ton", "son", "sa", "ses", "cette", "tu", "te",
        "me", "on", "y", "en", "à", "a", "ai", "as", "était", "avait", "l", "d", "j", "c", "n", "s", "qu", "m", "t", "où", "ça", "si", "tout", "plus", "comme", "leur", "ma", "ta", "par", "ou")
    private val WORD = Regex("\\p{L}+")

    private fun words(s: String) = WORD.findAll(s.lowercase()).map { it.value }.toList()
    private fun score(s: String) = words(s).count { it in EN }

    /** Texte clairement en anglais : une citation ou un titre anglais dans une phrase française ne suffit pas. */
    fun clear(s: String): Boolean { val w = words(s); val en = w.count { it in EN }; val fr = w.count { it in FR }; return if (fr == 0) en >= 2 else en >= 3 && en > fr * 2 }

    /**
     * Rangs des phrases de [tr] restées en anglais. Une phrase courte recopiée telle quelle de [src] compte aussi (« Stop the car! »).
     * [clean] retire les noms et expressions à garder avant de juger.
     */
    fun left(src: List<String>, tr: List<String>, clean: (String) -> String = { it }): List<Int> {
        val same = src.map { words(it) }.toHashSet()
        return tr.indices.filter { i ->
            val c = clean(tr[i])
            clear(c) || (score(c) >= 1 && words(c).size >= 2 && words(tr[i]).let { it.size >= 3 && it in same })
        }
    }
}
