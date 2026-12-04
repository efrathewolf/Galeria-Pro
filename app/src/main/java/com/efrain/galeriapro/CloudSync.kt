package com.efrain.galeriapro

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.MediaStore
import org.json.JSONArray
import java.io.File

/**
 * Sincronización automática a la nube (solo fotos y videos nuevos).
 *
 * - Solo corre si la nube está activada y configurada (CloudSettings).
 * - Solo por Wi-Fi cuando la opción está activada (por defecto sí).
 * - Solo sube fotos y videos NUEVOS del teléfono. No sube la biblioteca
 *   completa, ni lo que esté en la papelera, ni lo de la carpeta privada.
 * - Se dispara al abrir la app (una vez por proceso) y con el botón
 *   "Sincronizar ahora" de la sección Nube. En esta versión no hay servicio
 *   en segundo plano: la sincronización ocurre mientras la app está abierta.
 */
object CloudSync {
    @Volatile var running = false

    /** True cuando ya se intentó el auto-sync en este proceso (para no repetirlo a cada resume). */
    @Volatile var autoSyncDone = false

    /** Carpeta remota donde se suben las fotos y videos nuevos del teléfono. */
    const val REMOTE_DIR = "fotos"

    /** Máximo de archivos por cada pasada de sincronización. */
    private const val MAX_POR_PASADA = 50

    data class SyncStats(val uploaded: Int, val failed: Int, val skipped: Int)
    private data class Candidate(val id: Long, val uri: Uri, val name: String)

    fun isWifi(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    /**
     * Sube las fotos y videos nuevos. El onDone corre en el hilo de la
     * sincronización: el llamador debe pasarlo al hilo principal si toca la UI.
     */
    fun syncNow(context: Context, onDone: (SyncStats, String?) -> Unit) {
        if (running) {
            onDone(SyncStats(0, 0, 0), "Ya se está sincronizando")
            return
        }
        if (!CloudSettings.isConfigured(context)) {
            onDone(SyncStats(0, 0, 0), "La nube no está conectada")
            return
        }
        if (CloudSettings.wifiOnly(context) && !isWifi(context)) {
            onDone(SyncStats(0, 0, 0), "Sin Wi-Fi: la sincronización está configurada solo por Wi-Fi")
            return
        }
        running = true
        Thread {
            var uploaded = 0
            var failed = 0
            var skipped = 0
            var error: String? = null
            try {
                val appContext = context.applicationContext
                val synced = CloudSettings.syncedIds(appContext)
                val excluded = excludedIds(appContext)
                val candidates = collectNewMedia(appContext)
                for (entry in candidates) {
                    if (synced.contains(entry.id.toString()) || excluded.contains(entry.id)) {
                        skipped++
                        continue
                    }
                    val file = copyToTemp(appContext, entry)
                    if (file == null) {
                        failed++
                        continue
                    }
                    val res = NubeApi.upload(appContext, file, REMOTE_DIR)
                    try { file.delete() } catch (_: Exception) { }
                    if (res.ok) {
                        CloudSettings.markSynced(appContext, entry.id)
                        uploaded++
                    } else {
                        failed++
                        if (error == null) error = res.error
                    }
                    if (uploaded + failed >= MAX_POR_PASADA) break
                }
            } catch (e: Exception) {
                if (error == null) error = e.message ?: "Error al sincronizar"
            } finally {
                running = false
            }
            onDone(SyncStats(uploaded, failed, skipped), error)
        }.start()
    }

    /** Fotos y videos del teléfono, de los más viejos a los más recientes. */
    private fun collectNewMedia(context: Context): List<Candidate> {
        val out = mutableListOf<Candidate>()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED
        )
        val sort = MediaStore.MediaColumns.DATE_ADDED + " ASC"
        try {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, null, null, sort
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "foto"
                    val uri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
                    out.add(Candidate(id, uri, name))
                }
            }
        } catch (_: Exception) { }
        try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, projection, null, null, sort
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "video"
                    val uri = Uri.withAppendedPath(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id.toString())
                    out.add(Candidate(id, uri, name))
                }
            }
        } catch (_: Exception) { }
        return out
    }

    /** IDs de la papelera y de la carpeta privada: nunca se suben a la nube. */
    private fun excludedIds(context: Context): Set<Long> {
        val prefs = context.getSharedPreferences("galeria_pro", Context.MODE_PRIVATE)
        val ids = mutableSetOf<Long>()
        try {
            val arr = JSONArray(prefs.getString("trash", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                try { ids.add(arr.getJSONObject(i).getLong("id")) } catch (_: Exception) { }
            }
        } catch (_: Exception) { }
        prefs.getStringSet("private_ids", emptySet())?.forEach {
            try { ids.add(it.toLong()) } catch (_: Exception) { }
        }
        return ids
    }

    /** Copia el contenido a un archivo temporal para poder subirlo por HTTP. */
    private fun copyToTemp(context: Context, entry: Candidate): File? {
        return try {
            val dir = File(context.cacheDir, "nube-upload").apply { mkdirs() }
            val safeName = entry.id.toString() + "-" + entry.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val file = File(dir, safeName)
            context.contentResolver.openInputStream(entry.uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (file.length() <= 0) {
                try { file.delete() } catch (_: Exception) { }
                return null
            }
            file
        } catch (_: Exception) {
            null
        }
    }
}
