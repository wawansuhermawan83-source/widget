package com.mangalingo.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Canvas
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
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.Color
import android.graphics.Typeface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private lateinit var tts: TextToSpeech
    private val worker = Executors.newSingleThreadExecutor()
    private var readerMode = false
    private var downX = 0f
    private var downY = 0f
    private var lastTapAt = 0L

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
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.x
                        downY = event.y
                    }
                    MotionEvent.ACTION_UP -> {
                        val dx = abs(event.x - downX)
                        val dy = abs(event.y - downY)
                        val tapLimit = 18f * resources.displayMetrics.density
                        val now = System.currentTimeMillis()
                        if (dx < tapLimit && dy < tapLimit && now - lastTapAt > 450) {
                            lastTapAt = now
                            recognizeTappedWord(event.x, event.y)
                        }
                    }
                }
                false
            }
        }
        root.addView(web, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        showHome()
    }

    private fun showHome() {
        readerMode = false
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 36, 24, 24)
            setBackgroundColor(0xFF111118.toInt())
        }
        val title = TextView(this).apply {
            text = "MangaLingo"
            textSize = 28f
            setTextColor(Color.WHITE)
        }
        val hint = TextView(this).apply {
            text = "Masukkan URL website manga atau chapter"
            textSize = 14f
            setTextColor(0xFFBBBBCC.toInt())
            setPadding(0, 12, 0, 18)
        }
        val field = EditText(this).apply {
            this.hint = "https://website-manga.com/chapter/..."
            this.setSingleLine(true)
            setTextColor(Color.WHITE)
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
        val instruction = TextView(this).apply {
            text = "Ketuk kata untuk menerjemahkan"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        val home = Button(this).apply { text = "URL"; setOnClickListener { showHome() } }
        bar.addView(back)
        bar.addView(instruction, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(home)
        root.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        bar.bringToFront()
    }

    private fun recognizeTappedWord(x: Float, y: Float) {
        if (web.width <= 0 || web.height <= 0) return
        val bitmap = Bitmap.createBitmap(web.width, web.height, Bitmap.Config.ARGB_8888)
        web.draw(Canvas(bitmap))
        val halfW = (190f * resources.displayMetrics.density).toInt()
        val halfH = (65f * resources.displayMetrics.density).toInt()
        val left = max(0, x.toInt() - halfW)
        val top = max(0, y.toInt() - halfH)
        val right = min(bitmap.width, x.toInt() + halfW)
        val bottom = min(bitmap.height, y.toInt() + halfH)
        if (right <= left || bottom <= top) { bitmap.recycle(); return }
        val crop = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
        bitmap.recycle()
        val image = InputImage.fromBitmap(crop, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                val targetX = x - left
                val targetY = y - top
                val candidates = result.textBlocks.flatMap { block ->
                    block.lines.flatMap { line ->
                        line.elements.mapNotNull { element ->
                            val box = element.boundingBox ?: return@mapNotNull null
                            val word = element.text.trim().trim('.', ',', '!', '?', ':', ';', '"', '(', ')')
                            if (word.any { it.isLetter() }) Triple(word, Rect(box), line.text) else null
                        }
                    }
                }
                val exact = candidates.firstOrNull { (_, box, _) -> box.contains(targetX.toInt(), targetY.toInt()) }
                val nearest = exact ?: candidates.minByOrNull { (_, box, _) ->
                    val cx = (box.left + box.right) / 2f
                    val cy = (box.top + box.bottom) / 2f
                    (cx - targetX) * (cx - targetX) + (cy - targetY) * (cy - targetY)
                }?.takeIf { (_, box, _) ->
                    val cx = (box.left + box.right) / 2f
                    val cy = (box.top + box.bottom) / 2f
                    val maxDistance = 58f * resources.displayMetrics.density
                    (cx - targetX) * (cx - targetX) + (cy - targetY) * (cy - targetY) <= maxDistance * maxDistance
                }
                if (nearest != null) showWordDetails(nearest.first, nearest.third)
                else android.widget.Toast.makeText(this, "Tidak menemukan kata di titik itu. Ketuk tepat pada tulisan.", android.widget.Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener {
                android.widget.Toast.makeText(this, "Teks tidak dapat dikenali. Coba ketuk lagi.", android.widget.Toast.LENGTH_SHORT).show()
            }
            .addOnCompleteListener { crop.recycle(); recognizer.close() }
    }

    private fun translateText(text: String): String {
        val q = URLEncoder.encode(text, "UTF-8")
        val conn = URL("https://api.mymemory.translated.net/get?q=$q&langpair=en|id").openConnection() as HttpURLConnection
        conn.connectTimeout = 9000
        conn.readTimeout = 9000
        return try {
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                .optJSONObject("responseData")?.optString("translatedText") ?: "Terjemahan tidak tersedia"
        } finally { conn.disconnect() }
    }

    private fun showWordDetails(word: String, sentence: String) {
        worker.execute {
            var translation = "Terjemahan tidak tersedia"
            var sentenceTranslation = "Terjemahan kalimat tidak tersedia"
            var part = "Tidak diketahui"
            var definition = "Definisi belum tersedia"
            try { translation = translateText(word) } catch (_: Exception) {}
            try { sentenceTranslation = translateText(sentence) } catch (_: Exception) {}
            try {
                val conn = URL("https://api.dictionaryapi.dev/api/v2/entries/en/" + URLEncoder.encode(word, "UTF-8")).openConnection() as HttpURLConnection
                conn.connectTimeout = 9000
                conn.readTimeout = 9000
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                val meaning = arr.optJSONObject(0)?.optJSONArray("meanings")?.optJSONObject(0)
                part = meaning?.optString("partOfSpeech") ?: part
                definition = meaning?.optJSONArray("definitions")?.optJSONObject(0)?.optString("definition") ?: definition
                conn.disconnect()
            } catch (_: Exception) {}
            val tr = translation
            val sentenceTr = sentenceTranslation
            val pos = part
            val def = definition
            runOnUiThread {
                val content = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(22, 18, 22, 12)
                    setBackgroundColor(0xFFF8FAFC.toInt())
                }
                val title = TextView(this).apply {
                    text = word
                    textSize = 27f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(0xFF155E55.toInt())
                }
                val direction = TextView(this).apply {
                    text = "INGGRIS  →  INDONESIA"
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(0xFF64748B.toInt())
                    setPadding(0, 8, 0, 14)
                }
                val meaning = TextView(this).apply {
                    text = "Arti: $tr\n\nKelas kata: $pos\n\nDefinisi: $def"
                    textSize = 16f
                    setTextColor(0xFF1E293B.toInt())
                }
                val contextTitle = TextView(this).apply {
                    text = "\nKALIMAT DI HALAMAN"
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(0xFF64748B.toInt())
                }
                val context = TextView(this).apply {
                    text = "$sentence\n\nTerjemahan kalimat: $sentenceTr"
                    textSize = 15f
                    setTextColor(0xFF155E55.toInt())
                }
                content.addView(title)
                content.addView(direction)
                content.addView(meaning)
                content.addView(contextTitle)
                content.addView(context)
                val scroll = ScrollView(this).apply { addView(content) }
                val dialog = AlertDialog.Builder(this).setView(scroll)
                    .setPositiveButton("Ucapkan kata") { _, _ -> tts.speak(word, TextToSpeech.QUEUE_FLUSH, null, "word") }
                    .setNeutralButton("Baca kalimat") { _, _ -> tts.speak(sentence, TextToSpeech.QUEUE_FLUSH, null, "sentence") }
                    .setNegativeButton("Tutup", null).create()
                dialog.setOnShowListener {
                    dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.96f).toInt(), (resources.displayMetrics.heightPixels * 0.72f).toInt())
                    dialog.window?.setGravity(Gravity.BOTTOM)
                }
                dialog.show()
            }
        }
    }

    override fun onInit(status: Int) { if (status == TextToSpeech.SUCCESS) tts.language = Locale.US }
    override fun onBackPressed() {
        if (readerMode && web.canGoBack()) web.goBack() else showHome()
    }
    override fun onDestroy() { web.destroy(); tts.shutdown(); worker.shutdown(); super.onDestroy() }
}
