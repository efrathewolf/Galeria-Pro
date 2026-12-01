package com.efrain.galeriapro

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var content: LinearLayout
    private lateinit var nav: LinearLayout
    private var section = "Inicio"
    private val paypalEmail = "2cctv4@gmail.com"

    private val ink = Color.rgb(25, 32, 55)
    private val muted = Color.rgb(112, 120, 137)
    private val accent = Color.rgb(91, 76, 230)
    private val page = Color.rgb(246, 247, 251)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = page
        window.navigationBarColor = page
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(page)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(18))
            setBackgroundColor(Color.WHITE)
        }
        val brandRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val mark = TextView(this).apply {
            text = "G"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(accent, 16)
        }
        brandRow.addView(mark, LinearLayout.LayoutParams(dp(48), dp(48)))
        val brandText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        brandText.addView(label("Galería Pro", 21f, ink, true))
        brandText.addView(label("TU ESPACIO DIGITAL", 10f, muted, true).apply { letterSpacing = 0.12f })
        brandRow.addView(brandText, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(brandRow)
        root.addView(header)

        val navScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.WHITE)
            clipToPadding = false
            setPadding(dp(14), 0, dp(14), dp(14))
        }
        nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        navScroll.addView(nav)
        root.addView(navScroll)

        val scroll = ScrollView(this).apply { clipToPadding = false }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(30))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        buildNav()
        render()
    }

    private fun buildNav() {
        nav.removeAllViews()
        listOf("Inicio", "Fotos", "Videos", "Documentos", "Más").forEach { item ->
            val selected = item == section
            val tab = TextView(this).apply {
                text = item
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (selected) Color.WHITE else muted)
                background = rounded(if (selected) accent else page, 22)
                setPadding(dp(18), dp(12), dp(18), dp(12))
                minHeight = dp(44)
                isClickable = true
                isFocusable = true
                setOnClickListener { section = item; buildNav(); render() }
            }
            val params = LinearLayout.LayoutParams(-2, -2)
            params.marginEnd = dp(8)
            nav.addView(tab, params)
        }
    }

    private fun render() {
        content.removeAllViews()
        when (section) {
            "Inicio" -> {
                val hero = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = rounded(Color.rgb(35, 39, 75), 24)
                    setPadding(dp(22), dp(24), dp(22), dp(24))
                }
                hero.addView(label("TODO EN UN SOLO LUGAR", 11f, Color.rgb(190, 187, 255), true))
                hero.addView(label("Tus recuerdos.\nTus archivos.", 28f, Color.WHITE, true).apply { setPadding(0, dp(10), 0, dp(8)) })
                hero.addView(label("Accede fácilmente a fotos, videos y documentos de tu teléfono.", 14f, Color.rgb(225, 226, 242), false))
                content.addView(hero, matchWrap().apply { bottomMargin = dp(24) })
                sectionHeading("Explorar archivos", "Selecciona el tipo de contenido que quieres abrir.")
                action("📷", "Fotografías", "Selecciona una o varias imágenes") { pick("image/*", true) }
                action("▶", "Videos", "Abre tus videos con tu reproductor") { pick("video/*", true) }
                action("📄", "Documentos", "PDF, Word, Excel y más formatos") { pickDocuments() }
                action("📁", "Todos los archivos", "Explora cualquier archivo del dispositivo") { pick("*/*", false) }
            }
            "Fotos" -> {
                sectionHeading("Tus fotografías", "Elige una o varias imágenes guardadas en tu dispositivo.")
                action("📷", "Seleccionar fotografías", "Abrir selector de imágenes") { pick("image/*", true) }
            }
            "Videos" -> {
                sectionHeading("Tus videos", "Selecciona videos para reproducirlos con una aplicación compatible.")
                action("▶", "Seleccionar videos", "Abrir selector de videos") { pick("video/*", true) }
            }
            "Documentos" -> {
                sectionHeading("Tus documentos", "Encuentra archivos PDF, Word, Excel, PowerPoint, TXT y CSV.")
                action("📄", "Seleccionar documento", "Abrir selector de documentos") { pickDocuments() }
            }
            else -> {
                sectionHeading("Más opciones", "Información y apoyo al proyecto.")
                action("💜", "Apoyar el desarrollo", "Donación voluntaria mediante PayPal") { donation() }
                infoCard("Galería Pro 1.0.0\nDesarrollador: Efrain Vazquez")
            }
        }
    }

    private fun sectionHeading(title: String, subtitle: String) {
        content.addView(label(title, 23f, ink, true).apply { setPadding(0, 0, 0, dp(6)) })
        content.addView(label(subtitle, 14f, muted, false).apply { setPadding(0, 0, 0, dp(18)) })
    }

    private fun action(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Color.WHITE, 18)
            setPadding(dp(15), dp(16), dp(15), dp(16))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        val iconView = TextView(this).apply {
            text = icon
            textSize = 22f
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(241, 240, 255), 14)
        }
        card.addView(iconView, LinearLayout.LayoutParams(dp(50), dp(50)))
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(8), 0)
        }
        texts.addView(label(title, 16f, ink, true))
        texts.addView(label(subtitle, 12f, muted, false).apply { setPadding(0, dp(4), 0, 0) })
        card.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(label("›", 26f, muted, false))
        content.addView(card, matchWrap().apply { bottomMargin = dp(12) })
    }

    private fun infoCard(text: String) {
        val card = TextView(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(muted)
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = rounded(Color.WHITE, 18)
        }
        content.addView(card, matchWrap())
    }

    private fun donation() {
        content.removeAllViews()
        sectionHeading("Apoya Galería Pro 💜", "Si la aplicación te resulta útil, puedes apoyar voluntariamente su desarrollo. Tu apoyo no es obligatorio.")
        infoCard("Desarrollador: Efrain Vazquez\nPayPal: $paypalEmail")
        action("✉", "Copiar correo PayPal", paypalEmail) {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("PayPal", paypalEmail))
            Toast.makeText(this, "Correo copiado", Toast.LENGTH_SHORT).show()
        }
        action("↗", "Abrir PayPal", "Ir al sitio oficial de PayPal") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.paypal.com/")))
        }
        action("←", "Volver al menú", "Regresar a más opciones") { section = "Más"; buildNav(); render() }
        note("El pago directo requiere configurar un enlace oficial de donación en PayPal.")
    }

    private fun note(text: String) {
        content.addView(label(text, 12f, muted, false).apply { setPadding(0, dp(14), 0, 0) })
    }

    private fun pick(type: String, multiple: Boolean) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            this.type = type
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)
        }
        startActivityForResult(intent, 10)
    }

    private fun pickDocuments() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "application/pdf", "application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.ms-powerpoint", "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                "text/plain", "text/csv"
            ))
        }
        startActivityForResult(intent, 10)
    }

    @Deprecated("Uses Android document picker result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 10 || resultCode != RESULT_OK || data == null) return
        val uri = data.data ?: data.clipData?.getItemAt(0)?.uri ?: return
        try {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, contentResolver.getType(uri) ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(viewIntent)
        } catch (e: Exception) {
            Toast.makeText(this, "No se encontró una aplicación compatible para abrir el archivo.", Toast.LENGTH_LONG).show()
        }
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        includeFontPadding = true
        setLineSpacing(dp(2).toFloat(), 1f)
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}
