package com.mangalingo.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private lateinit var overlay: WordOverlay
    private lateinit var tts: TextToSpeech
    private val worker = Executors.newSingleThreadExecutor()
    private var readerMode = false
    private var readerBar: LinearLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        root = FrameLayout(this)
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
        }
        root.addView(web, FrameLayout.LayoutParams(-1, -1))
        overlay = WordOverlay()
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        showHome()
    }

    private fun showHome() {
        readerMode = false
        overlay.clear()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 36, 24, 24)
            setBackgroundColor(0xFF111118.toInt())
        }
        val title = TextView(this).apply {
            text = "MangaLingo"
            textSize = 28f
            setTextColor(0xFFFFFFFF.toInt())
        }
        val hint = TextView(this).apply {
            text = "Masukkan URL website manga atau chapter"
            textSize = 14f
            setTextColor(0xFFBBBBCC.toInt())
            setPadding(0, 12, 0, 18)
        }
        val field = EditText(this).apply {
            this.hint = "https://contoh-website.com/manga/..."
            this.setSingleLine(true)
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF888888.toInt())
        }
        val open = Button(this).apply {
            text = "Buka manga"
            setOnClickListener {
                var address = field.text.toString().trim()
                if (address.isBlank()) return@setOnClickListener
                if (!address.startsWith("http://") && !address.startsWith("https://")) address = "https://$address"
                root.removeView(panel)
                web.loadUrl(address)
                enterReader()
            }
        }
        panel.addView(title)
        panel.addView(hint)
        panel.addView(field, LinearLayout.LayoutParams(-1, -2))
        panel.addView(open)
        root.addView(panel, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
    }

    private fun enterReader() {
        readerMode = true
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(6, 4, 6, 4)
            setBackgroundColor(0xAA111118.toInt())
        }
        val back = Button(this).apply { text = "‹"; setOnClickListener { showHome() } }
        val scan = Button(this).apply { text = "Ketuk kata: Pindai"; setOnClickListener { scanVisiblePage() } }
        val home = Button(this).apply { text = "URL"; setOnClickListener { showHome() } }
        bar.addView(back)
        bar.addView(scan, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(home)
        root.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        bar.bringToFront()
        overlay.bringToFront()
    }

    private fun scanVisiblePage() {
        if (web.width <= 0 || web.height <= 0) return
        val bitmap = Bitmap.createBitmap(web.width, web.height, Bitmap.Config.ARGB_8888)
        web.draw(Canvas(bitmap))
        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                val boxes = result.textBlocks.flatMap { block -> block.lines.flatMap { line ->
                    line.elements.mapNotNull { element ->
                        val word = element.text.trim()
                        val rect = element.boundingBox
                        if (rect != null && word.any { it.isLetter() }) Pair(word, Rect(rect)) else null
                    }
                } }
                overlay.setWords(boxes)
                android.widget.Toast.makeText(this, "Ditemukan ${boxes.size} kata. Ketuk kata pada halaman.", android.widget.Toast.LENGTH_LONG).show()
            }
            .addOnFailureListener {
                android.widget.Toast.makeText(this, "Pemindaian teks gagal.", android.widget.Toast.LENGTH_SHORT).show()
            }
            .addOnCompleteListener { bitmap.recycle(); recognizer.close() }
    }

    private fun showWord(word: String) {
        worker.execute {
            var translation = "Terjemahan tidak tersedia"
            var part = "Tidak diketahui"
            try {
                val q = URLEncoder.encode(word, "UTF-8")
                val conn = URL("https://api.mymemory.translated.net/get?q=$q&langpair=en|id").openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                translation = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    .optJSONObject("responseData")?.optString("translatedText") ?: translation
                conn.disconnect()
            } catch (_: Exception) {}
            try {
                val conn = URL("https://api.dictionaryapi.dev/api/v2/entries/en/" + URLEncoder.encode(word, "UTF-8")).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                val arr = org.json.JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                part = arr.optJSONObject(0)?.optJSONArray("meanings")?.optJSONObject(0)?.optString("partOfSpeech") ?: part
                conn.disconnect()
            } catch (_: Exception) {}
            val tr = translation
            val pos = part
            runOnUiThread {
                AlertDialog.Builder(this)
                    .setTitle(word)
                    .setMessage("Arti: $tr\nKelas kata: $pos")
                    .setPositiveButton("Dengarkan") { _, _ -> tts.speak(word, TextToSpeech.QUEUE_FLUSH, null, "word") }
                    .setNegativeButton("Tutup", null)
                    .show()
            }
        }
    }

    inner class WordOverlay : View(this) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x55B7A5FF
            style = Paint.Style.FILL
        }
        private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB7A5FF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        private var words: List<Pair<String, Rect>> = emptyList()
        fun setWords(value: List<Pair<String, Rect>>) { words = value; invalidate() }
        fun clear() { words = emptyList(); invalidate() }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            words.forEach { (_, r) -> canvas.drawRect(r, paint); canvas.drawRect(r, border) }
        }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.action == MotionEvent.ACTION_UP) {
                val hit = words.lastOrNull { (_, r) -> r.contains(event.x.toInt(), event.y.toInt()) }
                if (hit != null) { showWord(hit.first); return true }
            }
            return words.isNotEmpty()
        }
    }

    override fun onInit(status: Int) { if (status == TextToSpeech.SUCCESS) tts.language = Locale.US }
    override fun onBackPressed() {
        if (readerMode && web.canGoBack()) web.goBack() else showHome()
    }
    override fun onDestroy() { web.destroy(); tts.shutdown(); worker.shutdown(); super.onDestroy() }
}
