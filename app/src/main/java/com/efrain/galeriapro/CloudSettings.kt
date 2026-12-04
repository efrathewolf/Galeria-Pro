package com.efrain.galeriapro

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Configuración de "Mi nube": URL del servidor y clave secreta.
 *
 * PRIVACIDAD: la clave vive SOLO en este teléfono, cifrada con
 * EncryptedSharedPreferences (Android Keystore). No hay URL ni clave en el
 * código ni en el repo. La app NUNCA contacta ningún servidor si la opción
 * está apagada o no hay clave configurada: sin eso, es solo galería local.
 */
object CloudSettings {
    private const val PREFS_NAME = "galeria_pro_nube"
    private const val KEY_ENABLED = "cloud_enabled"
    private const val KEY_URL = "cloud_url"
    private const val KEY_SECRET = "cloud_key"
    private const val KEY_WIFI_ONLY = "cloud_wifi_only"
    private const val KEY_SYNCED_IDS = "cloud_synced_ids"

    @Volatile
    private var cachedPrefs: SharedPreferences? = null
    @Volatile
    private var secureFailed = false

    /**
     * Prefs cifradas. Null si el Keystore no está disponible en este
     * teléfono: en ese caso la nube queda desactivada (nunca se guarda la
     * clave en texto plano).
     */
    @Synchronized
    fun securePrefs(context: Context): SharedPreferences? {
        cachedPrefs?.let { return it }
        if (secureFailed) return null
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            val prefs = EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
            cachedPrefs = prefs
            prefs
        } catch (_: Exception) {
            secureFailed = true
            null
        }
    }

    fun isEnabled(context: Context): Boolean =
        securePrefs(context)?.getBoolean(KEY_ENABLED, false) ?: false

    fun setEnabled(context: Context, enabled: Boolean) {
        securePrefs(context)?.edit()?.putBoolean(KEY_ENABLED, enabled)?.apply()
    }

    fun serverUrl(context: Context): String =
        securePrefs(context)?.getString(KEY_URL, "") ?: ""

    fun setServerUrl(context: Context, url: String) {
        securePrefs(context)?.edit()?.putString(KEY_URL, url.trim())?.apply()
    }

    fun secretKey(context: Context): String =
        securePrefs(context)?.getString(KEY_SECRET, "") ?: ""

    fun setSecretKey(context: Context, key: String) {
        securePrefs(context)?.edit()?.putString(KEY_SECRET, key)?.apply()
    }

    fun wifiOnly(context: Context): Boolean =
        securePrefs(context)?.getBoolean(KEY_WIFI_ONLY, true) ?: true

    fun setWifiOnly(context: Context, onlyWifi: Boolean) {
        securePrefs(context)?.edit()?.putBoolean(KEY_WIFI_ONLY, onlyWifi)?.apply()
    }

    /** True solo si la nube está activada y hay URL y clave configuradas. */
    fun isConfigured(context: Context): Boolean {
        val prefs = securePrefs(context) ?: return false
        if (!prefs.getBoolean(KEY_ENABLED, false)) return false
        val url = prefs.getString(KEY_URL, "") ?: ""
        val key = prefs.getString(KEY_SECRET, "") ?: ""
        return url.isNotBlank() && key.isNotBlank()
    }

    /**
     * IDs de MediaStore ya subidos a la nube. Son solo números, no secretos:
     * se guardan en las prefs normales de la app.
     */
    fun syncedIds(context: Context): MutableSet<String> {
        return context.getSharedPreferences("galeria_pro", Context.MODE_PRIVATE)
            .getStringSet(KEY_SYNCED_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
    }

    fun markSynced(context: Context, id: Long) {
        val prefs = context.getSharedPreferences("galeria_pro", Context.MODE_PRIVATE)
        val set = prefs.getStringSet(KEY_SYNCED_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        set.add(id.toString())
        prefs.edit().putStringSet(KEY_SYNCED_IDS, set).apply()
    }
}
