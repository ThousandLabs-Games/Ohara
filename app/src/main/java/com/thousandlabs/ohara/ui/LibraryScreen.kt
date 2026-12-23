package com.thousandlabs.ohara.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.background
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextOverflow
import com.thousandlabs.ohara.data.Fic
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thousandlabs.ohara.data.Library
import com.thousandlabs.ohara.data.Prefs
import com.thousandlabs.ohara.data.Shelves
import com.thousandlabs.ohara.data.Shelving
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import com.thousandlabs.ohara.data.Site
import com.thousandlabs.ohara.download.DownloadJob
import com.thousandlabs.ohara.download.Downloads
import com.thousandlabs.ohara.download.UpdateChecker
import com.thousandlabs.ohara.discover.Scoring

/** Doublons : la même histoire publiée sur FanFiction.net et SpaceBattles (ou deux fois ajoutée). */
object Dupes {
    private fun key(t: String) = t.lowercase()
        .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
        .replace(Regex("\\b(complete|completed|ongoing|si|oc|story only|thread|fic|discussion)\\b"), " ")
        .replace(Regex("[^\\p{L}\\p{N}]+"), "")

    var ignored: List<String> get() = Prefs.getList("dupes_ignored"); set(v) = Prefs.putList("dupes_ignored", v)

    fun pairKey(a: Fic, b: Fic) = listOf(a.id, b.id).sorted().joinToString("|")

    fun find(list: List<Fic> = Library.fics.value): List<Pair<Fic, Fic>> {
        val ign = ignored.toSet()
        return list.filter { key(it.title).length >= 4 }.groupBy { key(it.title) }.values
            .filter { it.size >= 2 }
            .flatMap { g -> g.indices.flatMap { i -> (i + 1 until g.size).map { j -> g[i] to g[j] } } }
            .filter { (a, b) -> a.site != b.site || a.author.equals(b.author, true) }
            .filter { (a, b) -> pairKey(a, b) !in ign }
    }
}

private enum class LibSort(val label: String) {
    OPENED("Ouvertes récemment"), ADDED("Ajoutées récemment"), UPDATED("Mises à jour sur le site"),
    TITLE("Titre"), NOTE("Ma note"), PROGRESS("Progression"), WORDS("Longueur")
}

/** Un groupe de fics dans un onglet de la bibliothèque. */
private class Group(val title: String?, val fics: List<Fic>)

/** Fic à jour : tous les chapitres parus sont lus, la suite n'est pas encore là. */
private fun waiting(f: Fic) = Shelving.caughtUp(f) && f.newChapters == 0

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryTab() {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val fics by Library.fics.collectAsState()
    val pv by Prefs.version.collectAsState()
    val jobs by Downloads.jobs.collectAsState()
    val check by UpdateChecker.progress.collectAsState()
    // onglet : une étagère de lecture, ou "" pour toutes les fics
    var tab by rememberSaveable { mutableStateOf(Prefs.getString("lib_tab", Shelves.READING)) }
    var free by rememberSaveable { mutableStateOf("") }
    var sortIdx by rememberSaveable { mutableStateOf(Prefs.getInt("lib_sort", 0)) }
    var onlyNew by rememberSaveable { mutableStateOf(false) }
    var onlyKept by rememberSaveable { mutableStateOf(false) }
    var siteFilter by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var coll by rememberSaveable { mutableStateOf("") }
    var selection by remember { mutableStateOf(setOf<String>()) }
    var menu by remember { mutableStateOf(false) }
    var filters by remember { mutableStateOf(false) }
    var shelfMenu by remember { mutableStateOf(false) }
    var newShelf by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var gridView by rememberSaveable { mutableStateOf(Prefs.getBool("lib_grid", false)) }
    val sort = LibSort.entries[sortIdx.coerceIn(0, LibSort.entries.lastIndex)]

    val collections = remember(fics, pv) { com.thousandlabs.ohara.discover.Collections.build(fics) }
    val currentColl = collections.firstOrNull { it.id == coll }
    val filterCount = listOf(free.isNotEmpty(), onlyNew, onlyKept, siteFilter.isNotEmpty(), sort != LibSort.OPENED).count { it }
    // une recherche porte sur toute la bibliothèque, quel que soit l'onglet
    val everywhere = query.isNotBlank() || currentColl != null || onlyNew
    val shown = remember(fics, tab, free, sort, onlyNew, onlyKept, query, siteFilter, pv, currentColl) {
        var l = fics
        if (currentColl != null) l = l.filter { it.id in currentColl.ids }
        if (tab.isNotEmpty() && !everywhere) l = l.filter { tab in it.shelves }
        if (free.isNotEmpty()) l = l.filter { free in it.shelves }
        if (onlyNew) l = l.filter { it.newChapters > 0 || it.completedAlert }
        if (onlyKept) l = l.filter { Library.downloadedCount(it.id) > 0 }
        if (siteFilter.isNotEmpty()) l = l.filter { it.site.code == siteFilter }
        if (query.isNotBlank()) {
            val q = query.trim().lowercase()
            l = l.filter { f -> f.title.lowercase().contains(q) || f.author.lowercase().contains(q) || f.fandoms.any { it.lowercase().contains(q) } ||
                f.characters.any { it.lowercase().contains(q) } || f.comment.lowercase().contains(q) }
        }
        when (sort) {
            LibSort.OPENED -> l.sortedByDescending { maxOf(it.lastOpened, it.addedAt) }
            LibSort.ADDED -> l.sortedByDescending { it.addedAt }
            LibSort.UPDATED -> l.sortedByDescending { it.updated }
            LibSort.TITLE -> l.sortedBy { it.title.lowercase() }
            LibSort.NOTE -> l.sortedByDescending { it.note }
            LibSort.PROGRESS -> l.sortedByDescending { if (it.totalChapters > 0) (it.maxChapterRead + 1).toFloat() / it.totalChapters else 0f }
            LibSort.WORDS -> l.sortedByDescending { it.words }
        }
    }
    val groups = remember(shown, tab, everywhere) {
        if (tab == Shelves.READING && !everywhere) {
            val fresh = shown.filter { it.newChapters > 0 || it.completedAlert }
            val rest = shown - fresh.toSet()
            listOf(Group("Nouveaux chapitres", fresh), Group("En pleine lecture", rest.filterNot { waiting(it) }), Group("À jour, en attente de la suite", rest.filter { waiting(it) }))
                .filter { it.fics.isNotEmpty() }
                .let { g -> if (g.size == 1 && g[0].title == "En pleine lecture") listOf(Group(null, g[0].fics)) else g }
        } else listOf(Group(null, shown))
    }
    val dupes = remember(fics, pv) { Dupes.find(fics) }
    val newCount = fics.count { it.newChapters > 0 || it.completedAlert }
    fun toggle(id: String) { selection = if (id in selection) selection - id else selection + id }

    Scaffold(
        topBar = {
            if (selection.isNotEmpty()) {
                TopAppBar(
                    title = { Text("${selection.size} sélectionnée${if (selection.size > 1) "s" else ""}") },
                    navigationIcon = { IconButton(onClick = { selection = emptySet() }) { Icon(Icons.Outlined.Close, "Annuler la sélection") } },
                    actions = {
                        IconButton(onClick = { selection = shown.map { it.id }.toSet() }) { Icon(Icons.Outlined.SelectAll, "Tout sélectionner") }
                        Column {
                            IconButton(onClick = { shelfMenu = true }) { Icon(Icons.Outlined.Bookmarks, "Ranger") }
                            DropdownMenu(shelfMenu, onDismissRequest = { shelfMenu = false }) {
                                fun done(msg: String) { shelfMenu = false; Toast.show(msg); selection = emptySet() }
                                DropdownMenuItem(text = { Text("Rangement automatique") }, leadingIcon = { Icon(Icons.Outlined.Autorenew, null) }, onClick = {
                                    selection.forEach { Library.pin(it, "") }; done("Rangées automatiquement.")
                                })
                                Shelves.all().forEach { (id, label) ->
                                    DropdownMenuItem(text = { Text("Ranger dans « $label »") }, onClick = {
                                        selection.forEach { fid -> if (id in Shelving.STATES) Library.pin(fid, id) else Library.setShelf(fid, id, true) }
                                        done("Rangées dans « $label ».")
                                    })
                                }
                                if (free.isNotEmpty()) DropdownMenuItem(text = { Text("Retirer de « ${Shelves.label(free)} »") }, onClick = {
                                    selection.forEach { Library.setShelf(it, free, false) }; shelfMenu = false; selection = emptySet()
                                })
                                androidx.compose.material3.HorizontalDivider()
                                DropdownMenuItem(text = { Text("L'histoire est terminée") }, leadingIcon = { Icon(Icons.Outlined.TaskAlt, null) }, onClick = {
                                    selection.mapNotNull { Library.get(it) }.forEach { setStatus(it, com.thousandlabs.ohara.data.FicStatus.COMPLETE) }; done("Marquées « Terminée ».")
                                })
                                DropdownMenuItem(text = { Text("L'histoire continue") }, leadingIcon = { Icon(Icons.Outlined.Autorenew, null) }, onClick = {
                                    selection.mapNotNull { Library.get(it) }.forEach { setStatus(it, com.thousandlabs.ohara.data.FicStatus.ONGOING) }; done("Marquées « En cours ».")
                                })
                            }
                        }
                        IconButton(onClick = {
                            selection.mapNotNull { Library.get(it) }.forEach { Downloads.enqueue(it) }
                            Toast.show("Ajoutées à la file de téléchargement."); selection = emptySet()
                        }) { Icon(Icons.Outlined.Download, "Télécharger") }
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, "Supprimer") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.primaryContainer)
                )
            } else {
                TopAppBar(
                    navigationIcon = { IconButton(onClick = { Nav.pop() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Retour au navigateur") } },
                    title = {
                        if (searching) OutlinedTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            placeholder = { Text("Titre, auteur, fandom, personnage…") }, modifier = Modifier.fillMaxWidth().padding(end = 4.dp)
                        ) else Text("Bibliothèque", style = MaterialTheme.typography.titleLarge.merge(SerifTitle))
                    },
                    actions = {
                        IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                            Icon(if (searching) Icons.Outlined.Close else Icons.Outlined.Search, "Chercher dans la bibliothèque")
                        }
                        if (!searching) {
                            BadgedBox(badge = { if (filterCount > 0) Badge(Modifier.padding(top = 8.dp, end = 8.dp)) { Text("$filterCount") } }) {
                                IconButton(onClick = { filters = true }) { Icon(Icons.Outlined.Tune, "Trier et filtrer") }
                            }
                            Column {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Plus") }
                                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("Ajouter des fics") }, leadingIcon = { Icon(Icons.Outlined.Add, null) }, onClick = { menu = false; Nav.push(Screen.Add) })
                                    DropdownMenuItem(text = { Text("Vérifier les nouveaux chapitres") }, leadingIcon = { Icon(Icons.Outlined.Refresh, null) }, onClick = {
                                        menu = false; UpdateChecker.checkAll(context.applicationContext); Toast.show("Recherche de nouveaux chapitres…")
                                    })
                                    DropdownMenuItem(text = { Text("Atelier") }, leadingIcon = { Icon(Icons.Outlined.EditNote, null) }, onClick = { menu = false; Nav.push(Screen.Workshop()) })
                                    DropdownMenuItem(text = { Text("Téléchargements") }, leadingIcon = { Icon(Icons.Outlined.Download, null) }, onClick = { menu = false; Nav.push(Screen.Downloads) })
                                    DropdownMenuItem(text = { Text("Rechercher dans les chapitres") }, leadingIcon = { Icon(Icons.Outlined.FindInPage, null) }, onClick = { menu = false; Nav.push(Screen.ChapterSearch()) })
                                    DropdownMenuItem(text = { Text("Statistiques de lecture") }, leadingIcon = { Icon(Icons.Outlined.BarChart, null) }, onClick = { menu = false; Nav.push(Screen.Stats) })
                                    DropdownMenuItem(text = { Text("Doublons") }, leadingIcon = { Icon(Icons.Outlined.MergeType, null) }, onClick = { menu = false; Nav.push(Screen.Duplicates) })
                                    DropdownMenuItem(text = { Text("Comment faire") }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.HelpOutline, null) }, onClick = { menu = false; Nav.push(Screen.Guide) })
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background)
                )
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            // Les quatre étagères de lecture se remplissent toutes seules (voir Shelving)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Shelves.READING to "En cours", Shelves.TO_READ to "À lire", Shelves.DONE to "Terminées", Shelves.ABANDONED to "Abandonnées", "" to "Toutes").forEach { (id, label) ->
                    val n = if (id.isEmpty()) fics.size else fics.count { id in it.shelves }
                    ShelfTab(label, n, tab == id && !everywhere) { tab = id; Prefs.putString("lib_tab", id); coll = ""; onlyNew = false }
                }
            }
            // Ce qui restreint la liste reste visible, et se retire d'un geste
            if (currentColl != null || free.isNotEmpty() || siteFilter.isNotEmpty() || onlyNew || onlyKept) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    @Composable fun tag(text: String, off: () -> Unit) = InputChip(selected = true, onClick = off, label = { Text(text) },
                        trailingIcon = { Icon(Icons.Outlined.Close, "Retirer", Modifier.size(18.dp)) })
                    if (currentColl != null) tag("Collection : ${currentColl.title}") { coll = "" }
                    if (free.isNotEmpty()) tag(Shelves.label(free)) { free = "" }
                    if (siteFilter.isNotEmpty()) tag(Site.of(siteFilter).label) { siteFilter = "" }
                    if (onlyNew) tag("Nouveautés") { onlyNew = false }
                    if (onlyKept) tag("Sur le téléphone") { onlyKept = false }
                }
            }
            if (check.running) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text("Vérification ${check.done + 1}/${check.total} : ${check.current}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(progress = { if (check.total > 0) check.done.toFloat() / check.total else 0f }, modifier = Modifier.fillMaxWidth())
                }
            } else if (check.summary.isNotEmpty()) {
                NoteCard(check.summary, icon = Icons.Outlined.Verified, action = { TextButton(onClick = { onlyNew = true }) { Text("Voir") } })
            }
            val active = jobs.filter { it.state != DownloadJob.State.ERROR }
            if (active.isNotEmpty()) {
                val run = jobs.firstOrNull { it.state == DownloadJob.State.RUNNING }
                val verify = jobs.any { it.state == DownloadJob.State.VERIFY }
                NoteCard(
                    when {
                        verify -> "Un site demande une vérification avant de continuer le téléchargement."
                        run != null -> "Téléchargement : ${run.title} (${run.done}/${run.total})" + if (active.size > 1) " · ${active.size - 1} en attente" else ""
                        else -> "${Fmt.plural(active.size, "fic")} en attente de téléchargement"
                    },
                    icon = if (verify) Icons.Outlined.ErrorOutline else Icons.Outlined.Download,
                    action = { TextButton(onClick = { Nav.push(Screen.Downloads) }) { Text("Ouvrir") } }
                )
            }
            if (fics.isEmpty()) {
                EmptyState(Icons.Outlined.LocalLibrary, "Votre bibliothèque est vide",
                    "Lisez une fic dans le navigateur : elle arrive ici toute seule après ${Fmt.number(ReadTracker.threshold.toLong())} mots lus. Vous pouvez aussi l'ajouter tout de suite depuis le menu du navigateur.") {
                    OutlinedButton(onClick = { Nav.push(Screen.Add) }) { Icon(Icons.Outlined.ContentPaste, null); Spacer(Modifier.width(8.dp)); Text("Coller un lien") }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { Nav.home() }) { Icon(Icons.Outlined.Public, null); Spacer(Modifier.width(8.dp)); Text("Ouvrir le navigateur") }
                }
            } else {
                val plain = !everywhere && free.isEmpty() && siteFilter.isEmpty() && !onlyKept && selection.isEmpty()
                val resume = if (plain && tab == Shelves.READING) shown.filter { it.lastOpened > 0 && !waiting(it) }.maxByOrNull { it.lastOpened } else null
                LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding) {
                    if (resume != null) item(key = "reprendre") { ResumeCard(resume) }
                    if (plain && tab.isEmpty()) {
                        if (dupes.isNotEmpty()) item(key = "doublons") {
                            NoteCard("${Fmt.plural(dupes.size, "doublon possible", "doublons possibles")} (même fic sur deux sites).", icon = Icons.Outlined.MergeType,
                                action = { TextButton(onClick = { Nav.push(Screen.Duplicates) }) { Text("Fusionner") } })
                        }
                        if (collections.isNotEmpty()) item(key = "collections") {
                            Text("Collections", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 6.dp))
                            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(collections, key = { it.id }) { c -> CollectionCard(c, fics) { coll = c.id } }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    if (shown.isEmpty()) item(key = "vide") {
                        when {
                            !plain -> EmptyState(Icons.Outlined.Search, "Aucune fic ici", "Retirez un filtre ou changez de recherche.")
                            tab == Shelves.READING -> EmptyState(Icons.AutoMirrored.Outlined.MenuBook, "Aucune lecture en cours", "Dès que vous ouvrez une fic, elle arrive ici et y reste tant qu'il y a une suite à lire ou à attendre.")
                            tab == Shelves.TO_READ -> EmptyState(Icons.Outlined.Bookmarks, "Rien en attente", "Les fics ajoutées sans avoir été ouvertes se rangent ici.")
                            tab == Shelves.DONE -> EmptyState(Icons.Outlined.TaskAlt, "Aucune fic terminée", "Une histoire terminée que vous lisez jusqu'au bout arrive ici toute seule.")
                            else -> EmptyState(Icons.Outlined.Inventory2, "Aucune fic abandonnée", "Les fics abandonnées par leur auteur, ou sans nouveau chapitre depuis longtemps une fois à jour, se rangent ici.")
                        }
                    }
                    groups.forEach { g ->
                        if (g.title != null) item(key = "t" + g.title) {
                            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(g.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Text("${g.fics.size}", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                            }
                        }
                        if (gridView) items(g.fics.chunked(3), key = { r -> "g" + r.first().id }) { r ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                r.forEach { f ->
                                    Box(Modifier.weight(1f)) {
                                        CoverCell(f, f.id in selection, onLongClick = { toggle(f.id) }) { if (selection.isNotEmpty()) toggle(f.id) else Nav.openFic(f.id) }
                                    }
                                }
                                repeat(3 - r.size) { Spacer(Modifier.weight(1f)) }
                            }
                        } else items(g.fics, key = { it.id }) { f ->
                            LibraryRow(f, f.id in selection, onLongClick = { toggle(f.id) }) { if (selection.isNotEmpty()) toggle(f.id) else Nav.openFic(f.id) }
                        }
                    }
                }
            }
        }
    }

    if (filters) ModalBottomSheet(onDismissRequest = { filters = false }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Trier et filtrer", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (filterCount > 0) TextButton(onClick = { free = ""; onlyNew = false; onlyKept = false; siteFilter = ""; sortIdx = 0; Prefs.putInt("lib_sort", 0) }) { Text("Tout effacer") }
            }
            FilterTitle("Affichage")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(!gridView, { gridView = false; Prefs.putBool("lib_grid", false) }, { Text("Liste") }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ViewList, null, Modifier.size(18.dp)) })
                FilterChip(gridView, { gridView = true; Prefs.putBool("lib_grid", true) }, { Text("Couvertures") }, leadingIcon = { Icon(Icons.Outlined.GridView, null, Modifier.size(18.dp)) })
            }
            FilterTitle("Trier par")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LibSort.entries.forEach { s -> FilterChip(sort == s, { sortIdx = s.ordinal; Prefs.putInt("lib_sort", s.ordinal) }, { Text(s.label) }) }
            }
            FilterTitle("Montrer seulement")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(onlyNew, { onlyNew = !onlyNew }, { Text(if (newCount > 0) "Nouveautés  $newCount" else "Nouveautés") })
                FilterChip(onlyKept, { onlyKept = !onlyKept }, { Text("Sur le téléphone") })
                listOf(Site.FFN, Site.SB, Site.WN, Site.OTHER, Site.LOCAL).filter { s -> fics.any { it.site == s } }.forEach { s ->
                    FilterChip(siteFilter == s.code, { siteFilter = if (siteFilter == s.code) "" else s.code }, { Text(s.label) })
                }
            }
            FilterTitle("Mes étagères")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Shelves.free().forEach { (id, label) ->
                    val n = fics.count { id in it.shelves }
                    FilterChip(free == id, { free = if (free == id) "" else id; if (free.isNotEmpty()) { tab = ""; Prefs.putString("lib_tab", "") } }, { Text(if (n > 0) "$label  $n" else label) })
                }
                FilterChip(false, { filters = false; newShelf = true }, { Text("Nouvelle") }, leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) })
            }
            FilterTitle("Rangement automatique")
            Text("Une fic à jour, sans nouveau chapitre depuis ce délai, passe dans « Abandonnées ». Elle en revient toute seule si l'auteur reprend.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(12 to "1 an", 24 to "2 ans", 36 to "3 ans", 0 to "Jamais").forEach { (m, l) -> FilterChip(Shelving.staleMonths == m, { Shelving.staleMonths = m }, { Text(l) }) }
            }
        }
    }
    if (newShelf) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newShelf = false },
            title = { Text("Nouvelle étagère") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Nom") }) },
            confirmButton = { TextButton(onClick = { Shelves.addCustom(name); newShelf = false }, enabled = name.isNotBlank()) { Text("Créer") } },
            dismissButton = { TextButton(onClick = { newShelf = false }) { Text("Annuler") } }
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer ${Fmt.plural(selection.size, "fic")} ?") },
            text = { Text("Les fics, leur progression, vos notes et les chapitres téléchargés seront effacés du téléphone.") },
            confirmButton = { TextButton(onClick = { selection.forEach { Library.remove(it) }; selection = emptySet(); confirmDelete = false }) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } }
        )
    }
}

@Composable
private fun FilterTitle(text: String) = Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp, bottom = 2.dp))

/** Onglet d'étagère : nom et nombre de fics. */
@Composable
private fun ShelfTab(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.clip(RoundedCornerShape(20.dp)).background(if (selected) cs.primary else cs.surfaceContainerHigh).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) cs.onPrimary else cs.onSurface)
        if (count > 0) { Spacer(Modifier.width(7.dp)); Text("$count", style = MaterialTheme.typography.labelMedium, color = (if (selected) cs.onPrimary else cs.onSurfaceVariant).copy(alpha = 0.75f)) }
    }
}

/** Ligne de la bibliothèque : grande couverture, titre, l'essentiel, progression. Le détail est sur la fiche. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun LibraryRow(f: Fic, selected: Boolean, onLongClick: () -> Unit, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(if (selected) cs.primaryContainer else Color.Transparent).combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .padding(start = 16.dp, end = 4.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        CoverTile(f, 60.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(f.title.ifBlank { "Sans titre" }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(f.fandomLabel.takeIf { f.fandoms.isNotEmpty() }, f.site.label).filterNotNull().joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val total = f.totalChapters
            val read = (f.maxChapterRead + 1).coerceIn(0, maxOf(total, 0))
            val state = when {
                f.deletedFromSite -> "Supprimée du site"
                f.completedAlert -> "L'histoire est maintenant terminée"
                f.newChapters > 0 -> Fmt.plural(f.newChapters, "nouveau chapitre", "nouveaux chapitres")
                Shelves.DONE in f.shelves -> if (f.note >= 0) "Note : ${f.note}/10" else "Lue en entier"
                Shelving.caughtUp(f) -> if (f.updated > 0) "À jour, dernier chapitre ${Fmt.relative(f.updated)}" else "À jour"
                read > 0 -> "${Fmt.plural(total - read, "chapitre")} à lire" + if (f.status == com.thousandlabs.ohara.data.FicStatus.COMPLETE) ", histoire terminée" else ""
                else -> "${Fmt.words(f.words)}, ${Fmt.plural(total, "chapitre")}"
            }
            val strong = f.newChapters > 0 || f.completedAlert
            Text(state, style = MaterialTheme.typography.bodySmall, color = if (f.deletedFromSite) cs.error else if (strong) cs.primary else cs.onSurface.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (total > 0 && read > 0 && read < total) {
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(progress = { read.toFloat() / total }, modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)), color = cs.primary, trackColor = cs.surfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text("$read/$total", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
        }
        IconButton(onClick = { Nav.push(Screen.FicDetail(f.id)) }) { Icon(Icons.Outlined.Info, "Fiche de la fic", tint = cs.onSurfaceVariant) }
    }
}

@Composable
fun DuplicatesScreen() {
    val fics by Library.fics.collectAsState()
    val pv by Prefs.version.collectAsState()
    val pairs = remember(fics, pv) { Dupes.find(fics) }
    Scaffold(topBar = { BackTopBar("Doublons", "Même histoire sur deux sites") }) { pad ->
        if (pairs.isEmpty()) {
            EmptyState(Icons.Outlined.MergeType, "Aucun doublon", "Ohara compare les titres de votre bibliothèque. Rien à fusionner pour l'instant.", Modifier.padding(pad))
            return@Scaffold
        }
        LazyColumn(Modifier.padding(pad), contentPadding = ListPadding) {
            item {
                NoteCard("Fusionner garde la fiche la plus avancée comme principale ; l'autre adresse reste connue (un lien collé ouvrira la bonne fic). Vos notes, surlignages et étagères sont réunis.")
            }
            items(pairs, key = { Dupes.pairKey(it.first, it.second) }) { (a, b) ->
                val keep = if (b.totalChapters > a.totalChapters) b else a
                val drop = if (keep === a) b else a
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(keep.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    for (f in listOf(keep, drop)) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                        SitePill(f.site); Spacer(Modifier.width(8.dp))
                        Text("${f.author} · ${Fmt.plural(f.totalChapters, "chapitre")} · ${Fmt.words(f.words)}" + if (f === keep) " · principale" else "",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { Library.mergeDuplicates(keep.id, drop.id); Toast.show("Fiches fusionnées.") }) { Text("Fusionner") }
                        TextButton(onClick = { Dupes.ignored = Dupes.ignored + Dupes.pairKey(a, b) }) { Text("Ce ne sont pas les mêmes") }
                    }
                }
                Divider()
            }
        }
    }
}

@Composable
fun DownloadsScreen() {
    val jobs by Downloads.jobs.collectAsState()
    val fics by Library.fics.collectAsState()
    val dv by Library.downloadVersion.collectAsState()
    var open by remember { mutableStateOf<String?>(null) }
    val kept = remember(fics, dv) { fics.filter { Library.downloadedCount(it.id) > 0 }.sortedByDescending { it.lastOpened } }
    Scaffold(topBar = {
        BackTopBar("Téléchargements", "${Fmt.plural(kept.size, "fic")} sur le téléphone") {
            if (jobs.any { it.state == DownloadJob.State.ERROR }) TextButton(onClick = { Downloads.clearFinishedErrors() }) { Text("Effacer les erreurs") }
        }
    }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = ListPadding) {
            if (jobs.isNotEmpty()) {
                item { SectionTitle("En cours") }
                if (jobs.any { it.state == DownloadJob.State.VERIFY }) item {
                    NoteCard("Le site demande de confirmer que vous n'êtes pas un robot. Touchez « Vérifier », cochez la case sur la page, puis le téléchargement reprendra.", icon = Icons.Outlined.ErrorOutline)
                }
                items(jobs, key = { "j" + it.ficId }) { j ->
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(j.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(
                                    when (j.state) {
                                        DownloadJob.State.WAITING -> "En attente"
                                        DownloadJob.State.RUNNING -> "${j.done}/${j.total} · ${j.message}"
                                        DownloadJob.State.PAUSED -> "En pause"
                                        DownloadJob.State.VERIFY -> "Vérification demandée par le site"
                                        DownloadJob.State.ERROR -> j.message
                                    },
                                    style = MaterialTheme.typography.bodySmall, maxLines = 2,
                                    color = if (j.state == DownloadJob.State.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            when (j.state) {
                                DownloadJob.State.RUNNING, DownloadJob.State.WAITING -> IconButton(onClick = { Downloads.pause(j.ficId) }) { Icon(Icons.Outlined.Pause, "Pause") }
                                DownloadJob.State.PAUSED, DownloadJob.State.ERROR -> IconButton(onClick = { Downloads.resume(j.ficId) }) { Icon(Icons.Outlined.PlayArrow, "Reprendre") }
                                DownloadJob.State.VERIFY -> TextButton(onClick = { j.verifyUrl?.let { u -> BrowserHolder.verifying = true; Nav.openBrowser(u) } }) { Text("Vérifier") }
                            }
                            IconButton(onClick = { Downloads.cancel(j.ficId) }) { Icon(Icons.Outlined.Close, "Retirer de la file") }
                        }
                        if (j.state == DownloadJob.State.RUNNING && j.total > 0) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(progress = { j.done.toFloat() / j.total }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Divider()
                }
            }
            item { SectionTitle("Sur le téléphone") }
            if (kept.isEmpty()) item {
                EmptyState(Icons.Outlined.Download, "Aucun chapitre gardé",
                    "Les chapitres que vous lisez sont gardés pour les fics de votre bibliothèque. Pour tout télécharger : menu du navigateur › « Télécharger la fic », ou bouton « Télécharger » sur la fiche.")
            }
            items(kept, key = { "k" + it.id }) { f ->
                val n = Library.downloadedCount(f.id)
                Column {
                    Row(Modifier.fillMaxWidth().clickable { open = if (open == f.id) null else f.id }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        CoverTile(f)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(f.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                            Text("$n chapitre${if (n > 1) "s" else ""} sur ${maxOf(f.totalChapters, n)} · lisibles sans connexion",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val first = Library.downloadedSet(f.id).let { set -> if (f.progressChapter in set) f.progressChapter else set.minOrNull() }
                        if (first != null) FilledTonalButtonCompact("Lire") { BrowserHolder.openOffline(f.id, first) }
                    }
                    if (open == f.id) {
                        Library.downloadedSet(f.id).sorted().forEach { i ->
                            Row(Modifier.fillMaxWidth().clickable { BrowserHolder.openOffline(f.id, i) }.padding(start = 78.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.width(36.dp))
                                Text(f.chapters.getOrNull(i)?.title ?: "Chapitre ${i + 1}", style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                                    color = if (i == f.progressChapter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    Divider()
                }
            }
        }
    }
}

@Composable
fun FilledTonalButtonCompact(label: String, onClick: () -> Unit) {
    androidx.compose.material3.FilledTonalButton(onClick = onClick,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { Text(label) }
}

/** Petit utilitaire : score d'une fic de la bibliothèque (pour l'afficher sur la fiche). */
fun libraryScore(f: Fic) = Scoring.score(f)

/** Carte « Reprendre la lecture » en haut de la bibliothèque. */
@Composable
fun ResumeCard(f: Fic, label: Boolean = true) {
    val cs = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        color = cs.primaryContainer, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(Modifier.clickable { Nav.openFic(f.id) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverTile(f, 72.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (label) Text("Reprendre la lecture", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                Text(f.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = cs.onPrimaryContainer)
                val total = f.totalChapters
                Text("Chapitre ${f.progressChapter + 1}" + (if (total > 0) " sur $total" else "") + " · ouverte ${Fmt.relative(f.lastOpened)}",
                    style = MaterialTheme.typography.bodySmall, color = cs.onPrimaryContainer.copy(alpha = 0.75f))
                if (total > 0) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(progress = { ((f.maxChapterRead + 1).coerceAtLeast(f.progressChapter)).toFloat() / total },
                        modifier = Modifier.fillMaxWidth().height(4.dp), color = cs.primary, trackColor = cs.surface.copy(alpha = 0.6f))
                }
            }
            Spacer(Modifier.width(10.dp))
            androidx.compose.material3.FilledIconButton(onClick = { Nav.openFic(f.id) }) {
                Icon(Icons.Outlined.PlayArrow, "Reprendre")
            }
        }
    }
}


/** Carte d'une collection automatique : trois couvertures, le titre et le nombre de fics. */
@Composable
private fun CollectionCard(c: com.thousandlabs.ohara.discover.Collections.Coll, fics: List<Fic>, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val covers = remember(c, fics) { fics.filter { it.id in c.ids }.sortedByDescending { maxOf(it.lastOpened, it.updated) }.take(3) }
    Column(Modifier.width(158.dp).clip(RoundedCornerShape(16.dp)).background(cs.surfaceContainerHigh).clickable(onClick = onClick).padding(10.dp)) {
        Box(Modifier.fillMaxWidth().height(78.dp)) {
            covers.forEachIndexed { i, f ->
                Box(Modifier.padding(start = (i * 34).dp).clip(RoundedCornerShape(8.dp))) { CoverTile(f, 56.dp) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(c.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("${Fmt.plural(c.size, "fic")} · ${c.subtitle}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Une fic en affichage « couvertures » : couverture, titre, progression ; appui long pour sélectionner, « i » pour la fiche. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CoverCell(f: Fic, selected: Boolean, onLongClick: () -> Unit, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            CoverTile(f, maxWidth)
            if (selected) Box(Modifier.matchParentSize().clip(RoundedCornerShape(8.dp)).background(cs.primary.copy(alpha = 0.35f))) {
                Icon(Icons.Outlined.CheckCircle, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(36.dp))
            }
            if (f.newChapters > 0) Text("+${f.newChapters}", color = cs.onPrimary, style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).background(cs.primary, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
            Icon(Icons.Outlined.Info, "Fiche de la fic", tint = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(26.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Color.Black.copy(alpha = 0.4f)).clickable { Nav.push(Screen.FicDetail(f.id)) }.padding(4.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(f.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        val total = f.totalChapters
        if (total > 0 && f.maxChapterRead >= 0) {
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(progress = { ((f.maxChapterRead + 1).toFloat() / total).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(3.dp), color = cs.primary, trackColor = cs.surfaceVariant)
        }
    }
}
