package com.thousandlabs.ohara.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.thousandlabs.ohara.data.Covers
import com.thousandlabs.ohara.data.Fic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/** Feuille « Couverture » : choisir une image, revenir à la couverture automatique, copier une description pour un générateur d'images. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoverSheet(fic: Fic, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var picked by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) picked = uri }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Text("Couverture", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverTile(fic, 96.dp)
                Spacer(Modifier.width(16.dp))
                Text(
                    if (Covers.has(fic)) "Image personnalisée. Elle suit la fic dans les sauvegardes."
                    else "Couverture automatique, aux couleurs du fandom. Vous pouvez la remplacer par une image de votre galerie.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(16.dp))
            SettingRow("Choisir une image", "Dans la galerie, puis recadrage au format livre", Icons.Outlined.Image, onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            })
            SettingRow("Coller l'image copiée", "Image copiée depuis Gemini, la galerie ou une autre appli (appui long › Copier)", Icons.Outlined.ContentPaste, onClick = {
                val uri = clipboardImage(context)
                if (uri != null) picked = uri else Toast.show("Le presse-papier ne contient pas d'image. Copiez d'abord l'image (appui long › Copier).")
            })
            if (Covers.has(fic)) SettingRow("Couverture automatique", "Retirer l'image personnalisée", Icons.Outlined.Restore, onClick = {
                Covers.remove(fic.id); Toast.show("Couverture automatique rétablie."); onDismiss()
            })
            SettingRow("Copier une description pour un générateur d'images",
                "En anglais, à coller dans ChatGPT, Gemini ou Bing Image Creator ; l'image obtenue se choisit ensuite ici", Icons.Outlined.ContentCopy, onClick = {
                    copyText(context, CoverPrompt.build(fic)); Toast.show("Description copiée.")
                })
        }
    }

    picked?.let { uri -> CoverCropDialog(uri, fic.id, onClose = { saved -> picked = null; if (saved) onDismiss() }) }
}

/** Image du presse-papier (adresse content:// d'une image copiée), ou null. */
private fun clipboardImage(context: Context): Uri? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = cm.primaryClip ?: return null
    for (i in 0 until clip.itemCount) {
        val uri = clip.getItemAt(i).uri ?: continue
        val type = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (type == null || type.startsWith("image/") || clip.description.hasMimeType("image/*")) return uri
    }
    return null
}

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Couverture", text))
}

/**
 * Recadrage : l'image se déplace et s'agrandit à deux doigts derrière un cadre au format livre (2 × 3).
 * « Valider » découpe exactement ce qui est dans le cadre.
 */
@Composable
fun CoverCropDialog(uri: Uri, ficId: String, onClose: (Boolean) -> Unit) {
    val context = LocalContext.current
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(uri) {
        val b = withContext(Dispatchers.IO) { runCatching { decode(context, uri) }.getOrNull() }
        if (b == null) failed = true else bmp = b
    }
    if (failed) { LaunchedEffect(Unit) { Toast.show("Image illisible."); onClose(false) }; return }

    Dialog(onDismissRequest = { if (!saving) onClose(false) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Text("Recadrer la couverture", color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(20.dp))
            Text("Déplacez et agrandissez l'image à deux doigts.", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp))
            val b = bmp
            if (b == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(20.dp)) {
                val density = LocalDensity.current
                val areaW = with(density) { maxWidth.toPx() }
                val areaH = with(density) { maxHeight.toPx() }
                // cadre au format livre, le plus grand possible dans la zone
                val frameW = min(areaW, areaH * Covers.RATIO)
                val frameH = frameW / Covers.RATIO
                val frameLeft = (areaW - frameW) / 2
                val frameTop = (areaH - frameH) / 2
                // échelle minimale : l'image couvre tout le cadre
                val minScale = max(frameW / b.width, frameH / b.height)
                var scale by remember(b) { mutableFloatStateOf(minScale) }
                var offset by remember(b) { mutableStateOf(Offset.Zero) } // décalage du centre de l'image par rapport au centre du cadre
                fun clamp(o: Offset, s: Float): Offset {
                    val maxX = (b.width * s - frameW) / 2
                    val maxY = (b.height * s - frameH) / 2
                    return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
                }
                val image = remember(b) { b.asImageBitmap() }
                Box(Modifier.fillMaxSize().pointerInput(b) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val s = (scale * zoom).coerceIn(minScale, minScale * 6f)
                        scale = s
                        offset = clamp(offset + pan, s)
                    }
                }) {
                    Canvas(Modifier.fillMaxSize()) {
                        val w = b.width * scale; val h = b.height * scale
                        drawImage(image, dstOffset = androidx.compose.ui.unit.IntOffset((areaW / 2 + offset.x - w / 2).toInt(), (areaH / 2 + offset.y - h / 2).toInt()),
                            dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt()))
                    }
                    // voile autour du cadre et bord du cadre
                    Canvas(Modifier.fillMaxSize()) {
                        val veil = Color.Black.copy(alpha = 0.6f)
                        drawRect(veil, Offset.Zero, Size(size.width, frameTop))
                        drawRect(veil, Offset(0f, frameTop + frameH), Size(size.width, size.height - frameTop - frameH))
                        drawRect(veil, Offset(0f, frameTop), Size(frameLeft, frameH))
                        drawRect(veil, Offset(frameLeft + frameW, frameTop), Size(size.width - frameLeft - frameW, frameH))
                        drawRect(Color.White.copy(alpha = 0.9f), Offset(frameLeft, frameTop), Size(frameW, frameH), style = Stroke(width = 2f))
                    }
                }
                // calcul du découpage, gardé à jour pour « Valider »
                CropState.rect = run {
                    val left = (b.width / 2f) - (frameW / 2 + offset.x) / scale
                    val top = (b.height / 2f) - (frameH / 2 + offset.y) / scale
                    android.graphics.RectF(left, top, left + frameW / scale, top + frameH / scale)
                }
            }
            Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { onClose(false) }, enabled = !saving, modifier = Modifier.weight(1f)) { Text("Annuler", color = Color.White) }
                Button(onClick = {
                    val src = bmp ?: return@Button
                    val r = CropState.rect ?: return@Button
                    saving = true
                    AppScope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                val x = r.left.toInt().coerceIn(0, src.width - 1)
                                val y = r.top.toInt().coerceIn(0, src.height - 1)
                                val w = r.width().toInt().coerceIn(1, src.width - x)
                                val h = r.height().toInt().coerceIn(1, src.height - y)
                                val cut = Bitmap.createBitmap(src, x, y, w, h)
                                val out = Bitmap.createScaledBitmap(cut, Covers.WIDTH, Covers.HEIGHT, true)
                                Covers.save(ficId, out)
                            }.isSuccess
                        }
                        saving = false
                        Toast.show(if (ok) "Couverture enregistrée." else "Enregistrement impossible.")
                        onClose(ok)
                    }
                }, enabled = !saving && bmp != null, modifier = Modifier.weight(1f)) {
                    if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White) else Text("Valider")
                }
            }
        }
    }
}

private object CropState { var rect: android.graphics.RectF? = null }

/** Image de la galerie, réduite à 2 000 px au plus et remise à l'endroit (photos prises de côté). */
private fun decode(context: Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2000) sample *= 2
    val bmp = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val rotation = runCatching {
        context.contentResolver.openInputStream(uri)?.use { s ->
            when (androidx.exifinterface.media.ExifInterface(s).getAttributeInt(
                androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL)) {
                androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    }.getOrDefault(0f)
    if (rotation == 0f) return bmp
    return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation) }, true)
}

/**
 * Description détaillée, en anglais, d'une couverture à faire dessiner par un générateur d'images
 * (structure éprouvée : sujet, éléments de l'histoire, arrière-plan, style, titre écrit dans l'image, à éviter).
 * Tout vient de la fiche : titre, fandoms, personnages, genres, résumé.
 */
object CoverPrompt {
    private val ANIME = listOf("naruto", "boruto", "one piece", "dragon ball", "hero academia", "boku no hero", "dxd", "bleach", "jujutsu",
        "demon slayer", "kimetsu", "hunter", "attack on titan", "shingeki", "fairy tail", "pokemon", "pokémon", "sword art", "overlord",
        "one punch", "mob psycho", "saiki", "chainsaw", "black clover", "fate", "evangelion", "re:zero", "konosuba", "tensei", "slime", "anime", "manga")
    private val COMICS = listOf("marvel", "spider", "avengers", "x-men", "iron man", "thor", "captain america", "dc", "batman", "superman", "justice league", "comics")

    private fun styleOf(f: Fic): String {
        val all = (f.fandoms + f.tags).joinToString(" ").lowercase()
        return when {
            ANIME.any { all.contains(it) } ->
                "High-end anime key visual, like a premium Japanese light novel cover: painterly semi-realistic rendering, sharp clean lineart on the characters, faithful to the official anime character designs."
            COMICS.any { all.contains(it) } ->
                "Premium modern comic book cover art blended with cinematic movie-poster realism: detailed painted rendering, strong anatomy, faithful to the characters' recognizable costumes and designs."
            else -> "Premium fantasy novel cover illustration: detailed digital painting, cinematic and realistic."
        }
    }

    private fun moodOf(f: Fic): String {
        val g = f.genres.joinToString(" ").lowercase()
        return when {
            g.contains("horror") || g.contains("tragedy") -> "dark, oppressive and tragic, deep shadows, desaturated palette with a single blood-red accent"
            g.contains("romance") -> "warm and intense, golden-hour light, soft glow between the main characters, rich warm palette with a cool contrast"
            g.contains("humor") || g.contains("parody") -> "bold, energetic and playful while staying polished, vivid saturated colors"
            g.contains("adventure") || g.contains("action") -> "epic and dynamic, sense of scale and motion, dramatic sky, strong complementary colors"
            g.contains("angst") || g.contains("hurt") -> "melancholic and tense, cold blue tones with a warm light in the distance"
            else -> "dramatic and intriguing, cinematic contrast between deep shadows and luminous accents"
        }
    }

    fun build(f: Fic): String {
        val fandom = f.fandoms.joinToString(" × ").ifBlank { "an original world" }
        val chars = f.characters.take(4)
        val main = chars.firstOrNull()
        val others = chars.drop(1)
        val summary = f.summary.replace(Regex("\\s+"), " ").trim().take(600)
        val crossover = f.crossover || f.fandoms.size > 1
        return buildString {
            appendLine("Create a vertical book cover illustration, 2:3 portrait aspect ratio, for a $fandom fan fiction titled \"${f.title}\".")
            appendLine()
            appendLine("SUBJECT")
            if (main != null) {
                append("$main, drawn faithfully to the official design (face, hair, eyes, signature outfit and accessories). ")
                append("Placed in the lower-center third, three-quarter view, looking straight at the viewer with an expression that matches the story: confident, intense, unforgettable. ")
                appendLine("A clear, striking pose that tells who this character is in this story, with a subtle visual hint of their power or ability.")
                if (others.isNotEmpty()) appendLine("Secondary characters, smaller and slightly behind or to the sides, each recognizable and on-model: ${others.joinToString(", ")}.")
            } else {
                appendLine("The protagonist of the story, in the lower-center third, three-quarter view, looking straight at the viewer, striking and recognizable silhouette.")
            }
            if (crossover) appendLine("This is a crossover: blend visual elements of both worlds (${f.fandoms.joinToString(" and ")}) in one coherent scene.")
            appendLine()
            if (summary.isNotBlank()) {
                appendLine("THE STORY, TO TURN INTO SYMBOLS")
                appendLine("Story summary: \"$summary\"")
                appendLine("Translate the core idea of this summary into two or three strong visual symbols around the main character (an object, a power, a threat, a place), without spoiling anything and without writing any of these words.")
                appendLine()
            }
            appendLine("BACKGROUND, IN LAYERS")
            appendLine("A recognizable location from the $fandom universe behind the character, seen at dusk or at night for drama. A distant looming threat or mystery in the sky or on the horizon, barely visible, ominous. Depth from foreground to background.")
            appendLine()
            appendLine("STYLE")
            appendLine(styleOf(f) + " Cinematic dramatic lighting, strong rim light on the main character, deep shadows, rich detail, depth of field. Mood: ${moodOf(f)}. Strong central composition, clear silhouette, readable as a small thumbnail.")
            appendLine()
            appendLine("TITLE")
            appendLine("At the top, in the upper fifth of the image, the title \"${f.title.uppercase()}\" in an elegant, sharp, high-contrast serif typeface, white with a subtle silver edge, perfectly spelled letter by letter, centered. No other text anywhere: no author name, no subtitle, no logo, no watermark, no signature.")
            appendLine()
            appendLine("AVOID")
            append("No chibi or cartoonish style, no off-model faces, no extra limbs or malformed hands, no blurry face, no characters that are not listed, no extra text, no misspelled letters. ")
            append("If the image contains a list or numbered items, number them in order with none missing or repeated.")
        }
    }
}
