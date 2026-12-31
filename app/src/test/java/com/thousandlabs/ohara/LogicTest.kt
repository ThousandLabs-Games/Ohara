package com.thousandlabs.ohara

import com.thousandlabs.ohara.data.ChapterInfo
import com.thousandlabs.ohara.data.Fic
import com.thousandlabs.ohara.data.FicStatus
import com.thousandlabs.ohara.data.Shelves
import com.thousandlabs.ohara.data.Shelving
import com.thousandlabs.ohara.data.Site
import com.thousandlabs.ohara.export.TextCache
import com.thousandlabs.ohara.translate.Ahead
import com.thousandlabs.ohara.translate.Literary
import com.thousandlabs.ohara.translate.Marks
import com.thousandlabs.ohara.ui.CoverPrompt
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    private fun fic(n: Int, read: Int, st: FicStatus, pin: String = "", new: Int = 0, opened: Long = if (read > 0) 1 else 0) = Fic(
        id = "loc:x", site = Site.LOCAL, storyId = "x", url = "u", title = "T", status = st, pin = pin, newChapters = new, lastOpened = opened,
        chapters = List(n) { ChapterInfo("c$it", "u$it") }, maxChapterRead = read - 1, shelves = setOf(Shelves.FAVORITES))

    @Test fun rangement() {
        assertEquals(Shelves.TO_READ, Shelving.place(fic(10, 0, FicStatus.COMPLETE)))
        assertEquals(Shelves.READING, Shelving.place(fic(10, 3, FicStatus.COMPLETE)))
        assertEquals(Shelves.DONE, Shelving.place(fic(10, 10, FicStatus.COMPLETE)))
        assertEquals(Shelves.READING, Shelving.place(fic(10, 10, FicStatus.ONGOING)))
        assertEquals(Shelves.ABANDONED, Shelving.place(fic(10, 4, FicStatus.DROPPED)))
        assertEquals(Shelves.DONE, Shelving.place(fic(10, 4, FicStatus.ONGOING, pin = Shelves.DONE)))
        assertEquals(Shelves.READING, Shelving.place(fic(10, 4, FicStatus.ONGOING, pin = Shelves.DONE, new = 2)))
        assertEquals(setOf(Shelves.FAVORITES, Shelves.READING), Shelving.apply(fic(10, 3, FicStatus.ONGOING)).shelves)
    }

    @Test fun anciennesFiches() {
        fun old(shelf: String, st: String, max: Int) = Fic.fromJson(JSONObject("""{"id":"ffn:1","site":"ffn","sid":"1","title":"T","status":"$st","chCount":10,"maxRead":$max,"shelves":["$shelf","favoris"]}"""))
        assertEquals("abandonnees", old("abandonnees", "ongoing", 3).pin)
        assertEquals("lues", old("lues", "unknown", 3).pin)
        assertEquals("", old("lues", "complete", 9).pin)
        assertEquals("", old("en_cours", "ongoing", 3).pin)
        val f = fic(3, 1, FicStatus.ONGOING).copy(pin = "a_lire", memory = "m\nn", memoryUpTo = 2, claudeUpTo = 3, ideas = "i", lastIdeas = "j", notesSentAt = 5)
        assertEquals(f, Fic.fromJson(JSONObject(f.toJson().toString())))
    }

    @Test fun decoupageCommeLaPage() = assertEquals(
        listOf("Hello ⟦there⟧ my friend.", "He said ⟦no⟧ ⟪loudly⟫.", "Second line here.", "Quote"),
        Ahead.units("<p>Hello <em>there</em> my friend.</p><p>He said <i>no</i> <b>loudly</b>.<br>Second line&nbsp;here.</p><hr><div><blockquote>Quote</blockquote> </div><p>12</p>"))

    @Test fun gemini() {
        val models = """{"models":[${listOf("gemini-2.5-flash-lite", "gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-3.6-flash", "gemini-9-flash-lite-preview", "gemini-3.1-flash-image")
            .joinToString(",") { """{"name":"models/$it","supportedGenerationMethods":["generateContent"]}""" }}]}"""
        assertEquals("gemini-3.5-flash-lite", Literary.pick(models, false))
        assertEquals("gemini-3.8-flash", Literary.pick(models, true))
        val body = JSONObject("""{"candidates":[{"content":{"parts":[{"text":"hm","thought":true},{"text":"[{\"i\":1,\"t\":\"Deux\"},{\"i\":0,\"t\":\"Un\"}]"}]}}]}""").toString()
        assertEquals(listOf("Un", "Deux", null), Literary.parse(body, 3))
        assertEquals(listOf(null), Literary.parse("""{"promptFeedback":{"blockReason":"OTHER"}}""", 1))
        assertEquals(listOf(0, 1, 2), Literary.groups(listOf("a".repeat(2400), "b".repeat(2400), "c")).flatten())
    }

    @Test fun fidelite() {
        val n = listOf("Sasuke", "Law")
        fun ok(a: String, b: String) = com.thousandlabs.ohara.translate.Fidelity.check(a, b, n)
        assertEquals("« Tu es en retard », dit Sasuke.", ok("\"You're late,\" Sasuke said.", "« Tu es en retard », dit Sasuke."))
        assertEquals(null, ok("\"You're late,\" Sasuke said.", "— Tu es en retard, dit Sasuke."))       // tirets de dialogue
        assertEquals("Il partit.", ok("He left.", "— Il partit."))                                          // tiret en tête réparé
        assertEquals(null, ok("\"You're late,\" Sasuke said.", "« Tu es en retard », dit-il."))            // nom perdu
        val t = com.thousandlabs.ohara.translate.Fidelity
        assertEquals(null, t.check("He threw a Rasengan at him.", "Il lui lança un orbe tourbillonnant.", listOf("Rasengan")))
        assertEquals("Il lui lança un Rasengan.", t.check("He threw a Rasengan at him.", "Il lui lança un Rasengan.", listOf("Rasengan")))
        assertTrue(com.thousandlabs.ohara.translate.Slang.VO.isNotEmpty())
        assertEquals(null, ok("He counted 12 guards.", "Il compta 13 gardes."))
        assertEquals("Il en compta 1 200.", ok("He counted 1,200.", "Il en compta 1 200."))
        assertEquals(null, ok("He left.", "Il partit (à regret)."))
        assertEquals(null, ok("It was ⟦not⟧ fine.", "Ça n'allait pas du tout."))
        assertEquals("Ça n'allait ⟦pas⟧.", ok("It was ⟦not⟧ fine.", "Ça n'allait ⟦pas⟧."))
        assertEquals("OÙ EST-IL ?!", ok("WHERE IS HE?!", "Où est-il ?!"))
        assertEquals(null, ok("The lawful man walked home slowly under the rain and thought about dinner for a while.", "Il rentra."))
        assertEquals("Peut-être viendra-t-il.", ok("Maybe he will come.", "Peut-être viendra-t-il."))
    }

    @Test fun phrasesLaisseesEnAnglais() {
        val e = com.thousandlabs.ohara.translate.English
        val src = listOf("He looked at the door.", "It was not supposed to be open.", "Stop the car!")
        assertEquals(listOf(1), e.left(src, listOf("Il regarda la porte.", "It was not supposed to be open.", "Arrêtez la voiture !")))
        assertEquals(listOf(2), e.left(src, listOf("Il regarda la porte.", "Elle n'était pas censée être ouverte.", "Stop the car !")))
        assertEquals(emptyList<Int>(), e.left(src, listOf("Il regarda la porte.", "Elle n'était pas censée être ouverte.", "Arrêtez la voiture !")))
        for (fr in listOf("Tu as raison, on y va, on part.", "Son but ? On me l'a dit.", "Il a crié : « Will of the King ! »", "Mon car est à l'heure.", "Le deal est simple : or ou argent.")) assertFalse(fr, e.clear(fr))
        assertEquals(emptyList<Int>(), e.left(listOf("Gomu Gomu no Pistol!"), listOf("Gomu Gomu no Pistol !")))
        assertEquals("guillemets", com.thousandlabs.ohara.translate.Fidelity.why("\"Go,\" he said.", "Vas-y, dit-il.", emptyList()))
    }

    @Test fun italiqueLaisseEnAnglais() {
        fun work(src: String, tr: String) = Marks.Work(Marks.parts(listOf(src)).first(), tr)
        fun left(src: String, tr: String) = work(src, tr).leftover { "the" in it.lowercase().split(' ') }
        val s = "He was ⟦absolutely certain⟧ that it was ⟦not⟧ over."
        assertEquals(listOf(0), left(s, "Il était ⟦absolutely certain⟧ que ce n'était ⟦pas⟧ fini."))
        assertEquals(listOf(0), left(s, "Il était absolutely certain que ce n'était ⟦pas⟧ fini."))        // repères perdus
        assertEquals(listOf(1), left(s, "Il était ⟦absolument certain⟧ que ce n'était ⟦not⟧ fini."))
        assertEquals(emptyList<Int>(), left(s, "Il était ⟦absolument certain⟧ que ce n'était ⟦pas⟧ fini."))
        assertEquals(listOf(0), left("⟦Where is the damn key⟧, he thought.", "⟦Où est the damn key⟧, pensa-t-il."))   // à moitié
        // phrase retraduite sans repères : l'italique revient autour des mots français
        val w = work(s, "Il était absolument certain que ce n'était pas fini.")
        assertEquals(emptyList<Int>(), w.leftover { false })
        w.search(0, "absolument certain"); w.search(1, "pas")
        assertEquals("Il était ⟦\uE000absolument certain⟧ que ce n'était ⟦\uE001pas⟧ fini.", w.render())
        // bout de mot en italique : le mot part entier, les autres passages gardent leur numéro
        val g = Marks.parts(listOf("That is ⟦un⟧believable, ⟦really⟧.")).first()
        assertEquals("That is unbelievable, ⟦really⟧.", g.send)
        assertEquals("C'est incroyable, ⟦\uE001vraiment⟧.", Marks.Work(g, "C'est incroyable, ⟦vraiment⟧.").render())
        assertTrue(Marks.sameWords("Impossible !", "impossible"))
    }

    @Test fun texteCompact() = assertEquals("A b\n***\nC", TextCache.compact("A   b\n\n~~~~~\n\n* * *\n\nC\n"))

    @Test fun couverture() {
        val f = fic(1, 0, FicStatus.ONGOING).copy(title = "Joy Ride", fandoms = listOf("Naruto"), characters = listOf("Sasuke U.", "Karin"), summary = "A boy wakes up. Complete!")
        CoverPrompt.Layout.entries.forEach { l ->
            val p = CoverPrompt.build(f, l)
            assertTrue(p.contains("Joy Ride") && p.contains("spiky black hair") && p.contains("A boy wakes up."))
            assertFalse(p.contains("looming threat") || p.contains("ominous"))
        }
        assertTrue(CoverPrompt.build(f, title = false).contains("No text of any kind"))
    }
}
