package com.efrain.galeriapro

import android.Manifest
import android.app.Activity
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
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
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
    private val paypalEmail = "2cctv4@gmail.com"
    private val ink = Color.rgb(25, 32, 55)
    private val muted = Color.rgb(112, 120, 137)
    private val accent = Color.rgb(91, 76, 230)
    private val page = Color.rgb(246, 247, 251)
    private val requestMedia = 41
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var mediaLoadToken = 0
    private val PAGE_SIZE = 120
    private data class MediaEntry(val id: Long, val uri: Uri, val name: String, val dateAdded: Long)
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
        if (savedInstanceState != null) {
            section = savedInstanceState.getString("section", "Inicio")
            mediaVideo = savedInstanceState.getBoolean("mediaVideo", false)
            visibleCount = savedInstanceState.getInt("visibleCount", PAGE_SIZE)
            searchText = savedInstanceState.getString("searchText", "")
            sortMode = savedInstanceState.getInt("sortMode", 0)
            pendingRecyclerState = savedInstanceState.getParcelable("recyclerState")
        }
        window.statusBarColor = page
        window.navigationBarColor = page
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(page) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(20), dp(22), dp(14)); setBackgroundColor(Color.WHITE) }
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
            background = rounded(Color.WHITE, 14)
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
        mediaRecycler = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, 3)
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
        if (!hasAnyMediaPermission()) requestMediaPermission()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("section", section)
        outState.putBoolean("mediaVideo", mediaVideo)
        outState.putInt("visibleCount", visibleCount)
        outState.putString("searchText", searchText)
        outState.putInt("sortMode", sortMode)
        mediaRecycler.layoutManager?.onSaveInstanceState()?.let { outState.putParcelable("recyclerState", it) }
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

    private fun render() {
        navBar.removeAllViews()
        listOf("Inicio", "Fotos", "Videos", "Documentos", "Más").forEach { item ->
            val b = TextView(this).apply {
                text = item; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                setTextColor(if (section == item) Color.WHITE else muted)
                background = rounded(if (section == item) accent else Color.WHITE, 20)
                setPadding(dp(14), dp(11), dp(14), dp(11)); minHeight = dp(42)
                setOnClickListener { section = item; render() }
            }
            val p = LinearLayout.LayoutParams(-2, -2); p.marginEnd = dp(7); navBar.addView(b, p)
        }
        if (section == "Fotos" || section == "Videos") {
            scrollView.visibility = View.GONE
            mediaContainer.visibility = View.VISIBLE
            showMedia(section == "Videos")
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
                val crash = File(filesDir, "crash-log.txt")
                if (crash.exists()) {
                    note("La app se cerró de forma inesperada la última vez. Puedes compartir el reporte desde la sección Más.")
                }
            }
            "Documentos" -> {
                sectionHeading("Organizar documentos", "Accesos por tipo para localizar y abrir tus archivos. Los documentos permanecen en tu teléfono.")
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
                val crash = File(filesDir, "crash-log.txt")
                if (crash.exists()) {
                    action("⚠", "Compartir reporte de fallo", "Enviar el registro del último cierre inesperado") {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, crash.readText())
                        }
                        startActivity(Intent.createChooser(send, "Compartir reporte de fallo"))
                    }
                }
                note("La donación es voluntaria y no desbloquea ni limita funciones.")
            }
        }
    }

    private fun showMedia(video: Boolean) {
        if (mediaVideo != video) {
            mediaVideo = video
            visibleCount = PAGE_SIZE
            searchText = ""
            sortMode = 0
            suppressSearch = true
            mediaSearch.setText("")
            suppressSearch = false
        }
        mediaVideo = video
        if (!hasMediaPermission(video)) {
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
                val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_ADDED)
                val sort = MediaStore.MediaColumns.DATE_ADDED + " DESC"
                contentResolver.query(collection, projection, null, null, sort)?.use { cursor ->
                    val idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val nameIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val dateIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idIndex)
                        val uri = ContentUris.withAppendedId(collection, id)
                        val filename = if (nameIndex >= 0) cursor.getString(nameIndex) ?: "" else ""
                        entries.add(MediaEntry(id, uri, filename, if (dateIndex >= 0) cursor.getLong(dateIndex) else 0L))
                    }
                }
            } catch (_: SecurityException) {
                permissionError = true
            } catch (_: Exception) {
                loadError = true
            }
            mainHandler.post {
                mediaLoading = false
                if (token != mediaLoadToken || (section != "Fotos" && section != "Videos")) return@post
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
                applyFilterAndSort()
                pendingRecyclerState?.let {
                    mediaRecycler.layoutManager?.onRestoreInstanceState(it)
                    pendingRecyclerState = null
                }
            }
        }.start()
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
                background = rounded(if (index == sortMode) accent else Color.WHITE, 16)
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
        val list = allEntries.filter { it.name.contains(searchText, ignoreCase = true) }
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
                if (mediaVideo) "Aún no hay videos para mostrar." else "Aún no hay fotografías para mostrar."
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
            val thumb: ImageView = (view as LinearLayout).getChildAt(0) as ImageView
            val name: TextView = (view as LinearLayout).getChildAt(1) as TextView
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val cell = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(3), dp(3), dp(3), dp(8))
                isClickable = true
                isFocusable = true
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
            return Holder(cell)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val entry = items[position]
            holder.itemView.tag = entry.id
            holder.name.text = entry.name
            holder.thumb.setImageResource(android.R.drawable.ic_menu_gallery)
            holder.itemView.setOnClickListener { openMedia(entry, mediaVideo) }
            holder.itemView.setOnLongClickListener { showMediaOptions(entry, mediaVideo); true }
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
                val bitmap: Bitmap? = if (file.exists()) {
                    BitmapFactory.decodeFile(file.absolutePath)
                } else {
                    val loaded = if (Build.VERSION.SDK_INT >= 29) {
                        contentResolver.loadThumbnail(entry.uri, android.util.Size(232, 232), null)
                    } else if (mediaVideo) {
                        MediaStore.Video.Thumbnails.getThumbnail(contentResolver, entry.id, MediaStore.Video.Thumbnails.MINI_KIND, null)
                    } else {
                        MediaStore.Images.Thumbnails.getThumbnail(contentResolver, entry.id, MediaStore.Images.Thumbnails.MINI_KIND, null)
                    }
                    if (loaded != null) {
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

    private fun openMedia(entry: MediaEntry, video: Boolean) {
        if (video) {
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
        try {
            val mime = contentResolver.getType(uri) ?: "*/*"
            startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (_: Exception) {
            Toast.makeText(this, "No hay una aplicación compatible para abrir este documento.", Toast.LENGTH_LONG).show()
        }
    }

    private fun showMediaOptions(entry: MediaEntry, video: Boolean) {
        AlertDialog.Builder(this)
            .setTitle(entry.name.ifBlank { if (video) "Video" else "Fotografía" })
            .setItems(arrayOf("Abrir", "Compartir", "Eliminar")) { _, which ->
                when (which) {
                    0 -> openMedia(entry, video)
                    1 -> shareMedia(entry.uri, video)
                    2 -> confirmDelete(entry.uri, entry.name)
                }
            }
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
        val card = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = rounded(Color.WHITE, 18); setPadding(dp(14), dp(14), dp(14), dp(14)); isClickable = true; isFocusable = true; setOnClickListener { onClick() } }
        card.addView(label(icon, 22f, accent, true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(42), dp(42)))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(5), 0) }
        texts.addView(label(title, 15f, ink, true))
        texts.addView(label(subtitle, 11f, muted, false).apply { setPadding(0, dp(3), 0, 0) })
        card.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(card, matchWrap().apply { bottomMargin = dp(10) })
    }

    private fun infoCard(text: String) {
        content.addView(label(text, 14f, muted, false).apply { background = rounded(Color.WHITE, 16); setPadding(dp(16), dp(16), dp(16), dp(16)) }, matchWrap())
    }

    private fun note(text: String) { content.addView(label(text, 12f, muted, false).apply { setPadding(0, dp(14), 0, 0) }) }

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color); typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        includeFontPadding = true; setLineSpacing(dp(2).toFloat(), 1f)
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}
