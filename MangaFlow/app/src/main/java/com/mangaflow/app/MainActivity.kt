package com.mangaflow.app
import android.app.Activity
import android.os.Bundle
import android.webkit.*
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.File
import java.net.URI
import java.net.URL
import java.util.concurrent.Executors
class MainActivity:Activity(){
 private lateinit var w:WebView; private val pool=Executors.newSingleThreadExecutor()
 private val p by lazy{getSharedPreferences("mf",0)}; private val root by lazy{File(filesDir,"manga").apply{mkdirs()}}
 @Suppress("SetJavaScriptEnabled") override fun onCreate(b:Bundle?){super.onCreate(b);w=WebView(this);w.settings.javaScriptEnabled=true;w.settings.domStorageEnabled=true;w.settings.allowFileAccess=true;w.addJavascriptInterface(Api(),"Manga");w.webViewClient=WebViewClient();setContentView(w);w.loadUrl("file:///android_asset/index.html")}
 private fun call(n:String,v:String){runOnUiThread{w.evaluateJavascript("window."+n+"("+JSONObject.quote(v)+")",null)}}
 private fun lib()=try{JSONArray(p.getString("lib","[]"))}catch(e:Exception){JSONArray()}
 private fun valid(s:String)=try{val u=URI(s.trim());if((u.scheme=="https"||u.scheme=="http")&&!u.host.isNullOrBlank())u.toString() else null}catch(e:Exception){null}
 inner class Api{
 @JavascriptInterface fun library(){call("onLibrary",lib().toString())}
 @JavascriptInterface fun add(raw:String){val u=valid(raw)?:run{call("onError","URL tidak valid");return};pool.execute{try{val d=Jsoup.connect(u).userAgent("Mozilla/5.0").timeout(18000).get();val title=d.selectFirst("meta[property=og:title]")?.attr("content")?.takeIf{it.isNotBlank()}?:d.title();val cover=d.selectFirst("meta[property=og:image]")?.attr("content")?:d.selectFirst("img")?.absUrl("src").orEmpty();val o=JSONObject().put("url",u).put("title",title).put("cover",cover);val a=lib();var exists=false;for(i in 0 until a.length())if(a.optJSONObject(i)?.optString("url")==u)exists=true;if(!exists)a.put(o);p.edit().putString("lib",a.toString()).apply();call("onAdded",o.toString())}catch(e:Exception){call("onError","Sumber tidak dapat dibaca: "+(e.message?:"unknown"))}}}
 @JavascriptInterface fun chapters(raw:String){val u=valid(raw)?:return;pool.execute{try{val d=Jsoup.connect(u).userAgent("Mozilla/5.0").timeout(18000).get();val a=JSONArray();val seen=HashSet<String>();d.select("a[href]").forEach{x->val h=x.absUrl("href");val m=(h+" "+x.text()).lowercase();if(h.startsWith("http")&&URI(h).host==URI(u).host&&(m.contains("chapter")||m.contains("chap")||m.contains("episode")||m.contains("/ch-"))&&seen.add(h))a.put(JSONObject().put("title",x.text().ifBlank{h.substringAfterLast('/')}).put("url",h))};call("onChapters",a.toString())}catch(e:Exception){call("onError","Gagal mengambil daftar chapter: "+(e.message?:"error"))}}}
 @JavascriptInterface fun download(ch:String,title:String){val u=valid(ch)?:return;pool.execute{try{val d=Jsoup.connect(u).userAgent("Mozilla/5.0").timeout(25000).get();val imgs=d.select("img").map{it.absUrl("data-src").ifBlank{it.absUrl("data-lazy-src")}.ifBlank{it.absUrl("src")}}.filter{it.startsWith("https://")&&!it.contains("logo",true)&&!it.contains("avatar",true)}.distinct();if(imgs.isEmpty())throw Exception("Gambar chapter tidak ditemukan");val dir=File(root,Integer.toHexString(u.hashCode())).apply{mkdirs()};val a=JSONArray();imgs.forEachIndexed{i,s->val c=URL(s).openConnection();c.setRequestProperty("User-Agent","Mozilla/5.0");c.setRequestProperty("Referer",u);c.connectTimeout=15000;c.readTimeout=20000;val f=File(dir,"%04d.jpg".format(i+1));c.getInputStream().use{x->f.outputStream().use{x.copyTo(it)}};a.put("file://"+f.absolutePath)};File(dir,"chapter.json").writeText(JSONObject().put("title",title).put("images",a).toString());call("onDownloaded",title+"|"+a.length())}catch(e:Exception){call("onError","Unduhan gagal: "+(e.message?:"error"))}}}
 @JavascriptInterface fun downloads(){val a=JSONArray();root.listFiles()?.filter{it.isDirectory}?.forEach{try{a.put(JSONObject(File(it,"chapter.json").readText()))}catch(e:Exception){}};call("onDownloads",a.toString())}
 @JavascriptInterface fun remove(u:String){val a=lib();val n=JSONArray();for(i in 0 until a.length())if(a.optJSONObject(i)?.optString("url")!=u)n.put(a.get(i));p.edit().putString("lib",n.toString()).apply();library()}
 }
 override fun onDestroy(){pool.shutdownNow();w.destroy();super.onDestroy()}
}