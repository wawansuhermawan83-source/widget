package com.readbookpro.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import java.util.zip.ZipInputStream
import org.xml.parsers.DocumentBuilderFactory

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private lateinit var titleView: TextView
    private lateinit var pageView: TextView
    private lateinit var statusView: TextView
    private lateinit var tts: TextToSpeech
    private val pages = mutableListOf<String>()
    private var pageIndex = 0
    private var ttsReady = false
    private var speaking = false
    private var paused = false
    private var rate = 1.0f

    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { uri ->
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            Thread { openBook(uri) }.start()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PDFBoxResourceLoader.init(applicationContext)
        tts = TextToSpeech(this, this)
        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(246, 248, 249))
            setPadding(18, 18, 18, 14)
        }
        titleView = TextView(this).apply {
            text = "ReadBook Pro"
            textSize = 23f
            setTextColor(Color.rgb(30, 95, 91))
            setPadding(0, 8, 0, 14)
        }
        val open = button("Buka Buku") { chooseBook() }
        statusView = TextView(this).apply {
            text = "Pilih PDF, EPUB, atau TXT. Buku yang dibuka tersimpan dan dibaca secara lokal."
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, 8, 0, 8)
        }
        pageView = TextView(this).apply {
            text = "Belum ada buku dibuka"
            textSize = 18f
            setTextColor(Color.rgb(31, 41, 55))
            setLineSpacing(8f, 1.35f)
            setPadding(8, 8, 8, 20)
            setTextIsSelectable(true)
        }
        val scroll = ScrollView(this).apply { addView(pageView) }
        val nav = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        nav.addView(button("Sebelumnya") { stopSpeech(); showPage(pageIndex - 1) })
        nav.addView(button("Berikutnya") { stopSpeech(); showPage(pageIndex + 1) })
        val voice = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        voice.addView(button("▶ Baca") { startReading() })
        voice.addView(button("Ⅱ Jeda") { pauseReading() })
        voice.addView(button("■ Stop") { stopSpeech() })
        val speed = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        speed.addView(button("0.8×") { rate = .8f })
        speed.addView(button("1×") { rate = 1f })
        speed.addView(button("1.2×") { rate = 1.2f })
        speed.addView(button("1.5×") { rate = 1.5f })
        root.addView(titleView)
        root.addView(open)
        root.addView(statusView)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(nav)
        root.addView(voice)
        root.addView(speed)
        setContentView(root)
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 12f
        isAllCaps = false
        setOnClickListener { action() }
    }

    private fun chooseBook() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "application/epub+zip", "text/plain"))
        }
        picker.launch(intent)
    }

    private fun openBook(uri: Uri) {
        try {
            val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else "Buku"
            } ?: "Buku"
            val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val loaded = when (ext) {
                "pdf" -> readPdf(uri)
                "epub" -> readEpub(uri)
                "txt", "md" -> readText(uri)
                else -> throw IllegalArgumentException("Format belum didukung. Gunakan PDF, EPUB, atau TXT.")
            }
            runOnUiThread {
                pages.clear()
                pages.addAll(loaded.filter { it.isNotBlank() })
                pageIndex = 0
                titleView.text = name
                if (pages.isEmpty()) statusView.text = "Tidak ada teks yang dapat dibaca."
                else {
                    statusView.text = "Offline • ${pages.size} halaman/bagian"
                    showPage(0)
                }
            }
        } catch (e: Exception) {
            runOnUiThread { Toast.makeText(this, "Gagal membuka buku: ${e.message}", Toast.LENGTH_LONG).show() }
        }
    }

    private fun readPdf(uri: Uri): List<String> {
        val input = contentResolver.openInputStream(uri) ?: error("File tidak dapat dibuka")
        val doc = PDDocument.load(input)
        return try {
            (1..doc.numberOfPages).map { p ->
                PDFTextStripper().apply { startPage = p; endPage = p }.getText(doc)
            }
        } finally { doc.close() }
    }

    private fun readText(uri: Uri): List<String> {
        val text = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use(BufferedReader::readText) ?: ""
        return paginate(text)
    }

    private fun readEpub(uri: Uri): List<String> {
        val entries = linkedMapOf<String, String>()
        ZipInputStream(contentResolver.openInputStream(uri) ?: error("File EPUB tidak dapat dibuka")).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (!e.isDirectory && (e.name.endsWith(".xhtml", true) || e.name.endsWith(".html", true) || e.name.endsWith(".htm", true))) {
                    entries[e.name] = zip.readBytes().toString(Charsets.UTF_8)
                }
                zip.closeEntry()
            }
        }
        val ordered = entries.toSortedMap().values
        return ordered.flatMap { html ->
            val plain = android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_LEGACY).toString()
            paginate(plain)
        }
    }

    private fun paginate(text: String): List<String> {
        val normalized = text.replace("\r", "").trim()
        if (normalized.isEmpty()) return emptyList()
        return normalized.chunked(2800)
    }

    private fun showPage(index: Int) {
        if (index !in pages.indices) return
        pageIndex = index
        pageView.text = pages[index]
        statusView.text = "Bagian ${index + 1} dari ${pages.size} • Offline"
    }

    private fun startReading() {
        if (!ttsReady || pages.isEmpty()) {
            Toast.makeText(this, "Buka buku dan pastikan mesin suara Android siap.", Toast.LENGTH_SHORT).show()
            return
        }
        if (paused) {
            paused = false
            speakCurrent()
            return
        }
        speaking = true
        speakCurrent()
    }

    private fun speakCurrent() {
        if (!speaking || pageIndex !in pages.indices) {
            speaking = false
            statusView.text = "Selesai membaca."
            return
        }
        tts.setSpeechRate(rate)
        tts.speak(pages[pageIndex], TextToSpeech.QUEUE_FLUSH, null, "readbook-page-${pageIndex}")
    }

    private fun pauseReading() {
        if (speaking) {
            paused = true
            tts.stop()
            statusView.text = "Pembacaan dijeda."
        }
    }

    private fun stopSpeech() {
        speaking = false
        paused = false
        if (ttsReady) tts.stop()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts.language = Locale("id", "ID")
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onError(id: String?) { runOnUiThread { statusView.text = "Mesin suara gagal membaca bagian ini." } }
                override fun onDone(id: String?) {
                    runOnUiThread {
                        if (speaking && !paused) {
                            if (pageIndex + 1 < pages.size) {
                                showPage(pageIndex + 1)
                                speakCurrent()
                            } else {
                                speaking = false
                                statusView.text = "Selesai membaca seluruh buku."
                            }
                        }
                    }
                }
            })
        } else {
            runOnUiThread { statusView.text = "Text-to-Speech Android tidak tersedia." }
        }
    }

    override fun onDestroy() {
        stopSpeech()
        if (::tts.isInitialized) tts.shutdown()
        super.onDestroy()
    }
}
