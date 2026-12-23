package com.thousandlabs.ohara.ui

import com.thousandlabs.ohara.data.Fic

/**
 * Description détaillée d'une couverture, en anglais, pour ChatGPT, Gemini ou Bing Image Creator.
 * Écrite comme la commande d'un directeur artistique : intention, scène, personnages, cadrage, lumière, couleurs, rendu, titre.
 * Le décor et l'action viennent de l'histoire ; rien d'inventé (ni menace, ni symbole, ni objet qui n'y est pas).
 */
object CoverPrompt {
    enum class Layout(val label: String, val help: String) {
        PORTRAIT("Portrait", "Le héros au premier plan, regard fort"),
        ACTION("Action", "Une scène en mouvement, pouvoir en pleine utilisation"),
        DUO("Duo", "Deux personnages et ce qui les lie"),
        GROUP("Équipe", "Tous les personnages de la fiche"),
        SCENE("Décor", "Un lieu immense, le héros petit dedans")
    }

    private class World(val keys: List<String>, val style: String, val places: String, val palette: String)

    private const val ANIME_STYLE = "premium Japanese light-novel cover art: crisp confident line art on the figures, painterly rendering on skin, hair and fabric, richly painted background"
    private const val COMIC_STYLE = "premium modern comic-book cover: solid anatomy, confident inks, fully painted color with believable materials (fabric weave, metal, leather)"

    private val WORLDS = listOf(
        World(listOf("naruto", "boruto"), ANIME_STYLE, "a Hidden Leaf rooftop above the village with the Hokage monument in the distance, a forest clearing with giant trees, or a training ground by the river", "deep navy and warm orange with touches of leaf green"),
        World(listOf("one piece"), ANIME_STYLE, "the deck of a ship under full sail, a sunlit harbor town, or an island jungle meeting the sea", "sea turquoise, sun-bleached wood, strong red accents"),
        World(listOf("dragon ball", "dbz"), ANIME_STYLE, "a rocky wasteland with tall mesas, the green seas of planet Namek, or a wide grass plain", "clear sky blue, energetic gold, saturated orange"),
        World(listOf("hero academia", "boku no hero", "mha"), ANIME_STYLE, "the U.A. High campus, a modern Japanese street, or a training city block", "bold primary colors softened by late-afternoon light"),
        World(listOf("one punch", "one-punch"), ANIME_STYLE, "a dense modern city street, a plain apartment rooftop, or a cracked avenue after a fight", "clean yellow, white and concrete grey"),
        World(listOf("dxd"), ANIME_STYLE, "Kuoh Academy's old school building, a moonlit church, or a grand underworld estate", "crimson, black and warm candle gold"),
        World(listOf("bleach"), ANIME_STYLE, "the white streets of the Seireitei, or a quiet town rooftop at night", "black, bone white, one intense accent color"),
        World(listOf("jujutsu"), ANIME_STYLE, "the temple grounds of Jujutsu High, or a neon crossing in Shibuya", "indigo, ink black, electric cyan"),
        World(listOf("spider-man", "spiderman", "spider man"), COMIC_STYLE, "a Manhattan rooftop, a fire escape above a busy avenue, or a swing between skyscrapers", "saturated red and blue against warm city light"),
        World(listOf("x-men", "x men"), COMIC_STYLE, "the grounds of the Xavier mansion, or its polished underground corridors", "deep blue, yellow and burnished steel"),
        World(listOf("marvel", "avengers", "iron man", "captain america"), COMIC_STYLE, "a New York skyline seen from a high terrace, a workshop full of machines, or a wrecked street", "cinematic teal and amber with one heroic accent color"),
        World(listOf("batman", "superman", "justice league", "dc comics"), COMIC_STYLE, "a gothic rooftop, or a gleaming metropolis at dawn", "midnight blue, steel grey, warm window light"),
        World(listOf("harry potter"), "premium fantasy novel cover, detailed digital painting with an almost classical finish", "a candle-lit castle corridor, the great staircase, or the lake shore below the castle", "deep burgundy, old gold, cool stone grey")
    )
    private val ANIME = listOf("demon slayer", "kimetsu", "hunter", "attack on titan", "shingeki", "fairy tail", "pokemon", "pokémon", "sword art", "overlord",
        "mob psycho", "saiki", "chainsaw", "black clover", "fate/", "evangelion", "re:zero", "konosuba", "tensei", "slime", "anime", "manga")

    /** Repères d'apparence des personnages les plus lus : sans eux, un générateur mélange souvent les tenues et les visages. */
    private val LOOKS = listOf(
        listOf("sasuke") to "spiky black hair longer at the back, black eyes, pale skin, high-collared dark blue shirt with the red-and-white fan crest on the back",
        listOf("naruto u", "uzumaki n") to "spiky blond hair, blue eyes, three whisker marks on each cheek, orange and dark jacket, metal-plated forehead protector",
        listOf("sakura") to "pink hair, green eyes, red sleeveless top",
        listOf("kakashi") to "gravity-defying silver hair, dark mask over the lower face, left eye covered by the slanted forehead protector, green flak vest",
        listOf("itachi") to "long black hair in a low ponytail, tired dark eyes with stress lines, black cloak with red clouds",
        listOf("hinata") to "long dark indigo hair, pale lavender eyes, lilac hooded jacket",
        listOf("karin") to "long red hair, one side spiky and the other straight, crimson eyes, brown-rimmed glasses",
        listOf("reiju") to "short pink hair covering one eye, curled eyebrow, elegant butterfly-like cape",
        listOf("luffy") to "messy black hair, small scar under the left eye, straw hat with a red ribbon, open red vest, blue shorts, wide grin",
        listOf("zoro") to "short green hair, scar over the closed left eye, three swords at the hip, open dark green coat",
        listOf("sanji") to "blond hair falling over one eye, curled eyebrow, slim black suit",
        listOf("nami") to "long orange hair, brown eyes, blue tattoo on the left shoulder",
        listOf("nico r", "robin n") to "long black hair, calm blue eyes, composed smile",
        listOf("trafalgar") to "short black hair, white spotted fur hat, tattooed hands, long nodachi sword",
        listOf("vegeta") to "black hair swept straight up in a flame shape, widow's peak, stern dark eyes, blue bodysuit with white and gold armor",
        listOf("goku") to "wild black hair with distinctive spikes, orange martial arts uniform with blue undershirt",
        listOf("bulma") to "turquoise hair, blue eyes, practical inventor's clothes",
        listOf("izuku", "midoriya", "deku") to "fluffy dark green hair, freckles, large green eyes, green hero costume with red shoes",
        listOf("bakugo", "bakugou", "katsuki") to "spiky ash-blond hair, red eyes, black hero costume with grenade-like gauntlets",
        listOf("rumi", "mirko") to "long white hair, tall white rabbit ears, tan skin, athletic build, white leotard with a crescent moon",
        listOf("issei") to "short spiky brown hair, brown eyes, open black school blazer over a red shirt",
        listOf("rias") to "very long crimson hair, blue-green eyes, elegant school uniform",
        listOf("saitama") to "completely bald, plain face, yellow jumpsuit, white cape, red gloves and boots",
        listOf("tatsumaki") to "curly emerald-green hair, green eyes, petite, long black dress",
        listOf("peter p", "spider-man") to "lean athletic build, short brown hair when unmasked, red and blue suit with a fine web pattern and large white eye lenses",
        listOf("gwen") to "blond shoulder-length hair with a black headband, blue eyes",
        listOf("felicia", "black cat") to "long platinum-white hair, green eyes, black catsuit with white fur trim",
        listOf("rogue") to "long auburn hair with a white streak at the front, green eyes, green and yellow suit, brown leather jacket",
        listOf("tony s", "iron man") to "dark hair, sharply trimmed goatee, red and gold armor",
        listOf("harry p") to "messy black hair, green eyes, round glasses, thin lightning-shaped scar on the forehead",
        listOf("hermione") to "bushy brown hair, brown eyes, school robes"
    )

    private fun world(f: Fic): World? {
        val all = (f.fandoms + f.tags).joinToString(" ").lowercase()
        return WORLDS.firstOrNull { w -> w.keys.any { k -> all.contains(k) } }
    }

    private fun look(name: String): String? {
        // « Sasuke U. », « Uchiha Sasuke », « Peter P./Spider-Man »
        val n = name.lowercase()
        return LOOKS.firstOrNull { (keys, _) -> keys.any { k -> Regex("(^|[^\\p{L}])" + Regex.escape(k)).containsMatchIn(n) } }?.second
    }

    private fun mood(f: Fic): Pair<String, String> {
        val g = f.genres.joinToString(" ").lowercase()
        fun has(vararg k: String) = k.any { g.contains(it) }
        return when {
            has("horror", "tragedy") -> "grave and restrained; the tension comes from faces and light, not from gore" to "low side light with large quiet shadows, one warm practical light source"
            has("angst", "hurt") -> "intimate, bruised but resilient" to "overcast window-like light with soft falloff, a warmer glow on the face"
            has("romance") -> "tender, charged, two people very aware of each other" to "late golden-hour light, soft bloom on hair and shoulders"
            has("humor", "parody") -> "mischievous and confident, with a knowing half-smile" to "bright clean daylight, crisp cheerful shadows"
            has("mystery", "suspense") -> "curious and alert, as if the character has just understood something" to "cool ambient light cut by one clear beam"
            has("adventure", "action", "sci") -> "driven and exhilarated, full of momentum" to "strong directional sunlight with a bright rim light and visible air perspective"
            else -> "self-assured and intriguing" to "cinematic key light from the upper left, soft fill, a clean rim light separating the figure from the background"
        }
    }

    /** Résumé débarrassé de ce qui ne se dessine pas (liens, avertissements, « complete », pairings entre crochets). */
    private fun story(f: Fic): String =
        f.summary.replace(Regex("https?://\\S+|\\[[^]]{0,60}]"), " ")
            .replace(Regex("\\b(complete|completed|on hold|hiatus|cross-?posted.*|rated \\w+|a/n.*|no harem|self-?insert|si/oc)\\b[.!]*", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ").trim().let { s -> if (s.length <= 900) s else s.take(900).substringBeforeLast('.').ifBlank { s.take(900) } + "." }

    /**
     * @param idea scène voulue par le lecteur, prioritaire sur le résumé (en français ou en anglais).
     * @param title false : illustration sans texte, avec une place gardée pour le titre.
     */
    fun build(f: Fic, layout: Layout = Layout.PORTRAIT, idea: String = "", title: Boolean = true): String {
        val w = world(f)
        val all = (f.fandoms + f.tags).joinToString(" ").lowercase()
        val fandom = f.fandoms.joinToString(" and ").ifBlank { "original" }
        val style = w?.style ?: if (ANIME.any { all.contains(it) }) ANIME_STYLE else "premium fantasy novel cover, detailed digital painting with believable light and materials"
        val (mood, light) = mood(f)
        val cast = f.characters.take(when (layout) { Layout.GROUP -> 6; Layout.DUO -> 2; Layout.PORTRAIT, Layout.SCENE -> 1; Layout.ACTION -> 2 })
        val summary = story(f)
        fun who(n: String) = n + (look(n)?.let { ": $it" } ?: ": exactly as in the official design (hairstyle, eye color, outfit, accessories, age)")
        return buildString {
            appendLine("Create one finished book-cover illustration, vertical 2:3 portrait format (for example 1024 x 1536), full bleed: the artwork fills the whole image, with no frame, no mockup of a book and no border.")
            appendLine()
            appendLine("PROJECT")
            appendLine("Cover for \"${f.title}\", a $fandom fan fiction" + (if (f.genres.isNotEmpty()) " (${f.genres.joinToString(", ").lowercase()})" else "") + ". It must look like a professional published volume and stay readable as a small thumbnail.")
            appendLine()
            appendLine("STORY")
            if (summary.isNotBlank()) appendLine("Summary: $summary")
            if (idea.isNotBlank()) appendLine("Scene requested by the reader, follow it closely: ${idea.trim()}")
            appendLine("Before drawing, choose the single most telling moment or situation in this " + (if (idea.isNotBlank()) "scene" else if (summary.isNotBlank()) "summary" else "premise") +
                " and show that, concretely, through what the character is doing, holding or facing. Everything visible must come from the story: do not add an enemy, a looming figure, eyes in the sky, floating symbols or mysterious objects that are not in it.")
            appendLine()
            appendLine("CHARACTERS")
            if (cast.isEmpty()) appendLine("The protagonist, designed to match the story and the official look of the $fandom universe.")
            cast.forEachIndexed { i, n -> appendLine((if (i == 0) "Main: " else "With: ") + who(n) + ".") }
            appendLine("Keep each face on-model and at the right age, eyes sharp and symmetrical, natural proportions, five fingers on each hand. Clothing has real folds and weight. Give the main character a specific expression, not a neutral stare: $mood.")
            appendLine()
            appendLine("COMPOSITION")
            appendLine(when (layout) {
                Layout.PORTRAIT -> "Waist-up three-quarter portrait, slightly low camera, main character filling about two thirds of the height, eyes on the upper third line, looking toward the viewer. One hand is visible and does something meaningful for the story."
                Layout.ACTION -> "Full-body action shot on a strong diagonal, wide-angle lens close to the ground, foreshortened limb toward the viewer, power or technique clearly in use, cloth and hair following the movement, debris and dust only where the action causes them."
                Layout.DUO -> "Two figures from the knees up, close together and overlapping, turned toward each other but not mirrored; their body language must show exactly what links them in the story. The main character is slightly closer to the viewer."
                Layout.GROUP -> "Pyramid composition: the main character in front and largest, the others staggered behind at different heights, each with a distinct silhouette, pose and expression; no one repeated, no extra people."
                Layout.SCENE -> "Epic wide view of the location with a clear foreground, middle ground and background; the main character is small but unmistakable on the lower third, lit so the eye finds them first."
            })
            appendLine("One clear focal point, simple readable silhouette, " + (if (title) "calm area in the top quarter for the title." else "calm uncluttered area in the top quarter, left empty of important details."))
            appendLine()
            appendLine("SETTING")
            appendLine("A specific, recognizable place that fits the chosen moment" + (w?.let { " (for instance ${it.places}; prefer whatever the summary mentions)" } ?: " in the $fandom universe") +
                ". Accurate architecture and vegetation, a natural sky with believable weather, objects that show people live there. Background slightly softer than the figure.")
            if (f.crossover || f.fandoms.size > 1) appendLine("This is a crossover: the place belongs to one world and the main character clearly comes from the other; unify them with the same light and rendering.")
            appendLine()
            appendLine("LIGHT AND COLOR")
            appendLine("Light: $light. Coherent shadows from a single main light. Palette: ${w?.palette ?: "three dominant colors chosen from the main character's outfit, one contrasting accent"}, controlled saturation, clear separation between figure and background.")
            appendLine()
            appendLine("RENDERING")
            appendLine("Style: $style. Fine detail concentrated on the face, hands and outfit, broader brushwork toward the edges. No plastic skin, no generic AI glow, no lens flare, no random particles.")
            appendLine()
            if (title) {
                appendLine("TITLE")
                appendLine("Write the title once, at the top, centered, on ${if (f.title.length > 22) "two or three balanced lines" else "one line"}: \"${f.title}\"")
                appendLine("Spell it exactly like this, letter by letter, same punctuation. Elegant display lettering suited to the genre, high contrast with the background, never touching the character's face. No other text at all: no author, tagline, logo, signature or watermark.")
            } else {
                appendLine("TEXT")
                appendLine("No text of any kind: no title, letters, logo, signature or watermark.")
            }
            appendLine()
            append("FINAL CHECK before delivering: right characters and outfits, correct hands and eyes, no duplicated person, nothing in the picture that the story does not justify" + (if (title) ", title spelled correctly." else ", no text."))
        }
    }
}
