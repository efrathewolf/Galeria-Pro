package com.efrain.galeriapro

import android.Manifest
import android.app.Activity
import androidx.appcompat.app.AppCompatActivity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.util.LruCache
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import android.text.InputFilter
import android.text.InputType
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var content: LinearLayout
    private lateinit var navBar: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var mediaContainer: LinearLayout
    private lateinit var mediaRecycler: RecyclerView
    private lateinit var mediaSearch: EditText
    private lateinit var mediaSortBar: LinearLayout
    private lateinit var mediaCount: TextView
    private lateinit var mediaMore: TextView
    private var section = "Inicio"
    private var nubePath = ""
    private var nubeLoading = false
    private var nubeLoadedPath: String? = null
    private var nubeEntries: List<NubeApi.RemoteEntry> = emptyList()
    private var nubeError: String? = null
    private val paypalEmail = "2cctv4@gmail.com"
    private var darkMode = false
    private var gridColumns = 3
    private val ink get() = if (darkMode) Color.WHITE else Color.rgb(25, 32, 55)
    private val muted get() = if (darkMode) Color.rgb(165, 172, 190) else Color.rgb(112, 120, 137)
    private val accent = Color.rgb(91, 76, 230)
    private val page get() = if (darkMode) Color.rgb(18, 20, 28) else Color.rgb(246, 247, 251)
    private val cardColor get() = if (darkMode) Color.rgb(35, 38, 52) else Color.WHITE
    private val requestMedia = 41
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var mediaLoadToken = 0
    private val PAGE_SIZE = 120
    private data class MediaEntry(val id: Long, val uri: Uri, val name: String, val dateAdded: Long, val bucket: String = "", val size: Long = 0L, val width: Int = 0, val height: Int = 0, val mime: String = "", val isVideo: Boolean = false)
    private var mediaMode = 0
    private var albumBucket: String? = null
    private var albumMonth: String? = null
    private var formatFilter = ""
    private var sizeFilter = 0
    private var dateFilter = 0
    private var selectionMode = false
    private val selectedIds = mutableSetOf<Long>()
    private lateinit var selectionBar: LinearLayout
    private lateinit var selectionCount: TextView
    private lateinit var filterBar: LinearLayout
    private var pendingTrashDelete = mutableListOf<Long>()
    private val trashDays = 30L
    private val allEntries = mutableListOf<MediaEntry>()
    private val filteredEntries = mutableListOf<MediaEntry>()
    private var visibleCount = PAGE_SIZE
    private var sortMode = 0
    private var searchText = ""
    private var mediaVideo = false
    private var mediaLoading = false
    private var pendingRecyclerState: Parcelable? = null
    private var suppressSearch = false
    private lateinit var mediaAdapter: MediaAdapter
    private val thumbExecutor = Executors.newFixedThreadPool(2)
    private val thumbMemCache = object : LruCache<Long, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()) {
        override fun sizeOf(key: Long, value: Bitmap): Int = value.byteCount / 1024
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashHandler()
        registerAppLockObserver()
        darkMode = prefs().getBoolean("dark_mode", false)
        gridColumns = prefs().getInt("grid_columns", 3)
        if (savedInstanceState != null) {
            section = savedInstanceState.getString("section", "Inicio")
            mediaVideo = savedInstanceState.getBoolean("mediaVideo", false)
            mediaMode = savedInstanceState.getInt("mediaMode", 0)
            albumBucket = savedInstanceState.getString("albumBucket")
            albumMonth = savedInstanceState.getString("albumMonth")
            formatFilter = savedInstanceState.getString("formatFilter", "")
            sizeFilter = savedInstanceState.getInt("sizeFilter", 0)
            dateFilter = savedInstanceState.getInt("dateFilter", 0)
            visibleCount = savedInstanceState.getInt("visibleCount", PAGE_SIZE)
            searchText = savedInstanceState.getString("searchText", "")
            sortMode = savedInstanceState.getInt("sortMode", 0)
            nubePath = savedInstanceState.getString("nubePath", "")
            pendingRecyclerState = savedInstanceState.getParcelable("recyclerState")
        }
        window.statusBarColor = page
        window.navigationBarColor = page
        window.decorView.systemUiVisibility = if (darkMode) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(page) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(20), dp(22), dp(14)); setBackgroundColor(cardColor) }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val mark = TextView(this).apply { text = "G"; textSize = 24f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD; background = rounded(accent, 16) }
        brand.addView(mark, LinearLayout.LayoutParams(dp(48), dp(48)))
        val name = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        name.addView(label("Galería Pro", 21f, ink, true))
        name.addView(label("TUS RECUERDOS, EN UN SOLO LUGAR", 9f, muted, true))
        brand.addView(name)
        header.addView(brand)
        root.addView(header)
        navBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(18), dp(14), dp(18), 0) }
        root.addView(navBar)
        scrollView = ScrollView(this)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(28)) }
        scrollView.addView(content)
        root.addView(scrollView, LinearLayout.LayoutParams(-1, 0, 1f))
        mediaContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(14), dp(18), dp(18)); visibility = View.GONE }
        mediaSearch = EditText(this).apply {
            hint = "Buscar por nombre…"
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = rounded(cardColor, 14)
        }
        mediaSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (suppressSearch) return
                searchText = s?.toString().orEmpty()
                visibleCount = PAGE_SIZE
                applyFilterAndSort()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        mediaContainer.addView(mediaSearch, matchWrap().apply { bottomMargin = dp(10) })
        mediaSortBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        mediaContainer.addView(mediaSortBar, matchWrap().apply { bottomMargin = dp(8) })
        filterBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        mediaContainer.addView(filterBar, matchWrap().apply { bottomMargin = dp(8) })
        selectionBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE; background = rounded(cardColor, 16); setPadding(dp(10), dp(10), dp(10), dp(10)) }
        selectionCount = label("0 seleccionados", 13f, ink, true)
        selectionBar.addView(selectionCount, LinearLayout.LayoutParams(0, -2, 1f))
        listOf("Compartir" to { shareSelected() }, "Favorito" to { favoriteSelected() }, "Privada" to { privateSelected() }, "Papelera" to { trashSelected() }, "X" to { exitSelection() }).forEach { pair ->
            val b = TextView(this).apply {
                text = pair.first; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                setTextColor(accent); setPadding(dp(8), dp(8), dp(8), dp(8))
                isClickable = true; isFocusable = true
                setOnClickListener { pair.second() }
            }
            selectionBar.addView(b)
        }
        mediaContainer.addView(selectionBar, matchWrap().apply { bottomMargin = dp(8) })
        mediaRecycler = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, gridColumns)
            setHasFixedSize(true)
        }
        mediaAdapter = MediaAdapter()
        mediaRecycler.adapter = mediaAdapter
        mediaRecycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy <= 0 || mediaLoading) return
                val manager = recyclerView.layoutManager as? GridLayoutManager ?: return
                val last = manager.findLastVisibleItemPosition()
                if (last >= mediaAdapter.itemCount - 6) loadMore()
            }
        })
        mediaContainer.addView(mediaRecycler, LinearLayout.LayoutParams(-1, 0, 1f))
        mediaCount = label("", 12f, muted, false).apply { setPadding(0, dp(12), 0, 0) }
        mediaContainer.addView(mediaCount, matchWrap())
        mediaMore = TextView(this).apply {
            text = "Cargar más"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(accent, 20)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            isClickable = true
            isFocusable = true
            visibility = View.GONE
            setOnClickListener { loadMore() }
        }
        mediaContainer.addView(mediaMore, matchWrap().apply { topMargin = dp(12) })
        root.addView(mediaContainer, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        render()
        promptAppLockIfNeeded()
        if (!hasAnyMediaPermission()) requestMediaPermission()
    }

    override fun onResume() {
        super.onResume()
        promptAppLockIfNeeded()
        maybeAutoSync()
    }

    override fun onPause() {
        super.onPause()
        // Si el usuario salió con el diálogo de bloqueo abierto, permitir
        // que al volver se vuelva a pedir la clave (el sistema cancela el
        // diálogo al pasar a segundo plano).
        AppLockSession.lockPromptActive = false
    }

    override fun onBackPressed() {
        if (selectionMode) {
            exitSelection()
            return
        }
        if (section == "Nube" && nubePath.isNotEmpty()) {
            nubePath = parentPath(nubePath)
            loadNube(nubePath)
            return
        }
        if (section != "Inicio") {
            section = "Inicio"
            render()
            return
        }
        super.onBackPressed()
    }

    /**
     * Registra una sola vez por proceso el observador que detecta cuando la
     * app pasa a segundo plano de verdad. ProcessLifecycleOwner espera 700 ms
     * antes de avisar ON_STOP, así que un recreate (modo oscuro, giro) o el
     * paso entre pantallas no cuenta como segundo plano.
     */
    private fun registerAppLockObserver() {
        if (AppLockSession.observerRegistered) return
        AppLockSession.observerRegistered = true
        ProcessLifecycleOwner.get().lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> AppLockSession.markBackground()
                Lifecycle.Event.ON_START -> AppLockSession.markForeground()
                else -> {}
            }
        })
    }

    /**
     * Pide huella o PIN solo si el bloqueo está activado y la sesión no sigue
     * válida (app recién abierta o más de 5 minutos en segundo plano).
     * Navegar entre pantallas internas, girar el teléfono o cambiar el modo
     * oscuro no vuelve a pedir la clave.
     */
    private fun promptAppLockIfNeeded() {
        if (!appLockEnabled()) return
        if (AppLockSession.isValid()) return
        if (AppLockSession.lockPromptActive) return
        AppLockSession.lockPromptActive = true
        authenticateWithBiometricOrPin("Galería Pro bloqueada", {
            AppLockSession.lockPromptActive = false
            AppLockSession.markUnlocked()
            maybeAutoSync()
        }, {
            AppLockSession.lockPromptActive = false
            // Sin desbloquear no se entra: cancelar el candado cierra la app.
            finish()
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("section", section)
        outState.putBoolean("mediaVideo", mediaVideo)
        outState.putInt("mediaMode", mediaMode)
        outState.putString("albumBucket", albumBucket)
        outState.putString("albumMonth", albumMonth)
        outState.putString("formatFilter", formatFilter)
        outState.putInt("sizeFilter", sizeFilter)
        outState.putInt("dateFilter", dateFilter)
        outState.putInt("visibleCount", visibleCount)
        outState.putString("searchText", searchText)
        outState.putInt("sortMode", sortMode)
        outState.putString("nubePath", nubePath)
        mediaRecycler.layoutManager?.onSaveInstanceState()?.let { outState.putParcelable("recyclerState", it) }
    }

    private fun prefs() = getSharedPreferences("galeria_pro", MODE_PRIVATE)

    private fun favoriteIds(): MutableSet<String> {
        return prefs().getStringSet("favorites", emptySet())?.toMutableSet() ?: mutableSetOf()
    }

    private fun isFavorite(id: Long): Boolean = favoriteIds().contains(id.toString())

    private fun toggleFavorite(id: Long) {
        val set = favoriteIds()
        if (set.contains(id.toString())) set.remove(id.toString()) else set.add(id.toString())
        prefs().edit().putStringSet("favorites", set).apply()
    }

    private fun trashArray(): JSONArray {
        return try { JSONArray(prefs().getString("trash", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
    }

    private fun trashIds(): Set<Long> {
        val ids = mutableSetOf<Long>()
        val arr = trashArray()
        for (i in 0 until arr.length()) {
            try { ids.add(arr.getJSONObject(i).getLong("id")) } catch (_: Exception) { }
        }
        return ids
    }

    private fun saveTrash(arr: JSONArray) {
        prefs().edit().putString("trash", arr.toString()).apply()
    }

    private fun moveToTrash(entries: List<MediaEntry>) {
        val arr = trashArray()
        val now = System.currentTimeMillis()
        for (e in entries) {
            borrarMiniatura(e.id)
            var exists = false
            for (i in 0 until arr.length()) {
                try { if (arr.getJSONObject(i).getLong("id") == e.id) exists = true } catch (_: Exception) { }
            }
            if (!exists) {
                val obj = JSONObject()
                obj.put("id", e.id)
                obj.put("uri", e.uri.toString())
                obj.put("name", e.name)
                obj.put("dateAdded", e.dateAdded)
                obj.put("deletedAt", now)
                arr.put(obj)
            }
        }
        saveTrash(arr)
    }

    private fun restoreFromTrash(id: Long) {
        val arr = trashArray()
        val kept = JSONArray()
        for (i in 0 until arr.length()) {
            try { if (arr.getJSONObject(i).getLong("id") != id) kept.put(arr.getJSONObject(i)) } catch (_: Exception) { }
        }
        saveTrash(kept)
    }

    private fun trashDaysLeft(deletedAt: Long): Int {
        return GalleryUtils.trashDaysLeft(deletedAt, System.currentTimeMillis(), trashDays)
    }

    private fun formatSize(bytes: Long): String {
        return GalleryUtils.formatSize(bytes)
    }

    private fun formatDate(timestampSeconds: Long): String {
        return SimpleDateFormat("dd MMM yyyy HH:mm", Locale("es", "ES")).format(Date(timestampSeconds * 1000))
    }

    // --- PIN endurecido ---
    // Antes el PIN se guardaba como SHA-256 directo, de 4 dígitos y sin
    // límite de intentos: con las preferencias fuera del teléfono se rompía
    // por fuerza bruta en segundos (solo 10.000 combinaciones). Ahora se
    // guarda PBKDF2-HMAC-SHA256 con sal aleatoria y 100.000 iteraciones, y
    // tras 5 intentos fallidos el PIN se bloquea 60 segundos.
    private val ITERACIONES_PIN = 100_000
    private val MAX_INTENTOS_PIN = 5
    private val BLOQUEO_PIN_MS = 60_000L

    private fun ByteArray.aHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexABytes(): ByteArray? {
        if (length % 2 != 0) return null
        return try {
            ByteArray(length / 2) { i ->
                ((Character.digit(this[i * 2], 16) shl 4) + Character.digit(this[i * 2 + 1], 16)).toByte()
            }
        } catch (_: Exception) { null }
    }

    private fun hashPinConSal(pin: String, sal: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), sal, ITERACIONES_PIN, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Hash viejo (SHA-256 sin sal). Solo se usa para migrar PIN existentes. */
    private fun pinHash(pin: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray(Charsets.UTF_8))
        return bytes.aHex()
    }

    private fun hasPin(): Boolean =
        prefs().getString("pin_hash_v2", null) != null || prefs().getString("pin_hash", null) != null

    /** Comprueba el PIN; registra el intento fallido y respeta el bloqueo temporal. */
    private fun checkPin(pin: String): Boolean {
        if (pinBloqueado()) return false
        val ok = verificarPin(pin)
        if (ok) limpiarPinFallidos() else registrarPinFallido()
        return ok
    }

    private fun verificarPin(pin: String): Boolean {
        val hashNuevo = prefs().getString("pin_hash_v2", null)
        val salHex = prefs().getString("pin_salt", null)
        if (hashNuevo != null && salHex != null) {
            val sal = salHex.hexABytes() ?: return false
            return hashPinConSal(pin, sal).aHex() == hashNuevo
        }
        // Migración: PIN viejo guardado como SHA-256 sin sal. Si coincide,
        // se re-guarda en el formato nuevo con sal y se borra el viejo.
        val hashViejo = prefs().getString("pin_hash", null) ?: return false
        if (pinHash(pin) != hashViejo) return false
        savePin(pin)
        return true
    }

    private fun savePin(pin: String) {
        val sal = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs().edit()
            .putString("pin_salt", sal.aHex())
            .putString("pin_hash_v2", hashPinConSal(pin, sal).aHex())
            .remove("pin_hash")
            .apply()
    }

    /** Milisegundos (epoch) hasta los que el PIN está bloqueado, 0 si no lo está. */
    private fun pinBloqueadoHastaMs(): Long = prefs().getLong("pin_locked_until", 0L)

    private fun pinBloqueado(): Boolean = System.currentTimeMillis() < pinBloqueadoHastaMs()

    private fun registrarPinFallido() {
        val intentos = prefs().getInt("pin_fail_count", 0) + 1
        val editor = prefs().edit().putInt("pin_fail_count", intentos)
        if (intentos >= MAX_INTENTOS_PIN) {
            editor.putLong("pin_locked_until", System.currentTimeMillis() + BLOQUEO_PIN_MS)
            editor.putInt("pin_fail_count", 0)
        }
        editor.apply()
    }

    private fun limpiarPinFallidos() {
        prefs().edit().remove("pin_fail_count").remove("pin_locked_until").apply()
    }

    private fun privateIds(): MutableSet<String> {
        return prefs().getStringSet("private_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
    }

    private fun isPrivate(id: Long): Boolean = privateIds().contains(id.toString())

    private fun moveToPrivate(entries: List<MediaEntry>) {
        val set = privateIds()
        entries.forEach {
            set.add(it.id.toString())
            borrarMiniatura(it.id)
        }
        prefs().edit().putStringSet("private_ids", set).apply()
    }

    /**
     * Borra la miniatura guardada en disco y en memoria de un archivo que
     * pasa a privada o a papelera. Si no, la miniatura queda huérfana en
     * cacheDir/thumbs/ y la foto seguiría viéndose en pequeño aunque el
     * archivo ya no esté en la galería.
     */
    private fun borrarMiniatura(id: Long) {
        thumbMemCache.remove(id)
        try {
            File(File(cacheDir, "thumbs"), id.toString() + ".jpg").delete()
        } catch (_: Exception) {
        }
    }

    private fun removeFromPrivate(entries: List<MediaEntry>) {
        val set = privateIds()
        entries.forEach { set.remove(it.id.toString()) }
        prefs().edit().putStringSet("private_ids", set).apply()
    }

    private fun appLockEnabled(): Boolean = prefs().getBoolean("app_lock", false)

    private fun recentDocs(): JSONArray {
        return try { JSONArray(prefs().getString("recent_docs", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
    }

    private fun saveRecentDoc(uri: Uri) {
        try {
            var name = uri.lastPathSegment ?: "Documento"
            var mime = contentResolver.getType(uri) ?: ""
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = cursor.getString(idx) ?: name
                }
            }
            val arr = recentDocs()
            val kept = JSONArray()
            for (i in 0 until arr.length()) {
                try { if (arr.getJSONObject(i).getString("uri") != uri.toString()) kept.put(arr.getJSONObject(i)) } catch (_: Exception) { }
            }
            val obj = JSONObject()
            obj.put("uri", uri.toString())
            obj.put("name", name)
            obj.put("mime", mime)
            obj.put("date", System.currentTimeMillis())
            kept.put(obj)
            while (kept.length() > 20) kept.remove(0)
            prefs().edit().putString("recent_docs", kept.toString()).apply()
        } catch (_: Exception) { }
    }

    private fun showPinDialog(title: String, onOk: (String) -> Unit, onCancel: (() -> Unit)? = null) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(4))
            hint = "PIN de 4 dígitos"
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(input)
            .setPositiveButton("Aceptar") { _, _ -> onOk(input.text.toString()) }
            .setNegativeButton("Cancelar") { _, _ -> onCancel?.invoke() }
            .show()
    }

    private fun authenticateWithBiometricOrPin(title: String, onSuccess: () -> Unit, onCancel: (() -> Unit)? = null) {
        // Pide el PIN de la app. Un PIN incorrecto vuelve a pedirlo (sin el
        // código correcto no se entra); si está bloqueado por demasiados
        // intentos fallidos, avisa y cancela sin volver a preguntar.
        fun pedirPin() {
            if (pinBloqueado()) {
                val segundos = ((pinBloqueadoHastaMs() - System.currentTimeMillis()) / 1000 + 1).coerceAtLeast(1)
                Toast.makeText(this, "Demasiados intentos. Espera $segundos segundos.", Toast.LENGTH_LONG).show()
                onCancel?.invoke()
                return
            }
            showPinDialog(title, { pin ->
                if (checkPin(pin)) onSuccess()
                else {
                    Toast.makeText(this@MainActivity, "PIN incorrecto", Toast.LENGTH_SHORT).show()
                    pedirPin()
                }
            }, onCancel)
        }
        val manager = BiometricManager.from(this)
        val canBio = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        if (canBio == BiometricManager.BIOMETRIC_SUCCESS) {
            val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    // El sistema canceló el diálogo (la app pasó a segundo
                    // plano o se destruyó): no se muestra otro diálogo encima.
                    if (errorCode == BiometricPrompt.ERROR_CANCELED) {
                        onCancel?.invoke()
                        return
                    }
                    if (hasPin()) {
                        pedirPin()
                    } else {
                        onCancel?.invoke()
                    }
                }
            })
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle("Usa tu huella o el PIN del teléfono")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
            prompt.authenticate(info)
        } else if (hasPin()) {
            pedirPin()
        } else {
            Toast.makeText(this, "Primero crea un PIN en Ajustes", Toast.LENGTH_LONG).show()
            onCancel?.invoke()
        }
    }

    private fun askCreatePin(onDone: () -> Unit) {
        showPinDialog("Crea tu PIN de 4 dígitos", { pin1 ->
            if (pin1.length != 4) {
                Toast.makeText(this, "El PIN debe tener 4 dígitos", Toast.LENGTH_SHORT).show()
            } else {
                showPinDialog("Confirma tu PIN", { pin2 ->
                    if (pin1 == pin2) {
                        savePin(pin1)
                        Toast.makeText(this, "PIN guardado", Toast.LENGTH_SHORT).show()
                        onDone()
                    } else {
                        Toast.makeText(this, "Los PIN no coinciden", Toast.LENGTH_SHORT).show()
                    }
                })
            }
        })
    }

    private fun installCrashHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val text = "Galeria Pro - cierre inesperado - " + time + " - " + throwable.stackTraceToString()
                File(filesDir, "crash-log.txt").writeText(text)
                val ext = getExternalFilesDir(null)
                if (ext != null) File(ext, "crash-log.txt").writeText(text)
            } catch (_: Exception) {
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    /** Borra el reporte de fallo de los dos lugares donde se guarda. */
    private fun borrarReporteFallo() {
        try { File(filesDir, "crash-log.txt").delete() } catch (_: Exception) { }
        try { getExternalFilesDir(null)?.let { File(it, "crash-log.txt").delete() } } catch (_: Exception) { }
    }

    private fun render() {
        navBar.removeAllViews()
        listOf("Inicio", "Fotos", "Videos", "Documentos", "Más").forEach { item ->
            val b = TextView(this).apply {
                text = item; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                setTextColor(if (section == item) Color.WHITE else muted)
                background = rounded(if (section == item) accent else cardColor, 20)
                setPadding(dp(14), dp(11), dp(14), dp(11)); minHeight = dp(42)
                setOnClickListener { section = item; render() }
            }
            val p = LinearLayout.LayoutParams(-2, -2); p.marginEnd = dp(7); navBar.addView(b, p)
        }
        if (section == "Privada") {
            if (!AppLockSession.privateUnlocked) {
                scrollView.visibility = View.VISIBLE
                mediaContainer.visibility = View.GONE
                content.removeAllViews()
                sectionHeading("Carpeta privada", "Tus archivos privados no aparecen en la galería. Desbloquéala con tu huella o PIN.")
                action("🔒", "Desbloquear carpeta privada", "Huella o PIN") {
                    authenticateWithBiometricOrPin("Carpeta privada", {
                        AppLockSession.privateUnlocked = true
                        render()
                    }, null)
                }
                return
            }
            scrollView.visibility = View.GONE
            mediaContainer.visibility = View.VISIBLE
            showMedia(4)
            return
        }
        if (section == "Fotos" || section == "Videos" || section == "Álbum" || section == "Favoritos") {
            scrollView.visibility = View.GONE
            mediaContainer.visibility = View.VISIBLE
            val mode = when (section) {
                "Videos" -> 1
                "Álbum" -> 2
                "Favoritos" -> 3
                else -> 0
            }
            showMedia(mode)
            return
        }
        mediaContainer.visibility = View.GONE
        scrollView.visibility = View.VISIBLE
        content.removeAllViews()
        when (section) {
            "Inicio" -> {
                val hero = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(Color.rgb(35, 39, 75), 22); setPadding(dp(20), dp(22), dp(20), dp(22)) }
                hero.addView(label("GALERÍA PRO", 11f, Color.rgb(190, 187, 255), true))
                hero.addView(label("Tus recuerdos. Siempre a la mano.", 26f, Color.WHITE, true).apply { setPadding(0, dp(8), 0, dp(8)) })
                hero.addView(label("Explora tus fotografías y videos en una galería visual.", 14f, Color.rgb(225, 226, 242), false))
                content.addView(hero, matchWrap().apply { bottomMargin = dp(22) })
                sectionHeading("Explorar", "Tus archivos multimedia")
                action("▦", "Todas las fotografías", "Ver imágenes en miniatura") { section = "Fotos"; render() }
                action("▶", "Todos los videos", "Ver videos guardados") { section = "Videos"; render() }
                action("▤", "Organizar documentos", "Abrir PDF, Word, Excel, PowerPoint y más") { section = "Documentos"; render() }
                action("▦", "Álbumes", "Ver por carpeta y por mes") { section = "Álbumes"; render() }
                action("♥", "Favoritos", "Tus fotos y videos marcados") { section = "Favoritos"; render() }
                action("🗑", "Papelera", "Restaurar o eliminar para siempre") { section = "Papelera"; render() }
                action("⧉", "Duplicados", "Encontrar copias y liberar espacio") { section = "Duplicados"; render() }
                action("🔒", "Carpeta privada", "Tus archivos ocultos con PIN o huella") { section = "Privada"; render() }
                action("⚙", "Ajustes", "Seguridad, modo oscuro y espacio") { section = "Ajustes"; render() }
                action("☁", "Mi nube", "Tus fotos y videos en tu nube privada") { section = "Nube"; render() }
                val crash = File(filesDir, "crash-log.txt")
                if (crash.exists()) {
                    note("La app se cerró de forma inesperada la última vez. Puedes compartir el reporte desde la sección Más.")
                }
            }
            "Ajustes" -> {
                sectionHeading("Ajustes", "Seguridad, apariencia y espacio.")
                val lockLabel = if (appLockEnabled()) "Bloqueo de app: activado" else "Bloqueo de app: desactivado"
                action("🔒", lockLabel, "Pedir huella o PIN al abrir la app") {
                    if (appLockEnabled()) {
                        // Quitar el bloqueo exige autenticarse primero: si no,
                        // cualquiera con el teléfono desbloqueado lo quita.
                        authenticateWithBiometricOrPin("Confirma para quitar el bloqueo", {
                            prefs().edit().putBoolean("app_lock", false).apply()
                            Toast.makeText(this, "Bloqueo de app desactivado", Toast.LENGTH_SHORT).show()
                            render()
                        }, null)
                    } else if (hasPin()) {
                        prefs().edit().putBoolean("app_lock", true).apply()
                        Toast.makeText(this, "Bloqueo de app activado", Toast.LENGTH_SHORT).show()
                        render()
                    } else {
                        askCreatePin {
                            prefs().edit().putBoolean("app_lock", true).apply()
                            Toast.makeText(this, "Bloqueo de app activado", Toast.LENGTH_SHORT).show()
                            render()
                        }
                    }
                }
                action("🔑", if (hasPin()) "Cambiar PIN" else "Crear PIN", "PIN de 4 dígitos para la carpeta privada") {
                    if (hasPin()) {
                        // Cambiar el PIN exige el PIN actual (o la huella):
                        // si no, cualquiera puede cambiarlo y dejar fuera al dueño.
                        authenticateWithBiometricOrPin("Confirma tu PIN actual", { askCreatePin { render() } }, null)
                    } else {
                        askCreatePin { render() }
                    }
                }
                action("🌙", if (darkMode) "Modo oscuro: activado" else "Modo oscuro: desactivado", "Cambiar entre claro y oscuro") {
                    darkMode = !darkMode
                    prefs().edit().putBoolean("dark_mode", darkMode).apply()
                    recreate()
                }
                action("▦", "Cuadrícula: " + gridColumns + " columnas", "Cambiar entre 3 y 4 columnas") {
                    gridColumns = if (gridColumns == 3) 4 else 3
                    prefs().edit().putInt("grid_columns", gridColumns).apply()
                    mediaRecycler.layoutManager = GridLayoutManager(this, gridColumns)
                    Toast.makeText(this, "Cuadrícula de " + gridColumns + " columnas", Toast.LENGTH_SHORT).show()
                    render()
                }
                action("🧹", "Limpiar caché de miniaturas", "Borra las miniaturas guardadas para liberar espacio") {
                    val thumbs = File(cacheDir, "thumbs")
                    var deleted = 0L
                    thumbs.listFiles()?.forEach { if (it.delete()) deleted++ }
                    thumbMemCache.evictAll()
                    Toast.makeText(this, "Caché limpiada: " + deleted + " miniaturas", Toast.LENGTH_SHORT).show()
                }
                note("Mi nube (opcional)")
                action("☁", if (CloudSettings.isEnabled(this)) "Conectar a mi nube: activado" else "Conectar a mi nube: desactivado", "Ver y subir tus fotos a tu nube privada") {
                    if (CloudSettings.isEnabled(this)) {
                        CloudSettings.setEnabled(this, false)
                        Toast.makeText(this, "Nube desactivada: la app ya no contacta ningún servidor", Toast.LENGTH_SHORT).show()
                        render()
                    } else {
                        val url = CloudSettings.serverUrl(this)
                        val key = CloudSettings.secretKey(this)
                        if (url.isBlank() || key.isBlank()) {
                            askCloudServer { askCloudKey { enableCloudAfterConfig() } }
                        } else {
                            CloudSettings.setEnabled(this, true)
                            Toast.makeText(this, "Nube activada", Toast.LENGTH_SHORT).show()
                            render()
                        }
                    }
                }
                action("🌐", "Servidor de mi nube", if (CloudSettings.serverUrl(this).isBlank()) "Sin configurar" else CloudSettings.serverUrl(this)) {
                    askCloudServer { render() }
                }
                action("🔑", "Clave de mi nube", if (CloudSettings.secretKey(this).isBlank()) "Sin configurar" else "Configurada (guardada solo en este teléfono)") {
                    askCloudKey { render() }
                }
                action("📶", if (CloudSettings.wifiOnly(this)) "Sincronizar solo por Wi-Fi: activado" else "Sincronizar solo por Wi-Fi: desactivado", "La subida automática usa Wi-Fi para no gastar datos") {
                    CloudSettings.setWifiOnly(this, !CloudSettings.wifiOnly(this))
                    render()
                }
                action("✓", "Probar conexión", "Comprobar que el servidor y la clave funcionan") {
                    testCloudConnection()
                }
                val appVersion = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0" } catch (_: Exception) { "1.0" }
                infoCard("Galería Pro - versión " + appVersion + " - Por defecto tus archivos nunca salen de tu teléfono y la app no requiere cuenta. Solo si activas 'Conectar a mi nube' en Ajustes, la app sube tus fotos nuevas a tu nube privada.")
            }
            "Nube" -> {
                showNube()
            }
            "Álbumes" -> {
                sectionHeading("Álbumes", "Tus fotos y videos por carpeta y por mes.")
                loadAlbums()
            }
            "Papelera" -> {
                sectionHeading("Papelera", "Los archivos aquí se guardan 30 días. Puedes restaurarlos o eliminarlos para siempre.")
                showTrash()
            }
            "Duplicados" -> {
                sectionHeading("Duplicados", "Copias con el mismo nombre y tamaño. Conservamos la más reciente y el resto va a la papelera.")
                loadDuplicates()
            }
            "Documentos" -> {
                sectionHeading("Organizar documentos", "Accesos por tipo para localizar y abrir tus archivos. Los documentos permanecen en tu teléfono.")
                val recents = recentDocs()
                if (recents.length() > 0) {
                    note("Recientes")
                    for (i in recents.length() - 1 downTo 0) {
                        try {
                            val obj = recents.getJSONObject(i)
                            val name = obj.getString("name")
                            val uri = Uri.parse(obj.getString("uri"))
                            val date = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("es", "ES")).format(Date(obj.getLong("date")))
                            action("📄", name, "Abierto: " + date) { openDocument(uri) }
                        } catch (_: Exception) { }
                    }
                    action("🧹", "Limpiar recientes", "Borrar la lista de documentos recientes") {
                        prefs().edit().putString("recent_docs", "[]").apply()
                        render()
                    }
                    note("Buscar por tipo")
                }
                action("📕", "Documentos PDF", "Buscar archivos PDF") { pickDocuments(arrayOf("application/pdf")) }
                action("📝", "Documentos Word", "DOC y DOCX") { pickDocuments(arrayOf("application/msword", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")) }
                action("📊", "Hojas de cálculo", "XLS, XLSX y CSV") { pickDocuments(arrayOf("application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/csv")) }
                action("📽", "Presentaciones", "PPT y PPTX") { pickDocuments(arrayOf("application/vnd.ms-powerpoint", "application/vnd.openxmlformats-officedocument.presentationml.presentation")) }
                action("📄", "Texto y otros documentos", "TXT y formatos compatibles") { pickDocuments(arrayOf("text/plain", "text/rtf")) }
                action("📂", "Explorar todos los documentos", "Elegir cualquier archivo del dispositivo") { pickDocuments(null) }
                note("Selecciona un archivo para abrirlo con una aplicación compatible instalada. La organización es por tipo de documento; no se mueven ni modifican tus archivos.")
            }
            else -> {
                sectionHeading("Apoya Galería Pro 💜", "Si la aplicación te resulta útil, puedes apoyar voluntariamente su desarrollo. Tu apoyo no es obligatorio.")
                infoCard("Desarrollador: Efrain Vazquez - PayPal: $paypalEmail")
                action("✉", "Copiar correo PayPal", paypalEmail) {
                    val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("PayPal", paypalEmail))
                    Toast.makeText(this, "Correo copiado", Toast.LENGTH_SHORT).show()
                }
                action("↗", "Abrir PayPal", "Ir al sitio oficial") { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.paypal.com/"))) }
                action("♥", "Favoritos", "Tus fotos y videos marcados") { section = "Favoritos"; render() }
                action("🗑", "Papelera", "Restaurar o eliminar para siempre") { section = "Papelera"; render() }
                action("⧉", "Duplicados", "Encontrar copias y liberar espacio") { section = "Duplicados"; render() }
                action("🔒", "Carpeta privada", "Tus archivos ocultos con PIN o huella") { section = "Privada"; render() }
                action("⚙", "Ajustes", "Seguridad, modo oscuro y espacio") { section = "Ajustes"; render() }
                action("☁", "Mi nube", "Tus fotos y videos en tu nube privada") { section = "Nube"; render() }
                val crash = File(filesDir, "crash-log.txt")
                if (crash.exists()) {
                    action("⚠", "Compartir reporte de fallo", "Enviar el registro del último cierre inesperado") {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, crash.readText())
                        }
                        startActivity(Intent.createChooser(send, "Compartir reporte de fallo"))
                        // El texto ya va en el intent, así que el archivo se
                        // puede borrar: si no, el aviso queda para siempre.
                        borrarReporteFallo()
                        render()
                    }
                }
                note("La donación es voluntaria y no desbloquea ni limita funciones.")
            }
        }
    }

    private fun queryMedia(collection: Uri, isVideo: Boolean, out: MutableList<MediaEntry>) {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.MIME_TYPE
        )
        val sort = MediaStore.MediaColumns.DATE_ADDED + " DESC"
        contentResolver.query(collection, projection, null, null, sort)?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val dateIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
            val bucketIndex = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            val sizeIndex = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val widthIndex = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
            val heightIndex = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
            val mimeIndex = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                val uri = ContentUris.withAppendedId(collection, id)
                val filename = if (nameIndex >= 0) cursor.getString(nameIndex) ?: "" else ""
                val date = if (dateIndex >= 0) cursor.getLong(dateIndex) else 0L
                val bucket = if (bucketIndex >= 0) cursor.getString(bucketIndex) ?: "" else ""
                val size = if (sizeIndex >= 0) cursor.getLong(sizeIndex) else 0L
                val width = if (widthIndex >= 0) cursor.getInt(widthIndex) else 0
                val height = if (heightIndex >= 0) cursor.getInt(heightIndex) else 0
                val mime = if (mimeIndex >= 0) cursor.getString(mimeIndex) ?: "" else ""
                out.add(MediaEntry(id, uri, filename, date, bucket, size, width, height, mime, isVideo))
            }
        }
    }

    private fun showMedia(mode: Int) {
        if (mediaMode != mode) {
            mediaMode = mode
            visibleCount = PAGE_SIZE
            searchText = ""
            sortMode = 0
            formatFilter = ""
            sizeFilter = 0
            dateFilter = 0
            exitSelection()
            suppressSearch = true
            mediaSearch.setText("")
            suppressSearch = false
        }
        mediaMode = mode
        mediaVideo = mode == 1
        if (!hasAnyMediaPermission()) {
            mediaAdapter.setItems(emptyList())
            mediaCount.text = "Da permiso para ver tus archivos."
            mediaMore.visibility = View.GONE
            Toast.makeText(this, "Da permiso para ver tus archivos", Toast.LENGTH_LONG).show()
            requestMediaPermission()
            return
        }
        val token = ++mediaLoadToken
        mediaLoading = true
        mediaCount.text = "Cargando tus archivos…"
        mediaMore.visibility = View.GONE
        Thread {
            val entries = mutableListOf<MediaEntry>()
            var permissionError = false
            var loadError = false
            try {
                when (mode) {
                    0 -> queryMedia(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, entries)
                    1 -> queryMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, entries)
                    2 -> {
                        queryMedia(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, entries)
                        queryMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, entries)
                        val filtered = entries.filter { e ->
                            val bucketOk = albumBucket == null || e.bucket == albumBucket
                            val monthOk = albumMonth == null || SimpleDateFormat("yyyy-MM", Locale.US).format(Date(e.dateAdded * 1000)) == albumMonth
                            bucketOk && monthOk
                        }
                        entries.clear()
                        entries.addAll(filtered.sortedByDescending { it.dateAdded })
                    }
                    3 -> {
                        queryMedia(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, entries)
                        queryMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, entries)
                        val favs = favoriteIds()
                        val filtered = entries.filter { favs.contains(it.id.toString()) }
                        entries.clear()
                        entries.addAll(filtered.sortedByDescending { it.dateAdded })
                    }
                    4 -> {
                        queryMedia(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, entries)
                        queryMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, entries)
                        val priv = privateIds()
                        val filtered = entries.filter { priv.contains(it.id.toString()) }
                        entries.clear()
                        entries.addAll(filtered.sortedByDescending { it.dateAdded })
                    }
                }
                val trashed = trashIds()
                entries.removeAll { trashed.contains(it.id) }
                if (mode != 4) {
                    val priv = privateIds()
                    entries.removeAll { priv.contains(it.id.toString()) }
                }
            } catch (_: SecurityException) {
                permissionError = true
            } catch (_: Exception) {
                loadError = true
            }
            mainHandler.post {
                mediaLoading = false
                if (token != mediaLoadToken || (section != "Fotos" && section != "Videos" && section != "Álbum" && section != "Favoritos" && section != "Privada")) return@post
                if (permissionError) {
                    mediaCount.text = "Permiso requerido. Autoriza el acceso a tus fotografías o videos."
                    return@post
                }
                if (loadError) {
                    mediaCount.text = "No se pudieron cargar los archivos. Intenta nuevamente."
                    return@post
                }
                allEntries.clear()
                allEntries.addAll(entries)
                if (mediaSearch.text.toString() != searchText) {
                    suppressSearch = true
                    mediaSearch.setText(searchText)
                    suppressSearch = false
                }
                buildSortBar()
                buildFilterBar()
                applyFilterAndSort()
                pendingRecyclerState?.let {
                    mediaRecycler.layoutManager?.onRestoreInstanceState(it)
                    pendingRecyclerState = null
                }
            }
        }.start()
    }

    private fun buildFilterBar() {
        filterBar.removeAllViews()
        val formatLabels = listOf("Formato: todos", "Formato: JPG", "Formato: PNG", "Formato: WEBP", "Formato: MP4", "Formato: MOV")
        val formatValues = listOf("", "jpg", "png", "webp", "mp4", "mov")
        val sizeLabels = listOf("Tamaño: todos", "Menos de 1 MB", "1 a 10 MB", "Más de 10 MB")
        val dateLabels = listOf("Fecha: todas", "Hoy", "Esta semana", "Este mes", "Este año")
        val chips = listOf(
            Pair(formatLabels[formatValues.indexOf(formatFilter)], { formatFilter = formatValues[(formatValues.indexOf(formatFilter) + 1) % formatValues.size] }),
            Pair(sizeLabels[sizeFilter], { sizeFilter = (sizeFilter + 1) % sizeLabels.size }),
            Pair(dateLabels[dateFilter], { dateFilter = (dateFilter + 1) % dateLabels.size })
        )
        chips.forEach { chip ->
            val b = TextView(this).apply {
                text = chip.first
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(muted)
                background = rounded(cardColor, 16)
                setPadding(dp(9), dp(9), dp(9), dp(9))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    chip.second()
                    visibleCount = PAGE_SIZE
                    buildFilterBar()
                    applyFilterAndSort()
                }
            }
            filterBar.addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) })
        }
    }

    private fun updateSelectionBar() {
        if (selectionMode) {
            selectionBar.visibility = View.VISIBLE
            selectionCount.text = selectedIds.size.toString() + " seleccionados"
        } else {
            selectionBar.visibility = View.GONE
        }
    }

    private fun exitSelection() {
        selectionMode = false
        selectedIds.clear()
        updateSelectionBar()
        if (::mediaAdapter.isInitialized) mediaAdapter.notifyDataSetChanged()
    }

    private fun toggleSelection(entry: MediaEntry, position: Int) {
        if (selectedIds.contains(entry.id)) selectedIds.remove(entry.id) else selectedIds.add(entry.id)
        if (selectedIds.isEmpty()) {
            exitSelection()
        } else {
            updateSelectionBar()
            mediaAdapter.notifyItemChanged(position)
        }
    }

    private fun selectedEntries(): List<MediaEntry> {
        return filteredEntries.filter { selectedIds.contains(it.id) }
    }

    private fun shareSelected() {
        val entries = selectedEntries()
        if (entries.isEmpty()) return
        try {
            val uris = ArrayList<Uri>()
            entries.forEach { uris.add(it.uri) }
            val allVideo = entries.all { it.isVideo }
            val allImage = entries.all { !it.isVideo }
            val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = if (allVideo) "video/*" else if (allImage) "image/*" else "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                clipData = android.content.ClipData.newUri(contentResolver, "Galería Pro", uris[0])
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, "Compartir " + entries.size + " archivos"))
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudieron compartir estos archivos.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun favoriteSelected() {
        val entries = selectedEntries()
        if (entries.isEmpty()) return
        entries.forEach { if (!isFavorite(it.id)) toggleFavorite(it.id) }
        Toast.makeText(this, entries.size.toString() + " archivos marcados como favoritos", Toast.LENGTH_SHORT).show()
        exitSelection()
    }

    private fun trashSelected() {
        val entries = selectedEntries()
        if (entries.isEmpty()) return
        moveToTrash(entries)
        Toast.makeText(this, entries.size.toString() + " archivos movidos a la papelera", Toast.LENGTH_SHORT).show()
        exitSelection()
        applyFilterAndSort()
    }

    private fun privateSelected() {
        val entries = selectedEntries()
        if (entries.isEmpty()) return
        if (!hasPin()) {
            askCreatePin { privateSelected() }
            return
        }
        moveToPrivate(entries)
        Toast.makeText(this, entries.size.toString() + " archivos movidos a la carpeta privada", Toast.LENGTH_SHORT).show()
        exitSelection()
        applyFilterAndSort()
    }

    private fun buildSortBar() {
        mediaSortBar.removeAllViews()
        val sortLabels = listOf("Más recientes", "Más antiguos", "Nombre")
        sortLabels.forEachIndexed { index, title ->
            val chip = TextView(this).apply {
                text = title
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(if (index == sortMode) Color.WHITE else muted)
                background = rounded(if (index == sortMode) accent else cardColor, 16)
                setPadding(dp(9), dp(9), dp(9), dp(9))
                setOnClickListener {
                    sortMode = index
                    visibleCount = PAGE_SIZE
                    buildSortBar()
                    applyFilterAndSort()
                }
            }
            mediaSortBar.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) })
        }
    }

    private fun applyFilterAndSort() {
        filteredEntries.clear()
        val now = System.currentTimeMillis()
        val dayStart = now - (now % 86400000L)
        val list = allEntries.filter { e ->
            val nameOk = e.name.contains(searchText, ignoreCase = true)
            val formatOk = formatFilter.isEmpty() || e.name.lowercase().endsWith("." + formatFilter) || e.mime.lowercase().contains(formatFilter)
            val sizeOk = when (sizeFilter) {
                1 -> e.size < 1024 * 1024
                2 -> e.size in 1024 * 1024 until 10 * 1024 * 1024
                3 -> e.size >= 10 * 1024 * 1024
                else -> true
            }
            val dateMs = e.dateAdded * 1000
            val dateOk = when (dateFilter) {
                1 -> dateMs >= dayStart
                2 -> dateMs >= now - 7 * 86400000L
                3 -> dateMs >= now - 30 * 86400000L
                4 -> dateMs >= now - 365 * 86400000L
                else -> true
            }
            nameOk && formatOk && sizeOk && dateOk
        }
        val sorted = when (sortMode) {
            1 -> list.sortedBy { it.dateAdded }
            2 -> list.sortedBy { it.name.lowercase() }
            else -> list.sortedByDescending { it.dateAdded }
        }
        filteredEntries.addAll(sorted)
        val visible = filteredEntries.take(visibleCount)
        mediaAdapter.setItems(visible)
        if (filteredEntries.isEmpty()) {
            mediaCount.text = if (allEntries.isEmpty()) {
                when (mediaMode) {
                    1 -> "Aún no hay videos para mostrar."
                    3 -> "Aún no tienes favoritos. Mantén pulsada una foto o video para marcarlo."
                    4 -> "La carpeta privada está vacía. Mantén pulsada una foto o video para moverla aquí."
                    else -> "Aún no hay fotografías para mostrar."
                }
            } else {
                "No se encontraron archivos."
            }
        } else if (visible.size < filteredEntries.size) {
            mediaCount.text = "Mostrando " + visible.size + " de " + filteredEntries.size + " archivos. Baja para cargar más."
        } else {
            mediaCount.text = "Mostrando todos los " + filteredEntries.size + " archivos."
        }
        mediaMore.visibility = if (visible.size < filteredEntries.size) View.VISIBLE else View.GONE
        if (visible.size < filteredEntries.size) {
            mediaMore.text = "Cargar " + PAGE_SIZE + " más (" + visible.size + " de " + filteredEntries.size + ")"
        }
    }

    private fun loadMore() {
        if (mediaLoading) return
        val oldSize = mediaAdapter.itemCount
        if (oldSize >= filteredEntries.size) return
        visibleCount += PAGE_SIZE
        val visible = filteredEntries.take(visibleCount)
        mediaAdapter.appendItems(visible, oldSize)
        if (visible.size < filteredEntries.size) {
            mediaCount.text = "Mostrando " + visible.size + " de " + filteredEntries.size + " archivos. Baja para cargar más."
            mediaMore.text = "Cargar " + PAGE_SIZE + " más (" + visible.size + " de " + filteredEntries.size + ")"
            mediaMore.visibility = View.VISIBLE
        } else {
            mediaCount.text = "Mostrando todos los " + filteredEntries.size + " archivos."
            mediaMore.visibility = View.GONE
        }
    }

    private inner class MediaAdapter : RecyclerView.Adapter<MediaAdapter.Holder>() {
        private var items: List<MediaEntry> = emptyList()

        inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
            val thumb: ImageView = ((view as android.widget.FrameLayout).getChildAt(0) as LinearLayout).getChildAt(0) as ImageView
            val name: TextView = ((view as android.widget.FrameLayout).getChildAt(0) as LinearLayout).getChildAt(1) as TextView
            val check: TextView = (view as android.widget.FrameLayout).getChildAt(1) as TextView
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val cell = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(3), dp(3), dp(3), dp(8))
            }
            val thumb = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = rounded(Color.rgb(230, 232, 240), 10)
            }
            cell.addView(thumb, LinearLayout.LayoutParams(-1, dp(112)))
            val name = label("", 10f, muted, false).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(dp(3), dp(4), dp(3), 0)
            }
            cell.addView(name)
            val root = android.widget.FrameLayout(parent.context)
            root.addView(cell, android.widget.FrameLayout.LayoutParams(-1, -2))
            val check = TextView(parent.context).apply {
                text = "✓"
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = rounded(accent, 20)
                visibility = View.GONE
            }
            root.addView(check, android.widget.FrameLayout.LayoutParams(dp(30), dp(30)).apply {
                gravity = Gravity.TOP or Gravity.END
                setMargins(0, dp(6), dp(6), 0)
            })
            return Holder(root)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val entry = items[position]
            holder.itemView.tag = entry.id
            holder.name.text = entry.name
            holder.thumb.setImageResource(android.R.drawable.ic_menu_gallery)
            holder.check.visibility = if (selectedIds.contains(entry.id)) View.VISIBLE else View.GONE
            holder.thumb.alpha = if (selectedIds.contains(entry.id)) 0.6f else 1f
            holder.itemView.setOnClickListener {
                if (selectionMode) {
                    toggleSelection(entry, holder.bindingAdapterPosition)
                } else {
                    openMedia(entry)
                }
            }
            holder.itemView.setOnLongClickListener {
                if (!selectionMode) {
                    selectionMode = true
                    selectedIds.add(entry.id)
                    updateSelectionBar()
                    notifyItemChanged(holder.bindingAdapterPosition)
                } else {
                    showMediaOptions(entry)
                }
                true
            }
            loadThumb(entry, holder)
        }

        override fun getItemCount(): Int = items.size

        fun setItems(newItems: List<MediaEntry>) {
            items = newItems
            notifyDataSetChanged()
        }

        fun appendItems(newItems: List<MediaEntry>, oldSize: Int) {
            items = newItems
            notifyItemRangeInserted(oldSize, newItems.size - oldSize)
        }
    }

    private fun loadThumb(entry: MediaEntry, holder: MediaAdapter.Holder) {
        val cached = thumbMemCache.get(entry.id)
        if (cached != null) {
            holder.thumb.setImageBitmap(cached)
            return
        }
        thumbExecutor.execute {
            try {
                val dir = File(cacheDir, "thumbs").apply { mkdirs() }
                val file = File(dir, entry.id.toString() + ".jpg")
                val bitmap: Bitmap? = if (isPrivate(entry.id)) {
                    if (Build.VERSION.SDK_INT >= 29) {
                        contentResolver.loadThumbnail(entry.uri, android.util.Size(232, 232), null)
                    } else if (entry.isVideo) {
                        MediaStore.Video.Thumbnails.getThumbnail(contentResolver, entry.id, MediaStore.Video.Thumbnails.MINI_KIND, null)
                    } else {
                        MediaStore.Images.Thumbnails.getThumbnail(contentResolver, entry.id, MediaStore.Images.Thumbnails.MINI_KIND, null)
                    }
                } else if (file.exists()) {
                    BitmapFactory.decodeFile(file.absolutePath)
                } else {
                    val loaded = if (Build.VERSION.SDK_INT >= 29) {
                        contentResolver.loadThumbnail(entry.uri, android.util.Size(232, 232), null)
                    } else if (entry.isVideo) {
                        MediaStore.Video.Thumbnails.getThumbnail(contentResolver, entry.id, MediaStore.Video.Thumbnails.MINI_KIND, null)
                    } else {
                        MediaStore.Images.Thumbnails.getThumbnail(contentResolver, entry.id, MediaStore.Images.Thumbnails.MINI_KIND, null)
                    }
                    if (loaded != null && !isPrivate(entry.id)) {
                        try {
                            FileOutputStream(file).use { out -> loaded.compress(Bitmap.CompressFormat.JPEG, 85, out) }
                        } catch (_: Exception) {
                        }
                    }
                    loaded
                }
                if (bitmap != null) {
                    thumbMemCache.put(entry.id, bitmap)
                    mainHandler.post {
                        if (holder.itemView.tag == entry.id) holder.thumb.setImageBitmap(bitmap)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private inner class ZoomImageView(context: Context) : ImageView(context) {
        private var scale = 1f
        private var lastX = 0f
        private var lastY = 0f
        private var onZoomChanged: ((Boolean) -> Unit)? = null
        private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                scale = (scale * detector.scaleFactor).coerceIn(1f, 5f)
                scaleX = scale
                scaleY = scale
                onZoomChanged?.invoke(scale > 1f)
                return true
            }
        })

        init {
            scaleType = ScaleType.FIT_CENTER
            setBackgroundColor(Color.BLACK)
        }

        fun setOnZoomChanged(listener: (Boolean) -> Unit) {
            onZoomChanged = listener
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            scaleDetector.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.x
                    lastY = event.y
                }
                MotionEvent.ACTION_MOVE -> {
                    if (scale > 1f) {
                        translationX += event.x - lastX
                        translationY += event.y - lastY
                        lastX = event.x
                        lastY = event.y
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (scale <= 1f) {
                        translationX = 0f
                        translationY = 0f
                    }
                }
            }
            return true
        }

        fun resetZoom() {
            scale = 1f
            scaleX = 1f
            scaleY = 1f
            translationX = 0f
            translationY = 0f
            onZoomChanged?.invoke(false)
        }
    }

    private fun openMedia(entry: MediaEntry) {
        if (entry.isVideo) {
            try {
                val viewer = Dialog(this)
                val player = VideoView(this).apply {
                    setVideoURI(entry.uri)
                    val controller = MediaController(this@MainActivity)
                    controller.setAnchorView(this)
                    setMediaController(controller)
                    setOnPreparedListener { mediaPlayer ->
                        mediaPlayer.isLooping = false
                        start()
                    }
                    setOnErrorListener { _, _, _ ->
                        Toast.makeText(this@MainActivity, "No se pudo reproducir este video.", Toast.LENGTH_SHORT).show()
                        viewer.dismiss()
                        true
                    }
                }
                viewer.setContentView(player)
                viewer.window?.setBackgroundDrawableResource(android.R.color.black)
                viewer.show()
                viewer.window?.setLayout(-1, -1)
                viewer.window?.setBackgroundDrawableResource(android.R.color.black)
            } catch (_: Exception) {
                Toast.makeText(this, "No se pudo abrir este video dentro de Galería Pro.", Toast.LENGTH_SHORT).show()
            }
            return
        }
        try {
            val viewer = Dialog(this)
            val pager = ViewPager2(this).apply { setBackgroundColor(Color.BLACK) }
            val startIndex = filteredEntries.indexOfFirst { it.id == entry.id }.coerceAtLeast(0)
            pager.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                    val image = ZoomImageView(parent.context)
                    image.layoutParams = ViewGroup.LayoutParams(-1, -1)
                    image.setOnZoomChanged { zoomed -> pager.isUserInputEnabled = !zoomed }
                    return object : RecyclerView.ViewHolder(image) {}
                }

                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                    val view = holder.itemView as ZoomImageView
                    view.resetZoom()
                    view.setImageURI(filteredEntries[position].uri)
                }

                override fun getItemCount(): Int = filteredEntries.size
            }
            pager.setCurrentItem(startIndex, false)
            viewer.setContentView(pager)
            viewer.window?.setBackgroundDrawableResource(android.R.color.black)
            viewer.show()
            viewer.window?.setLayout(-1, -1)
            viewer.window?.setBackgroundDrawableResource(android.R.color.black)
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo abrir esta fotografía dentro de Galería Pro.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadAlbums() {
        infoCard("Cargando álbumes…")
        Thread {
            val entries = mutableListOf<MediaEntry>()
            try {
                queryMedia(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, entries)
                queryMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, entries)
                val trashed = trashIds()
                entries.removeAll { trashed.contains(it.id) }
                val priv = privateIds()
                entries.removeAll { priv.contains(it.id.toString()) }
            } catch (_: Exception) {
            }
            val byBucket = LinkedHashMap<String, MutableList<MediaEntry>>()
            val byMonth = LinkedHashMap<String, MutableList<MediaEntry>>()
            for (e in entries) {
                val bucket = if (e.bucket.isNotEmpty()) e.bucket else "Sin carpeta"
                byBucket.getOrPut(bucket) { mutableListOf() }.add(e)
                val month = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(e.dateAdded * 1000))
                byMonth.getOrPut(month) { mutableListOf() }.add(e)
            }
            mainHandler.post {
                if (section != "Álbumes") return@post
                content.removeAllViews()
                sectionHeading("Álbumes", "Tus fotos y videos por carpeta y por mes.")
                if (entries.isEmpty()) {
                    infoCard("Aún no hay archivos para mostrar.")
                    return@post
                }
                note("Por carpeta")
                byBucket.entries.sortedByDescending { it.value.size }.take(12).forEach { pair ->
                    action("📁", pair.key, pair.value.size.toString() + " archivos") {
                        albumBucket = pair.key
                        albumMonth = null
                        section = "Álbum"
                        render()
                    }
                }
                note("Por mes")
                byMonth.entries.sortedByDescending { it.key }.take(12).forEach { pair ->
                    val title = try {
                        val parsed = SimpleDateFormat("yyyy-MM", Locale.US).parse(pair.key)
                        SimpleDateFormat("MMMM yyyy", Locale("es", "ES")).format(parsed ?: Date())
                    } catch (_: Exception) { pair.key }
                    action("📅", title, pair.value.size.toString() + " archivos") {
                        albumBucket = null
                        albumMonth = pair.key
                        section = "Álbum"
                        render()
                    }
                }
            }
        }.start()
    }

    private fun showTrash() {
        val arr = trashArray()
        if (arr.length() == 0) {
            infoCard("La papelera está vacía.")
            return
        }
        action("🗑", "Vaciar papelera", "Eliminar para siempre los " + arr.length() + " archivos") {
            val uris = ArrayList<Uri>()
            pendingTrashDelete.clear()
            for (i in 0 until arr.length()) {
                try {
                    val obj = arr.getJSONObject(i)
                    pendingTrashDelete.add(obj.getLong("id"))
                    uris.add(Uri.parse(obj.getString("uri")))
                } catch (_: Exception) { }
            }
            deleteForever(uris)
        }
        for (i in 0 until arr.length()) {
            try {
                val obj = arr.getJSONObject(i)
                val id = obj.getLong("id")
                val name = obj.getString("name")
                val deletedAt = obj.getLong("deletedAt")
                val days = trashDaysLeft(deletedAt)
                val status = if (days == 0) "Vencido, se puede eliminar para siempre" else "Quedan " + days + " días"
                action("🗑", name, status) {
                    AlertDialog.Builder(this)
                        .setTitle(name)
                        .setItems(arrayOf("Restaurar", "Eliminar para siempre")) { _, which ->
                            when (which) {
                                0 -> {
                                    restoreFromTrash(id)
                                    Toast.makeText(this, "Archivo restaurado", Toast.LENGTH_SHORT).show()
                                    render()
                                }
                                1 -> {
                                    pendingTrashDelete.clear()
                                    pendingTrashDelete.add(id)
                                    deleteForever(arrayListOf(Uri.parse(obj.getString("uri"))))
                                }
                            }
                        }
                        .show()
                }
            } catch (_: Exception) { }
        }
    }

    private fun deleteForever(uris: List<Uri>) {
        if (uris.isEmpty()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val request = MediaStore.createDeleteRequest(contentResolver, uris)
                startIntentSenderForResult(request.intentSender, 54, null, 0, 0, 0)
            } else {
                var deleted = 0
                uris.forEach { if (contentResolver.delete(it, null, null) > 0) deleted++ }
                val arr = trashArray()
                val kept = JSONArray()
                for (i in 0 until arr.length()) {
                    try { if (!pendingTrashDelete.contains(arr.getJSONObject(i).getLong("id"))) kept.put(arr.getJSONObject(i)) } catch (_: Exception) { }
                }
                saveTrash(kept)
                pendingTrashDelete.clear()
                Toast.makeText(this, "Eliminados para siempre: " + deleted, Toast.LENGTH_SHORT).show()
                render()
            }
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudieron eliminar estos archivos.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadDuplicates() {
        infoCard("Buscando duplicados…")
        Thread {
            val entries = mutableListOf<MediaEntry>()
            try {
                queryMedia(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, entries)
                queryMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, entries)
                val trashed = trashIds()
                entries.removeAll { trashed.contains(it.id) }
                val priv = privateIds()
                entries.removeAll { priv.contains(it.id.toString()) }
            } catch (_: Exception) {
            }
            val groups = entries.filter { it.size > 0 }
                .groupBy { it.size.toString() + "|" + it.name }
                .filter { it.value.size > 1 }
                .entries.sortedByDescending { (it.value.size - 1) * it.value[0].size }
                .take(12)
            mainHandler.post {
                if (section != "Duplicados") return@post
                content.removeAllViews()
                sectionHeading("Duplicados", "Copias con el mismo nombre y tamaño. Conservamos la más reciente y el resto va a la papelera.")
                if (groups.isEmpty()) {
                    infoCard("No se encontraron duplicados.")
                    return@post
                }
                var totalFreed = 0L
                groups.forEach { group ->
                    val list = group.value.sortedByDescending { it.dateAdded }
                    val freed = (list.size - 1) * list[0].size
                    totalFreed += freed
                    action("⧉", list[0].name, list.size.toString() + " copias - se liberan " + formatSize(freed)) {
                        val copies = list.drop(1)
                        moveToTrash(copies)
                        Toast.makeText(this, copies.size.toString() + " copias movidas a la papelera", Toast.LENGTH_SHORT).show()
                        render()
                    }
                }
                note("En total se pueden liberar " + formatSize(totalFreed) + " moviendo las copias a la papelera.")
            }
        }.start()
    }

    private fun openDocument(uri: Uri) {
        try {
            val mime = contentResolver.getType(uri) ?: "*/*"
            startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
            saveRecentDoc(uri)
        } catch (_: Exception) {
            Toast.makeText(this, "No hay una aplicación compatible para abrir este documento.", Toast.LENGTH_LONG).show()
        }
    }

    private fun pickDocuments(mimeTypes: Array<String>?) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (mimeTypes == null || mimeTypes.isEmpty()) "*/*" else if (mimeTypes.size == 1) mimeTypes[0] else "*/*"
            if (mimeTypes != null && mimeTypes.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try { startActivityForResult(intent, 52) }
        catch (_: Exception) { Toast.makeText(this, "No se pudo abrir el selector de documentos.", Toast.LENGTH_SHORT).show() }
    }

    @Deprecated("Uses Android document picker result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 54) {
            if (resultCode == RESULT_OK) {
                val arr = trashArray()
                val kept = JSONArray()
                for (i in 0 until arr.length()) {
                    try { if (!pendingTrashDelete.contains(arr.getJSONObject(i).getLong("id"))) kept.put(arr.getJSONObject(i)) } catch (_: Exception) { }
                }
                saveTrash(kept)
                pendingTrashDelete.clear()
                Toast.makeText(this, "Eliminado para siempre", Toast.LENGTH_SHORT).show()
                render()
            }
            return
        }
        if (requestCode == 53) {
            if (resultCode == RESULT_OK) {
                Toast.makeText(this, "Archivo eliminado", Toast.LENGTH_SHORT).show()
                render()
            }
            return
        }
        if (requestCode != 52 || resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data!!
        try {
            val flags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            if (flags != 0) contentResolver.takePersistableUriPermission(uri, flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) { }
        openDocument(uri)
    }

    private fun showMediaOptions(entry: MediaEntry) {
        val video = entry.isVideo
        val favLabel = if (isFavorite(entry.id)) "Quitar de favoritos" else "Marcar como favorito"
        AlertDialog.Builder(this)
            .setTitle(entry.name.ifBlank { if (video) "Video" else "Fotografía" })
            .setItems(arrayOf("Abrir", "Compartir", "Mover a la papelera", favLabel, if (isPrivate(entry.id)) "Sacar de la carpeta privada" else "Mover a la carpeta privada", "Detalles")) { _, which ->
                when (which) {
                    0 -> openMedia(entry)
                    1 -> shareMedia(entry.uri, video)
                    2 -> {
                        moveToTrash(listOf(entry))
                        Toast.makeText(this, "Movido a la papelera", Toast.LENGTH_SHORT).show()
                        applyFilterAndSort()
                    }
                    3 -> {
                        toggleFavorite(entry.id)
                        Toast.makeText(this, if (isFavorite(entry.id)) "Marcado como favorito" else "Quitado de favoritos", Toast.LENGTH_SHORT).show()
                    }
                    4 -> {
                        if (isPrivate(entry.id)) {
                            removeFromPrivate(listOf(entry))
                            Toast.makeText(this, "Sacado de la carpeta privada", Toast.LENGTH_SHORT).show()
                            applyFilterAndSort()
                        } else if (!hasPin()) {
                            askCreatePin {
                                moveToPrivate(listOf(entry))
                                Toast.makeText(this, "Movido a la carpeta privada", Toast.LENGTH_SHORT).show()
                                applyFilterAndSort()
                            }
                        } else {
                            moveToPrivate(listOf(entry))
                            Toast.makeText(this, "Movido a la carpeta privada", Toast.LENGTH_SHORT).show()
                            applyFilterAndSort()
                        }
                    }
                    5 -> showDetails(entry)
                }
            }
            .show()
    }

    private fun showDetails(entry: MediaEntry) {
        val resolution = if (entry.width > 0 && entry.height > 0) entry.width.toString() + " x " + entry.height + " px" else "No disponible"
        val text = "Nombre: " + entry.name +
            " - Tipo: " + (if (entry.mime.isNotEmpty()) entry.mime else if (entry.isVideo) "video" else "imagen") +
            " - Tamaño: " + formatSize(entry.size) +
            " - Resolución: " + resolution +
            " - Fecha: " + formatDate(entry.dateAdded) +
            " - Carpeta: " + (if (entry.bucket.isNotEmpty()) entry.bucket else "Sin carpeta") +
            " - Favorito: " + (if (isFavorite(entry.id)) "sí" else "no")
        AlertDialog.Builder(this)
            .setTitle("Detalles del archivo")
            .setMessage(text)
            .setPositiveButton("Cerrar", null)
            .show()
    }

    private fun shareMedia(uri: Uri, video: Boolean) {
        try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = if (video) "video/*" else "image/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = android.content.ClipData.newUri(contentResolver, "Galería Pro", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, "Compartir archivo"))
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo compartir este archivo.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmDelete(uri: Uri, filename: String) {
        AlertDialog.Builder(this)
            .setTitle("Eliminar archivo")
            .setMessage("¿Seguro que deseas eliminar \"" + filename + "\"? Esta acción no se puede deshacer.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Eliminar") { _, _ -> deleteMedia(uri) }
            .show()
    }

    private fun deleteMedia(uri: Uri) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val request = MediaStore.createDeleteRequest(contentResolver, listOf(uri))
                startIntentSenderForResult(request.intentSender, 53, null, 0, 0, 0)
            } else {
                val deleted = contentResolver.delete(uri, null, null)
                if (deleted > 0) {
                    Toast.makeText(this, "Archivo eliminado", Toast.LENGTH_SHORT).show()
                    render()
                } else {
                    Toast.makeText(this, "No se pudo eliminar el archivo.", Toast.LENGTH_SHORT).show()
                }
            }
        } catch (_: SecurityException) {
            Toast.makeText(this, "Android requiere autorización para eliminar este archivo.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo eliminar el archivo.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hasAnyMediaPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= 33) {
            checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                (Build.VERSION.SDK_INT >= 34 && checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED)
        } else {
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasMediaPermission(video: Boolean): Boolean {
        if (Build.VERSION.SDK_INT >= 33) {
            return if (video) {
                checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
            } else {
                checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                    (Build.VERSION.SDK_INT >= 34 && checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED)
            }
        }
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestMediaPermission() {
        val permissions = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        requestPermissions(permissions, requestMedia)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == requestMedia) render()
    }

    private fun sectionHeading(title: String, subtitle: String) {
        content.addView(label(title, 22f, ink, true).apply { setPadding(0, 0, 0, dp(5)) })
        content.addView(label(subtitle, 13f, muted, false).apply { setPadding(0, 0, 0, dp(16)) })
    }

    private fun action(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
        val card = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = rounded(cardColor, 18); setPadding(dp(14), dp(14), dp(14), dp(14)); isClickable = true; isFocusable = true; setOnClickListener { onClick() } }
        card.addView(label(icon, 22f, accent, true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(42), dp(42)))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(5), 0) }
        texts.addView(label(title, 15f, ink, true))
        texts.addView(label(subtitle, 11f, muted, false).apply { setPadding(0, dp(3), 0, 0) })
        card.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(card, matchWrap().apply { bottomMargin = dp(10) })
    }

    private fun infoCard(text: String) {
        content.addView(label(text, 14f, muted, false).apply { background = rounded(cardColor, 16); setPadding(dp(16), dp(16), dp(16), dp(16)) }, matchWrap())
    }

    private fun note(text: String) { content.addView(label(text, 12f, muted, false).apply { setPadding(0, dp(14), 0, 0) }) }

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color); typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        includeFontPadding = true; setLineSpacing(dp(2).toFloat(), 1f)
    }

    // --- Mi nube ---
    // La nube es opcional y apagada por defecto. Sin activarla y sin clave,
    // la app nunca contacta ningún servidor (ver CloudSettings).

    private fun parentPath(path: String): String {
        val idx = path.lastIndexOf('/')
        return if (idx <= 0) "" else path.substring(0, idx)
    }

    private fun showNube() {
        sectionHeading("Mi nube", "Tus fotos y videos en tu nube privada.")
        if (!CloudSettings.isConfigured(this)) {
            infoCard("La nube no está conectada. Actívala en Ajustes: elige tu servidor y tu clave. Sin eso, la app no contacta ningún servidor y sigue siendo solo galería local.")
            action("⚙", "Ir a Ajustes", "Conectar a mi nube") { section = "Ajustes"; render() }
            return
        }
        note("Conectado a " + CloudSettings.serverUrl(this))
        action("↻", "Actualizar", "Volver a cargar la lista de archivos") { loadNube(nubePath) }
        action("⇪", "Sincronizar ahora", "Subir las fotos y videos nuevos del teléfono") { syncNowFromUi() }
        if (nubePath.isNotEmpty()) {
            action("⬆", "Carpeta superior", "Volver a " + parentPath(nubePath)) {
                nubePath = parentPath(nubePath)
                loadNube(nubePath)
            }
        }
        if (!nubeLoading && nubeLoadedPath != nubePath) {
            loadNube(nubePath)
            return
        }
        if (nubeLoading) {
            infoCard("Cargando…")
            return
        }
        if (nubeEntries.isEmpty()) {
            infoCard(nubeError ?: "No hay archivos en esta carpeta.")
            return
        }
        for (entry in nubeEntries) {
            if (entry.isDir) {
                action("📁", entry.name, "Carpeta") {
                    nubePath = entry.path
                    loadNube(nubePath)
                }
            } else {
                val icon = if (entry.isImage) "🖼" else if (entry.isVideo) "▶" else "📄"
                val sub = formatSize(entry.size) + if (entry.modified > 0) " - " + formatDate(entry.modified) else ""
                action(icon, entry.name, sub) { openNubeFile(entry) }
            }
        }
    }

    private fun loadNube(path: String) {
        nubePath = path
        nubeLoadedPath = path
        nubeLoading = true
        render()
        Thread {
            val res = NubeApi.list(this, path)
            mainHandler.post {
                nubeLoading = false
                if (section != "Nube") return@post
                if (res.ok) {
                    nubeEntries = res.value ?: emptyList()
                    nubeError = null
                } else {
                    nubeEntries = emptyList()
                    nubeError = res.error ?: "No se pudo cargar la nube"
                    Toast.makeText(this, nubeError, Toast.LENGTH_LONG).show()
                }
                render()
            }
        }.start()
    }

    private fun openNubeFile(entry: NubeApi.RemoteEntry) {
        val safeName = entry.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dest = File(File(cacheDir, "nube"), safeName)
        Toast.makeText(this, "Descargando " + entry.name + "…", Toast.LENGTH_SHORT).show()
        Thread {
            val res = NubeApi.download(this, entry.path, dest)
            mainHandler.post {
                if (!res.ok || res.value == null) {
                    Toast.makeText(this, res.error ?: "No se pudo descargar", Toast.LENGTH_LONG).show()
                    return@post
                }
                val file = res.value
                if (entry.isImage) {
                    showNubeImage(file)
                } else if (entry.isVideo) {
                    showNubeVideo(file)
                } else {
                    Toast.makeText(this, "Descargado: " + file.name, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun showNubeImage(file: File) {
        try {
            val bitmap = BitmapFactory.decodeFile(file.absolutePath)
            if (bitmap == null) {
                Toast.makeText(this, "No se pudo abrir esta imagen.", Toast.LENGTH_SHORT).show()
                return
            }
            val viewer = Dialog(this)
            val image = ImageView(this).apply {
                setImageBitmap(bitmap)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(Color.BLACK)
            }
            viewer.setContentView(image)
            viewer.window?.setBackgroundDrawableResource(android.R.color.black)
            viewer.show()
            viewer.window?.setLayout(-1, -1)
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo abrir esta imagen.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showNubeVideo(file: File) {
        try {
            val viewer = Dialog(this)
            val player = VideoView(this).apply {
                setVideoPath(file.absolutePath)
                val controller = MediaController(this@MainActivity)
                controller.setAnchorView(this)
                setMediaController(controller)
                setOnPreparedListener { mediaPlayer ->
                    mediaPlayer.isLooping = false
                    start()
                }
                setOnErrorListener { _, _, _ ->
                    Toast.makeText(this@MainActivity, "No se pudo reproducir este video.", Toast.LENGTH_SHORT).show()
                    viewer.dismiss()
                    true
                }
            }
            viewer.setContentView(player)
            viewer.window?.setBackgroundDrawableResource(android.R.color.black)
            viewer.show()
            viewer.window?.setLayout(-1, -1)
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo abrir este video.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun syncNowFromUi() {
        if (!CloudSettings.isConfigured(this)) {
            Toast.makeText(this, "La nube no está conectada", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "Sincronizando…", Toast.LENGTH_SHORT).show()
        CloudSync.syncNow(this) { stats, _ ->
            mainHandler.post {
                val msg = if (stats.uploaded > 0 && stats.failed == 0) {
                    "Sincronizados " + stats.uploaded + " archivos nuevos"
                } else if (stats.uploaded > 0) {
                    "Sincronizados " + stats.uploaded + ", " + stats.failed + " con error"
                } else if (stats.failed > 0) {
                    "No se pudo sincronizar. Revisa la conexión."
                } else {
                    "No hay archivos nuevos para subir"
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                if (section == "Nube") render()
            }
        }
    }

    /** Sincronización automática al abrir la app (una vez por proceso, en silencio). */
    private fun maybeAutoSync() {
        if (CloudSync.autoSyncDone) return
        if (!CloudSettings.isConfigured(this)) return
        if (appLockEnabled() && !AppLockSession.isValid()) return
        CloudSync.autoSyncDone = true
        CloudSync.syncNow(this) { _, _ -> }
    }

    private fun askCloudServer(onDone: () -> Unit) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            hint = "https://nube.degdl.com"
            setText(CloudSettings.serverUrl(this@MainActivity))
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        AlertDialog.Builder(this)
            .setTitle("Servidor de mi nube")
            .setMessage("La dirección de tu nube privada. Solo se guarda en este teléfono.")
            .setView(input)
            .setPositiveButton("Guardar") { _, _ ->
                val url = input.text.toString().trim().trimEnd('/')
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    Toast.makeText(this, "La dirección debe empezar por https://", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (CloudSettings.securePrefs(this) == null) {
                    Toast.makeText(this, "No se pudo guardar de forma segura en este teléfono", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                CloudSettings.setServerUrl(this, url)
                onDone()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun askCloudKey(onDone: () -> Unit) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "Clave secreta"
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        AlertDialog.Builder(this)
            .setTitle("Clave de mi nube")
            .setMessage("La clave que pusiste en el servidor. Solo se guarda en este teléfono, cifrada.")
            .setView(input)
            .setPositiveButton("Guardar") { _, _ ->
                val key = input.text.toString()
                if (key.isBlank()) {
                    Toast.makeText(this, "La clave no puede estar vacía", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (CloudSettings.securePrefs(this) == null) {
                    Toast.makeText(this, "No se pudo guardar de forma segura en este teléfono", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                CloudSettings.setSecretKey(this, key)
                onDone()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun enableCloudAfterConfig() {
        if (CloudSettings.serverUrl(this).isBlank() || CloudSettings.secretKey(this).isBlank()) {
            Toast.makeText(this, "Falta el servidor o la clave", Toast.LENGTH_SHORT).show()
            return
        }
        CloudSettings.setEnabled(this, true)
        Toast.makeText(this, "Nube activada", Toast.LENGTH_SHORT).show()
        render()
    }

    private fun testCloudConnection() {
        if (!CloudSettings.isConfigured(this)) {
            Toast.makeText(this, "Primero configura el servidor y la clave", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, "Probando conexión…", Toast.LENGTH_SHORT).show()
        Thread {
            val res = NubeApi.list(this, "")
            mainHandler.post {
                if (res.ok) {
                    Toast.makeText(this, "Conexión correcta: " + (res.value?.size ?: 0).toString() + " elementos en tu nube", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, res.error ?: "No se pudo conectar", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}
