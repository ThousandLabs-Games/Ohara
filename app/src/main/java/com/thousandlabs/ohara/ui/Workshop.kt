package com.thousandlabs.ohara.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thousandlabs.ohara.data.Fic
import com.thousandlabs.ohara.data.Highlight
import com.thousandlabs.ohara.data.Library
import com.thousandlabs.ohara.data.Shelves
import com.thousandlabs.ohara.data.Site
import com.thousandlabs.ohara.export.ClaudePack
import com.thousandlabs.ohara.export.SendMode

/**
 * Atelier : tout ce qui sert à écrire avec Claude, fic par fic. Passages annotés en lisant, envies pour la suite,
 * mémoire de l'histoire, et les envois les plus légers possibles.
 */
@Composable
fun WorkshopScreen(ficId: String?) {
    if (ficId == null) WorkshopList() else WorkshopFic(ficId)
}

@Composable
private fun WorkshopList() {
    val fics by Library.fics.collectAsState()
    val list = remember(fics) {
        fics.filter { it.site == Site.LOCAL || Shelves.CLAUDE in it.shelves || it.ideas.isNotBlank() || it.memory.isNotBlank() || it.highlights.isNotEmpty() }
            .sortedByDescending { maxOf(it.lastOpened, it.addedAt) }
    }
    Scaffold(topBar = { BackTopBar("Atelier", "Écrire avec Claude") }) { pad ->
        if (list.isEmpty()) {
            EmptyState(Icons.Outlined.EditNote, "Rien dans l'atelier",
                "Les fics importées arrivent ici toutes seules. Pour une fic en ligne, annotez un passage en lisant (appui long › « Noter ») ou ouvrez sa fiche › « Atelier ».", Modifier.padding(pad))
            return@Scaffold
        }
        LazyColumn(Modifier.padding(pad), contentPadding = ListPadding) {
            items(list, key = { it.id }) { f ->
                Row(Modifier.fillMaxWidth().clickable { Nav.push(Screen.Workshop(f.id)) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CoverTile(f, 52.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Lu ${(f.maxChapterRead + 1).coerceAtLeast(0)} sur ${Fmt.plural(f.totalChapters, "chapitre")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val notes = ClaudePack.newNotes(f).size
                        val bits = listOfNotNull(
                            notes.takeIf { it > 0 }?.let { Fmt.plural(it, "remarque à envoyer", "remarques à envoyer") },
                            "envies notées".takeIf { f.ideas.isNotBlank() },
                            "mémoire à jour".takeIf { f.memory.isNotBlank() && f.memoryUpTo >= f.totalChapters },
                            "mémoire à compléter".takeIf { f.memory.isNotBlank() && f.memoryUpTo < f.totalChapters })
                        if (bits.isNotEmpty()) Text(bits.joinToString(" · ").replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Divider()
            }
        }
    }
}

@Composable
private fun WorkshopFic(ficId: String) {
    val context = LocalContext.current
    val fics by Library.fics.collectAsState()
    val f = fics.firstOrNull { it.id == ficId }
    if (f == null) {
        Scaffold(topBar = { BackTopBar("Atelier") }) { pad -> EmptyState(Icons.Outlined.EditNote, "Cette fic n'est plus dans la bibliothèque", "", Modifier.padding(pad)) }
        return
    }
    var sheet by remember { mutableStateOf<Pair<SendMode, String>?>(null) }
    var editNote by remember { mutableStateOf<Highlight?>(null) }
    val fresh = ClaudePack.newNotes(f)
    val hasRemarks = fresh.isNotEmpty() || f.ideas.isNotBlank()
    val cs = MaterialTheme.colorScheme

    Scaffold(topBar = {
        BackTopBar("Atelier", f.title) {
            IconButton(onClick = { Nav.openFic(f.id) }) { Icon(Icons.AutoMirrored.Outlined.MenuBook, "Reprendre la lecture") }
            IconButton(onClick = { Nav.push(Screen.FicDetail(f.id)) }) { Icon(Icons.Outlined.Info, "Fiche de la fic") }
        }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 48.dp)) {
            // --- la suite
            Block("Demander la suite") {
                Text(if (hasRemarks) "À envoyer : ${listOfNotNull(fresh.size.takeIf { it > 0 }?.let { Fmt.plural(it, "remarque") }, "vos envies".takeIf { f.ideas.isNotBlank() }).joinToString(" et ")}. Un message court, sans aucun chapitre, à coller dans la conversation où la fic s'écrit."
                    else "Annotez des passages en lisant ou notez vos envies ci-dessous : elles partiront en un message court, sans aucun chapitre.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { sheet = SendMode.NOTES to "suite" }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Outlined.Send, null); Spacer(Modifier.width(8.dp)); Text("Demander la suite")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { sheet = SendMode.NOTES to "corriger" }, enabled = fresh.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("Corriger", maxLines = 1) }
                    OutlinedButton(onClick = { sheet = SendMode.SMART to "pistes" }, modifier = Modifier.weight(1f)) { Text("Trois pistes", maxLines = 1) }
                }
            }
            // --- envies
            Block("Mes envies pour la suite") {
                var ideas by remember(f.id, f.notesSentAt) { mutableStateOf(f.ideas) }
                // une envie ajoutée depuis le navigateur pendant que l'écran est ouvert
                LaunchedEffect(f.ideas) { if (f.ideas != ideas) ideas = f.ideas }
                OutlinedTextField(ideas, { v -> ideas = v; Library.update(f.id) { it.copy(ideas = v) } }, minLines = 3, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Un combat, un retour, une réplique, une relation à creuser…") })
                if (f.ideas.isBlank() && f.lastIdeas.isNotBlank()) TextButton(onClick = { Library.update(f.id) { it.copy(ideas = it.lastIdeas) } }) { Text("Reprendre les envies du dernier envoi") }
            }
            // --- remarques
            Block(if (f.highlights.isEmpty()) "Passages annotés" else "Passages annotés (${f.highlights.size})") {
                if (f.highlights.isEmpty()) Text("En lisant, appui long sur une phrase › « Noter » : dites ce qui vous plaît ou vous gêne. Claude saura exactement de quelle phrase vous parlez.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                f.highlights.sortedWith(compareBy({ it.createdAt <= f.notesSentAt }, { it.chapter }, { it.createdAt })).forEach { h ->
                    val sent = h.createdAt <= f.notesSentAt
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { editNote = h }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Chapitre ${h.chapter + 1}" + if (sent) " · déjà envoyé" else "", style = MaterialTheme.typography.labelSmall, color = if (sent) cs.onSurfaceVariant else cs.primary)
                            Text("« ${h.text} »", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            if (h.note.isNotBlank()) Text(h.note, style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(onClick = { Library.update(f.id) { it.copy(highlights = it.highlights - h) } }) { Icon(Icons.Outlined.Delete, "Supprimer", tint = cs.outline) }
                    }
                }
            }
            // --- mémoire
            Block("Mémoire de l'histoire") {
                Text(when {
                    f.memory.isBlank() -> "Un résumé dense que Claude écrit une fois. Ensuite, elle remplace le texte de tous les anciens chapitres : une nouvelle conversation démarre avec quelques milliers de tokens au lieu de centaines de milliers."
                    f.memoryUpTo >= f.totalChapters -> "À jour jusqu'au chapitre ${f.memoryUpTo}, ${Fmt.words(Library.countWords(f.memory).toLong())}."
                    else -> "Couvre les chapitres 1 à ${f.memoryUpTo} sur ${f.totalChapters}, ${Fmt.words(Library.countWords(f.memory).toLong())}."
                }, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                if (f.site == Site.LOCAL && f.memory.isBlank()) Text("Fic écrite par Claude : demandez-la dans la conversation où elle s'écrit, aucun chapitre n'est à renvoyer.",
                    style = MaterialTheme.typography.bodySmall, color = cs.primary, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // mémoire existante : seuls les chapitres parus depuis partent en entier
                    OutlinedButton(onClick = { sheet = (if (f.memory.isNotBlank()) SendMode.SMART else if (f.site == Site.LOCAL) SendMode.NOTES else SendMode.FULL) to "memoire" }, modifier = Modifier.weight(1f)) {
                        Text(if (f.memory.isBlank()) "La demander" else "La mettre à jour", maxLines = 1)
                    }
                    FilledTonalButton(onClick = {
                        val t = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                        if (t.length < 200) Toast.show("Copiez d'abord la mémoire écrite par Claude (réponse entière), puis touchez « Coller ».")
                        else {
                            Library.update(f.id) { it.copy(memory = t, memoryUpTo = (if (it.site == Site.LOCAL) it.totalChapters else if (it.claudeUpTo > 0) it.claudeUpTo else it.maxChapterRead + 1).coerceIn(1, it.totalChapters.coerceAtLeast(1))) }
                            Toast.show("Mémoire enregistrée.")
                        }
                    }, modifier = Modifier.weight(1f)) { Icon(Icons.Outlined.ContentPaste, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Coller", maxLines = 1) }
                }
                if (f.memory.isNotBlank()) {
                    var open by remember { mutableStateOf(false) }
                    TextButton(onClick = { open = !open }) { Text(if (open) "Replier" else "Lire et corriger") }
                    if (open) {
                        var m by remember(f.id, f.memoryUpTo) { mutableStateOf(f.memory) }
                        OutlinedTextField(m, { v -> m = v; Library.update(f.id) { it.copy(memory = v) } }, modifier = Modifier.fillMaxWidth(), minLines = 6, textStyle = MaterialTheme.typography.bodySmall)
                        var up by remember(f.id, f.memoryUpTo) { mutableStateOf(f.memoryUpTo.toString()) }
                        OutlinedTextField(up, { v -> up = v.filter(Char::isDigit); up.toIntOrNull()?.let { n -> Library.update(f.id) { it.copy(memoryUpTo = n.coerceIn(0, it.totalChapters)) } } },
                            label = { Text("Couvre jusqu'au chapitre") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                }
            }
            // --- nouvelle conversation
            Block("Nouvelle conversation") {
                Text("Pour repartir de zéro sans tout renvoyer : la mémoire, une ligne de repère par ancien chapitre et les derniers chapitres en entier.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { sheet = SendMode.SMART to "continuer" }, modifier = Modifier.weight(1f)) { Text("Envoi économe", maxLines = 1) }
                    OutlinedButton(onClick = { sheet = SendMode.STYLE to "nouvelle" }, modifier = Modifier.weight(1f)) { Text("Même style", maxLines = 1) }
                }
            }
        }
    }
    sheet?.let { (m, p) -> ClaudeSheet(f, m, p) { sheet = null } }
    editNote?.let { h -> NoteDialog(h.text, h.note, "Chapitre ${h.chapter + 1}", onDismiss = { editNote = null }) { n ->
        Library.update(f.id) { cur -> cur.copy(highlights = cur.highlights.map { if (it == h) it.copy(note = n, createdAt = System.currentTimeMillis()) else it }) }
        editNote = null
    } }
}

@Composable
private fun Block(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        content()
    }
}

/** Remarque sur un passage : ce qui plaît, ce qui gêne. */
@Composable
fun NoteDialog(passage: String, note0: String = "", where: String = "", onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var note by remember { mutableStateOf(note0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (where.isBlank()) "Noter ce passage" else where) },
        text = {
            Column {
                Text("« ${passage.take(260)}${if (passage.length > 260) "…" else ""} »", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(note, { note = it }, minLines = 2, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Votre remarque (facultatif)") })
                FlowChips(listOf("J'adore", "Trop répétitif", "Hors personnage", "Incohérent", "Trop long", "À développer")) { c -> note = if (note.isBlank()) c else "$note. $c" }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(note.trim()) }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowChips(list: List<String>, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
        list.forEach { c -> SuggestionChip(onClick = { onPick(c) }, label = { Text(c) }) }
    }
}

/** Ajoute une envie pour la suite depuis le navigateur, sans quitter le chapitre. */
@Composable
fun IdeaDialog(f: Fic, onDismiss: () -> Unit) {
    var t by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Noter une envie") },
        text = {
            Column {
                Text("Pour la suite de « ${f.title} ». Elle attend dans l'Atelier et partira avec votre prochain message à Claude.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(t, { t = it }, minLines = 3, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = t.isNotBlank(), onClick = {
            Library.update(f.id) { it.copy(ideas = (if (it.ideas.isBlank()) "" else it.ideas.trimEnd() + "\n") + "- (ch. ${it.progressChapter + 1}) " + t.trim()) }
            Toast.show("Envie notée dans l'Atelier."); onDismiss()
        }) { Text("Ajouter") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}
