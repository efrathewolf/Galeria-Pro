package com.efrain.galeriapro

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Cliente HTTP mínimo para la API de la nube personal (nube.degdl.com/api.php).
 *
 * - Nunca se usa si la nube no está activada y configurada (ver CloudSettings).
 * - La clave viaja solo como cabecera X-Nube-Key, por HTTPS, al servidor del usuario.
 * - Sin dependencias nuevas: HttpURLConnection + org.json (ya en el proyecto).
 * - Todas las funciones hacen red: llamarlas desde un hilo en segundo plano.
 */
object NubeApi {
    data class RemoteEntry(
        val name: String,
        val path: String,
        val isDir: Boolean,
        val size: Long,
        val modified: Long,
        val mime: String
    ) {
        val isImage: Boolean get() = mime.startsWith("image/")
        val isVideo: Boolean get() = mime.startsWith("video/")
    }

    data class ApiResult<T>(val ok: Boolean, val value: T?, val error: String?)

    private fun baseUrl(context: Context): String? {
        val url = CloudSettings.serverUrl(context).trim().trimEnd('/')
        return if (url.isEmpty()) null else url
    }

    private fun keyOrError(context: Context): String? {
        val key = CloudSettings.secretKey(context)
        return if (key.isEmpty()) null else key
    }

    /** Lista archivos y carpetas de una ruta remota ("" = raíz de la nube). */
    fun list(context: Context, path: String): ApiResult<List<RemoteEntry>> {
        val base = baseUrl(context) ?: return ApiResult(false, null, "Servidor no configurado")
        val key = keyOrError(context) ?: return ApiResult(false, null, "Clave no configurada")
        return try {
            val url = URL("$base/api.php?action=list&path=" + URLEncoder.encode(path, "UTF-8"))
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("X-Nube-Key", key)
            }
            val code = conn.responseCode
            val body = readBody(conn)
            conn.disconnect()
            if (code == 200) {
                val json = JSONObject(body)
                if (!json.optBoolean("ok", false)) {
                    return ApiResult(false, null, json.optString("error", "El servidor devolvió un error"))
                }
                val arr = json.optJSONArray("entries") ?: JSONArray()
                val list = mutableListOf<RemoteEntry>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        RemoteEntry(
                            name = o.optString("name", ""),
                            path = o.optString("path", ""),
                            isDir = o.optString("type", "") == "dir",
                            size = o.optLong("size", 0L),
                            modified = o.optLong("mtime", 0L),
                            mime = o.optString("mime", "")
                        )
                    )
                }
                ApiResult(true, list, null)
            } else {
                ApiResult(false, null, httpError(code, body))
            }
        } catch (e: Exception) {
            ApiResult(false, null, e.message ?: "Error de red")
        }
    }

    /** Descarga un archivo remoto a destFile (lo crea si no existe). */
    fun download(context: Context, remotePath: String, destFile: File): ApiResult<File> {
        val base = baseUrl(context) ?: return ApiResult(false, null, "Servidor no configurado")
        val key = keyOrError(context) ?: return ApiResult(false, null, "Clave no configurada")
        return try {
            val url = URL("$base/api.php?action=download&path=" + URLEncoder.encode(remotePath, "UTF-8"))
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 120000
                setRequestProperty("X-Nube-Key", key)
            }
            val code = conn.responseCode
            if (code != 200) {
                val body = readBody(conn)
                conn.disconnect()
                return ApiResult(false, null, httpError(code, body))
            }
            destFile.parentFile?.mkdirs()
            conn.inputStream.use { input ->
                FileOutputStream(destFile).use { output -> input.copyTo(output) }
            }
            conn.disconnect()
            ApiResult(true, destFile, null)
        } catch (e: Exception) {
            ApiResult(false, null, e.message ?: "Error de red")
        }
    }

    /** Sube un archivo local a una carpeta remota (remoteDir "" = raíz). */
    fun upload(context: Context, file: File, remoteDir: String): ApiResult<String> {
        val base = baseUrl(context) ?: return ApiResult(false, null, "Servidor no configurado")
        val key = keyOrError(context) ?: return ApiResult(false, null, "Clave no configurada")
        return try {
            val boundary = "----GaleriaPro" + System.currentTimeMillis()
            val safeName = file.name.replace("\"", "_")
            val url = URL("$base/api.php?action=upload&path=" + URLEncoder.encode(remoteDir, "UTF-8"))
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 120000
                setRequestProperty("X-Nube-Key", key)
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }
            val out = conn.outputStream
            val header = ("--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\n" +
                "Content-Type: application/octet-stream\r\n\r\n").toByteArray(Charsets.UTF_8)
            out.write(header)
            file.inputStream().use { input -> input.copyTo(out) }
            out.write(("\r\n--$boundary--\r\n").toByteArray(Charsets.UTF_8))
            out.flush()
            out.close()
            val code = conn.responseCode
            val body = readBody(conn)
            conn.disconnect()
            if (code == 200) {
                val json = JSONObject(body)
                if (json.optBoolean("ok", false)) {
                    ApiResult(true, json.optString("path", file.name), null)
                } else {
                    ApiResult(false, null, json.optString("error", "El servidor rechazó la subida"))
                }
            } else {
                ApiResult(false, null, httpError(code, body))
            }
        } catch (e: Exception) {
            ApiResult(false, null, e.message ?: "Error de red")
        }
    }

    private fun readBody(conn: HttpURLConnection): String {
        return try {
            val stream: InputStream? = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun httpError(code: Int, body: String): String {
        if (code == 403) return "Clave incorrecta o sin acceso a la nube"
        if (code == 404) return "No encontrado en la nube"
        return try {
            val json = JSONObject(body)
            json.optString("error", "Error del servidor (HTTP $code)")
        } catch (_: Exception) {
            "Error del servidor (HTTP $code)"
        }
    }
}
