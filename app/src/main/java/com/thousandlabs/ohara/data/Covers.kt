package com.thousandlabs.ohara.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File

/**
 * Couvertures personnalisées : une image JPEG par fic, gardée sur le téléphone (dossier « couvertures »).
 * Sans image, Ohara dessine une couverture automatique (voir CoverTile).
 * Un fichier .ohara peut en apporter : entrée « couvertures/<id de la fic>.jpg » (le « : » de l'id remplacé par « _ »).
 */
object Covers {
    /** Format d'une couverture : 2 de large pour 3 de haut, comme un livre. */
    const val RATIO = 2f / 3f
    const val WIDTH = 800
    const val HEIGHT = 1200

    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun dir(): File = File(Library.dataDir(), "couvertures").apply { mkdirs() }

    fun fileName(id: String) = id.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".jpg"

    fun file(id: String) = File(dir(), fileName(id))

    fun has(f: Fic) = f.coverVersion > 0 && file(f.id).exists()

    /** Image décodée (réduite si elle est très grande), gardée en mémoire tant qu'elle sert. */
    fun load(f: Fic): ImageBitmap? {
        if (f.coverVersion <= 0) return null
        val key = "${f.id}@${f.coverVersion}"
        cache.get(key)?.let { return it }
        val file = file(f.id)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outHeight / (sample * 2) >= 600) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        return bmp.asImageBitmap().also { cache.put(key, it) }
    }

    /** Enregistre une couverture déjà recadrée au format livre. */
    fun save(id: String, bmp: Bitmap) {
        val scaled = if (bmp.width > WIDTH) Bitmap.createScaledBitmap(bmp, WIDTH, (WIDTH / RATIO).toInt(), true) else bmp
        SafeFile.writeBytes(file(id)) { out -> scaled.compress(Bitmap.CompressFormat.JPEG, 90, out) }
        Library.update(id) { it.copy(coverVersion = System.currentTimeMillis()) }
    }

    /** Revient à la couverture automatique. */
    fun remove(id: String) {
        file(id).delete()
        Library.update(id) { it.copy(coverVersion = 0) }
    }

    /** Après une restauration : les fics dont l'image vient d'arriver prennent leur couverture. */
    fun refresh(ids: Collection<String>) {
        val now = System.currentTimeMillis()
        ids.forEach { id -> if (file(id).exists()) Library.update(id) { it.copy(coverVersion = now) } }
    }
}
