package com.readbookpro.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private val fileRequestCode = 4107
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false

    inner class AndroidTtsBridge {
        @JavascriptInterface fun isReady(): Boolean = ttsReady
        @JavascriptInterface fun speak(text: String, language: String, rate: Float, token: String) {
            runOnUiThread {
                val engine = tts ?: return@runOnUiThread
                if (!ttsReady) {
                    webView.evaluateJavascript("window.onNativeTtsError && window.onNativeTtsError('$token','TTS belum siap')", null)
                    return@runOnUiThread
                }
                val locale = if (language.startsWith("id")) Locale("id", "ID") else Locale.US
                val result = engine.setLanguage(locale)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.getDefault())
                }
                engine.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
                val params = Bundle()
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, token)
            }
        }
        @JavascriptInterface fun stop() { runOnUiThread { tts?.stop() } }
        @JavascriptInterface fun pause() { runOnUiThread { tts?.stop() } }
        @JavascriptInterface fun resume() {
            runOnUiThread {
                webView.evaluateJavascript("window.onNativeTtsResume && window.onNativeTtsResume()", null)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(21, 70, 67)
        window.navigationBarColor = android.graphics.Color.rgb(21, 70, 67)

        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) tts?.language = Locale.US
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                val id = utteranceId ?: return
                runOnUiThread {
                    webView.evaluateJavascript("window.onNativeTtsDone && window.onNativeTtsDone('$id')", null)
                }
            }
            @Deprecated("Deprecated by Android")
            override fun onError(utteranceId: String?) {
                val id = utteranceId ?: return
                runOnUiThread {
                    webView.evaluateJavascript("window.onNativeTtsError && window.onNativeTtsError('$id','Gagal membacakan teks')", null)
                }
            }
        })

        webView = WebView(this)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.allowFileAccess = true
        webView.settings.allowContentAccess = true
        webView.addJavascriptInterface(AndroidTtsBridge(), "AndroidTTS")
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                return !(url.startsWith("file:///android_asset/") ||
                    url.startsWith("https://") || url.startsWith("http://"))
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView?, filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.fileCallback?.onReceiveValue(null)
                this@MainActivity.fileCallback = filePathCallback
                val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                return try {
                    startActivityForResult(intent, fileRequestCode); true
                } catch (e: Exception) {
                    this@MainActivity.fileCallback?.onReceiveValue(null)
                    this@MainActivity.fileCallback = null; false
                }
            }
        }
        setContentView(webView)
        webView.loadUrl("file:///android_asset/index.html")
    }

    @Deprecated("Deprecated in Android API; required for WebView file chooser compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == fileRequestCode) {
            val results: Array<Uri>? = if (resultCode == RESULT_OK) when {
                data?.clipData != null -> Array(data.clipData!!.itemCount) { data.clipData!!.getItemAt(it).uri }
                data?.data != null -> arrayOf(data.data!!)
                else -> null
            } else null
            fileCallback?.onReceiveValue(results); fileCallback = null
        }
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) { webView.stopLoading(); webView.destroy() }
        tts?.stop(); tts?.shutdown(); tts = null
        super.onDestroy()
    }
}
