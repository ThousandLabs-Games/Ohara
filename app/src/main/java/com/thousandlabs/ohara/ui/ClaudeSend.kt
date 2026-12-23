package com.thousandlabs.ohara.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.thousandlabs.ohara.data.Fic
import com.thousandlabs.ohara.data.Library
import com.thousandlabs.ohara.data.Prefs
import com.thousandlabs.ohara.data.Shelves
import com.thousandlabs.ohara.export.ClaudePack
import com.thousandlabs.ohara.export.Exporter
import com.thousandlabs.ohara.export.SendMode
import com.thousandlabs.ohara.export.SendPlan
import com.thousandlabs.ohara.export.TextCache
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.thousandlabs.ohara.download.DownloadService
import com.thousandlabs.ohara.download.Notify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Envoi en un geste à l'appli Claude : les fichiers du pack et une consigne prête. */
object ClaudeSend {
    const val PACKAGE = "com.anthropic.claude"

    fun send(context: Context, files: List<File>, prompt: String) {
        if (files.isEmpty()) { sendText(context, prompt); return }
        val uris = ArrayList<Uri>(files.map { FileProvider.getUriForFile(context, "${context.packageName}.fichiers", it) })
        val clip = ClipData.newRawUri(files.first().name, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        fun intent() = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = "text/plain"
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.first()) else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            putExtra(Intent.EXTRA_TEXT, prompt)
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        // La consigne est aussi copiée : certaines applis ne reprennent pas le texte quand il y a des fichiers.
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Consigne pour Claude", prompt))
        }
        try {
            context.startActivity(intent().setPackage(PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Toast.show("Envoyé à Claude. La consigne est aussi copiée : collez-la si elle n'apparaît pas.")
        } catch (_: ActivityNotFoundException) {
            Toast.show("L'appli Claude n'est pas installée : choisissez où envoyer les fichiers.")
            context.startActivity(Intent.createChooser(intent(), "Envoyer à Claude").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/** Message sans fichier (remarques, envies) : l'envoi le plus léger. */
private fun sendText(context: Context, prompt: String) {
    fun intent() = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, prompt)
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Message pour Claude", prompt))
    }
    try {
        context.startActivity(intent().setPackage(ClaudeSend.PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Toast.show("Envoyé à Claude. Le message est aussi copié : vous pouvez le coller dans la conversation de cette fic.")
    } catch (_: ActivityNotFoundException) {
        Toast.show("L'appli Claude n'est pas installée : choisissez où envoyer le message.")
        context.startActivity(Intent.createChooser(intent(), "Envoyer à Claude").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Une préparation d'envoi à Claude en cours (ou terminée, en attente d'un geste pour ouvrir Claude). */
data class ClaudeTask(
    val ficId: String,
    val title: String,
    val message: String,
    val done: Int = 0,
    val total: Int = 0,
    val ready: ClaudePrep.Ready? = null
)

/**
 * Préparation des fichiers pour Claude, indépendante de l'écran : elle continue si la fenêtre est fermée
 * ou si l'on quitte Ohara (service de premier plan avec notification). Quand Ohara n'est pas à l'écran à la fin,
 * Android interdit d'ouvrir une autre appli : une notification « Prêt à envoyer à Claude » attend alors un geste,
 * et l'envoi part aussi tout seul dès qu'on revient dans Ohara.
 */
object ClaudePrep {
    class Ready(val files: List<File>, val prompt: String, val ficId: String, val plan: SendPlan)

    /** Ouvre Claude, puis retient ce qui est parti : le prochain envoi ne portera que le nouveau. */
    private fun deliver(context: Context, r: Ready) {
        ClaudeSend.send(context, r.files, r.prompt)
        Library.update(r.ficId) { f ->
            val chapters = r.plan.mode == SendMode.SMART || r.plan.mode == SendMode.NEW || r.plan.mode == SendMode.FULL
            val remarks = r.plan.mode != SendMode.STYLE && r.plan.remarks
            f.copy(
                claudeUpTo = if (chapters) maxOf(f.claudeUpTo, r.plan.range.to + 1) else f.claudeUpTo,
                notesSentAt = if (remarks) System.currentTimeMillis() else f.notesSentAt,
                lastIdeas = if (remarks && f.ideas.isNotBlank()) f.ideas else f.lastIdeas,
                ideas = if (remarks) "" else f.ideas
            )
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val _state = MutableStateFlow<ClaudeTask?>(null)
    val state: StateFlow<ClaudeTask?> = _state.asStateFlow()

    /** Ohara est-elle à l'écran ? (tenu à jour par l'activité principale) */
    @Volatile var visible = false
        private set

    fun start(context: Context, fic: Fic, plan: SendPlan, prompt: String) {
        val app = context.applicationContext
        job?.cancel()
        Notify.cancelClaude(app)
        _state.value = ClaudeTask(fic.id, fic.title, "Préparation…")
        DownloadService.start(app)
        job = scope.launch {
            try {
                val built = withContext(Dispatchers.IO) {
                    var lastRefresh = 0L
                    ClaudePack.build(app, fic, plan) { msg, d, t ->
                        _state.update { it?.copy(message = msg, done = d, total = t) }
                        // la notification est rafraîchie au plus trois fois par seconde
                        val now = System.currentTimeMillis()
                        if (now - lastRefresh > 330) { lastRefresh = now; DownloadService.refresh(app) }
                    }
                }
                Library.setShelf(fic.id, Shelves.CLAUDE, true)
                val note = if (built.missing > 0) "\n(${built.missing} chapitre${if (built.missing > 1) "s manquent" else " manque"} dans le fichier : pas encore sur mon téléphone.)" else ""
                val ready = Ready(built.files, prompt + note, fic.id, plan)
                if (visible && !Locker.locked) {
                    _state.value = null
                    deliver(app, ready)
                } else {
                    _state.update { it?.copy(message = "Prêt : touchez la notification pour ouvrir Claude.", ready = ready) }
                    Notify.claudeReady(app, fic.title)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = null
                val msg = "Préparation impossible : ${e.message ?: "erreur inconnue"}"
                Toast.show(msg)
                if (!visible) Notify.claudeFailed(app, msg)
            } finally {
                DownloadService.refresh(app)
            }
        }
    }

    fun cancel(context: Context) {
        job?.cancel()
        job = null
        _state.value = null
        Notify.cancelClaude(context.applicationContext)
        DownloadService.refresh(context.applicationContext)
        Toast.show("Envoi à Claude annulé.")
    }

    /** Ohara revient à l'écran : si des fichiers attendent, on les envoie maintenant. */
    fun onVisible(context: Context) {
        visible = true
        val ready = _state.value?.ready ?: return
        _state.value = null
        Notify.cancelClaude(context.applicationContext)
        DownloadService.refresh(context.applicationContext)
        deliver(context, ready)
    }

    fun markVisible() { visible = true }

    fun onHidden() { visible = false }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ClaudeSheet(fic0: Fic, mode0: SendMode? = null, prompt0: String? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val fic = remember { Library.get(fic0.id) ?: Library.upsert(fic0) }
    val total = fic.totalChapters.coerceAtLeast(1)
    val kept = remember { (0 until total).count { Library.hasChapter(fic.id, it) } }
    // Par défaut : jusqu'au dernier chapitre lu (ou tout, si rien n'a été lu).
    val lastRead = if (fic.maxChapterRead >= 0) fic.maxChapterRead + 1 else total
    var from by remember { mutableStateOf("1") }
    // mise à jour d'une mémoire : tout ce qui est paru depuis part en entier
    val refresh = prompt0 == "memoire" && fic.memory.isNotBlank()
    var to by remember { mutableStateOf((if (prompt0 == "memoire") total else lastRead.coerceIn(1, total)).toString()) }
    var mode by remember { mutableStateOf(mode0 ?: SendMode.of(Prefs.getString("claude_mode", "econome")).let { if (it == SendMode.NOTES || it == SendMode.NEW) SendMode.SMART else it }) }
    var lastFull by remember { mutableIntStateOf(if (refresh) (total - fic.memoryUpTo).coerceIn(1, total) else Prefs.getInt("claude_last", 3)) }
    var onlyKept by remember { mutableStateOf(false) }
    var direct by remember { mutableStateOf(ClaudePack.direct) }
    val range = run {
        val a = (from.toIntOrNull() ?: 1).coerceIn(1, total) - 1
        Exporter.Range(a, ((to.toIntOrNull() ?: total).coerceIn(a + 1, total)) - 1)
    }
    var chosen by remember { mutableStateOf(prompt0 ?: Prefs.getString("claude_prompt", "continuer")) }
    val prompts = remember(range, mode, lastFull, direct) { ClaudePack.prompts(fic, SendPlan(range, mode, lastFull)) }
    val current = (prompts.firstOrNull { it.id == chosen } ?: prompts.first()).id
    val plan = SendPlan(range, mode, lastFull, onlyKept, remarks = current in ClaudePack.WITH_REMARKS)
    var text by remember(prompts, current) { mutableStateOf(prompts.first { it.id == current }.text) }
    // Le texte est préparé dès l'ouverture : à l'envoi, tout est déjà prêt.
    LaunchedEffect(Unit) { TextCache.warm(fic.id) }
    var size by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    LaunchedEffect(plan) {
        size = withContext(Dispatchers.IO) { ClaudePack.tokens(ClaudePack.estimate(fic, plan)) to ClaudePack.tokens(ClaudePack.estimate(fic, plan.copy(mode = SendMode.FULL))) }
    }
    val task by ClaudePrep.state.collectAsState()
    val mine = task?.takeIf { it.ficId == fic.id }
    val other = task?.takeIf { it.ficId != fic.id }

    // La préparation de cette fic vient de se terminer (envoyée, annulée ou en erreur) : la fenêtre se ferme.
    var started by remember { mutableStateOf(mine != null) }
    LaunchedEffect(mine == null) {
        if (mine != null) started = true
        else if (started) onDismiss()
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Text("Envoyer à Claude", style = MaterialTheme.typography.titleLarge)
            if (mine != null) {
                Spacer(Modifier.height(16.dp))
                Text(mine.message, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                if (mine.total > 0 && mine.ready == null) {
                    LinearProgressIndicator(progress = { mine.done.toFloat() / mine.total }, modifier = Modifier.fillMaxWidth())
                } else if (mine.ready == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
                Text("Vous pouvez fermer cette fenêtre ou quitter Ohara : la préparation continue. Si Ohara n'est plus à l'écran à la fin, une notification vous permet d'ouvrir Claude d'un geste.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Row {
                    OutlinedButton(onClick = { ClaudePrep.cancel(context) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Close, null); Spacer(Modifier.width(8.dp)); Text("Annuler")
                    }
                    Spacer(Modifier.width(12.dp))
                    if (mine.ready != null) Button(onClick = { ClaudePrep.onVisible(context) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.AutoMirrored.Outlined.Send, null); Spacer(Modifier.width(8.dp)); Text("Ouvrir Claude")
                    } else Button(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Continuer en fond") }
                }
            } else {
                Text(fic.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(14.dp))
                SendMode.entries.forEach { m ->
                    val ok = m != SendMode.NEW || fic.claudeUpTo in 1 until total
                    ModeRow(m, mode == m, ok, if (m == SendMode.NEW && fic.claudeUpTo > 0) "Claude a déjà reçu ${Fmt.plural(fic.claudeUpTo, "chapitre")}. " else "") {
                        mode = m; Prefs.putString("claude_mode", m.id)
                    }
                }
                size?.let { (now, full) ->
                    val less = if (full > 0) (100 - now * 100 / full).toInt().coerceAtMost(99) else 0
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Environ ${Fmt.number(now)} tokens", style = MaterialTheme.typography.titleSmall)
                            Text(if (mode == SendMode.FULL) "Tout le texte des chapitres choisis" else "Contre ${Fmt.number(full)} pour le texte complet",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (less > 0) Text("−$less %", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (mode != SendMode.NOTES) {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(from, { from = it.filter(Char::isDigit) }, label = { Text("Du chapitre") }, singleLine = true, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(12.dp))
                        OutlinedTextField(to, { to = it.filter(Char::isDigit) }, label = { Text("au chapitre") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                if (mode == SendMode.SMART) {
                    Spacer(Modifier.height(8.dp))
                    Text("Derniers chapitres envoyés en entier", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 2, 3, 5, 10).forEach { n -> FilterChip(lastFull == n, { lastFull = n; Prefs.putInt("claude_last", n) }, { Text("$n") }) }
                    }
                    Text(if (fic.memory.isNotBlank()) "La mémoire de la fic couvre les chapitres 1 à ${fic.memoryUpTo} : elle remplace leur texte."
                        else "Pas encore de mémoire pour cette fic : choisissez la consigne « Créer la mémoire », puis collez la réponse dans l'Atelier. Les envois suivants seront bien plus précis.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val need = remember(plan) { ClaudePack.needed(fic, plan).count { !Library.hasChapter(fic.id, it) } }
                if (need > 0) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (onlyKept) "${Fmt.plural(need, "chapitre manquant", "chapitres manquants")} : ils ne partiront pas."
                            else "${Fmt.plural(need, "chapitre")} à télécharger d'abord ($kept sur $total déjà sur le téléphone).",
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onlyKept = !onlyKept }) { Text(if (onlyKept) "Les télécharger" else "Envoyer sans eux") }
                    }
                } else if (mode != SendMode.NOTES) Text("Tout est déjà sur le téléphone : l'envoi part tout de suite.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(12.dp))
                Text("Consigne", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    prompts.forEach { p -> FilterChip(current == p.id, { chosen = p.id; if (mode != SendMode.NOTES) Prefs.putString("claude_prompt", p.id) }, { Text(p.label) }) }
                }
                OutlinedTextField(text, { text = it }, minLines = 4, maxLines = 10, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Modifiez ce qui est entre crochets avant d'envoyer.") })
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Réponse directe", style = MaterialTheme.typography.bodyMedium)
                        Text("Pas de récapitulatif ni de commentaire : la réponse coûte moins aussi.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(direct, { direct = it; ClaudePack.direct = it })
                }
                Spacer(Modifier.height(12.dp))
                if (other != null) Text("« ${other.title} » est déjà en préparation : un nouvel envoi la remplacera.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                Button(onClick = {
                    started = true
                    ClaudePrep.start(context, fic, plan, text)
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Outlined.Send, null); Spacer(Modifier.width(8.dp)); Text("Envoyer à Claude")
                }
            }
        }
    }
}

@Composable
private fun ModeRow(m: SendMode, selected: Boolean, enabled: Boolean, extra: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(shape)
            .background(if (selected) cs.primaryContainer else cs.surfaceContainerLow)
            .border(1.dp, if (selected) cs.primary else cs.outlineVariant, shape)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(m.label, style = MaterialTheme.typography.titleSmall, color = if (enabled) cs.onSurface else cs.outline)
            if (selected || !enabled) Text(if (enabled) extra + m.help else "Disponible quand un premier envoi a eu lieu et que d'autres chapitres sont parus.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        if (selected) Icon(Icons.Outlined.Check, null, tint = cs.primary)
    }
}
