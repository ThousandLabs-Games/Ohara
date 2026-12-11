package com.thousandlabs.ohara.data

import java.io.File

/** Écriture sûre : le fichier est d'abord écrit à côté, puis remplace l'ancien d'un coup (rien n'est perdu si l'appli s'arrête en plein milieu). */
object SafeFile {
    fun write(f: File, text: String) {
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(f)) { f.writeText(text); tmp.delete() }
        }
    }

    /** Même principe pour un fichier binaire (image). */
    fun writeBytes(f: File, fill: (java.io.OutputStream) -> Unit) {
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.outputStream().use(fill)
            if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
        }
    }
}
