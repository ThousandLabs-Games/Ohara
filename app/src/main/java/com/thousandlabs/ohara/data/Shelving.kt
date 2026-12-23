package com.thousandlabs.ohara.data

/**
 * Rangement automatique : chaque fic est sur une seule des quatre étagères de lecture, déduite de ce qui se passe vraiment
 * (chapitres lus, statut donné par le site, date du dernier chapitre). Un choix fait à la main ([Fic.pin]) passe avant.
 *
 * - En cours : commencée, et il reste des chapitres à lire ou à paraître ;
 * - Terminées : histoire terminée et lue jusqu'au bout ;
 * - Abandonnées : abandonnée par l'auteur, ou lue jusqu'au dernier chapitre et sans suite depuis [staleMonths] mois ;
 * - À lire : jamais ouverte.
 */
object Shelving {
    val STATES = setOf(Shelves.TO_READ, Shelves.READING, Shelves.DONE, Shelves.ABANDONED)

    /** Mois sans nouveau chapitre avant de considérer une fic à jour comme abandonnée (0 = jamais). */
    var staleMonths: Int get() = Prefs.getInt("lib_stale_months", 24)
        set(v) { Prefs.putInt("lib_stale_months", v); Library.reshelve() }

    fun started(f: Fic): Boolean = f.maxChapterRead >= 0 || f.lastOpened > 0 || f.wordsRead > 0 || f.progressChapter > 0

    /** Tous les chapitres parus sont lus. */
    fun caughtUp(f: Fic): Boolean = f.totalChapters > 0 && f.maxChapterRead >= f.totalChapters - 1

    private fun stale(f: Fic, now: Long): Boolean {
        if (f.site == Site.LOCAL || f.updated <= 0) return false
        val m = staleMonths
        return m > 0 && now - f.updated > m * 30L * 24 * 3600 * 1000
    }

    fun auto(f: Fic, now: Long = System.currentTimeMillis()): String = when {
        f.status == FicStatus.DROPPED -> Shelves.ABANDONED
        !started(f) -> Shelves.TO_READ
        caughtUp(f) && f.status == FicStatus.COMPLETE -> Shelves.DONE
        caughtUp(f) && stale(f, now) -> Shelves.ABANDONED
        else -> Shelves.READING
    }

    /** Étagère de lecture de la fic. De nouveaux chapitres ramènent toujours une fic « Terminées » dans « En cours ». */
    fun place(f: Fic, now: Long = System.currentTimeMillis()): String =
        if (f.pin in STATES && !(f.pin == Shelves.DONE && f.newChapters > 0)) f.pin else auto(f, now)

    fun apply(f: Fic, now: Long = System.currentTimeMillis()): Fic {
        val s = f.shelves - STATES + place(f, now)
        return if (s == f.shelves) f else f.copy(shelves = s)
    }

    /** Bibliothèque d'avant le rangement automatique : on garde ce qui avait été rangé à la main. */
    fun legacy(f: Fic): Fic = when {
        Shelves.ABANDONED in f.shelves -> f.copy(pin = Shelves.ABANDONED)
        Shelves.DONE in f.shelves && f.status != FicStatus.ONGOING && !caughtUp(f) -> f.copy(pin = Shelves.DONE)
        else -> f
    }
}
