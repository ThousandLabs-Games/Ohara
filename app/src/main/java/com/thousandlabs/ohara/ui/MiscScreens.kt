package com.thousandlabs.ohara.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.thousandlabs.ohara.data.Library
import com.thousandlabs.ohara.data.Prefs
import com.thousandlabs.ohara.data.ReadingLog
import com.thousandlabs.ohara.data.Shelves
import com.thousandlabs.ohara.discover.HiddenLog
import com.thousandlabs.ohara.discover.JunkFilter
import com.thousandlabs.ohara.privacy.AdBlocker
import java.util.Calendar

// ---------- Dossier « Masquées » ----------

@Composable
fun HiddenScreen() {
    val pv by Prefs.version.collectAsState()
    @Suppress("UNUSED_EXPRESSION") pv
    var refresh by remember { mutableIntStateOf(0) }
    var reason by remember { mutableStateOf<JunkFilter.Reason?>(null) }
    val entries = remember(refresh, pv) { HiddenLog.list() }
    val shown = if (reason == null) entries else entries.filter { it.reason == reason }
    Scaffold(topBar = {
        BackTopBar("Masquées", "Écartées par le filtre anti-déchets") {
            if (entries.isNotEmpty()) TextButton(onClick = { HiddenLog.clear(); refresh++ }) { Text("Vider") }
        }
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = ListPadding) {
            item {
                NoteCard("Les dernières fics écartées des recherches et propositions, avec la raison. « Toujours afficher » les met sur la liste blanche : elles ne seront plus jamais filtrées.")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = reason == null, onClick = { reason = null }, label = { Text("Toutes  ${entries.size}") })
                    JunkFilter.Reason.entries.forEach { r ->
                        val n = entries.count { it.reason == r }
                        if (n > 0) FilterChip(selected = reason == r, onClick = { reason = if (reason == r) null else r }, label = { Text("${r.label}  $n") })
                    }
                }
            }
            if (shown.isEmpty()) item { EmptyState(Icons.Outlined.VisibilityOff, "Rien de masqué", "Les fics écartées apparaîtront ici.") }
            items(shown, key = { it.fic.id }) { e ->
                FicRow(e.fic, why = "Masquée : ${e.reason.label}" + if (e.detail.isNotBlank()) " (${e.detail})" else "", trailing = {
                    IconButton(onClick = { JunkFilter.alwaysShow(e.fic); refresh++; Toast.show("« ${e.fic.title} » sera toujours affichée.") }) {
                        Icon(Icons.Outlined.Visibility, "Toujours afficher", tint = MaterialTheme.colorScheme.primary)
                    }
                }) { Nav.push(Screen.FicDetail(e.fic.id, e.fic)) }
                Divider()
            }
            val white = JunkFilter.whitelistEntries()
            if (white.isNotEmpty()) {
                item { SectionTitle("Liste blanche (${white.size})") }
                items(white, key = { "w" + it.first }) { (id, title) ->
                    SettingRow(title, "Toujours affichée", Icons.Outlined.Visibility) {
                        IconButton(onClick = { JunkFilter.unWhitelist(id); refresh++ }) { Icon(Icons.Outlined.Close, "Retirer de la liste blanche") }
                    }
                }
            }
        }
    }
}

// ---------- Guide « Comment faire » ----------

private val GUIDE = listOf(
    "Naviguer" to "Ohara s'ouvre sur le navigateur. La barre du haut sert à taper une adresse ou une recherche ; la barre du bas : page précédente, page suivante, accueil, onglets (le chiffre), bibliothèque et menu. Les pages s'affichent comme sur le téléphone ; menu › « Version ordinateur » pour passer en version ordinateur sur un onglet.",
    "Onglets et groupes" to "Touchez le carré chiffré en bas : chaque onglet montre un aperçu de sa page et l'icône du site. Les onglets d'une même fic (ou d'un même site) sont réunis en groupe : touchez l'en-tête pour le replier, la croix pour fermer tout le groupe. Le bouton en haut à droite active ou coupe les groupes. Cherchez un onglet par son titre, ouvrez-en un nouveau avec le bouton du bas. Les onglets sont gardés quand vous fermez l'appli.",
    "Onglets privés" to "Menu › « Onglet privé », ou « Privés » dans la liste des onglets. Les barres deviennent sombres. Rien n'est gardé : ni historique, ni lecture comptée pour la bibliothèque, ni page en cache, et ces onglets ne sont pas rouverts au prochain lancement. Leurs cookies sont séparés et effacés quand vous fermez le dernier onglet privé (sur les téléphones dont le composant WebView est trop ancien, les cookies restent communs).",
    "Favoris" to "Menu › « Ajouter aux favoris » : nommez la page et choisissez un dossier, ou créez-en un. Les favoris s'affichent sur la page d'accueil ; menu › « Favoris » pour tous les voir, les chercher, les déplacer d'un dossier à l'autre (crayon) ou les retirer. Supprimer un dossier remet ses favoris dans « Favoris ».",
    "Recherche en touchant un mot" to "Faites un appui long sur un mot ou un nom (un personnage, un lieu, une technique) : un panneau de recherche s'ouvre en bas de l'écran, sans quitter le chapitre. Il affiche les résultats de Google, en quatre onglets : « Tout » (infos, articles), « Images » (photos), « Wiki » (pages des wikis Fandom) et « Définition » (pour un à trois mots). Sur une fic de la bibliothèque, « Avec le fandom » ajoute le nom du fandom à la recherche pour éviter les homonymes ; touchez-le pour le retirer. Panneau ouvert, étendez la sélection avec ses poignées, jusqu'à une phrase entière ou un paragraphe : la recherche suit. À partir de quatre mots, « Phrase exacte » cherche la phrase mot pour mot, entre guillemets, sans le fandom, pour retrouver d'où vient une réplique ou une citation. Sur une page traduite, « Texte anglais d'origine » cherche la phrase telle qu'elle est écrite en anglais (proposé quand la sélection couvre presque toute la ligne). Touchez le texte cherché, ou le crayon, pour le modifier avant de relancer ; « Revenir à la sélection » annule la modification. Tirez la poignée vers le haut pour agrandir le panneau, vers le bas pour le fermer, ou touchez-la pour passer de la taille réduite à la grande taille. Touchez la page, ou la croix, pour le fermer. Un lien de résultat s'ouvre dans un nouvel onglet ; la flèche en haut du panneau ouvre toute la recherche dans un onglet. L'icône à l'œil barré ramène la barre « Masquer » pour la même sélection ; sans panneau ouvert, une sélection longue fait apparaître la barre « Masquer », qui propose « Rechercher ». Réglages › Lecture › Autres fonctions des pages, ou menu › « Réglages de ce site », pour le couper partout ou sur un site seulement.",
    "Appui long sur un lien" to "Touchez un lien longuement : ouvrir dans un nouvel onglet, en arrière-plan ou en privé, ajouter la fic à la bibliothèque ou la télécharger sans l'ouvrir, l'ajouter aux favoris, copier ou partager le lien.",
    "Statistiques de lecture" to "Menu de la bibliothèque › « Statistiques de lecture », ou Réglages. Le temps est compté quand vous lisez un chapitre dans l'onglet affiché : les pauses sans toucher l'écran comptent, mais plus rien après 2 min 30 sans faire défiler, appli en arrière-plan ou écran éteint. Un chapitre compte comme lu à 60 % parcourus, une seule fois. Choisissez la période (7 jours, 30 jours, 12 mois) et la mesure (temps, mots, chapitres) ; touchez une barre pour voir son détail. Les onglets privés ne comptent jamais. La corbeille en haut remet le journal à zéro sans toucher aux fics.",
    "Rechercher dans les chapitres" to "Menu de la bibliothèque › « Rechercher dans les chapitres », menu d'une fiche › « Rechercher dans cette fic », ou menu du navigateur › « Rechercher dans mes fics ». Tapez une phrase, une réplique ou un nom puis validez : Ohara cherche dans tous les chapitres gardés sur le téléphone, sans connexion. Les majuscules, les accents et les apostrophes n'ont pas d'importance. Touchez un résultat : le chapitre s'ouvre et le passage est surligné (flèches pour passer d'un passage à l'autre). La recherche se fait dans le texte d'origine : si la traduction est activée, le passage peut ne pas être surligné dans la page traduite.",
    "Filtre de nuit" to "Réglages › Lecture › Filtre de nuit : coupé, le soir (de 21 h à 6 h par défaut, heures réglables) ou toujours ; réglez la chaleur de la teinte et la pénombre. Menu du navigateur › « Filtre de nuit » pour l'allumer ou l'éteindre jusqu'au lendemain matin, sans changer le réglage. Le filtre couvre tout l'écran d'Ohara et laisse passer les gestes.",
    "Bilan du mois" to "Statistiques › « Bilan du mois » : temps de lecture et comparaison avec le mois précédent, mots, chapitres, jours de lecture, moyenne, meilleur jour, vitesse, fic et fandoms du mois. Les flèches passent d'un mois à l'autre. Les sept premiers jours du mois, l'écran s'ouvre sur le mois qui vient de finir, et Ohara vous prévient une fois qu'il est prêt.",
    "Ranger le menu du navigateur" to "Ouvrez le menu (en bas à droite du navigateur), puis touchez le crayon en haut. Touchez un bouton pour le choisir (il est entouré), puis utilisez les flèches : monter, à gauche, à droite, descendre. « Masquer » le retire du menu (il reste visible en gris pendant le rangement, « Afficher » le remet). « Ordre d'origine » remet le menu comme au départ. « Terminé » pour finir. Les boutons propres aux pages de fic ou au mode lecture apparaissent en gris pendant le rangement, et seulement là où ils servent ensuite. Le menu défile si tous les boutons ne tiennent pas à l'écran.",
    "Lire en plein écran" to "Quand vous descendez dans une page, les barres d'Ohara et la bande du téléphone (heure, réseau, batterie) disparaissent : le chapitre prend tout l'écran. Remontez un peu pour tout faire revenir, ou glissez le doigt depuis le bord du haut pour voir l'heure un instant. Réglages › Lecture › « Plein écran en lisant » pour désactiver.",
    "Passer au chapitre suivant en glissant" to "Arrivé tout en bas d'un chapitre, continuez à faire défiler vers le bas et gardez le doigt sur l'écran : une jauge se remplit en une seconde, puis le chapitre suivant s'ouvre. Tout en haut, continuez vers le haut pour revenir au chapitre précédent. Lâchez avant la fin de la jauge pour annuler. Fonctionne sur FanFiction.net, SpaceBattles, WebNovel et dans les chapitres téléchargés ; Réglages › Lecture pour le couper.",
    "Changer de thème" to "Réglages › Apparence › « Thèmes » : dix thèmes complets, cinq clairs (Ohara, Stèle, Parchemin, Corail, Lagon) et cinq sombres (Nuit, Sous-bois, Aurore, Or, Encre au fond noir). Touchez une carte : le fond, les cartes, les textes et les boutons changent aussitôt. « Suivre le mode sombre du téléphone » passe tout seul au thème de nuit de votre choix. Le mode lecture garde son propre thème, réglé dans « Affichage de lecture ».",
    "Changer le style des fics importées" to "Ouvrez un chapitre, puis menu › « Style de page » : FanFiction.net, WebNovel ou SpaceBattles. Le choix vaut pour toutes les fics importées, sauf si vous activez « Seulement pour cette fic ». Le style général se règle aussi dans Réglages › Lecture. En style WebNovel, touchez le texte pour régler la taille, la police et le fond ou ouvrir le sommaire ; après six chapitres enchaînés, un bouton ouvre la suite sur une nouvelle page. Le mode lecture, s'il est actif, remplace le style.",
    "Mode lecture" to "Menu › « Mode lecture » : la page ne garde que le texte du chapitre, avec des boutons Précédent et Suivant. Menu › « Affichage de lecture » pour choisir le thème (clair, sépia, sombre, noir), la police, la taille, l'interligne, les marges et le texte justifié. Il peut s'appliquer à tous les chapitres d'office (Réglages › Lecture). La traduction et le masquage continuent de fonctionner.",
    "La bibliothèque se remplit toute seule" to "Lisez une fic dans le navigateur : dès que vous en avez lu 10 000 mots (réglable), elle entre dans la bibliothèque, étagère « En cours ». Un chapitre compte comme lu quand vous en avez parcouru 60 %. Sous la barre d'adresse, une ligne indique où vous en êtes. Pour l'ajouter tout de suite : menu › « Ajouter à la bibliothèque ».",
    "Reprendre là où vous vous êtes arrêté" to "Dans la bibliothèque, ou dans « Reprendre la lecture » sur la page d'accueil, touchez une fic : elle s'ouvre exactement à la dernière page lue. Le bouton « i » ouvre sa fiche (étagères, note, commentaire, personnages, chapitres, exports).",
    "Retrouver l'endroit exact du chapitre" to "Ohara retient où vous en êtes dans chaque chapitre : au milieu, ou tout en bas si vous l'aviez fini. Quittez l'appli, revenez plus tard (même si le téléphone l'a fermée entre-temps), rouvrez la fic depuis la bibliothèque ou revenez sur son onglet : le chapitre se replace à cet endroit au lieu de repartir du haut. Cela marche en ligne, dans les chapitres téléchargés et dans les fics importées, et reste juste avec le mode lecture, la traduction ou une autre taille de texte. Le moindre geste pendant le replacement l'arrête. Les onglets privés ne retiennent rien. Les onglets de chapitres téléchargés sont désormais rouverts eux aussi au lancement. Réglages › Lecture › « Reprendre à la position de lecture » pour le couper.",
    "Défilement automatique" to "Menu › « Défilement automatique » : la page défile toute seule. Posez le doigt pour une pause, lâchez pour reprendre ; il continue de chapitre en chapitre. Menu › « Vitesse » change la vitesse (cinq niveaux, mémorisée).",
    "« Précédemment »" to "Si vous rouvrez une fic laissée depuis plus de 7 jours, Ohara affiche les phrases clés des deux derniers chapitres lus, pour vous remettre dans l'histoire. C'est un résumé automatique fait sur le téléphone, à partir des chapitres gardés : il choisit des phrases du texte, il ne les réécrit pas. Traduit si la traduction est activée. Disponible aussi sur la fiche de la fic et dans le menu du navigateur ; délai et activation dans Réglages › Lecture.",
    "Collections automatiques" to "En haut de la bibliothèque, des collections se forment toutes seules : mises à jour ce mois-ci, actives et prometteuses, presque à jour, à rattraper, très longues, pour une soirée, en pause depuis un an, pas rouvertes depuis longtemps, crossovers, et par fandom ou fandom et type (self-insert, isekai…). Les fics en cours y ont toute leur place. Touchez-en une pour n'afficher qu'elle ; la croix pour revenir à tout.",
    "Rechercher un nom en le touchant" to "Appui long sur un mot ou un nom : un panneau de recherche s'ouvre en bas, sans quitter le chapitre (infos, onglet Images). Pour un nom en plusieurs mots, un seul appui suffit : sur « Captain », la sélection prend aussi « America » ; sur « Peter », elle prend « Peter Parker ». Si vous ne vouliez qu'un mot, réduisez la sélection avec ses poignées : elle ne s'étend plus. Pour chercher une phrase (savoir d'où elle vient), étendez la sélection avec les poignées une fois le panneau ouvert, ou sélectionnez-la puis « Rechercher » : elle est cherchée mot pour mot (« Phrase exacte »), en anglais d'origine si la page est traduite. Touchez le texte cherché pour le corriger. Le panneau se tire vers le haut pour l'agrandir, vers le bas pour le fermer.",
    "Masquer une phrase ou un passage" to "Appui long sur une phrase, puis « Masquer » : seule cette phrase (ou sa ligne, si elle est courte) disparaît, tout de suite et dans les chapitres suivants. Juste après, « Annuler » la fait revenir. Plus tard : menu › « Passages masqués » pour réafficher un passage (ou tout afficher sur la page), ou Réglages › Passages masqués pour supprimer une règle. Choisissez la portée : cette fic, cet auteur, ou partout. La règle reconnaît le passage même si un nombre ou quelques mots changent. Les promos (Patreon, Discord, chapitres d'avance…), les notes d'auteur et l'annonce du prochain chapitre (« Chapter 51: titre » en fin de chapitre, qui peut spoiler) sont masquées d'office. Tout se gère dans Réglages › Passages masqués.",
    "Masquer un élément d'un site" to "Menu › « Masquer un élément » : touchez une bannière ou un encart gênant, « Agrandir » si besoin, puis « Masquer ». Il reste masqué sur tout le site. Si vous touchez le texte du chapitre, seul ce passage est masqué, comme une phrase : le texte ne peut jamais disparaître en entier. Menu › « Passages masqués » pour réafficher un élément.",
    "Réglages par site" to "Menu › « Réglages de ce site » : coupez sur ce site seulement le glissement d'un chapitre à l'autre, les barres qui se cachent, le mode lecture d'office, le masquage, la barre « Masquer », le menu des liens ou la traduction. Les réglages généraux sont dans Réglages › Lecture. Sur WebNovel, le glissement est coupé d'office : le site enchaîne déjà les chapitres.",
    "Traduire" to "Touchez l'icône de traduction à côté de l'adresse : la page se traduit en français sur place, en commençant par ce qui est à l'écran, et toutes les pages suivantes aussi jusqu'à ce que vous la touchiez à nouveau. Par défaut, la traduction se fait en ligne : les paragraphes partent entiers, par paquets envoyés en même temps, et le français est bien plus naturel (expressions, ton des dialogues). Sans réseau, Ohara repasse tout seul sur le modèle du téléphone (environ 30 Mo téléchargés une seule fois). Pour que rien ne quitte le téléphone : Réglages › Traduction en français. La page est traduite par phrases entières, même quand un mot est en italique ou en gras : les mots restent à leur place. Les longs paragraphes sont découpés entre deux phrases, les phrases criées en majuscules sont comprises puis rendues en majuscules, et le texte suit la typographie française (guillemets « », espaces avant ! et ?). L'italique, le gras (même combinés), le souligné et le barré sont remis autour des bons mots, y compris quand le français change l'ordre de la phrase ; si le passage ne peut pas être retrouvé avec certitude, il reste en texte simple. Une phrase oubliée au milieu d'un paragraphe, ou un passage en italique ou en gras laissé en anglais, est repéré et retraduit ; seuls les noms, les techniques et les expressions que vous gardez restent tels quels. Si le service en ligne ne répond pas, le téléphone traduit en attendant et les paragraphes sont refaits en ligne tout seuls dès qu'il répond de nouveau ; les paragraphes traduits sont gardés sur le téléphone, donc un chapitre déjà lu se réaffiche tout de suite, même sans connexion. Les noms propres de One Piece, Naruto, My Hero Academia, Marvel et One Punch Man restent tels quels (voir « Noms à ne pas traduire »).",
    "Traduction littéraire" to "Réglages › Traduction en français › « Traduction littéraire ». Avec une clé Google AI Studio, gratuite, à créer une seule fois, une intelligence artificielle reprend la traduction en comprenant la scène : tutoiement, ironie, relations entre personnages. Vos listes s'appliquent aussi : personnages, lieux et techniques (One Piece, Naruto, My Hero Academia et les autres listes actives), vos propres noms, argot et mèmes laissés en version originale. La traduction ordinaire s'affiche d'abord, puis chaque paragraphe est remplacé ; celui que vous êtes en train de lire attend d'être sorti de l'écran. Vous pouvez ajouter vos consignes (« tutoiement entre camarades »). Chaque paragraphe est contrôlé avant l'affichage : nom perdu, nombre changé, phrase ajoutée ou sautée, phrase laissée en anglais, tirets ou guillemets différents de l'original. Un paragraphe refusé est redemandé une fois, puis la traduction ordinaire reste. Ohara utilise d'abord le modèle Gemini le plus soigné, puis le léger quand la limite gratuite du premier est atteinte. Une petite erreur de sens peut encore passer : appui long sur la phrase, puis l'icône de note, pour voir le texte anglais. Si les deux limites sont atteintes, la traduction ordinaire reste, et la version littéraire reprend toute seule après la pause, tant que la page est ouverte. La clé ne quitte pas le téléphone, sauf vers Google, et n'entre pas dans les sauvegardes.",
    "Traduire à l'avance" to "Pendant la lecture, le chapitre suivant est traduit s'il est déjà sur le téléphone : il s'ouvre directement en français. Pour en préparer davantage, par exemple avant un trajet sans réseau : fiche de la fic › « Traduire à l'avance » (jusqu'à 60 chapitres, Ohara ouverte).",
    "Argot, mèmes et langage d'internet" to "Réglages › Traduction en français › « Comprendre l'argot et le langage d'internet » (activé d'office). Avant la traduction, Ohara remplace les expressions d'internet par leur sens : « lol » devient un rire, « no cap » devient « sans mentir », « sus » devient « louche », « skill issue » devient « c'est ton manque de niveau », « OOC » devient « hors personnage », « A/N » devient « note de l'auteur ». Il tient compte du contexte : « salty » ne change que pour une personne (« so salty about it »), pas pour une soupe, et « lit » seulement dans « it's lit », pas dans « she lit a candle ». Les mots étirés (« Sooooo », « Noooo ») sont ramenés à leur forme normale. Coupez l'interrupteur pour une traduction brute.",
    "Garder l'argot en version originale" to "Réglages › Traduction en français › « Garder l'argot et les mèmes en version originale » (coupé d'office). Une fois activé, « skill issue », « womp womp », « rizz », « no cap », « bruh », « touch grass », « lol »… restent en anglais au milieu de la phrase française, au lieu d'être remplacés par leur sens. Seules ces expressions sont concernées : le reste de la phrase est traduit normalement, et les autres règles (« OOC », « A/N », mots étirés) continuent de s'appliquer. « Voir la liste intégrée » montre les expressions prévues ; ajoutez les vôtres dans le champ en dessous, retirez-les avec la corbeille.",
    "Lire une fic importée" to "Une fic reçue sous forme de fichier Ohara (par exemple une fic écrite pour vous) : le plus simple est de toucher le fichier (ou « Partager » › Ohara) : il s'ouvre dans Ohara et se fusionne tout seul. Sinon, Réglages › Sauvegarde et restauration › Restaurer, choisissez le fichier, puis « Fusionner » (jamais « Remplacer », qui effacerait votre bibliothèque). Elle apparaît dans la Bibliothèque avec sa fiche complète (classement, genres, personnages, mots, résumé, liste des chapitres), comme une fic de FanFiction.net. Ses chapitres sont sur le téléphone mais s'ouvrent comme une page d'un site, avec un en-tête comme sur FanFiction.net et toutes les fonctions habituelles : mode lecture, glissement d'un chapitre à l'autre, rechargement, suivi de lecture, traduction, surlignage. Ohara ne cherche pas de nouveaux chapitres pour elle : une suite arrive par un nouveau fichier, à restaurer de la même façon. Ce fichier peut ne contenir que les nouveaux chapitres : en « Fusionner », ils s'ajoutent à la suite de ceux que vous avez déjà, sans rien effacer ni toucher à votre progression.",
    "Noms à ne pas traduire" to "Pendant la traduction, les personnages, lieux, techniques et titres restent écrits comme en anglais, univers par univers : One Piece, Naruto, My Hero Academia, Marvel et One Punch Man. « Drum Island » ne devient pas « l'île des tambours », « Usopp » reste « Usopp », « Spider-Man », « Rogue », « S.H.I.E.L.D. », « Saitama » ou « Genos » restent tels quels, « Kakashi-sensei » et « Law-ya » gardent leur suffixe. Les termes propres à l'univers prennent leur nom officiel en français : « Devil Fruit » devient « Fruit du démon », « Whitebeard » « Barbe Blanche », « Infinity Stones » « Pierres d'Infinité », « Winter Soldier » « Soldat de l'Hiver », « Hero Association » « Association des Héros », « S-Class » « Classe S », « Dragon-level » « niveau Dragon » (option à couper dans les réglages). Les fruits (« … no Mi »), les attaques « Gomu Gomu no … », les techniques « … no Jutsu » et les villes de One Punch Man (« Z-City ») sont reconnus d'office. Réglages › Noms à ne pas traduire : chaque univers a son propre interrupteur, pour couper ceux que vous ne lisez pas ; voyez tous les noms, ajoutez les vôtres. Pour ajouter un nom depuis une page : coupez la traduction, faites un appui long sur le nom en anglais, puis « Ne pas traduire » ; la page se retraduit aussitôt.",
    "Chapitres gardés et lecture sans connexion" to "Chaque chapitre que vous lisez d'une fic de la bibliothèque est gardé sur le téléphone. Menu › « Télécharger la fic » (ou le bouton de la fiche) récupère tous les chapitres. Menu › « Téléchargements » : les fics gardées s'ouvrent comme des pages, avec Précédent et Suivant, même sans connexion.",
    "Rechercher une fic précise" to "Menu › « Découvrir » › Recherche : site, fandom, personnages, type (self-insert, crossover, AU, fix-it, isekai, time travel, System, transmigration, OC), longueur, chapitres, statut, dates et tri. Une touche sur un type l'inclut, deux touches l'excluent. « Pour vous » propose des fics proches de vos lectures, « Nouveautés » les nouvelles fics de vos fandoms.",
    "Le score « Prometteuse »" to "Il compare l'intérêt des lecteurs (favoris, abonnés, vues, réponses) à l'âge et à la longueur de la fic, tient compte de l'activité récente et repère les jeunes fics qui démarrent fort. Tous les critères sont détaillés et réglables dans Réglages › Score « Prometteuse » ; sur la fiche d'une fic, touchez la ligne du score pour voir le calcul.",
    "Le filtre anti-déchets" to "Toujours actif sur les recherches et propositions : pas de harem ni de fics « react », pas de fics chinoises récentes (l'année se règle), System et transmigration seulement quand elles sont bonnes. Depuis une fiche : « Masquer ce genre », « Bloquer l'auteur » ou « Auteur de confiance ». Tout ce qui est écarté va dans « Masquées ».",
    "Rangement automatique de la bibliothèque" to "La bibliothèque a quatre étagères qui se remplissent toutes seules. « En cours » : toute fic commencée dont il reste des chapitres à lire ou à attendre ; elle y est séparée en nouveaux chapitres, pleine lecture et à jour. « Terminées » : histoire terminée et lue jusqu'au bout. « Abandonnées » : abandonnée par l'auteur, ou à jour et sans nouveau chapitre depuis deux ans (délai réglable dans « Trier et filtrer ») ; elle revient seule dans « En cours » si l'auteur reprend. « À lire » : jamais ouverte. Pour décider vous-même : fiche de la fic › « Étagère de lecture », ou appui long dans la bibliothèque pour plusieurs fics ; « Automatique » annule votre choix.",
    "Mes étagères, notes et tri" to "Le bouton des réglettes, en haut de la bibliothèque, réunit l'affichage (liste ou couvertures), le tri, les filtres (nouveautés, sur le téléphone, par site) et vos étagères libres : Favoris, Pour Claude et celles que vous créez. Sur la fiche d'une fic : note sur 10, commentaire, raison d'abandon et fiches personnages.",
    "Marquer une histoire comme terminée" to "Fiche de la fic › « Statut de l'histoire » : En cours, Terminée, En pause ou Abandonnée par l'auteur. Pour une fic d'un site, le statut choisi à la main n'est plus remplacé par les vérifications (« Suivre le statut du site » pour y revenir). Pour une fic importée, le statut se choisit ici ou arrive avec le fichier. L'étagère de lecture suit d'elle-même. Pour plusieurs fics d'un coup : appui long dans la bibliothèque, bouton de rangement › « L'histoire est terminée ».",
    "Couvertures" to "Chaque fic a une couverture automatique aux couleurs de son fandom, avec le titre et l'auteur. Pour la changer : fiche de la fic › touchez la couverture › « Choisir une image » (galerie) ou « Coller l'image copiée » (image copiée dans Gemini, la galerie ou une autre appli par appui long › Copier), puis déplacez et agrandissez l'image à deux doigts dans le cadre au format livre, et « Valider ». « Couverture automatique » remet celle d'origine. Pour créer une image : choisissez un cadrage (Portrait, Action, Duo, Équipe, Décor), décrivez au besoin la scène voulue, puis « Copier la description » : une commande complète en anglais (histoire, apparence exacte des personnages, composition, lieu, lumière, couleurs, rendu, titre) à coller dans Gemini ou ChatGPT. Le décor et l'action viennent du résumé, rien d'inventé. Si l'image est presque bonne, demandez une seule correction à la fois dans la même conversation (par exemple « Fix the spelling of the title, keep everything else identical »). Copiez ensuite l'image et collez-la ici. Les couvertures suivent la fic dans les sauvegardes, et une fic importée peut arriver avec la sienne. Bibliothèque › « Trier et filtrer » pour voir les fics en couvertures (trois par ligne) plutôt qu'en liste.",
    "Nouveaux chapitres" to "Ohara vérifie chaque jour vos fics et vous prévient. Un point sur l'icône de bibliothèque signale des nouveautés. Les badges indiquent les nouveaux chapitres, les fics terminées, inactives ou supprimées du site.",
    "Envoyer une fic à Claude" to "Fiche de la fic ou menu du navigateur › « Envoyer à Claude ». Choisissez la forme : « Économe » (mémoire de la fic, une ligne de repère par ancien chapitre, derniers chapitres en entier), « Nouveaux chapitres » (seulement ce que Claude n'a pas encore), « Extraits de style » (six passages pour imiter un ton), « Mes remarques » (aucun chapitre) ou « Texte complet ». L'estimation en tokens s'affiche avec l'économie par rapport au texte complet. Choisissez ensuite une consigne et modifiez-la au besoin. Les chapitres déjà sur le téléphone sont préparés à l'avance : l'envoi part tout de suite ; s'il en manque, vous pouvez les télécharger ou envoyer sans eux. Si vous quittez Ohara pendant un téléchargement, une notification vous ramène à Claude. « Réponse directe » demande le résultat seul, sans récapitulatif.",
    "L'Atelier : écrire avec Claude" to "Menu › « Atelier ». En lisant, appui long sur une phrase › « Noter » : votre remarque est rattachée au passage exact (en anglais d'origine, même sur une page traduite). Menu › « Noter une envie » garde une idée pour la suite. Dans l'Atelier, « Demander la suite » réunit tout en un message court, sans aucun chapitre, à coller dans la conversation où la fic s'écrit ; « Corriger » n'envoie que les passages annotés. Ce qui est parti n'est pas renvoyé la fois suivante.",
    "La mémoire d'une fic" to "Atelier › « Mémoire de l'histoire » › « La demander » : Claude écrit un résumé dense (personnages, événements, fils ouverts, style). Copiez sa réponse, revenez dans l'Atelier et touchez « Coller ». Elle remplace ensuite le texte de tous les anciens chapitres dans les envois économes : une nouvelle conversation démarre avec très peu de tokens. « La mettre à jour » n'envoie que les chapitres parus depuis.",
    "Rechercher dans la page, partager" to "Menu › « Rechercher dans la page » pour trouver un mot dans un chapitre ; menu › « Partager » pour envoyer le lien.",
    "Historique" to "Désactivé par défaut. Réglages › Historique (ou menu › Historique) pour l'activer : pages, recherches et fics ouvertes, retrouvées par jour, par type ou par mot. La barre d'adresse propose aussi les pages déjà visitées.",
    "Sites FanFiction.net et WebNovel" to "Si un site demande « Je ne suis pas un robot », cochez la case : c'est lui qui vérifie. Si un site affiche une erreur 504 ou semblable, son serveur ne répond pas : « Réessayer » un peu plus tard.",
    "Navigation libre" to "Le navigateur est limité aux sites de fics. Pour tous les sites : Réglages › touchez sept fois la ligne de version, puis Réglages › Navigation libre, avec un moteur de recherche respectueux de la vie privée.",
    "Sauvegarder la bibliothèque" to "Réglages › Sauvegarde : un seul fichier contient tout. Pour changer de téléphone, copiez ce fichier puis « Restaurer » sur le nouveau.",
    "Changer l'icône de l'appli" to "Réglages › Apparence › Icône de l'appli : « Automatique selon l'heure » (arbre le matin, stèle l'après-midi, bibliothèque le soir, île la nuit) ou une seule icône fixe. L'icône change toute seule à l'heure de chaque tranche (6 h, 12 h, 18 h, 21 h), sans ouvrir Ohara, y compris après un redémarrage du téléphone. Si Ohara est restée ouverte en arrière-plan, le changement attend la prochaine extinction de l'écran (ou 10 minutes sans y revenir), jamais pendant la lecture ni un téléchargement ; vos onglets et votre position de lecture sont retrouvés à la réouverture. « Appliquer maintenant » le fait tout de suite. Sur un téléphone Tecno, touchez « Autoriser en arrière-plan » dans cette section, activez le démarrage automatique d'Ohara dans Phone Master et évitez de la « nettoyer » : sinon le téléphone bloque ses réveils.",
    "Verrouiller l'appli et mettre à jour" to "Réglages › Bloqueur et anti-pistage › Verrouiller Ohara par empreinte. Réglages › Mises à jour › « Télécharger et installer » pour la dernière version publiée sur GitHub."
)

@Composable
fun GuideScreen() {
    var open by remember { mutableStateOf(setOf<Int>()) }
    Scaffold(topBar = { BackTopBar("Comment faire") }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = ListPadding) {
            items(GUIDE.size) { i ->
                val (q, a) = GUIDE[i]
                val isOpen = i in open
                Column(Modifier.fillMaxWidth().clickable { open = if (isOpen) open - i else open + i }.padding(horizontal = 16.dp, vertical = 14.dp).animateContentSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(q, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Icon(if (isOpen) Icons.Outlined.ExpandMore else Icons.AutoMirrored.Outlined.KeyboardArrowRight, null,
                            tint = MaterialTheme.colorScheme.outline, modifier = Modifier.rotate(0f))
                    }
                    if (isOpen) { Spacer(Modifier.height(8.dp)); Text(a, style = MaterialTheme.typography.bodyMedium) }
                }
                Divider()
            }
        }
    }
}

// ---------- Nouveautés de l'appli ----------

private val VERSIONS = listOf(
    "Traduction plus soignée, sans phrases oubliées — 31 décembre 2026" to listOf(
        "Une phrase laissée en anglais au milieu d'un paragraphe est repérée et retraduite, dans la traduction ordinaire comme dans la littéraire.",
        "Traduction littéraire : le modèle Gemini le plus soigné est utilisé d'abord, et le léger prend le relais quand sa limite gratuite est atteinte.",
        "De plus longs passages sont envoyés à la fois, pour mieux garder le fil de la scène et user moins vite la limite.",
        "Un paragraphe refusé par les contrôles est redemandé une fois avec l'erreur à corriger : moins de mélange entre les deux traductions.",
        "Après une pause (limite gratuite ou réseau), la traduction littéraire reprend toute seule là où elle s'était arrêtée.",
        "Les traductions gardées sont refaites à la prochaine ouverture d'un chapitre, avec une connexion."
    ),
    "Mots en italique enfin traduits — 30 décembre 2026" to listOf(
        "Les mots en italique, en gras ou soulignés que le traducteur laissait parfois en anglais sont repérés : la phrase est retraduite, puis le style est remis autour des mots français.",
        "Même contrôle pour la traduction par Gemini : si un passage reste en anglais sans raison, la traduction ordinaire est gardée.",
        "Un mot dont une partie seulement est en italique est maintenant traduit en entier.",
        "Les noms, techniques et expressions de vos listes restent tels quels, même en italique.",
        "Les traductions gardées sont refaites à la prochaine ouverture d'un chapitre, avec une connexion."
    ),
    "Trois styles de page — 24 décembre 2026" to listOf(
        "Vos fics importées peuvent s'afficher façon FanFiction.net, WebNovel ou SpaceBattles : menu › « Style de page ». Le texte et votre place ne changent pas.",
        "WebNovel : couverture, résumé et sommaire au début, chapitres qui s'enchaînent en descendant, réglages du texte en touchant la page.",
        "SpaceBattles : un message par chapitre, avec la liste des threadmarks.",
        "FanFiction.net : liste déroulante pour aller directement à un chapitre."
    ),
    "Lecture sans tremblement — 24 décembre 2026" to listOf(
        "Corrigé : la page tremblait quand les barres apparaissaient ou disparaissaient. Elle ne bouge plus du tout, les barres glissent par-dessus."
    ),
    "Traduction littéraire sous contrôle — 23 décembre 2026" to listOf(
        "La mise en page des chapitres ne bouge plus : aucun tiret, étoile, puce ou parenthèse ajouté, mêmes guillemets, même italique et même gras que dans l'original.",
        "Un paragraphe où un nom manque, où un nombre change ou dont la longueur s'écarte trop de l'original est refusé : la traduction ordinaire reste à sa place.",
        "Personnages, lieux, techniques, vos propres noms, argot et mèmes : les listes à ne pas traduire s'appliquent aussi à la traduction littéraire, et un nom ou une technique de la liste qui manque fait refuser le paragraphe.",
        "Les traductions littéraires déjà gardées sont refaites avec ces contrôles."
    ),
    "Vrai plein écran — 23 décembre 2026" to listOf(
        "En lisant, la bande du téléphone (heure, réseau, batterie) disparaît avec les barres d'Ohara, et revient quand vous remontez."
    ),
    "Dix thèmes et icônes redessinées — 23 décembre 2026" to listOf(
        "Dix thèmes complets à choisir d'un geste dans Réglages › Apparence : cinq clairs et cinq sombres. Le fond, les cartes, les textes et les boutons changent ensemble.",
        "Le mode sombre du téléphone peut lancer le thème de nuit de votre choix.",
        "Les quatre icônes gardent leurs scènes mais sont entièrement redessinées, avec bien plus de détails.",
        "L'heure et la batterie restent lisibles en haut de l'écran, quel que soit le thème."
    ),
    "Grande refonte : bibliothèque, traduction, Atelier — 23 décembre 2026" to listOf(
        "Bibliothèque refaite et rangée toute seule : « En cours », « À lire », « Terminées » et « Abandonnées » suivent vos lectures et le statut de chaque histoire. « En cours » sépare les nouveaux chapitres, les lectures ouvertes et les fics à jour.",
        "Tri, filtres, affichage et étagères réunis dans un seul panneau ; lignes plus claires, avec de grandes couvertures.",
        "Traduction littéraire (clé gratuite à ajouter dans les réglages) : tutoiement, ironie et argot compris, vos consignes respectées.",
        "Traduction à l'avance du chapitre suivant, ou de tous les chapitres téléchargés pour lire sans réseau. Les traductions gardées passent de 9 000 à 24 000 paragraphes.",
        "Envoi à Claude immédiat quand les chapitres sont sur le téléphone, avec cinq formes d'envoi et l'estimation des tokens.",
        "Nouveau : l'Atelier. Passages annotés en lisant, envies pour la suite, mémoire de l'histoire, et des messages courts à la place de chapitres entiers.",
        "Couvertures : description pour générateur d'images entièrement réécrite, cinq cadrages, scène au choix, avec ou sans titre.",
        "Accueil et fiche des fics réorganisés."
    ),
    "Gras et italique gardés à la traduction — 22 décembre 2026" to listOf(
        "Le gras et l'italique ne redeviennent plus du texte simple dès qu'un seul repère se perd : les autres passages du paragraphe gardent leur style, et le passage perdu est recherché dans la phrase française.",
        "Quand le français change l'ordre des mots, chaque passage garde son propre style.",
        "Nouveau : gras et italique combinés, souligné et barré sont gardés, ainsi que les styles que certains sites posent sans les balises habituelles.",
        "Les pensées et les passages entièrement en italique le restent toujours en entier.",
        "Les chapitres déjà traduits sont retraduits à leur prochaine ouverture pour retrouver leur mise en forme (connexion nécessaire pour la meilleure qualité)."
    ),
    "Boutons Précédent et Suivant avec la traduction — 20 décembre 2026" to listOf(
        "Correction : avec la traduction activée, les boutons « Précédent » et « Suivant » des chapitres gardés et du mode lecture se collaient en bas à gauche et menaient tous les deux au chapitre précédent. Ils restent maintenant chacun de leur côté et mènent au bon chapitre.",
        "Sur les sites, deux liens côte à côte (« Previous » et « Next », menus, barres de navigation) sont désormais traduits chacun de leur côté au lieu d'être fusionnés dans le premier."
    ),
    "Icône automatique et noms Marvel et One Punch Man — 14 décembre 2026" to listOf(
        "L'icône change enfin toute seule à chaque tranche horaire : un réveil Android à l'heure pile (même en mode économie), reprogrammé après un redémarrage, une mise à jour ou un changement d'heure. Plus besoin de la changer à la main.",
        "Ohara laissée ouverte en arrière-plan : la nouvelle icône s'affiche à la prochaine extinction de l'écran, ou après 10 minutes sans y revenir. Jamais pendant la lecture ni pendant un téléchargement ; onglets et position de lecture retrouvés à la réouverture.",
        "Réglages › Apparence › « Changement fiable de l'icône » : autorisez Ohara à fonctionner en arrière-plan (indispensable sur les téléphones Tecno, Infinix et itel).",
        "Deux nouvelles listes de noms à ne pas traduire : Marvel (Avengers, Spider-Man, X-Men, Gwen Stacy, Rogue, S.H.I.E.L.D., Wakanda…) et One Punch Man (Saitama, Genos, Tatsumaki, Garou, Z-City…), avec leurs termes en français (Pierres d'Infinité, Association des Héros, Classe S, niveau Dragon…).",
        "Chaque univers (One Piece, Naruto, My Hero Academia, Marvel, One Punch Man) s'active ou se désactive séparément dans Réglages › Noms à ne pas traduire."
    ),
    "Recherche tactile : phrases entières et onglets — 13 décembre 2026" to listOf(
        "Le panneau de recherche suit maintenant la sélection quelle que soit sa longueur : étendez-la avec les poignées jusqu'à une phrase ou un paragraphe, la recherche se met à jour (elle s'arrêtait à environ cinq mots).",
        "« Phrase exacte » : à partir de quatre mots, la phrase est cherchée mot pour mot, sans le fandom, pour retrouver d'où vient une réplique ou une citation. Sur une page traduite, « Texte anglais d'origine » la cherche telle qu'elle est écrite en anglais.",
        "Nouveaux onglets « Wiki » (pages des wikis Fandom) et « Définition » (pour un à trois mots), en plus de « Tout » et « Images ».",
        "Touchez le texte cherché, ou le crayon, pour le modifier avant de relancer la recherche."
    ),
    "Coller une couverture et description détaillée — 11 décembre 2026 (soir)" to listOf(
        "Couverture › « Coller l'image copiée » : une image copiée (appui long › Copier, dans Gemini, la galerie ou une autre appli) se colle directement, sans l'enregistrer d'abord, puis se recadre au format livre.",
        "« Copier une description pour un générateur d'images » donne maintenant une description bien plus complète : personnage principal fidèle à son design officiel, personnages secondaires, symboles tirés du résumé, décor en plusieurs plans, style adapté au fandom (anime, comics ou roman), ambiance selon les genres, titre écrit en haut de l'image et défauts à éviter."
    ),
    "Statut « Terminée » et couvertures — 11 décembre 2026" to listOf(
        "Fiche de la fic › « Statut de la fic » : En cours, Terminée, En pause ou Abandonnée par l'auteur, au choix. Les fics importées (fics écrites pour vous) peuvent enfin passer en « Terminée », et le statut peut aussi arriver avec le fichier.",
        "Un statut choisi à la main n'est plus remplacé par les vérifications du site ; « Suivre le statut du site » pour revenir en arrière.",
        "Une fic terminée lue jusqu'au dernier chapitre passe toute seule de « En cours » à « Déjà lues ». « En cours », « Déjà lues » et « Abandonnées » s'excluent désormais.",
        "Sélection de plusieurs fics : « Marquer comme terminées » ou « Marquer comme en cours » dans le menu des étagères.",
        "Nouvelles couvertures automatiques : couleurs propres aux grands fandoms (Naruto, One Piece, Marvel, Spider-Man, Dragon Ball, My Hero Academia, High School DxD…), cadre fin, titre en entier, filet orné et auteur.",
        "Couverture personnalisée : touchez la couverture sur la fiche › « Choisir une image », recadrage au format livre à deux doigts. Une description en anglais se copie pour créer l'image avec un générateur (ChatGPT, Gemini, Bing Image Creator).",
        "Bibliothèque en couvertures : bouton d'affichage en haut, trois couvertures par ligne avec la progression ; le bouton « i » sur chaque couverture ouvre la fiche.",
        "Les couvertures sont gardées dans les sauvegardes, et un fichier .ohara peut apporter la couverture de sa fic."
    ),
    "Noms complets et titre des fics importées — 6 décembre 2026" to listOf(
        "Recherche en touchant un mot : un appui long sur un nom en plusieurs mots le prend en entier. « Captain » devient « Captain America », « Peter » devient « Peter Parker », « Monkey » devient « Monkey D. Luffy », « Hell's » devient « Hell's Kitchen ».",
        "Les petits mots qui commencent une phrase (The, Then, Le, Quand…) ne sont jamais ajoutés. Si vous réduisez la sélection à un seul mot avec les poignées, elle reste comme vous l'avez laissée.",
        "Fics importées (fichiers .ohara) : la barre d'adresse affiche le titre de la fic et le numéro du chapitre, avec l'icône de la bibliothèque, au lieu de « hors-ligne.ohara ». La liste des onglets aussi."
    ),
    "Reprise au bon endroit du chapitre — 1er décembre 2026 (soir)" to listOf(
        "Un chapitre rouvert revient là où vous en étiez : au milieu, ou tout en bas si vous l'aviez fini, au lieu de remonter en haut. Cela vaut après avoir quitté Ohara (même fermée par le téléphone), en rouvrant la fic depuis la bibliothèque ou en revenant sur un onglet.",
        "La position est mesurée par rapport au texte du chapitre : elle reste juste avec le mode lecture, la traduction ou une autre taille de texte. Passer en mode lecture à la main garde aussi l'endroit où vous étiez.",
        "Les onglets de chapitres téléchargés (lus sans connexion) sont maintenant rouverts au lancement, au lieu de disparaître.",
        "Réglages › Lecture › « Reprendre à la position de lecture » pour couper la fonction."
    ),
    "Défilement automatique et fandoms de l'année — 1er décembre 2026" to listOf(
        "Statistiques › « Fandoms de l'année » : vos fandoms classés sur l'année en cours, avec le temps, les mots, le nombre de fics et la part du temps de lecture de l'année.",
        "Menu › « Défilement automatique » : la page défile toute seule, pour lire sans toucher l'écran.",
        "Posez le doigt pour faire une pause, lâchez pour reprendre. Il continue de chapitre en chapitre tant qu'il est activé.",
        "Menu › « Vitesse » : cinq vitesses, de « Très lente » à « Très rapide », mémorisées pour la prochaine fois."
    ),
    "Recherche en touchant un mot — 29 novembre 2026" to listOf(
        "Appui long sur un mot ou un nom : un panneau de recherche s'ouvre en bas de l'écran, sans quitter le chapitre, comme sur Chrome. Utile pour voir à quoi ressemble un personnage : infos dans l'onglet « Tout », photos dans l'onglet « Images ».",
        "Le panneau se tire vers le haut pour l'agrandir et vers le bas pour le fermer. Toucher la page le ferme aussi. Un lien de résultat s'ouvre dans un nouvel onglet.",
        "Sur une fic de la bibliothèque, le nom du fandom est ajouté à la recherche pour éviter les homonymes (à retirer d'un geste).",
        "Réglages › Lecture › « Recherche en touchant un mot » pour le couper partout, ou menu › « Réglages de ce site » pour le couper sur un site seulement."
    ),
    "Ouverture directe des fichiers Ohara — 26 novembre 2026" to listOf(
        "Touchez un fichier .ohara (dans Téléchargements ou depuis la conversation) ou utilisez « Partager » › Ohara : l'appli s'ouvre et le fusionne toute seule, sans passer par Réglages › Sauvegarde et restauration.",
        "C'est toujours une fusion : rien n'est effacé, la progression et les surlignages restent en place. La restauration manuelle reste disponible dans les Réglages."
    ),
    "Suites de fics importées — 24 novembre 2026 (soir)" to listOf(
        "Une fic importée peut maintenant recevoir sa suite dans un fichier qui ne contient que les nouveaux chapitres : restaurez-le en « Fusionner », ils s'ajoutent à la suite des chapitres déjà présents. Rien n'est effacé, la progression et les surlignages restent en place.",
        "Les fichiers complets (tous les chapitres depuis le premier) fonctionnent toujours comme avant."
    ),
    "Menu du navigateur à votre goût — 24 novembre 2026 (nuit)" to listOf(
        "Le menu du navigateur défile : sur une page de fic, « Réglages » et « Comment faire » ne disparaissent plus sous le bas de l'écran.",
        "Rangez le menu comme vous voulez : crayon en haut du menu, touchez un bouton, puis flèches pour le monter, le descendre, le mettre à gauche ou à droite. « Masquer » retire un bouton dont vous ne vous servez pas, « Ordre d'origine » remet tout comme avant. Votre ordre est gardé, et inclus dans la sauvegarde."
    ),
    "Recherche dans les chapitres, filtre de nuit, bilan du mois — 24 novembre 2026" to listOf(
        "Rechercher dans les chapitres : retrouvez une scène, une réplique ou un nom dans toutes les fics gardées sur le téléphone, ou dans une seule. Majuscules, accents et apostrophes n'ont pas d'importance, et un résultat ouvre le chapitre avec le passage surligné. Menu de la bibliothèque, menu d'une fiche ou menu du navigateur.",
        "Filtre de nuit : teinte chaude et pénombre sur tout l'écran, toujours ou seulement le soir (heures au choix), avec l'intensité réglable. Menu du navigateur › « Filtre de nuit » pour l'allumer ou l'éteindre pour la soirée.",
        "Bilan du mois : temps de lecture comparé au mois précédent, mots, chapitres, jours de lecture, meilleur jour, fic et fandoms du mois. Statistiques › « Bilan du mois » ; au début de chaque mois, Ohara vous prévient que le bilan est prêt.",
        "Moins d'écritures pendant la lecture : la bibliothèque n'est plus réenregistrée toutes les quelques secondes, ce qui ménage la batterie avec une grande bibliothèque.",
        "Téléchargements plus solides : une coupure de réseau passagère pendant un chapitre ne fait plus échouer toute la fic, deux nouveaux essais sont faits automatiquement."
    ),
    "Statistiques corrigées — 24 novembre 2026" to listOf(
        "Le temps de lecture est enfin juste : avant, une pause de lecture sans toucher l'écran remettait le compteur à zéro, et seule une petite partie du temps était comptée. Désormais tout le temps passé sur un chapitre compte, pauses comprises, et le compteur s'arrête après 2 min 30 sans faire défiler, appli en arrière-plan, écran éteint, appli verrouillée ou autre écran d'Ohara ouvert.",
        "WebNovel : chaque chapitre enchaîné sur la même page est compté (mots, temps, progression). Avant, seul le premier l'était.",
        "Mode Reader de SpaceBattles : chaque chapitre de la page compte à part et la progression suit le chapitre affiché.",
        "Les mots lus sont ceux du texte d'origine, même quand la page est affichée traduite ; une relecture ne compte plus deux fois, même après avoir fermé l'appli.",
        "Le temps passé sur une fic avant son entrée dans la bibliothèque lui est maintenant attribué.",
        "Nouvel écran de statistiques : chapitres lus, record de jours d'affilée, graphique sur 7 jours, 30 jours ou 12 mois en temps, mots ou chapitres (touchez une barre pour son détail), résumé du jour, de la semaine et du mois, meilleur jour, fandoms et fics les plus lus.",
        "La vitesse de lecture n'utilise que les mesures faites avec le nouveau suivi. Bouton en haut à droite pour remettre le journal à zéro.",
        "Fiche d'une fic : temps passé, mots lus et temps restant estimé à votre vitesse."
    ),
    "Argot en version originale — 23 novembre 2026" to listOf(
        "Nouvel interrupteur dans Réglages › Traduction en français : « Garder l'argot et les mèmes en version originale ». « Skill issue », « womp womp », « rizz », « no cap », « bruh »… restent en anglais dans la phrase française, sans équivalent cherché.",
        "Seules les expressions sont concernées : le reste de la phrase est traduit normalement.",
        "Liste intégrée d'une soixantaine d'expressions, visible dans les réglages, et vos propres expressions à ajouter ou retirer.",
        "Les pages ouvertes se retraduisent dès que l'interrupteur ou la liste change."
    ),
    "Traduction plus solide, argot et mèmes — 21 novembre 2026" to listOf(
        "Argot, mèmes et langage d'internet compris : « lol », « no cap », « sus », « skill issue », « OOC », « A/N »… sont remplacés par leur sens avant la traduction, en tenant compte du contexte (« salty » pour une personne, pas pour une soupe). Interrupteur dans Réglages › Traduction en français.",
        "L'italique et le gras d'une phrase restent autour des bons mots après la traduction. Fini les mots collés quand un passage en italique est suivi d'un passage en gras.",
        "Le service de traduction en ligne est retenté sur deux adresses avant d'abandonner, avec des pauses de plus en plus longues (1, 3 puis 5 minutes), et reprend tout seul dès qu'il répond.",
        "Un paragraphe qui échoue n'est plus perdu : il est retenté automatiquement, jusqu'à cinq fois. Avant, il restait en anglais tant que la page n'était pas rechargée.",
        "Traduit par le téléphone faute de mieux ? Le paragraphe est refait en ligne dès que le service répond, au lieu de rester à la qualité du secours.",
        "Les traductions sont gardées sur le téléphone : un chapitre déjà lu se réaffiche tout de suite, sans réseau. Bouton « Effacer les traductions gardées » dans les réglages.",
        "Contrôle des résultats : une traduction vide, tronquée ou restée en anglais est détectée et refaite. Un texte déjà en français est laissé tel quel.",
        "Les signes « &#39; » et « &quot; » parfois renvoyés par le service sont remplacés par la vraie apostrophe et les vrais guillemets ; les doubles espaces et les espaces avant une virgule disparaissent.",
        "Nouvelle liste de noms gardés tels quels : My Hero Academia (Izuku Midoriya, Bakugo, Todoroki, All Might, All For One…).",
        "Les chapitres déjà traduits sont refaits avec ces corrections."
    ),
    "Icône corrigée — 19 novembre 2026 (nuit)" to listOf(
        "L'icône choisie dans les réglages s'applique enfin : bouton « Appliquer maintenant », ou retour depuis le premier écran, qui ferme désormais vraiment Ohara quand une nouvelle icône attend.",
        "L'icône automatique change à l'heure : réveil au début de chaque tranche (6 h, 12 h, 18 h, 21 h) et vérification toutes les 15 minutes au lieu d'une fois par heure.",
        "Appli balayée des applis récentes : la nouvelle icône s'affiche environ une minute après. Ohara laissée en arrière-plan n'est jamais fermée."
    ),
    "Traduction corrigée — 19 novembre 2026" to listOf(
        "Les noms de personnages ne sont plus suivis d'un mot parasite (« Luffy personne ») : la traduction en ligne prenait le repère du nom pour un nombre.",
        "La page ne saute plus pendant la traduction : quand un paragraphe au-dessus de l'écran change de longueur, la lecture reste au même endroit.",
        "Les chapitres déjà traduits en ligne sont refaits avec la correction.",
        "Fics importées : restaurer en « Fusionner » le nouveau fichier d'une fic déjà présente ajoute ses nouveaux chapitres et met sa fiche à jour, sans toucher à votre progression."
    ),
    "Traduction en ligne et fics importées — 19 novembre 2026" to listOf(
        "Nouvelle traduction en ligne, activée d'office : chaque paragraphe est traduit entier, avec son contexte. Le français est bien plus naturel, les expressions et le ton des dialogues sont respectés.",
        "Bien plus rapide : les paragraphes partent par paquets, plusieurs à la fois. Le haut de la page s'affiche d'abord, le reste suit en quelques secondes.",
        "Sans réseau, ou si le service ne répond pas, Ohara repasse tout seul sur le modèle du téléphone. Réglages › Traduction en français pour tout garder sur le téléphone.",
        "Les noms protégés, les termes officiels et la typographie française sont gardés avec les deux moteurs. Les chapitres déjà traduits sont refaits avec le nouveau moteur.",
        "Les chapitres d'une fic importée s'ouvrent comme une page d'un site, avec un en-tête comme sur FanFiction.net : mode lecture, glissement d'un chapitre à l'autre et toutes les fonctions habituelles.",
        "Fics importées : une fic reçue en fichier Ohara se restaure en « Fusionner » et apparaît avec sa fiche complète, comme une fic de FanFiction.net. Elle se lit sans connexion, avec suivi de lecture et traduction."
    ),
    "Traduction retravaillée — 18 novembre 2026" to listOf(
        "Les pages sont traduites par phrases entières : un mot en italique ou en gras ne coupe plus la phrase en morceaux traduits séparément, les mots restent à leur place.",
        "Les longs paragraphes sont découpés entre deux phrases avant la traduction : moins de passages oubliés ou mélangés, et un nom mal recopié n'abîme plus tout le paragraphe.",
        "Les phrases criées en majuscules (« WHERE IS LUFFY?! ») sont comprises par le traducteur, puis rendues en majuscules.",
        "Typographie française : guillemets « », points de suspension, espaces avant ! ? ; et :.",
        "Liste One Piece très agrandie : Vinsmoke, équipages de Barbe Blanche, Barbe Noire et du Roux, Dressrosa, Whole Cake, Wano, Egghead, Elbaf, Marine, Gouvernement, lieux, navires, fruits et techniques.",
        "Termes officiels en français : Fruit du démon, Grand Corsaire, Barbe Blanche, Roi des pirates, Chapeau de paille, Haki des rois, granit marin, Siècle oublié, village caché de Konoha, Mode Ermite…",
        "Fruits « … no Mi », attaques « Gomu Gomu no … » et techniques « … no Jutsu » reconnus d'office ; suffixes -ya (Law) et -swan (Sanji) gardés avec le nom.",
        "Les chapitres déjà traduits sont refaits avec la nouvelle méthode."
    ),
    "Noms propres gardés pendant la traduction — 18 novembre 2026" to listOf(
        "Les noms de One Piece et de Naruto (personnages, îles, villages, techniques, titres) ne sont plus traduits ni déformés : « Drum Island » reste « Drum Island », « Usopp » reste « Usopp ».",
        "Les suffixes collés au nom (-san, -sensei, -chan…) restent avec lui.",
        "Réglages › Noms à ne pas traduire : une liste par fandom à activer ou couper, la liste complète à consulter, et vos propres noms à ajouter.",
        "Appui long sur un nom dans une page en anglais › « Ne pas traduire » : il est ajouté à votre liste et la page se retraduit aussitôt.",
        "Les chapitres déjà traduits sont retraduits automatiquement avec les noms protégés.",
        "Anti-spoiler : en fin de chapitre, l'annonce du prochain chapitre (« Chapter 51: titre », « Next chapter: … ») est masquée avec son titre, même s'il est sur la ligne suivante. Le titre en haut du chapitre n'est jamais touché. Réglages › Passages masqués pour la couper."
    ),
    "Envoi à Claude bien plus rapide — 17 novembre 2026 (soir)" to listOf(
        "« Envoyer à Claude » ne reste plus bloqué sur « Préparation des fichiers » : le filtre des promos et des passages masqués est préparé une seule fois au lieu d'être refait pour chaque paragraphe, ce qui accélère aussi les exports EPUB, TXT et Pack Claude et l'ouverture des chapitres.",
        "Compteur pendant la préparation (chapitre 45 sur 300…) et bouton « Annuler ».",
        "La préparation continue si vous fermez la fenêtre ou quittez Ohara, avec une notification de progression.",
        "Si Ohara n'est plus à l'écran à la fin, la notification « Prêt à envoyer à Claude » ouvre Claude d'un geste ; l'envoi part aussi tout seul dès que vous revenez dans Ohara (après l'empreinte si l'appli est verrouillée)."
    ),
    "Révision générale — 17 novembre 2026 (nuit)" to listOf(
        "Statistiques justes : le temps de lecture est compté pendant que vous avancez dans une page (pas quand le téléphone reste posé), et les mots lus de chaque nouveau chapitre aussi.",
        "Les chapitres gardés sur le téléphone sont toujours le texte d'origine, même quand la page était affichée traduite.",
        "Ouvrir une fic de la bibliothèque reprend l'onglet déjà ouvert sur elle, au lieu d'en ajouter un.",
        "Les favoris apparaissent dans les propositions de la barre d'adresse.",
        "La sauvegarde contient aussi les favoris, l'historique et les fics en cours de découverte.",
        "Enregistrements plus sûrs (favoris, historique, chapitres, journal de lecture) : rien n'est abîmé si l'appli s'arrête net ; une bibliothèque illisible est mise de côté au lieu d'être écrasée.",
        "Vérification des nouveaux chapitres plus prudente : courtes pauses entre les fics, arrêt pour un site qui demande une vérification, plus de fausse alerte « 95 nouveaux chapitres » pour une fic entrée par la lecture.",
        "Mise à jour de l'appli plus sûre : téléchargement chiffré uniquement, fichier vérifié, bibliothèque enregistrée avant l'installation.",
        "Partage de fichiers limité aux exports et à l'envoi à Claude."
    ),
    "Masquage réparé et réglages par site — 17 novembre 2026" to listOf(
        "Masquer une phrase de promo ne masque plus le reste du chapitre : les mots courants (the, and, you…) ne comptent plus pour reconnaître un passage, et jamais plus d'un tiers d'un chapitre ne peut être masqué.",
        "« Masquer un élément » ne peut plus cacher tous les paragraphes d'un site ; les règles qui le faisaient sont retirées automatiquement.",
        "« Passages masqués » liste aussi les éléments masqués du site, avec « Afficher de nouveau ».",
        "Réglages de ce site : chaque fonction d'Ohara peut être coupée sur un site seulement.",
        "Glisser pour changer de chapitre : le geste doit commencer tout au bout de la page, et s'annule si le site charge la suite ; coupé d'office sur WebNovel.",
        "Les barres ne clignotent plus en bas d'un chapitre."
    ),
    "Correctif du masquage — 17 novembre 2026" to listOf(
        "Masquer une phrase ne masque plus que cette phrase : sur FanFiction.net, tout le chapitre pouvait disparaître. Les règles abîmées par ce défaut sont retirées automatiquement.",
        "« Annuler » juste après avoir masqué, et menu › « Passages masqués » pour réafficher un passage ou tout afficher sur la page."
    ),
    "Favoris, onglets privés et lecture — 17 novembre 2026 (soir)" to listOf(
        "Passer au chapitre suivant en continuant à faire défiler tout en bas du chapitre (une seconde), au précédent tout en haut.",
        "Mode lecture : seulement le texte du chapitre, avec votre thème, votre police et votre taille.",
        "« Précédemment » : les phrases clés des derniers chapitres lus quand vous reprenez une fic laissée depuis une semaine.",
        "Collections automatiques dans la bibliothèque, pensées aussi pour les fics en cours.",
        "Favoris rangés en dossiers, affichés sur la page d'accueil.",
        "Onglets privés, aux barres sombres, qui ne laissent rien derrière eux.",
        "Groupes d'onglets : les onglets d'une même fic sont réunis.",
        "Appui long sur un lien : nouvel onglet, arrière-plan, privé, ajouter ou télécharger la fic, favoris, copier, partager.",
        "« Envoyer à Claude » : le pack et la consigne partent en un geste vers l'appli Claude."
    ),
    "Onglets et plein écran — 17 novembre 2026" to listOf(
        "Liste des onglets avec un aperçu de chaque page, l'icône du site et une recherche dans les onglets.",
        "Les barres se cachent quand vous descendez dans un chapitre et reviennent quand vous remontez."
    ),
    "Ohara devient un navigateur — 17 novembre 2026" to listOf(
        "Ohara s'ouvre directement sur le navigateur, en version téléphone ; « Version ordinateur » au choix dans le menu, onglet par onglet.",
        "Onglets, page d'accueil (recherche, reprise de lecture, sites, raccourcis), barre d'outils en bas, menu complet, recherche dans la page, propositions dans la barre d'adresse.",
        "La bibliothèque se remplit toute seule : une fic y entre après 10 000 mots lus (réglable), et s'ouvre ensuite à la dernière page lue.",
        "Appui long sur une phrase › « Masquer » : elle disparaît tout de suite et dans les chapitres suivants.",
        "Les chapitres lus sont gardés ; « Téléchargements » les affiche comme des pages, sans connexion.",
        "Le lecteur séparé est retiré : tout se lit dans le navigateur, avec la traduction en un bouton."
    ),
    "Lecture plus rapide — 17 novembre 2026 (fin de matinée)" to listOf(
        "Le chapitre suivant s'affiche tout de suite ; la traduction se fait ensuite sur place, en commençant par l'écran visible, comme dans un navigateur.",
        "Menu de traduction dans le lecteur : « Traduire ce chapitre », « Afficher le texte original », « Toujours traduire l'anglais ».",
        "Masquage plus efficace : passages retirés complètement, règles tolérantes aux nombres et aux petites différences, notes d'auteur sur plusieurs paragraphes, plus de formules de promo reconnues.",
        "Quand le serveur d'un site ne répond pas (erreur 504…), le navigateur l'explique et propose « Réessayer » ou la version mobile du site.",
        "Appli plus fluide : la position de lecture n'est plus enregistrée à chaque mouvement, bibliothèque plus rapide, transitions entre les écrans."
    ),
    "Améliorations — 17 novembre 2026 (après-midi)" to listOf(
        "WebNovel : si son interface de données refuse, Ohara lit directement le sommaire et les pages du site ; le chapitre affiché dans le navigateur est gardé tel quel.",
        "Le navigateur invisible d'Ohara tourne désormais derrière l'écran de l'appli, ce qui lui permet de passer les protections anti-robot automatiques.",
        "Les messages d'erreur indiquent la page qui a posé problème.",
        "WebNovel fonctionne : les demandes au site partent désormais d'une vraie page du site, et Ohara ne confond plus les pages normales avec une vérification anti-robot (même correction pour SpaceBattles).",
        "Les pages FanFiction.net et WebNovel, ouvertes en version ordinateur, sont remises à la largeur du téléphone.",
        "Traduction en un bouton dans le navigateur : toutes les pages s'affichent en français tant qu'elle est activée.",
        "Lecteur réglé comme sur le site (police simple, texte aligné à gauche), avec un bouton « Comme sur le site » dans l'affichage.",
        "Historique activable : pages, recherches et fics ouvertes.",
        "Score « Prometteuse » : critères détaillés et réglables, détail du calcul sur chaque fiche.",
        "Couvertures dessinées aux couleurs du fandom et carte « Reprendre la lecture » dans la bibliothèque."
    ),
    "Correctifs — 17 novembre 2026" to listOf(
        "Coller un lien ouvre maintenant la fic à coup sûr : si le site demande une vérification ou tarde à répondre, la page s'ouvre dans le navigateur d'Ohara et la fic s'ouvre toute seule dès que la page s'affiche.",
        "Sur FanFiction.net, la fiche et le chapitre affiché sont lus directement sur la page, sans attendre.",
        "Ohara ne se ferme plus toute seule en arrière-plan : l'icône du moment change désormais seulement quand l'appli est fermée.",
        "Le bouton « Vérifier » du lecteur ramène directement au chapitre une fois la vérification passée.",
        "Navigateur : « Ajouter », « Télécharger » et « Lire » lisent la fic directement sur la page affichée, avec un indicateur pendant l'opération.",
        "Nouveau : traduction en français dans le lecteur, faite sur le téléphone.",
        "FanFiction.net et WebNovel s'ouvrent dans leur version ordinateur : c'est elle qu'Ohara sait lire, et la vérification anti-robot reste valable pour les téléchargements."
    ),
    "Première version — novembre 2026" to listOf(
        "Bibliothèque avec étagères (À lire, En cours, Favoris, Pour Claude, Déjà lues, Abandonnées et étagères personnelles), notes sur 10, commentaires, raisons d'abandon et fiches personnages.",
        "Lecteur : polices, taille, interligne, marges, thèmes clair, sépia, sombre et noir, lecture continue ou par chapitre, surlignages avec notes, temps restant, reprise exacte.",
        "« Masquer ce genre de passage » par appui long ; promos Patreon repliées d'office.",
        "Téléchargement de tous les chapitres de FanFiction.net, SpaceBattles et WebNovel, file d'attente, écran éteint, vérification anti-robot.",
        "Recherche avancée multi-sites, score « Prometteuse », onglets « Pour vous » et « Nouveautés », « Trouver une fic similaire ».",
        "Filtre anti-déchets toujours actif, dossier « Masquées » avec liste blanche, auteurs bloqués ou de confiance.",
        "Exports EPUB, TXT et Pack Claude.",
        "Navigateur intégré avec bloqueur de publicités, anti-pistage et « Masquer un élément » ; navigation libre cachée dans les réglages.",
        "Sauvegarde et restauration dans un seul fichier, statistiques de lecture, verrouillage par empreinte.",
        "Quatre icônes qui changent selon le moment de la journée, mises à jour depuis GitHub."
    )
)

@Composable
fun WhatsNewScreen() {
    Scaffold(topBar = { BackTopBar("Nouveautés de l'appli") }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 48.dp)) {
            VERSIONS.forEach { (title, items) ->
                SectionTitle(title)
                items.forEach { t ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text("—", color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(20.dp))
                        Text(t, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
