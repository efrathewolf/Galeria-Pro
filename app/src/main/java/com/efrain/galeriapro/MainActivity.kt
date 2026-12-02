package com.efrain.galeriapro

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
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
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.GridLayout
import android.widget.EditText
import android.widget.ImageView
import android.widget.MediaController
import android.widget.VideoView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.content.ContentUris
import android.text.TextWatcher
import android.text.Editable

class MainActivity : Activity() {
    private lateinit var content: LinearLayout
    private var section = "Inicio"
    private val paypalEmail = "2cctv4@gmail.com"
    private val ink = Color.rgb(25, 32, 55)
    private val muted = Color.rgb(112, 120, 137)
    private val accent = Color.rgb(91, 76, 230)
    private val page = Color.rgb(246, 247, 251)
    private val requestMedia = 41
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var mediaLoadToken = 0
    private lateinit var scrollView: ScrollView
    private val PAGE_SIZE = 120
    private var mediaLimit = 120
    private var mediaHasMore = false
    private var mediaTotal = 0
    private var mediaLoadingMore = false
    private var mediaVideo = false
    private var mediaSearchText = ""
    private var mediaSortMode = 0
    private data class MediaEntry(val uri: Uri, val name: String, val dateAdded: Long, val bitmap: Bitmap?)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        val scroll = ScrollView(this)
        scrollView = scroll
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(28)) }
        scroll.addView(content)
        scroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            if ((section == "Fotos" || section == "Videos") && mediaHasMore && !mediaLoadingMore) {
                val bottom = content.height - scroll.height - scrollY
                if (bottom <= dp(300)) {
                    mediaLoadingMore = true
                    mediaLimit += PAGE_SIZE
                    showMedia(mediaVideo, mediaLimit)
                }
            }
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        render()
        // Solicitar acceso desde el primer inicio, no esperar a que el usuario entre a una pestaña.
        if (!hasAnyMediaPermission()) requestMediaPermission()
    }

    private fun render() {
        content.removeAllViews()
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        listOf("Inicio", "Fotos", "Videos", "Documentos", "Más").forEach { item ->
            val b = TextView(this).apply {
                text = item; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                setTextColor(if (section == item) Color.WHITE else muted)
                background = rounded(if (section == item) accent else Color.WHITE, 20)
                setPadding(dp(14), dp(11), dp(14), dp(11)); minHeight = dp(42)
                setOnClickListener { section = item; render() }
            }
            val p = LinearLayout.LayoutParams(-2, -2); p.marginEnd = dp(7); nav.addView(b, p)
        }
        content.addView(nav, matchWrap().apply { bottomMargin = dp(20) })
        when (section) {
            "Inicio" -> {
                val hero = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(Color.rgb(35,39,75), 22); setPadding(dp(20),dp(22),dp(20),dp(22)) }
                hero.addView(label("GALERÍA PRO", 11f, Color.rgb(190,187,255), true))
                hero.addView(label("Tus recuerdos.\nSiempre a la mano.", 26f, Color.WHITE, true).apply { setPadding(0,dp(8),0,dp(8)) })
                hero.addView(label("Explora tus fotografías y videos en una galería visual.", 14f, Color.rgb(225,226,242), false))
                content.addView(hero, matchWrap().apply { bottomMargin = dp(22) })
                sectionHeading("Explorar", "Tus archivos multimedia")
                action("▦", "Todas las fotografías", "Ver imágenes en miniatura") { section = "Fotos"; render() }
                action("▶", "Todos los videos", "Ver videos guardados") { section = "Videos"; render() }
                action("▤", "Organizar documentos", "Abrir PDF, Word, Excel, PowerPoint y más") { section = "Documentos"; render() }
            }
            "Fotos" -> showMedia(false)
            "Videos" -> showMedia(true)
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
                infoCard("Desarrollador: Efrain Vazquez\nPayPal: $paypalEmail")
                action("✉", "Copiar correo PayPal", paypalEmail) {
                    val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("PayPal", paypalEmail))
                    Toast.makeText(this, "Correo copiado", Toast.LENGTH_SHORT).show()
                }
                action("↗", "Abrir PayPal", "Ir al sitio oficial") { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.paypal.com/"))) }
                note("La donación es voluntaria y no desbloquea ni limita funciones.")
            }
        }
    }

    private fun showMedia(video: Boolean, limit: Int = PAGE_SIZE) {
        mediaVideo = video
        mediaLimit = limit
        if (limit == PAGE_SIZE) {
            mediaSearchText = ""
            mediaSortMode = 0
        }
        sectionHeading(if (video) "Tus videos" else "Tus fotografías", "Contenido multimedia disponible en este dispositivo")
        if (!hasMediaPermission(video)) {
            action("🔒", "Dar permiso para ver archivos", "Android necesita tu autorización para mostrar tu contenido") { requestMediaPermission() }
            return
        }

        // La consulta y la generación de miniaturas se ejecutan fuera del hilo principal.
        val token = ++mediaLoadToken
        infoCard("Cargando tus archivos…")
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
                    // Cargar solo hasta el límite actual (120, 240, 360...) para mantener la app rápida.
                    // El total de archivos se guarda para saber si quedan más por cargar.
                    mediaTotal = cursor.count
                    mediaHasMore = mediaTotal > limit
                    while (cursor.moveToNext() && entries.size < limit) {
                        val id = cursor.getLong(idIndex)
                        val uri = ContentUris.withAppendedId(collection, id)
                        val filename = if (nameIndex >= 0) cursor.getString(nameIndex) ?: "" else ""
                        val bitmap = try {
                            if (Build.VERSION.SDK_INT >= 29) {
                                contentResolver.loadThumbnail(uri, android.util.Size(dp(116), dp(116)), null)
                            } else if (video) {
                                MediaStore.Video.Thumbnails.getThumbnail(contentResolver, id, MediaStore.Video.Thumbnails.MINI_KIND, null)
                            } else {
                                MediaStore.Images.Thumbnails.getThumbnail(contentResolver, id, MediaStore.Images.Thumbnails.MINI_KIND, null)
                            }
                        } catch (_: Exception) { null }
                        entries.add(MediaEntry(uri, filename, if (dateIndex >= 0) cursor.getLong(dateIndex) else 0L, bitmap))
                    }
                }
            } catch (_: SecurityException) {
                permissionError = true
            } catch (_: Exception) {
                loadError = true
            }

            mainHandler.post {
                // Ignorar resultados de una pestaña anterior o de una carga reemplazada.
                if (token != mediaLoadToken || section != if (video) "Videos" else "Fotos") {
                    mediaLoadingMore = false
                    return@post
                }
                content.removeAllViews()
                val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                listOf("Inicio", "Fotos", "Videos", "Documentos", "Más").forEach { item ->
                    val b = TextView(this).apply {
                        text = item; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                        setTextColor(if (section == item) Color.WHITE else muted)
                        background = rounded(if (section == item) accent else Color.WHITE, 20)
                        setPadding(dp(14), dp(11), dp(14), dp(11)); minHeight = dp(42)
                        setOnClickListener { section = item; render() }
                    }
                    val p = LinearLayout.LayoutParams(-2, -2); p.marginEnd = dp(7); nav.addView(b, p)
                }
                content.addView(nav, matchWrap().apply { bottomMargin = dp(20) })
                sectionHeading(if (video) "Tus videos" else "Tus fotografías", "Contenido multimedia disponible en este dispositivo")

                if (permissionError) {
                    action("🔒", "Permiso requerido", "Autoriza el acceso a tus fotografías o videos") { requestMediaPermission() }
                    return@post
                }
                if (loadError) {
                    infoCard("No se pudieron cargar los archivos. Intenta nuevamente.")
                    action("↻", "Volver a intentar", "Actualizar la galería") { render() }
                    return@post
                }
                if (entries.isEmpty()) {
                    infoCard(if (video) "Aún no hay videos para mostrar." else "Aún no hay fotografías para mostrar.")
                    return@post
                }
                val search = EditText(this).apply {
                    hint = "Buscar por nombre…"
                    setText(mediaSearchText)
                    textSize = 14f
                    setSingleLine(true)
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    background = rounded(Color.WHITE, 14)
                }
                content.addView(search, matchWrap().apply { bottomMargin = dp(10) })
                val sortBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val grid = GridLayout(this).apply { columnCount = 3; useDefaultMargins = false }
                var sortMode = mediaSortMode
                fun drawGrid(filter: String) {
                    grid.removeAllViews()
                    val filtered = entries.filter { it.name.contains(filter, ignoreCase = true) }.let { list ->
                        when (sortMode) {
                            1 -> list.sortedBy { it.dateAdded }
                            2 -> list.sortedBy { it.name.lowercase() }
                            else -> list.sortedByDescending { it.dateAdded }
                        }
                    }
                    if (filtered.isEmpty()) {
                        grid.addView(label("No se encontraron archivos.", 13f, muted, false).apply {
                            setPadding(dp(12), dp(18), dp(12), dp(18))
                        })
                    }
                    filtered.forEach { entry ->
                        val cell = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(3), dp(3), dp(3), dp(8))
                            isClickable = true
                            isFocusable = true
                            setOnClickListener { openMedia(entry.uri, video) }
                            setOnLongClickListener { showMediaOptions(entry, video); true }
                        }
                        val thumb = ImageView(this).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            background = rounded(Color.rgb(230,232,240), 10)
                            if (entry.bitmap != null) setImageBitmap(entry.bitmap)
                            else setImageResource(android.R.drawable.ic_menu_gallery)
                        }
                        cell.addView(thumb, LinearLayout.LayoutParams(-1, dp(112)))
                        cell.addView(label(entry.name, 10f, muted, false).apply {
                            maxLines = 1
                            ellipsize = android.text.TextUtils.TruncateAt.END
                            setPadding(dp(3), dp(4), dp(3), 0)
                        })
                        val params = GridLayout.LayoutParams().apply {
                            width = 0
                            height = -2
                            columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                        }
                        grid.addView(cell, params)
                    }
                }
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
                            mediaSortMode = index
                            for (i in 0 until sortBar.childCount) {
                                val item = sortBar.getChildAt(i) as? TextView
                                item?.setTextColor(if (i == sortMode) Color.WHITE else muted)
                                item?.background = rounded(if (i == sortMode) accent else Color.WHITE, 16)
                            }
                            drawGrid(search.text.toString())
                        }
                    }
                    sortBar.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply {
                        marginEnd = dp(5)
                    })
                }
                content.addView(sortBar, matchWrap().apply { bottomMargin = dp(8) })
                content.addView(grid, matchWrap())
                search.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { mediaSearchText = s?.toString().orEmpty(); drawGrid(mediaSearchText) }
                    override fun afterTextChanged(s: Editable?) {}
                })
                drawGrid(mediaSearchText)
                mediaLoadingMore = false
                if (mediaHasMore) {
                    note("Mostrando " + entries.size + " de " + mediaTotal + " archivos. Baja hasta el final para cargar más, o usa el botón.")
                    val more = TextView(this).apply {
                        text = "Cargar " + PAGE_SIZE + " más (" + entries.size + " de " + mediaTotal + ")"
                        textSize = 15f
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                        setTextColor(Color.WHITE)
                        background = rounded(accent, 20)
                        setPadding(dp(14), dp(14), dp(14), dp(14))
                        isClickable = true
                        isFocusable = true
                        setOnClickListener {
                            if (!mediaLoadingMore) {
                                mediaLoadingMore = true
                                mediaLimit += PAGE_SIZE
                                showMedia(video, mediaLimit)
                            }
                        }
                    }
                    content.addView(more, matchWrap().apply { topMargin = dp(14) })
                    if (mediaLimit > PAGE_SIZE) scrollView.post { scrollView.scrollTo(0, content.height) }
                } else if (mediaTotal > PAGE_SIZE) {
                    note("Mostrando todos los " + entries.size + " archivos. Mantén pulsado un archivo para compartirlo o eliminarlo.")
                } else {
                    note("Mantén pulsado un archivo para compartirlo o eliminarlo.")
                }
            }
        }.start()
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
                    0 -> openMedia(entry.uri, video)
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
            .setMessage("¿Seguro que deseas eliminar \"$filename\"? Esta acción no se puede deshacer.")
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

    private fun openMedia(uri: Uri, video: Boolean) {
        // Abrir el contenido dentro de Galería Pro, sin lanzar el selector de aplicaciones de Android.
        try {
            val viewer = Dialog(this)
            if (video) {
                val player = VideoView(this).apply {
                    setVideoURI(uri)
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
            } else {
                val image = ImageView(this).apply {
                    setBackgroundColor(Color.BLACK)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    contentDescription = "Fotografía"
                    setImageURI(uri)
                }
                viewer.setContentView(image)
            }
            viewer.window?.setBackgroundDrawableResource(android.R.color.black)
            viewer.show()
            viewer.window?.setLayout(-1, -1)
            viewer.window?.setBackgroundDrawableResource(android.R.color.black)
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo abrir este archivo dentro de Galería Pro.", Toast.LENGTH_SHORT).show()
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
        content.addView(label(title, 22f, ink, true).apply { setPadding(0,0,0,dp(5)) })
        content.addView(label(subtitle, 13f, muted, false).apply { setPadding(0,0,0,dp(16)) })
    }
    private fun action(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
        val card = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = rounded(Color.WHITE,18); setPadding(dp(14),dp(14),dp(14),dp(14)); isClickable = true; isFocusable = true; setOnClickListener { onClick() } }
        card.addView(label(icon,22f,accent,true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(42),dp(42)))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12),0,dp(5),0) }
        texts.addView(label(title,15f,ink,true))
        texts.addView(label(subtitle,11f,muted,false).apply { setPadding(0,dp(3),0,0) })
        card.addView(texts, LinearLayout.LayoutParams(0,-2,1f))
        content.addView(card, matchWrap().apply { bottomMargin = dp(10) })
    }
    private fun infoCard(text: String) {
        content.addView(label(text,14f,muted,false).apply { background = rounded(Color.WHITE,16); setPadding(dp(16),dp(16),dp(16),dp(16)) }, matchWrap())
    }
    private fun note(text: String) { content.addView(label(text,12f,muted,false).apply { setPadding(0,dp(14),0,0) }) }
    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text=text; textSize=size; setTextColor(color); typeface=if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        includeFontPadding=true; setLineSpacing(dp(2).toFloat(),1f)
    }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius=dp(radius).toFloat() }
    private fun matchWrap() = LinearLayout.LayoutParams(-1,-2)
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}