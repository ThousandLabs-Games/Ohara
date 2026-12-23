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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CoverSheet(fic: Fic, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var picked by remember { mutableStateOf<Uri?>(null) }
    var layout by remember { mutableStateOf(CoverPrompt.Layout.PORTRAIT) }
    var idea by remember { mutableStateOf("") }
    var withTitle by remember { mutableStateOf(true) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) picked = uri }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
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
            Spacer(Modifier.height(12.dp))
            Text("Description pour un générateur d'images", style = MaterialTheme.typography.titleMedium)
            Text("Choisissez le cadrage, copiez, collez dans Gemini ou ChatGPT, puis revenez ici avec l'image copiée.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverPrompt.Layout.entries.forEach { l -> androidx.compose.material3.FilterChip(layout == l, { layout = l }, { Text(l.label) }) }
            }
            Text(layout.help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            androidx.compose.material3.OutlinedTextField(idea, { idea = it.take(600) }, label = { Text("Scène voulue (facultatif)") },
                placeholder = { Text("Sinon, elle est tirée du résumé") }, minLines = 2, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Écrire le titre dans l'image", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                androidx.compose.material3.Switch(withTitle, { withTitle = it })
            }
            Button(onClick = { copyText(context, CoverPrompt.build(fic, layout, idea, withTitle)); Toast.show("Description copiée.") }, modifier = Modifier.fillMaxWidth()) {
                androidx.compose.material3.Icon(Icons.Outlined.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Copier la description")
            }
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

