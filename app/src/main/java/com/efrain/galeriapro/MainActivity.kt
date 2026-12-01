package com.efrain.galeriapro

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.graphics.Color
import android.widget.*

class MainActivity : Activity() {
    private lateinit var content: LinearLayout
    private var section = "Inicio"
    private val paypalEmail = "2cctv4@gmail.com"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(247,248,252)) }
        root.addView(TextView(this).apply {
            text = "  Galería Pro"; textSize = 24f; setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(31,48,76)); setPadding(24,22,16,22)
        })
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Color.WHITE) }
        listOf("Inicio","Fotos","Videos","Documentos","Más").forEach { item ->
            nav.addView(Button(this).apply { text=item; textSize=10f; isAllCaps=false
                setOnClickListener { section=item; render() } }, LinearLayout.LayoutParams(0,56,1f))
        }
        root.addView(nav)
        val scroll = ScrollView(this)
        content = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(20,20,20,24) }
        scroll.addView(content); root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root); render()
    }

    private fun render() {
        content.removeAllViews()
        when(section) {
            "Inicio" -> {
                title("Tus archivos, en un solo lugar")
                note("Explora y abre fotografías, videos y documentos guardados en tu teléfono.")
                action("📷 Elegir fotografías") { pick("image/*", true) }
                action("🎬 Elegir videos") { pick("video/*", true) }
                action("📄 Abrir documento") { pickDocuments() }
                action("📂 Explorar cualquier archivo") { pick("*/*", false) }
            }
            "Fotos" -> { title("Fotografías"); note("Elige una o varias imágenes del dispositivo."); action("Seleccionar fotografías") { pick("image/*", true) } }
            "Videos" -> { title("Videos"); note("Elige videos para abrirlos con un reproductor compatible."); action("Seleccionar videos") { pick("video/*", true) } }
            "Documentos" -> { title("Documentos"); note("PDF, Word, Excel, PowerPoint, TXT, CSV y otros formatos compatibles."); action("Seleccionar documento") { pickDocuments() } }
            else -> {
                title("Más opciones")
                note("Galería Pro 1.0.0\nDesarrollador: Efrain Vazquez")
                action("❤️ Apoyar al desarrollador") { donation() }
                action("Acerca de Galería Pro") { note("Aplicación para explorar archivos locales. Versión 1.0.0.") }
            }
        }
    }

    private fun title(s:String) { content.addView(TextView(this).apply { text=s; textSize=22f; setTextColor(Color.rgb(31,48,76)); setPadding(0,8,0,18) }) }
    private fun note(s:String) { content.addView(TextView(this).apply { text=s; textSize=15f; setTextColor(Color.DKGRAY); setPadding(0,4,0,14) }) }
    private fun action(s:String, f:()->Unit) { content.addView(Button(this).apply { text=s; isAllCaps=false; setOnClickListener { f() } }, LinearLayout.LayoutParams(-1,58).apply { bottomMargin=10 }) }

    private fun pick(type:String, multiple:Boolean) {
        val i=Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); this.type=type
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE,multiple)
        }
        startActivityForResult(i, 10)
    }
    private fun pickDocuments() {
        val i=Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type="*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf","application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.ms-excel","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.ms-powerpoint","application/vnd.openxmlformats-officedocument.presentationml.presentation",
                "text/plain","text/csv"))
        }
        startActivityForResult(i,10)
    }
    private fun donation() {
        content.removeAllViews()
        title("Apoya Galería Pro ❤️")
        note("Si la aplicación te resulta útil, puedes apoyar voluntariamente su desarrollo. La donación no es obligatoria.\n\nDesarrollador: Efrain Vazquez\nPayPal: $paypalEmail")
        action("Copiar correo PayPal") {
            val cm=getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("PayPal",paypalEmail))
            Toast.makeText(this,"Correo copiado",Toast.LENGTH_SHORT).show()
        }
        action("Abrir PayPal") { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.paypal.com/"))) }
        action("Volver") { section="Más"; render() }
        note("El pago directo requiere configurar un enlace oficial de donación en PayPal.")
    }
    @Deprecated("Uses Android document picker result")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(resultCode!=RESULT_OK || data==null) return
        val uri=data.data ?: data.clipData?.getItemAt(0)?.uri ?: return
        try {
            val view=Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri,contentResolver.getType(uri) ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(view)
        } catch(e:Exception) {
            Toast.makeText(this,"No se encontró una aplicación compatible para abrir el archivo.",Toast.LENGTH_LONG).show()
        }
    }
}
