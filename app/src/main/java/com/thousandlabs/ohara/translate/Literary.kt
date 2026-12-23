package com.thousandlabs.ohara.translate

import com.thousandlabs.ohara.data.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Traduction littéraire : les paragraphes sont confiés à Gemini avec la clé gratuite du lecteur (Google AI Studio).
 * Contrairement à un service de traduction, le modèle comprend la scène : qui parle à qui, tutoiement, ironie, argot, mèmes.
 * Elle passe toujours après la traduction ordinaire, déjà à l'écran : si la clé manque, si la limite gratuite est atteinte
 * ou si un passage est refusé, rien ne se voit, la première traduction reste.
 *
 * La clé reste dans les réglages du téléphone : elle n'est jamais mise dans une sauvegarde.
 */
object Literary {
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/"
    const val KEY_URL = "https://aistudio.google.com/apikey"
    /** Caractères par demande : assez pour garder le fil, assez peu pour que la réponse arrive vite. */
    private const val GROUP = 5000

    var key: String get() = Prefs.getString("gemini_key", ""); set(v) = Prefs.putString("gemini_key", v.trim())
    var enabled: Boolean get() = Prefs.getBool("tr_lit", true); set(v) = Prefs.putBool("tr_lit", v)
    val active: Boolean get() = enabled && key.isNotBlank() && Translate.online

    /** Modèle le plus soigné (limites gratuites plus basses) au lieu du plus rapide. */
    var careful: Boolean get() = Prefs.getBool("tr_lit_careful", false)
        set(v) { Prefs.putBool("tr_lit_careful", v); Prefs.remove("gemini_model"); model = "" }

    /** Consigne personnelle ajoutée à la traduction (« tutoiement entre tous les ninjas », « garde les insultes crues »…). */
    var wishes: String get() = Prefs.getString("tr_lit_wishes", ""); set(v) = Prefs.putString("tr_lit_wishes", v)

    fun signature(): String = "|lit3" + (if (careful) "s" else "") + wishes.trim().let { if (it.isEmpty()) "" else "." + it.hashCode().toString(36) }

    @Volatile private var pausedUntil = 0L
    @Volatile private var limits = 0
    /** Dernier souci rencontré, affiché dans les réglages. */
    @Volatile var trouble: String = ""
        private set
    val available: Boolean get() = System.currentTimeMillis() >= pausedUntil
    val pausedFor: Long get() = (pausedUntil - System.currentTimeMillis()).coerceAtLeast(0L)

    private class ApiError(val code: Int, message: String) : IOException(message)

    private fun http(path: String, k: String, body: String?): String {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000; c.readTimeout = 90_000
            c.setRequestProperty("x-goog-api-key", k)
            if (body != null) {
                c.requestMethod = "POST"; c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            if (code !in 200..299) {
                val err = runCatching { c.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
                throw ApiError(code, runCatching { JSONObject(err).getJSONObject("error").optString("message") }.getOrDefault("").ifBlank { "erreur $code" })
            }
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }

    // ---------- Choix du modèle ----------

    @Volatile private var model = ""
    private val RX_MODEL = Regex("^models/gemini-(\\d+(?:\\.\\d+)?)-flash(-lite)?$")

    /** Le modèle stable le plus récent de la famille voulue, d'après la liste donnée par Google : rien à changer quand un nouveau sort. */
    internal fun pick(json: String, careful: Boolean): String? {
        val a = JSONObject(json).optJSONArray("models") ?: return null
        val all = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { o ->
            val m = o.optJSONArray("supportedGenerationMethods")
            m != null && (0 until m.length()).any { m.optString(it) == "generateContent" }
        }.mapNotNull { RX_MODEL.find(it.optString("name")) }
        val best = compareBy<MatchResult> { it.groupValues[1].toDouble() }
        val lite = all.filter { it.groupValues[2].isNotEmpty() }.maxWithOrNull(best)
        val full = all.filter { it.groupValues[2].isEmpty() }.maxWithOrNull(best)
        return (if (careful) full ?: lite else lite ?: full)?.value?.removePrefix("models/")
    }

    private fun currentModel(k: String): String {
        if (model.isBlank()) model = Prefs.getString("gemini_model", "")
        if (model.isBlank()) {
            model = pick(http("models?pageSize=200", k, null), careful) ?: throw IOException("aucun modèle disponible avec cette clé")
            Prefs.putString("gemini_model", model)
        }
        return model
    }

    /** Vérifie une clé par une vraie petite traduction ; rend la phrase obtenue, ou lève une erreur en clair. */
    suspend fun check(k: String): String = withContext(Dispatchers.IO) {
        model = ""; Prefs.remove("gemini_model"); pausedUntil = 0L; limits = 0; trouble = ""
        try {
            ask(k.trim(), listOf("\"You're late, dumbass,\" she said, but she was smiling."), emptyList()).first() ?: throw IOException("réponse vide")
        } catch (e: ApiError) { throw IOException(explain(e)) }
    }

    private fun explain(e: ApiError): String = when (e.code) {
        400, 401, 403 -> "clé refusée par Google (${e.message?.take(120)})"
        404 -> "modèle introuvable"
        429 -> "limite gratuite atteinte"
        in 500..599 -> "service surchargé"
        else -> e.message ?: "erreur ${e.code}"
    }

    // ---------- Demande ----------

    /** Paragraphes regroupés, dans l'ordre, en demandes d'environ [GROUP] caractères. */
    fun groups(texts: List<String>): List<List<Int>> {
        val out = ArrayList<List<Int>>(); var cur = ArrayList<Int>(); var n = 0
        texts.forEachIndexed { i, t ->
            // la première demande est courte : le haut de la page arrive plus vite
            if (cur.isNotEmpty() && n + t.length > (if (out.isEmpty()) GROUP / 2 else GROUP)) { out += cur; cur = ArrayList(); n = 0 }
            cur += i; n += t.length
        }
        if (cur.isNotEmpty()) out += cur
        return out
    }

    private fun rules(joined: String): String = buildString {
        append("Tu es un traducteur littéraire : tu traduis des fanfictions de l'anglais vers le français. ")
        append("Le résultat doit se lire comme un roman écrit directement en français, jamais comme une traduction.\n")
        append("- Rends le sens, le ton et le rythme, pas les mots : idiomes courants, ironie, sous-entendus et injures ont leur équivalent français, au même niveau de langue.\n")
        append("- Dialogues naturels. Choisis « tu » ou « vous » d'après la relation entre les personnages et garde ce choix d'un paragraphe à l'autre.\n")
        append("- Récit au passé simple et à l'imparfait quand l'anglais est au passé ; au présent quand il est au présent. Accorde le genre des personnages d'après le contexte.\n")
        append("- Évite les calques : trop d'adverbes en -ment, participes présents en chaîne, « il pouvait sentir », possessifs devant les parties du corps.\n")
        append("- N'ajoute rien, ne retire rien, n'adoucis rien, n'explique rien. Aucune note, aucune parenthèse de ton cru. Dans le doute, reste au plus près du texte.\n")
        append("- Mise en page intouchable : un paragraphe reste un paragraphe. Garde les guillemets là où l'original en met, au même nombre ; ne les remplace jamais par des tirets de dialogue. N'ajoute ni tiret, ni étoile, ni puce, ni retour à la ligne, ni symbole. Ce qui est EN CAPITALES reste en capitales.\n")
        append("- Noms propres et nombres : exactement ceux de l'original, écrits de la même façon (un nombre en lettres reste en lettres).\n")
        append("- Garde les repères ⟦ ⟧ et ⟪ ⟫ exactement autour des mots français qui correspondent, même nombre et même ordre d'ouverture que dans l'original.\n")
        // les listes de l'appli : mêmes règles que la traduction ordinaire
        val found = Names.found(joined)
        append("- Ne traduis jamais les noms de personnages, de lieux, d'organisations, d'objets ni de techniques, même s'ils ont un sens en anglais ou en japonais : ")
        append("ils restent écrits exactement comme dans l'original (Rasengan, Gomu Gomu no Pistol, One For All, Drum Island).")
        if (found.keep.isNotEmpty()) append(" Dans ce passage, à garder tels quels : ").append(found.keep.take(120).joinToString(", ")).append('.')
        append('\n')
        if (found.terms.isNotEmpty()) append("- Seules exceptions, termes officiels français imposés : ").append(found.terms.entries.take(80).joinToString(" ; ") { "${it.key} = ${it.value}" }).append(".\n")
        append("- Argot d'internet et mèmes : laisse-les en anglais au milieu de la phrase française, sans équivalent, sans guillemets ajoutés, sans explication.")
        val slang = Slang.found(joined)
        if (slang.isNotEmpty()) append(" Dans ce passage : ").append(slang.take(60).joinToString(", ")).append('.')
        append('\n')
        if (wishes.isNotBlank()) append("- Souhaits du lecteur : ").append(wishes.trim().take(500)).append('\n')
        append("Tu reçois un objet JSON : « avant » (fin du passage précédent, déjà traduite, pour le contexte seulement) et « textes » (paragraphes numérotés qui se suivent). ")
        append("Rends un tableau JSON avec, pour chaque numéro i, sa traduction t.")
    }

    @Volatile private var plain = false

    private fun request(texts: List<String>, before: List<String>, thinking: Boolean): String {
        val input = JSONObject().put("avant", JSONArray(before.map { Marks.strip(it) }))
            .put("textes", JSONArray().also { a -> texts.forEachIndexed { i, t -> a.put(JSONObject().put("i", i).put("t", t)) } })
        val schema = JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "OBJECT")
            .put("properties", JSONObject().put("i", JSONObject().put("type", "INTEGER")).put("t", JSONObject().put("type", "STRING")))
            .put("required", JSONArray(listOf("i", "t"))))
        val config = JSONObject().put("responseMimeType", "application/json").put("responseSchema", schema)
        // une traduction n'a pas besoin d'une longue réflexion : réponse plus rapide
        if (thinking) config.put("thinkingConfig", JSONObject().put("thinkingLevel", "low"))
        return JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", rules(texts.joinToString("\n"))))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", input.toString())))))
            .put("generationConfig", config).toString()
    }

    /** Réponse de Gemini → traductions dans l'ordre ; null pour un paragraphe absent. */
    internal fun parse(body: String, count: Int): List<String?> {
        val out = arrayOfNulls<String>(count)
        val parts = JSONObject(body).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: return out.toList()
        val text = (0 until parts.length()).mapNotNull { parts.optJSONObject(it) }.filter { !it.optBoolean("thought") }.joinToString("") { it.optString("text") }
        val a = JSONArray(text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
        for (k in 0 until a.length()) a.optJSONObject(k)?.let { o ->
            val i = o.optInt("i", -1)
            if (i in 0 until count) out[i] = o.optString("t").replace(Regex("\\s*\\n\\s*"), " ").replace('\t', ' ').takeIf { it.isNotBlank() }
        }
        return out.toList()
    }

    private suspend fun ask(k: String, texts: List<String>, before: List<String>): List<String?> {
        repeat(3) { attempt ->
            val m = currentModel(k)
            try {
                return parse(http("models/$m:generateContent", k, request(texts, before, !plain)), texts.size)
            } catch (e: ApiError) {
                when {
                    // modèle sans réglage de réflexion : même demande sans lui
                    e.code == 400 && !plain && e.message.orEmpty().contains("think", ignoreCase = true) -> { plain = true }
                    // modèle retiré par Google : on en choisit un autre
                    e.code == 404 && attempt < 2 -> { model = ""; Prefs.remove("gemini_model") }
                    e.code in 500..599 && attempt < 2 -> delay(1500L * (attempt + 1))
                    else -> throw e
                }
            }
        }
        throw IOException("pas de réponse")
    }

    private val gate = Mutex()

    /** Traduit des paragraphes qui se suivent ; null pour ceux que le service n'a pas rendus. Ne lève pas d'erreur de réseau. */
    suspend fun translate(texts: List<String>, before: List<String>): List<String?> = gate.withLock {
        if (texts.isEmpty() || !active || !available) return@withLock texts.map { null }
        withContext(Dispatchers.IO) {
            try {
                ask(key, texts, before).also { limits = 0; trouble = "" }
            } catch (e: CancellationException) { throw e }
            catch (e: ApiError) {
                trouble = explain(e)
                // limite par minute d'abord, puis limite du jour si elle se répète
                val wait = if (e.code == 429) { limits++; if (limits >= 4) 3_600_000L else 65_000L } else if (e.code in 400..403) 600_000L else 60_000L
                pausedUntil = System.currentTimeMillis() + wait
                texts.map { null }
            } catch (e: Exception) {
                trouble = e.message ?: "pas de connexion"
                pausedUntil = System.currentTimeMillis() + 20_000L
                texts.map { null }
            }
        }
    }
}
