package com.thousandlabs.ohara.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.thousandlabs.ohara.data.Library
import com.thousandlabs.ohara.net.Http
import com.thousandlabs.ohara.privacy.Privacy
import kotlinx.coroutines.delay
import java.net.URLEncoder

/**
 * Recherche tactile, comme sur Chrome : un appui long sur un mot ou un nom ouvre en bas un panneau de recherche
 * (infos, photos) sans quitter la page. On le tire vers le haut pour l'agrandir, vers le bas pour le fermer.
 */
object TouchSearch {
    /** Une sélection courte (un mot, un nom, quelques mots) ouvre le panneau d'elle-même. */
    fun isTerm(s: String): Boolean {
        val x = s.trim()
        return x.length in 2..60 && !x.contains('\n') && x.split(Regex("\\s+")).size <= 5
    }

    /** Le texte à chercher : espaces nettoyés, ponctuation et guillemets retirés aux deux bouts. */
    fun clean(s: String): String =
        s.replace(Regex("\\s+"), " ").trim().trim { it in "\"«»“”‘’'.,;:!?()[]…—–-" }.take(120).trim()

    fun url(query: String, images: Boolean): String {
        val q = URLEncoder.encode(query, "UTF-8")
        return "https://www.google.com/search?q=$q&hl=fr" + if (images) "&tbm=isch" else ""
    }

    private val GOOGLE = Regex("^(.+\\.)?(google\\.[a-z.]+|gstatic\\.com|googleusercontent\\.com|googleapis\\.com)$")

    fun isGoogle(host: String?): Boolean = host != null && GOOGLE.matches(host.lowercase())

    /** Ferme le panneau et retire la sélection dans la page. */
    fun close(t: Tab) {
        t.web?.evaluateJavascript("var s=window.getSelection();if(s)s.removeAllRanges();", null)
        t.selection = null
        t.search = null
        t.searchOff = null
        t.searchFull = false
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun searchWebViewFor(ctx: Context, t: Tab, onLoading: (Boolean) -> Unit, openExternal: (String) -> Unit): WebView {
        val w = WebView(ctx)
        Privacy.configure(w, private = t.private)
        w.settings.userAgentString = Http.userAgent
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url ?: return false
                val scheme = u.scheme ?: ""
                if (scheme != "http" && scheme != "https") return true
                if (isGoogle(u.host)) {
                    if (u.path == "/url") {
                        val real = u.getQueryParameter("q") ?: u.getQueryParameter("url")
                        if (real != null && real.startsWith("http")) { openExternal(real); return true }
                    }
                    return false
                }
                openExternal(u.toString())
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                onLoading(true)
                // Un lien de résultat qui change de page sans passer par le panneau : il s'ouvre dans un onglet.
                if (url != null && url.startsWith("http") && !isGoogle(runCatching { Uri.parse(url).host }.getOrNull())) {
                    view?.stopLoading()
                    openExternal(url)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) { onLoading(false) }
        }
        return w
    }
}

private const val PEEK = 0.42f
private const val FULL = 0.9f

/** Le panneau de recherche, posé en bas de l'écran du navigateur. */
@Composable
fun TouchSearchPanel(t: Tab, modifier: Modifier = Modifier) {
    val sel = t.selection
    val enabled = SiteRules.on(SiteRules.Feature.SEARCH, t.url)

    // Ouverture automatique : une sélection courte ouvre le panneau, et le suit quand la sélection change.
    LaunchedEffect(sel?.first, enabled) {
        val txt = sel?.first ?: return@LaunchedEffect
        if (!enabled || !TouchSearch.isTerm(txt) || t.searchOff == txt) return@LaunchedEffect
        val term = TouchSearch.clean(txt)
        if (term.length < 2) return@LaunchedEffect
        delay(150)
        t.search = term
    }
    // Une nouvelle page ferme le panneau.
    LaunchedEffect(t.url) { t.search = null; t.searchOff = null; t.searchFull = false }

    val term = t.search ?: return
    BackHandler(true) { TouchSearch.close(t) }

    val fandom = remember(t.url) { BrowserHolder.ficInfo(t.url)?.let { Library.get(it.ficId)?.fandoms?.firstOrNull() } }
    var withFandom by remember { mutableStateOf(true) }
    var images by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    val query = if (fandom != null && withFandom) "$term $fandom" else term
    val target = TouchSearch.url(query, images)

    val screenH = LocalConfiguration.current.screenHeightDp.dp
    val screenPx = with(LocalDensity.current) { screenH.toPx() }
    var frac by remember { mutableFloatStateOf(PEEK) }
    var dragging by remember { mutableStateOf(false) }
    val animated by animateFloatAsState(frac, label = "panneau de recherche")
    val shown = if (dragging) frac else animated
    SideEffect { t.searchFull = frac > 0.6f }

    fun settle() {
        dragging = false
        when {
            frac < 0.25f -> TouchSearch.close(t)
            frac < 0.6f -> frac = PEEK
            else -> frac = FULL
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth().height(screenH * shown),
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 14.dp
    ) {
        Column(Modifier.navigationBarsPadding()) {
            // Poignée et en-tête : on les tire pour monter, descendre ou fermer le panneau.
            Column(
                Modifier.pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = { settle() },
                        onDragCancel = { settle() },
                        onVerticalDrag = { change, dy ->
                            change.consume()
                            frac = (frac - dy / screenPx).coerceIn(0.05f, FULL)
                        }
                    )
                }
            ) {
                Box(
                    Modifier.fillMaxWidth().clickable { frac = if (frac > 0.6f) PEEK else FULL }.padding(top = 10.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.width(38.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.outlineVariant))
                }
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text(term, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    IconButton(onClick = { t.searchOff = t.selection?.first; t.search = null }) { Icon(Icons.Outlined.VisibilityOff, "Masquer ce passage…") }
                    IconButton(onClick = { val u = target; TouchSearch.close(t); BrowserHolder.newTab(u) }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Ouvrir dans un onglet") }
                    IconButton(onClick = { TouchSearch.close(t) }) { Icon(Icons.Outlined.Close, "Fermer") }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = !images, onClick = { images = false }, label = { Text("Tout") })
                FilterChip(selected = images, onClick = { images = true }, label = { Text("Images") })
                if (fandom != null) FilterChip(selected = withFandom, onClick = { withFandom = !withFandom }, label = { Text("Avec « $fandom »", maxLines = 1) })
            }
            Spacer(Modifier.height(6.dp))
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp)) else Spacer(Modifier.height(2.dp))
            AndroidView(
                factory = { ctx ->
                    TouchSearch.searchWebViewFor(ctx, t, { loading = it }, { u -> TouchSearch.close(t); BrowserHolder.newTab(u) })
                },
                update = { w -> if (w.tag != target) { w.tag = target; w.loadUrl(target) } },
                onRelease = { w -> w.stopLoading(); w.destroy() },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }
}
