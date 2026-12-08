package com.mangaflow.app

import android.app.Activity
import android.os.Bundle
import android.webkit.*
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.common.model.DownloadConditions
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.File
import java.net.URI
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors

private class ProtoReader(private val data: ByteArray) {
    private var pos = 0
    fun next(): Pair<Int, Int>? {
        if (pos >= data.size) return null
        val tag = varint().toInt()
        return (tag ushr 3) to (tag and 7)
    }
    fun varint(): Long {
        var result = 0L
        var shift = 0
        while (pos < data.size && shift < 64) {
            val b = data[pos++].toInt() and 255
            result = result or ((b and 127).toLong() shl shift)
            if (b and 128 == 0) return result
            shift += 7
        }
        throw IllegalArgumentException("Format data API tidak valid")
    }
    fun bytes(): ByteArray {
        val len = varint().toInt()
        require(len >= 0 && pos + len <= data.size) { "Panjang data API tidak valid" }
        return data.copyOfRange(pos, pos + len).also { pos += len }
    }
    fun string() = bytes().toString(Charsets.UTF_8)
    fun skip(wire: Int) {
        when (wire) {
            0 -> varint()
            1 -> pos += 8
            2 -> { val n = varint().toInt(); require(n >= 0); pos += n }
            5 -> pos += 4
            else -> throw IllegalArgumentException("Tipe data API tidak dikenal")
        }
        require(pos <= data.size) { "Data API terpotong" }
    }
}

class MainActivity : Activity() {
    private lateinit var w: WebView
    private val pool = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("mf", 0) }
    private val root by lazy { File(filesDir, "manga").apply { mkdirs() } }
    private val mpHost = "mangaplus.shueisha.co.jp"
    private val mpApi = "https://jumpg-webapi.tokyo-cdn.com/api"
    private val textRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private var translator: Translator? = null
    private fun getTranslator(): Translator = translator ?: Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.ENGLISH).setTargetLanguage(TranslateLanguage.INDONESIAN).build()).also { translator = it }

    @Suppress("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        w = WebView(this)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.allowFileAccess = true
        w.addJavascriptInterface(Api(), "Manga")
        w.webViewClient = WebViewClient()
        setContentView(w)
        w.loadUrl("file:///android_asset/index.html")
    }

    private fun call(name: String, value: String) {
        runOnUiThread { w.evaluateJavascript("window." + name + "(" + JSONObject.quote(value) + ")", null) }
    }
    private fun lib() = try { JSONArray(prefs.getString("lib", "[]")) } catch (_: Exception) { JSONArray() }
    private fun valid(s: String): String? = try {
        val u = URI(s.trim())
        if ((u.scheme == "https" || u.scheme == "http") && !u.host.isNullOrBlank()) u.toString() else null
    } catch (_: Exception) { null }

    private fun mangaPlusId(url: String): String? {
        val u = try { URI(url) } catch (_: Exception) { return null }
        if (!u.host.equals(mpHost, true)) return null
        return Regex("/titles/(\\d+)").find(u.path ?: "")?.groupValues?.get(1)
    }

    private fun mpRequest(path: String): ByteArray {
        val c = URL("$mpApi/$path").openConnection()
        c.connectTimeout = 20000
        c.readTimeout = 25000
        c.setRequestProperty("Accept", "application/json, text/plain, */*")
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        c.setRequestProperty("Origin", "https://$mpHost")
        c.setRequestProperty("Referer", "https://$mpHost/")
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
        c.setRequestProperty("Session-Token", UUID.randomUUID().toString())
        return c.getInputStream().use { it.readBytes() }
    }

    private fun fields(data: ByteArray, wanted: Int): List<ByteArray> {
        val r = ProtoReader(data); val out = mutableListOf<ByteArray>()
        while (true) {
            val tag = r.next() ?: break
            if (tag.second == 2) {
                val b = r.bytes()
                if (tag.first == wanted) out.add(b)
            } else r.skip(tag.second)
        }
        return out
    }
    private fun str(data: ByteArray, wanted: Int): String? {
        val r = ProtoReader(data)
        while (true) {
            val tag = r.next() ?: break
            if (tag.first == wanted && tag.second == 2) return r.string()
            r.skip(tag.second)
        }
        return null
    }
    private fun number(data: ByteArray, wanted: Int): Long? {
        val r = ProtoReader(data)
        while (true) {
            val tag = r.next() ?: break
            if (tag.first == wanted && tag.second == 0) return r.varint()
            r.skip(tag.second)
        }
        return null
    }
    private fun mpSuccess(response: ByteArray): ByteArray {
        val success = fields(response, 1).firstOrNull()
        if (success != null) return success
        val err = fields(response, 2).firstOrNull()
        val popup = err?.let { fields(it, 2).firstOrNull() }
        val msg = popup?.let { str(it, 2) }
        throw IllegalStateException(msg ?: "MANGA Plus tidak mengembalikan data yang dapat dibaca.")
    }
    private fun mpTitleDetails(id: String): ByteArray {
        val success = mpSuccess(mpRequest("title_detailV3?title_id=$id&clang=eng"))
        return fields(success, 8).firstOrNull() ?: throw IllegalStateException("Detail manga tidak tersedia di MANGA Plus.")
    }
    private fun mpTitleInfo(detail: ByteArray): JSONObject {
        val title = fields(detail, 1).firstOrNull() ?: ByteArray(0)
        return JSONObject()
            .put("id", number(title, 1) ?: 0)
            .put("title", str(title, 2) ?: "MANGA Plus")
            .put("cover", str(title, 4) ?: "")
            .put("url", "https://$mpHost/titles/" + (number(title, 1) ?: 0))
    }
    private fun mpChapters(detail: ByteArray): JSONArray {
        val out = JSONArray(); val seen = HashSet<Long>()
        fields(detail, 28).forEach { group ->
            (fields(group, 2) + fields(group, 4)).forEach { ch ->
                val id = number(ch, 2) ?: return@forEach
                val subtitle = str(ch, 4)
                if (subtitle.isNullOrBlank() || !seen.add(id)) return@forEach
                val name = str(ch, 3).orEmpty()
                out.put(JSONObject().put("title", if (subtitle == name || name.isBlank()) subtitle else "$name · $subtitle")
                    .put("url", "https://$mpHost/viewer/$id").put("chapterId", id))
            }
        }
        return out
    }

    inner class Api {
        @JavascriptInterface fun library() { call("onLibrary", lib().toString()) }

        @JavascriptInterface fun add(raw: String) {
            val u = valid(raw) ?: run { call("onError", "URL tidak valid"); return }
            pool.execute {
                try {
                    val id = mangaPlusId(u)
                    val item = if (id != null) {
                        val detail = mpTitleDetails(id)
                        mpTitleInfo(detail)
                    } else {
                        val d = Jsoup.connect(u).userAgent("Mozilla/5.0").timeout(18000).get()
                        val title = d.selectFirst("meta[property=og:title]")?.attr("content")?.takeIf { it.isNotBlank() } ?: d.title()
                        val cover = d.selectFirst("meta[property=og:image]")?.attr("content") ?: d.selectFirst("img")?.absUrl("src").orEmpty()
                        JSONObject().put("url", u).put("title", title).put("cover", cover)
                    }
                    val a = lib(); var exists = false
                    for (i in 0 until a.length()) if (a.optJSONObject(i)?.optString("url") == item.optString("url")) exists = true
                    if (!exists) a.put(item)
                    prefs.edit().putString("lib", a.toString()).apply()
                    call("onAdded", item.toString())
                } catch (e: Exception) { call("onError", "Gagal menambahkan manga: " + (e.message ?: "error")) }
            }
        }

        @JavascriptInterface fun chapters(raw: String) {
            val u = valid(raw) ?: return
            pool.execute {
                try {
                    val id = mangaPlusId(u)
                    val chapters = if (id != null) mpChapters(mpTitleDetails(id)) else {
                        val d = Jsoup.connect(u).userAgent("Mozilla/5.0").timeout(18000).get()
                        val a = JSONArray(); val seen = HashSet<String>()
                        d.select("a[href]").forEach { x ->
                            val h = x.absUrl("href"); val m = (h + " " + x.text()).lowercase()
                            if (h.startsWith("http") && URI(h).host == URI(u).host &&
                                (m.contains("chapter") || m.contains("chap") || m.contains("episode") || m.contains("/ch-")) && seen.add(h)) {
                                a.put(JSONObject().put("title", x.text().ifBlank { h.substringAfterLast('/') }).put("url", h))
                            }
                        }
                        a
                    }
                    call("onChapters", chapters.toString())
                } catch (e: Exception) { call("onError", "Gagal mengambil chapter: " + (e.message ?: "error")) }
            }
        }

        @JavascriptInterface fun download(ch: String, title: String) {
            val u = valid(ch) ?: return
            pool.execute {
                try {
                    val viewerId = if (URI(u).host.equals(mpHost, true)) Regex("/viewer/(\\d+)").find(URI(u).path ?: "")?.groupValues?.get(1) else null
                    val dir = File(root, Integer.toHexString(u.hashCode())).apply { mkdirs() }
                    val images = JSONArray()
                    if (viewerId != null) {
                        val viewer = fields(mpSuccess(mpRequest("manga_viewer_v3?chapter_id=$viewerId&split=no&img_quality=high&clang=eng")), 10).firstOrNull()
                            ?: throw IllegalStateException("Halaman chapter tidak tersedia atau tidak dapat diakses.")
                        val viewToken = str(viewer, 19).orEmpty()
                        val pageMessages = fields(viewer, 1)
                        pageMessages.forEachIndexed { index, pageMessage ->
                            val page = fields(pageMessage, 1).firstOrNull() ?: return@forEachIndexed
                            val imageUrl = str(page, 1).orEmpty()
                            if (!imageUrl.startsWith("https://")) return@forEachIndexed
                            val conn = URL(imageUrl).openConnection()
                            conn.connectTimeout = 20000; conn.readTimeout = 30000
                            conn.setRequestProperty("Referer", "https://$mpHost/")
                            if (viewToken.isNotBlank()) conn.setRequestProperty("Plus-Vw-Token", viewToken)
                            val bytes = conn.getInputStream().use { it.readBytes() }
                            val key = str(page, 5)
                            val decoded = if (!key.isNullOrBlank()) {
                                val keyBytes = key.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                                if (keyBytes.isEmpty()) bytes else ByteArray(bytes.size) { i -> (bytes[i].toInt() xor keyBytes[i % keyBytes.size].toInt()).toByte() }
                            } else bytes
                            val file = File(dir, "%04d.jpg".format(index + 1))
                            file.writeBytes(decoded)
                            images.put("file://" + file.absolutePath)
                        }
                    } else {
                        val d = Jsoup.connect(u).userAgent("Mozilla/5.0").timeout(25000).get()
                        val imgs = d.select("img").map { it.absUrl("data-src").ifBlank { it.absUrl("data-lazy-src") }.ifBlank { it.absUrl("src") } }
                            .filter { it.startsWith("https://") && !it.contains("logo", true) && !it.contains("avatar", true) }.distinct()
                        imgs.forEachIndexed { i, src ->
                            val c = URL(src).openConnection(); c.setRequestProperty("User-Agent", "Mozilla/5.0"); c.setRequestProperty("Referer", u)
                            c.connectTimeout = 15000; c.readTimeout = 20000
                            val f = File(dir, "%04d.jpg".format(i + 1))
                            c.getInputStream().use { input -> f.outputStream().use { output -> input.copyTo(output) } }
                            images.put("file://" + f.absolutePath)
                        }
                    }
                    if (images.length() == 0) throw IllegalStateException("Tidak ada halaman gambar yang dapat diunduh untuk chapter ini.")
                    File(dir, "chapter.json").writeText(JSONObject().put("title", title).put("url", u).put("images", images).toString())
                    call("onDownloaded", title + "|" + images.length())
                } catch (e: Exception) { call("onError", "Unduhan gagal: " + (e.message ?: "error")) }
            }
        }


        @JavascriptInterface fun openOnline(ch: String, title: String) {
            val u = valid(ch) ?: return
            pool.execute {
                try {
                    val viewerId = if (URI(u).host.equals(mpHost, true)) Regex("/viewer/(\\d+)").find(URI(u).path ?: "")?.groupValues?.get(1) else null
                    if (viewerId == null) throw IllegalArgumentException("Sumber ini belum mendukung baca online.")
                    val viewer = fields(mpSuccess(mpRequest("manga_viewer_v3?chapter_id=$viewerId&split=no&img_quality=high&clang=eng")), 10).firstOrNull()
                        ?: throw IllegalStateException("Halaman chapter tidak tersedia.")
                    val token = str(viewer, 19).orEmpty()
                    val dir = File(cacheDir, "mangaflow-online-" + UUID.randomUUID()).apply { mkdirs() }
                    val images = JSONArray()
                    fields(viewer, 1).forEachIndexed { i, pageMessage ->
                        val page = fields(pageMessage, 1).firstOrNull() ?: return@forEachIndexed
                        val imageUrl = str(page, 1).orEmpty()
                        if (!imageUrl.startsWith("https://")) return@forEachIndexed
                        val conn = URL(imageUrl).openConnection()
                        conn.connectTimeout = 20000; conn.readTimeout = 30000
                        conn.setRequestProperty("Referer", "https://$mpHost/")
                        if (token.isNotBlank()) conn.setRequestProperty("Plus-Vw-Token", token)
                        val bytes = conn.getInputStream().use { it.readBytes() }
                        val key = str(page, 5)
                        val decoded = if (!key.isNullOrBlank()) {
                            val kb = key.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                            if (kb.isEmpty()) bytes else ByteArray(bytes.size) { n -> (bytes[n].toInt() xor kb[n % kb.size].toInt()).toByte() }
                        } else bytes
                        val file = File(dir, "%04d.jpg".format(i + 1)); file.writeBytes(decoded)
                        images.put("file://" + file.absolutePath)
                    }
                    if (images.length() == 0) throw IllegalStateException("Tidak ada halaman yang dapat dimuat.")
                    call("onOnlineReady", JSONObject().put("title", title).put("images", images).toString())
                } catch (e: Exception) { call("onError", "Baca online gagal: " + (e.message ?: "error")) }
            }
        }

        @JavascriptInterface fun translateAt(imagePath: String, nx: Float, ny: Float) {
            pool.execute {
                try {
                    val bitmap = BitmapFactory.decodeFile(imagePath.removePrefix("file://")) ?: throw IllegalStateException("Gambar halaman tidak ditemukan.")
                    textRecognizer.process(InputImage.fromBitmap(bitmap, 0))
                        .addOnSuccessListener { result ->
                            val px = (nx.coerceIn(0f, 1f) * bitmap.width).toInt()
                            val py = (ny.coerceIn(0f, 1f) * bitmap.height).toInt()
                            val lines = result.textBlocks.flatMap { it.lines }
                            val chosen = lines.firstOrNull { line ->
                                val b = line.boundingBox
                                b != null && px >= b.left && px <= b.right && py >= b.top && py <= b.bottom
                            } ?: lines.minByOrNull { line ->
                                val b = line.boundingBox
                                if (b == null) Int.MAX_VALUE else {
                                    val dx = (b.left + b.right) / 2 - px; val dy = (b.top + b.bottom) / 2 - py
                                    dx * dx + dy * dy
                                }
                            }
                            val source = chosen?.text?.trim().orEmpty()
                            if (source.isBlank()) { call("onTranslateResult", "Tidak ada tulisan Inggris terdeteksi di area itu."); return@addOnSuccessListener }
                            val t = getTranslator()
                            t.downloadModelIfNeeded(DownloadConditions.Builder().build())
                                .addOnSuccessListener { t.translate(source).addOnSuccessListener { call("onTranslateResult", source + "\\n" + it) }.addOnFailureListener { call("onTranslateResult", "Terjemahan gagal: " + (it.localizedMessage ?: "error")) } }
                                .addOnFailureListener { call("onTranslateResult", "Model Inggris–Indonesia gagal diunduh. Sambungkan internet lalu coba lagi.") }
                        }
                        .addOnFailureListener { call("onTranslateResult", "OCR gagal membaca tulisan pada gambar.") }
                } catch (e: Exception) { call("onTranslateResult", e.message ?: "Gagal menerjemahkan.") }
            }
        }

        @JavascriptInterface fun deleteDownload(ch: String) {
            pool.execute {
                try {
                    val dir = File(root, ch)
                    if (ch.matches(Regex("[a-f0-9]+")) && dir.exists()) dir.deleteRecursively()
                    call("onDeleted", ch)
                    downloads()
                } catch (e: Exception) { call("onError", "Gagal menghapus chapter: " + (e.message ?: "error")) }
            }
        }

        @JavascriptInterface fun downloads() {
            val a = JSONArray()
            root.listFiles()?.filter { it.isDirectory }?.forEach { dir ->
                try { a.put(JSONObject(File(dir, "chapter.json").readText()).put("downloadId", dir.name)) } catch (_: Exception) { }
            }
            call("onDownloads", a.toString())
        }

        @JavascriptInterface fun remove(url: String) {
            val old = lib(); val next = JSONArray()
            for (i in 0 until old.length()) if (old.optJSONObject(i)?.optString("url") != url) next.put(old.get(i))
            prefs.edit().putString("lib", next.toString()).apply(); library()
        }
    }

    override fun onDestroy() {
        pool.shutdownNow(); translator?.close(); textRecognizer.close(); w.destroy(); super.onDestroy()
    }
}
