# Carte du code d'Ohara

À lire en premier avant toute modification : elle dit où intervenir, pour ne pas relire tout le projet.
Elle ne donne pas de numéros de ligne (ils changent) : chercher le nom indiqué avec `grep -n`, puis ne lire que ce passage.

Dépôt : https://github.com/ThousandLabs-Games/Ohara
Racine du code, sous-entendue partout : `app/src/main/java/com/thousandlabs/ohara/`

## Où intervenir

| Sujet | Fichier › repère |
|---|---|
| Ouverture de l'appli, liens partagés, import d'un fichier `.ohara` | `MainActivity.kt` › `handleIntent`, `importerFichier` |
| Préparation au lancement | `OharaApp.kt` |
| Lien de fic collé ou partagé | `ui/LinkFlow.kt`, `download/LinkOpener.kt`, `ui/AddScreen.kt` |
| Écrans et navigation entre eux | `ui/Nav.kt` ; verrouillage : `ui/App.kt` › `Locker` |
| Navigateur : onglets, chargement, scripts injectés | `ui/BrowserScreen.kt` › `BrowserHolder` |
| Barre d'adresse, barre du bas, menu, liste des onglets, accueil | `ui/BrowserScreen.kt` › `AddressBar`, `BottomToolbar`, `BrowserMenu`, `TabSwitcher`, `StartPage` |
| Favoris, menu d'un lien, style du mode lecture, réglages d'un site | `ui/BrowserSheets.kt` |
| Données des favoris et de l'historique | `data/Bookmarks.kt`, `data/History.kt` ; écran : `ui/HistoryScreen.kt` |
| Glissement entre chapitres, mode lecture (script des pages) | `ui/PageTools.kt` |
| Styles de page des fics importées (WebNovel, SpaceBattles) | `ui/PageStyles.kt` ; style FanFiction.net, choix et chargement : `ui/BrowserScreen.kt` › `offlineHtml`, `pageStyle` ; fenêtre : `ui/BrowserSheets.kt` › `PageStyleSheet` |
| Reprise à l'endroit exact d'un chapitre | `ui/ScrollMemory.kt` |
| Défilement automatique, filtre de nuit | `ui/AutoScroll.kt`, `ui/NightFilter.kt` |
| Recherche tactile (appui long sur un mot) | `ui/TouchSearch.kt` |
| Masquage de passages : règles | `discover/Masking.kt` ; application dans la page : `ui/PageMask.kt` |
| « Masquer un élément » d'un site | `ui/BrowserScreen.kt` (section « Masquer un élément ») et `privacy/AdBlocker.kt` › `UserHiding` |
| Fonctions coupées site par site | `ui/SiteRules.kt` |
| Traduction : déroulement général et textes gardés | `translate/Translate.kt` ; dans la page : `ui/BrowserExtras.kt` › `PageTranslator` |
| Traduction en ligne | `translate/Online.kt` |
| Noms à ne pas traduire, termes officiels | `translate/Names.kt` |
| Argot et mèmes | `translate/Slang.kt` |
| Traduction littéraire (Gemini) : clé, modèle, consignes, limites | `translate/Literary.kt` ; mémoire : `translate/Translate.kt` › `literary` ; dans la page : `PageTranslator` › `polish`, `soft` |
| Contrôles de la traduction littéraire (noms, nombres, longueur, mise en page) | `translate/Fidelity.kt` |
| Phrases restées en anglais | `translate/English.kt` ; refaites dans `Translate.redoSentences` |
| Traduction à l'avance | `translate/Ahead.kt` (découpage identique à `PageTranslator.JS`) |
| Italique, gras, souligné, barré : repères et passages perdus | `translate/Marks.kt` ; dans la page : `ui/BrowserExtras.kt` › `fmtOf`, `marked`, `assign`, `rebuild` |
| Typographie française | `translate/Typo.kt` |
| Bloqueur de publicités, anti-pistage | `privacy/AdBlocker.kt`, `privacy/Privacy.kt` |
| Sites pris en charge | `sources/` : `FanFictionNet.kt`, `SpaceBattles.kt`, `WebNovel.kt`, `GenericSource.kt` (sites ajoutés), `LocalSource.kt` (fics importées) |
| Accès aux pages, vérifications anti-robot | `net/Fetcher.kt` (point d'entrée), `net/Http.kt`, `net/WebFetcher.kt`, `net/ApiBrowser.kt` (WebNovel) |
| Fiche d'une fic : données, lecture et écriture JSON | `data/Models.kt` › `Fic`, `ChapterInfo` |
| Bibliothèque et texte des chapitres | `data/Library.kt` ; écran : `ui/LibraryScreen.kt` |
| Rangement automatique (En cours, À lire, Terminées, Abandonnées) | `data/Shelving.kt` ; appliqué à chaque écriture par `Library` |
| Entrée automatique en bibliothèque, temps et mots lus | `ui/ReadTracker.kt` ; journal : `data/Library.kt` › `ReadingLog` |
| Écran d'une fic, étagères, statut | `ui/FicScreen.kt` › `FicScreen`, `toggleShelf`, `setStatus` |
| Couvertures | `data/Covers.kt`, `ui/CoverEditor.kt`, `ui/CoverPrompt.kt` (description pour générateur d'images), `ui/Common.kt` › `AutoCover` |
| Statistiques, bilan du mois, « Précédemment » | `ui/StatsScreen.kt`, `ui/MonthReport.kt`, `ui/Recap.kt` |
| Recherche avancée multi-sites | `discover/Search.kt` ; écran : `ui/DiscoverScreen.kt` |
| « Pour vous », « Nouveautés », fics similaires | `discover/Taste.kt` › `Taste`, `Discover` |
| Collections automatiques, index des fandoms | `discover/Collections.kt`, `discover/FandomIndex.kt` |
| Score « Prometteuse », types de fics, filtre anti-déchets | `discover/Scoring.kt`, `discover/Types.kt`, `discover/JunkFilter.kt` |
| Recherche dans les chapitres | `ui/ChapterSearch.kt` |
| Téléchargements, nouveaux chapitres, notifications | `download/Downloads.kt`, `download/DownloadService.kt`, `download/UpdateChecker.kt`, `download/Notify.kt` |
| Exports EPUB, TXT, Pack Claude | `export/Exporter.kt` |
| Envoi à Claude : formes, tokens, consignes | `export/ClaudePack.kt` ; fenêtre et départ : `ui/ClaudeSend.kt` ; texte préparé : `export/TextCache.kt` |
| Atelier (remarques, envies, mémoire) | `ui/Workshop.kt` ; « Noter » : `ui/BrowserScreen.kt` › `SelectionBar` |
| Sauvegarde, restauration, fusion d'un `.ohara` | `backup/Backup.kt` › `create`, `restore`, `appendChapters` |
| Valeurs des réglages | `data/Prefs.kt` |
| Écrans de réglages | `ui/SettingsScreen.kt` : une fonction par page (`ReadingSection`, `TranslationSection`…) |
| Dessin des icônes | `res/drawable-xxxhdpi/ic_bg_*.webp` (scène entière) ; `res/drawable/ic_fg_*.xml` : silhouette pour les icônes à thème d'Android |
| Icônes selon l'heure | `IconSwitcher.kt` et les alias d'activité de `app/src/main/AndroidManifest.xml` |
| Thèmes (couleurs) | `ui/Theme.kt` › `PALETTES`, `Themes` ; choix : `ui/SettingsScreen.kt` › `ThemeGrid` |
| Composants communs | `ui/Common.kt` |
| Mise à jour de l'appli | `update/AppUpdater.kt` |

## À mettre à jour à chaque changement visible

1. `ui/MiscScreens.kt` › `GUIDE` (« Comment faire ») : couples question et réponse.
2. `ui/MiscScreens.kt` › `VERSIONS` (« Nouveautés de l'appli »).
3. `README.md`.
4. Cette carte, si un fichier est ajouté, renommé ou change de rôle.

`MiscScreens.kt` contient de très longs textes : le lire par extraits.

## Pièges connus

- **Barres du navigateur** : pendant la lecture elles sont posées par-dessus la page, dont la taille ne change jamais (`BrowserHome`). Ne pas la redimensionner à leur apparition : elle tremble. Les marges du haut et du bas de la page viennent de `BrowserHolder.setPagePadding`.
- **WebNovel** change de chapitre sans recharger la page : tout ce qui dépend du chapitre doit aussi suivre `doUpdateVisitedHistory`.
- **WebNovel** refuse les requêtes directes : passer par `net/ApiBrowser.kt`.
- **Cloudflare** ajoute un script « challenge-platform » à des pages normales : sa seule présence ne prouve pas une vérification (`net/Http.kt` › `isChallengeHtml`).
- **Sites de fanfictions** : jamais de brouillage d'empreinte, leur protection anti-robot le refuse (`privacy/Privacy.kt`).
- **Navigateur invisible** : il doit être attaché à une fenêtre, sinon rien ne s'affiche (`net/HiddenHost.kt`).
- **FanFiction.net** : un chapitre entier peut être un seul bloc. Masquer la phrase touchée, jamais le bloc ; `PageMask.kt` garde une limite d'un tiers du texte.
- **Annonce du prochain chapitre** : masquée seulement en fin de chapitre (`Masking.kt`).
- **Traductions gardées** : après un changement du traitement des noms ou de la mise en forme, changer `VERSION` dans `translate/Names.kt`, sinon les anciens textes restent affichés.
- **Passages entre repères** : le traducteur recopie parfois en anglais ce qui est entre ⟦ ⟧ ou ⟪ ⟫. `Marks.Work.leftover` les repère, `Translate.redoLeftovers` et `literaryLeftovers` les traitent.
- **Icône** : elle ne change que si l'appli est fermée, sinon Android ferme la tâche en cours (`MainActivity.kt`, `IconSwitcher.kt`).
- **Fichiers de données** : toujours écrire avec `data/SafeFile.kt`.
- **Version publiée** : le code est réduit à la compilation (`isMinifyEnabled`). Une classe appelée par son nom ou par réflexion demande une règle dans `app/proguard-rules.pro`.
- **APK** : `arm64-v8a` uniquement.

- **Étagères de lecture** : ne jamais écrire « en_cours », « a_lire », « lues » ou « abandonnees » dans `shelves`, `Shelving` les recalcule. Pour forcer : `Library.pin`.
- **Découpage des paragraphes** : tout changement dans `PageTranslator.JS` (`unitsOf`, `marked`) se reporte dans `Ahead.units`, sinon la traduction à l'avance ne sert plus.
- **Clé Gemini** : `gemini_key` et les noms de modèles restent dans `Backup.LOCAL_KEYS`.

- **Style WebNovel** : plusieurs chapitres dans la même page. `window.__ohCur` donne le chapitre en cours ; un script qui cherche « le » texte doit l'utiliser, sinon il se trompe de chapitre.

## Fics importées (`.ohara`)

Une archive ZIP : `ohara.json` (avec `"app": "Ohara"`), `fics.json` (liste de fiches) et `chapitres/loc_<sid>/<index>.html`.

- Les clés de `fics.json` sont celles de `Fic.toJson` et `ChapterInfo.toJson` dans `data/Models.kt` (chapitre : `t` titre, `u` adresse, `w` mots, `d` date en millisecondes, affichée par le style SpaceBattles).
- Les index partent de 0. Adresse d'un chapitre : `https://hors-ligne.ohara/loc:<sid>/<index>`.
- Fichier partiel : `"from"` est l'index du premier chapitre fourni ; `chapters` ne liste que ceux du fichier.
- Dans un fichier partiel, le total de mots est recalculé à partir des `w` des chapitres : ne pas les oublier.
- Un import remplace les chapitres portant le même index. L'en-tête affiché vient de `BrowserScreen.kt` › `localMeta`.

## Compilation et publication

- Un envoi sur `main` compile, signe et publie une nouvelle version que l'appli propose ensuite au téléchargement.
- Pour un changement de documentation seul, ajouter `[skip ci]` au message d'enregistrement : aucune version inutile.
- Pour vérifier la compilation sans rien publier : envoyer sur une branche `test/...`. Les essais de `app/src/test/` (rangement, découpage, couvertures) y sont lancés aussi.
- Le titre de l'enregistrement devient la note de version : l'écrire en français, pour le lecteur.
- Auteur : `Thousand Labs <thousandlabs@users.noreply.github.com>`.
