package com.thousandlabs.ohara.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thousandlabs.ohara.data.Fic
import com.thousandlabs.ohara.data.FicStatus
import com.thousandlabs.ohara.data.Library
import com.thousandlabs.ohara.data.Site
import com.thousandlabs.ohara.discover.FicType
import com.thousandlabs.ohara.discover.Scoring
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// ---------- Mise en forme ----------

object Fmt {
    private val fr = Locale.FRANCE

    fun words(n: Long): String = when {
        n <= 0 -> "? mots"
        n < 1000 -> "$n mots"
        n < 1_000_000 -> String.format(fr, "%.1f k mots", n / 1000.0).replace(",0 k", " k")
        else -> String.format(fr, "%.2f M mots", n / 1_000_000.0)
    }

    fun number(n: Long): String = String.format(fr, "%,d", n).replace(' ', ' ').replace(' ', ' ')

    fun date(t: Long): String = if (t <= 0) "date inconnue" else SimpleDateFormat("d MMM yyyy", fr).format(Date(t))

    fun relative(t: Long, now: Long = System.currentTimeMillis()): String {
        if (t <= 0) return "date inconnue"
        val d = (now - t) / 1000
        return when {
            d < 60 -> "à l'instant"
            d < 3600 -> "il y a ${d / 60} min"
            d < 86400 -> "il y a ${d / 3600} h"
            d < 2 * 86400 -> "hier"
            d < 30 * 86400 -> "il y a ${d / 86400} jours"
            d < 365 * 86400 -> "il y a ${d / (30 * 86400)} mois"
            else -> { val y = d / (365 * 86400); "il y a $y an${if (y > 1) "s" else ""}" }
        }
    }

    fun duration(seconds: Long): String {
        if (seconds < 60) return "moins d'une minute"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        return when {
            h == 0L -> "$m min"
            h < 24 -> if (m > 0) "$h h $m min" else "$h h"
            else -> "${h / 24} j ${h % 24} h"
        }
    }

    fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n > 1) many else one}"

    fun bytes(b: Long): String = when {
        b < 1024 -> "$b o"
        b < 1024 * 1024 -> "${b / 1024} Ko"
        b < 1024L * 1024 * 1024 -> String.format(fr, "%.1f Mo", b / 1048576.0)
        else -> String.format(fr, "%.2f Go", b / 1073741824.0)
    }
}

// ---------- Éléments communs ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(title: String, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = {
            Column {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                if (subtitle != null) Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        navigationIcon = {
            IconButton(onClick = { Nav.pop() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Retour") }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
    )
}

/** Petite étiquette arrondie (site, statut, badge). */
@Composable
fun Pill(text: String, color: Color = MaterialTheme.colorScheme.secondaryContainer, textColor: Color = MaterialTheme.colorScheme.onSecondaryContainer, outlined: Boolean = false) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.clip(shape)
            .then(if (outlined) Modifier.border(1.dp, color, shape) else Modifier.background(color))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = if (outlined) color else textColor, maxLines = 1)
    }
}

@Composable
fun siteColor(site: Site): Color = when (site) {
    Site.FFN -> Color(0xFF2F5E9E)
    Site.SB -> Color(0xFF8A5A2B)
    Site.WN -> Color(0xFF7A3FA0)
    Site.OTHER -> Color(0xFF5B6B66)
    Site.LOCAL -> Color(0xFF3F6B4E)
}

@Composable
fun SitePill(site: Site) = Pill(site.short, color = siteColor(site), textColor = Color.White)

@Composable
fun ScorePill(score: Int) {
    val label = Scoring.label(score) ?: return
    Pill(label, color = Color(0xFFB7791F), textColor = Color.White)
}

private val COVER_COLORS = listOf(
    Color(0xFF1E5F74) to Color(0xFF133B5C), Color(0xFF7A3E48) to Color(0xFF4A1F2B), Color(0xFF2E6B4F) to Color(0xFF173F2C),
    Color(0xFF6B4E9B) to Color(0xFF3D2B63), Color(0xFF9B6A2E) to Color(0xFF5E3D15), Color(0xFF34558B) to Color(0xFF1D3157),
    Color(0xFF8A3B2E) to Color(0xFF52201A), Color(0xFF3E6F7A) to Color(0xFF223F47), Color(0xFF5A6B2E) to Color(0xFF333E17)
)

/** Couleurs propres aux fandoms les plus lus (mot cherché dans le nom du fandom), les autres prennent une couleur fixe d'après leur nom. */
private val FANDOM_COLORS = listOf(
    listOf("naruto", "boruto") to (Color(0xFFB4532A) to Color(0xFF4F1E0C)),
    listOf("one piece") to (Color(0xFF9E2B25) to Color(0xFF3F0F0D)),
    listOf("spider-man", "spiderman", "spider man") to (Color(0xFFA3222D) to Color(0xFF1B2856)),
    listOf("x-men", "x men") to (Color(0xFF2F4F8A) to Color(0xFF2A1A08)),
    listOf("marvel", "avengers", "iron man", "thor", "captain america") to (Color(0xFF8E1F2F) to Color(0xFF240A11)),
    listOf("dragon ball", "dbz") to (Color(0xFFC0741E) to Color(0xFF4F250A)),
    listOf("hero academia", "boku no hero", "mha") to (Color(0xFF2F6E4F) to Color(0xFF10301F)),
    listOf("dxd") to (Color(0xFF7A1630) to Color(0xFF250812)),
    listOf("harry potter") to (Color(0xFF6B1F1F) to Color(0xFF2C1C0B)),
    listOf("bleach") to (Color(0xFF3A3A46) to Color(0xFF0E0E13)),
    listOf("jujutsu") to (Color(0xFF3B2E6B) to Color(0xFF130F26)),
    listOf("pokemon", "pokémon") to (Color(0xFF2C5AA0) to Color(0xFF8A6A12)),
    listOf("dc", "batman", "superman", "justice league") to (Color(0xFF263A5C) to Color(0xFF0B1220))
)

private fun coverColors(fic: Fic): Pair<Color, Color> {
    val all = fic.fandoms.joinToString(" ").lowercase()
    FANDOM_COLORS.firstOrNull { (keys, _) -> keys.any { k -> if (k.length <= 3) Regex("\\b${Regex.escape(k)}\\b").containsMatchIn(all) else all.contains(k) } }
        ?.let { return it.second }
    val key = fic.fandoms.firstOrNull() ?: fic.title
    return COVER_COLORS[(key.lowercase().hashCode() and 0x7fffffff) % COVER_COLORS.size]
}

/**
 * Couverture d'une fic, au format livre (2 × 3).
 * Image personnalisée si le lecteur en a choisi une (ou si le fichier importé en apporte une) ;
 * sinon couverture dessinée : couleurs du fandom, cadre fin, titre en entier (initiales sur les petites vignettes), auteur.
 */
@Composable
fun CoverTile(fic: Fic, width: androidx.compose.ui.unit.Dp = 48.dp) {
    val h = width / com.thousandlabs.ohara.data.Covers.RATIO
    val img = androidx.compose.runtime.remember(fic.id, fic.coverVersion) { runCatching { com.thousandlabs.ohara.data.Covers.load(fic) }.getOrNull() }
    val radius = if (width >= 64.dp) 8.dp else 6.dp
    Box(Modifier.width(width).height(h).clip(RoundedCornerShape(radius))) {
        if (img != null) {
            androidx.compose.foundation.Image(img, contentDescription = "Couverture de ${fic.title}", modifier = Modifier.width(width).height(h),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        } else AutoCover(fic, width, h)
        // tranche du livre
        Box(Modifier.align(Alignment.CenterStart).width(if (width >= 64.dp) 4.dp else 3.dp).height(h)
            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent))))
    }
}

@Composable
private fun AutoCover(fic: Fic, width: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp) {
    val (c1, c2) = coverColors(fic)
    val serif = androidx.compose.ui.text.font.FontFamily.Serif
    val ink = Color.White
    Box(
        Modifier.width(width).height(h)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c1, c2)))
            .drawBehind {
                // fines diagonales et lumière douce en haut : un papier travaillé plutôt qu'un aplat
                val step = 9.dp.toPx()
                var x = -size.height
                while (x < size.width) {
                    drawLine(Color.White.copy(alpha = 0.035f), androidx.compose.ui.geometry.Offset(x, size.height), androidx.compose.ui.geometry.Offset(x + size.height, 0f), strokeWidth = 1f)
                    x += step
                }
                drawRect(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.3f, size.height * 0.15f), radius = size.width * 0.9f))
                // cadre fin à l'intérieur
                val inset = (if (width >= 64.dp) 6.dp else 3.dp).toPx()
                drawRect(Color.White.copy(alpha = 0.38f), topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f))
            }
    ) {
        if (width < 64.dp) {
            val initials = fic.title.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() && it.lowercase() !in setOf("the", "a", "of", "an", "and", "le", "la", "les", "de", "in") }
                .take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }
            Text(initials, modifier = Modifier.align(Alignment.Center), color = ink.copy(alpha = 0.94f),
                fontSize = (width.value * 0.34f).sp, fontWeight = FontWeight.SemiBold, fontFamily = serif)
            Text(fic.site.short, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp), color = ink.copy(alpha = 0.7f),
                fontSize = (width.value * 0.15f).sp, fontWeight = FontWeight.Medium)
        } else {
            val w = width.value
            val len = fic.title.length
            val titleSize = w * when { len > 70 -> 0.095f; len > 40 -> 0.11f; len > 20 -> 0.13f; else -> 0.155f }
            Column(Modifier.fillMaxSize().padding(horizontal = (w * 0.12f).dp, vertical = (w * 0.13f).dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(fic.fandoms.firstOrNull()?.uppercase() ?: fic.site.label.uppercase(), color = ink.copy(alpha = 0.75f),
                    fontSize = (w * 0.062f).sp, letterSpacing = (w * 0.012f).sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.weight(1f))
                Text(fic.title, color = ink, fontFamily = serif, fontWeight = FontWeight.SemiBold, fontSize = titleSize.sp,
                    lineHeight = (titleSize * 1.15f).sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 6, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height((w * 0.06f).dp))
                // filet orné : trait, losange, trait
                Canvas(Modifier.width((w * 0.5f).dp).height((w * 0.05f).dp)) {
                    val cy = size.height / 2; val d = size.height / 2
                    val col = Color.White.copy(alpha = 0.6f)
                    drawLine(col, androidx.compose.ui.geometry.Offset(0f, cy), androidx.compose.ui.geometry.Offset(size.width / 2 - d * 1.8f, cy), strokeWidth = 1f)
                    drawLine(col, androidx.compose.ui.geometry.Offset(size.width / 2 + d * 1.8f, cy), androidx.compose.ui.geometry.Offset(size.width, cy), strokeWidth = 1f)
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(size.width / 2, cy - d); lineTo(size.width / 2 + d, cy); lineTo(size.width / 2, cy + d); lineTo(size.width / 2 - d, cy); close()
                    }
                    drawPath(path, col, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f))
                }
                Spacer(Modifier.weight(1f))
                if (fic.author.isNotBlank()) Text(fic.author, color = ink.copy(alpha = 0.85f), fontFamily = serif, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    fontSize = (w * 0.075f).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Une fic dans une liste (bibliothèque, recherche, propositions). */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun FicRow(
    fic: Fic,
    modifier: Modifier = Modifier,
    score: Int? = null,
    types: Set<FicType> = emptySet(),
    why: String? = null,
    showProgress: Boolean = false,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    trailingText: String? = null,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth()
            .background(if (selected) cs.primaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        CoverTile(fic)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(fic.title.ifBlank { "Sans titre" }, style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val by = listOfNotNull(fic.author.takeIf { it.isNotBlank() }, fic.fandomLabel.takeIf { fic.fandoms.isNotEmpty() }).joinToString(" · ")
            if (by.isNotEmpty()) Text(by, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SitePill(fic.site)
                if (score != null) ScorePill(score)
                if (fic.newChapters > 0) Pill(Fmt.plural(fic.newChapters, "nouveau chapitre", "nouveaux chapitres"), color = cs.primary, textColor = cs.onPrimary)
                if (fic.completedAlert) Pill("Enfin terminée", color = Color(0xFF2E7D32), textColor = Color.White)
                if (fic.deletedFromSite) Pill("Supprimée du site", color = cs.error, outlined = true)
                else if (Library.contains(fic.id) && Scoring.isInactive(fic)) Pill("Inactive", color = cs.outline, outlined = true)
                if (fic.status == FicStatus.COMPLETE && !fic.completedAlert) Pill("Terminée", outlined = true, color = cs.secondary)
                types.take(3).forEach { Pill(it.label, outlined = true, color = cs.tertiary) }
            }
            Spacer(Modifier.height(5.dp))
            val stats = buildList {
                add(Fmt.words(fic.words))
                if (fic.totalChapters > 0) add(Fmt.plural(fic.totalChapters, "chapitre"))
                if (fic.favs > 0) add("${Fmt.number(fic.favs.toLong())} favoris")
                else if (fic.views > 0) add("${Fmt.number(fic.views.toLong())} vues")
                if (fic.updated > 0) add("màj ${Fmt.relative(fic.updated)}")
            }.joinToString(" · ")
            Text(stats, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            if (why != null && why.isNotBlank()) {
                Text(why, style = MaterialTheme.typography.labelSmall, color = cs.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!showProgress && fic.summary.isNotBlank() && !Library.contains(fic.id)) {
                Spacer(Modifier.height(4.dp))
                Text(fic.summary, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis, color = cs.onSurface.copy(alpha = 0.85f))
            }
            if (showProgress && fic.totalChapters > 0) {
                Spacer(Modifier.height(6.dp))
                val read = (fic.maxChapterRead + 1).coerceIn(0, fic.totalChapters)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { read.toFloat() / fic.totalChapters },
                        modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = cs.primary, trackColor = cs.surfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Ch. ${fic.progressChapter + 1}/${fic.totalChapters}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
        }
        if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
        if (trailingText != null) {
            Spacer(Modifier.width(8.dp))
            Text(trailingText, style = MaterialTheme.typography.labelSmall, color = cs.outline)
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(Locale.FRANCE), modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, letterSpacing = 0.8.sp)
}

@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) { Spacer(Modifier.width(12.dp)); trailing() }
        else if (onClick != null) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String? = null, checked: Boolean, icon: ImageVector? = null, onChange: (Boolean) -> Unit) {
    SettingRow(title, subtitle, icon, onClick = { onChange(!checked) }) { Switch(checked = checked, onCheckedChange = onChange) }
}

@Composable
fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, label: (Float) -> String, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(label(value), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps)
    }
}

@Composable
fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

/** Message centré quand une liste est vide. */
@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, action: (@Composable ColumnScope.() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(16.dp)); action() }
    }
}

/** Carte d'information discrète (avertissement d'un site, astuce). */
@Composable
fun NoteCard(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        if (action != null) action()
    }
}

val ListPadding = PaddingValues(bottom = 96.dp)

fun Float.pct(): String = "${(this * 100).roundToInt()} %"
