package app.tierly

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.*
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File

/** The whole note; the window is as tall as the text needs and scrolls after that. */
@Composable
fun NoteWindow(text: String, close: () -> Unit) = Dialog(close) {
    val limit = (LocalConfiguration.current.screenHeightDp * .75f).dp
    Column(Modifier.fillMaxWidth().heightIn(max = limit).clip(RoundedCornerShape(30.dp)).background(LocalSkin.current.solid).padding(20.dp),
        Arrangement.spacedBy(14.dp)) {
        Txt(tr("Note", "Заметка"), 20, 800)
        Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { Txt(text, 16) }
        Pill(Modifier.fillMaxWidth(), main = true, onClick = close) { Txt(tr("Close", "Закрыть"), 15, 800, OnAccent) }
    }
}

// Reads the pictures and tier names of the template page that is open.
private const val GRAB = """(function(){
var urls=[];
function add(s){if(!s)return;try{s=new URL(s,location.href).href}catch(e){return}
if(s.indexOf('http')!==0||/logo|icon|avatar|badge|banner|sprite|\.svg/i.test(s)||urls.indexOf(s)>=0)return;urls.push(s);}
function bg(e){var m=getComputedStyle(e).backgroundImage.match(/url\(["']?(.*?)["']?\)/);return m&&m[1];}
function img(e){add(e.getAttribute('data-src')||e.currentSrc||e.getAttribute('src'));}
document.querySelectorAll('.character,.draggable').forEach(function(e){add(bg(e));if(e.tagName==='IMG')img(e);e.querySelectorAll('img').forEach(img);});
document.querySelectorAll('#create-image-carousel img,#create-image-carousel div,.draggable-items img').forEach(function(e){if(e.tagName==='IMG')img(e);else add(bg(e));});
if(!urls.length)document.querySelectorAll('img[src*="/images/chart"],img[data-src*="/images/chart"],img[src*="template_images"]').forEach(img);
var tiers=[];
document.querySelectorAll('.tier-row').forEach(function(r){var l=r.querySelector('.label-holder')||r.querySelector('.label');
if(l)tiers.push({n:l.innerText.trim(),c:getComputedStyle(l).backgroundColor});});
var h=document.querySelector('h1');
return JSON.stringify({title:(h?h.innerText:document.title).replace(/ Tier List Maker$/i,''),urls:urls.slice(0,300),tiers:tiers.slice(0,10),
images:document.images.length,page:location.pathname});})()"""

private fun colour(css: String, fallback: Long): Long {
    val n = Regex("\\d+").findAll(css).map { it.value.toLong() }.toList()
    return if (n.size < 3 || (n.size > 3 && n[3] == 0L)) fallback else 0xFF000000 or (n[0] shl 16) or (n[1] shl 8) or n[2]
}

private suspend fun WebView.eval(js: String): String = suspendCoroutine { next -> evaluateJavascript(js) { next.resume(it ?: "null") } }
private fun unquote(raw: String) = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()

private fun store(c: Context, data: ByteArray): Item? = runCatching {
    val temp = File(c.cacheDir, "${uid()}.tmp")
    temp.writeBytes(data)
    val made = importImage(c, Uri.fromFile(temp))
    temp.delete()
    made?.copy(name = "")
}.getOrNull()

// Downloaded by the app; if the site refuses, the page itself fetches the picture.
private suspend fun grabPicture(c: Context, view: WebView, url: String): Item? {
    val headers = mapOf("User-Agent" to view.settings.userAgentString, "Referer" to (view.url ?: "https://tiermaker.com/"),
        "Cookie" to (CookieManager.getInstance().getCookie(url) ?: ""))
    withContext(Dispatchers.IO) { runCatching { bytes(url, headers) }.getOrNull()?.let { store(c, it) } }?.let { return it }
    view.eval("window.__t='';fetch(${JSONObject.quote(url)}).then(function(r){return r.blob()}).then(function(b){var f=new FileReader();" +
        "f.onload=function(){window.__t=f.result};f.readAsDataURL(b)}).catch(function(){window.__t='!'});1")
    repeat(60) {
        delay(200)
        val data = unquote(view.eval("window.__t")).orEmpty()
        if (data == "!") return null
        if (data.startsWith("data:")) return withContext(Dispatchers.IO) {
            runCatching { Base64.decode(data.substringAfter(','), Base64.DEFAULT) }.getOrNull()?.let { store(c, it) }
        }
    }
    return null
}

@Composable
fun TierMaker(link: String, close: () -> Unit, done: (Board) -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var web by remember { mutableStateOf<WebView?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var status by remember { mutableStateOf("") }
    val direct = remember {
        val full = if (link.startsWith("http")) link else "https://$link"
        val host = Uri.parse(full).host.orEmpty()
        if (link.isNotEmpty() && (host == "tiermaker.com" || host.endsWith(".tiermaker.com"))) full.replace("http://", "https://") else null
    }
    fun stop() {
        job?.cancel()
        job = null
        status = ""
    }
    fun leave() {
        stop()
        close()
    }
    BackHandler { if (job != null) stop() else if (web?.canGoBack() == true) web?.goBack() else leave() }
    fun grab(wait: Boolean) {
        val view = web ?: return
        if (job != null) return
        job = scope.launch {
            status = tr("Looking for pictures…", "Ищу картинки…")
            var data: JSONObject? = null
            var last = -1
            // Pictures appear after the page has loaded: look until their number stops growing.
            for (attempt in 0 until if (wait) 15 else 4) {
                view.eval("window.scrollTo(0,document.body.scrollHeight/3);1")
                data = unquote(view.eval(GRAB))?.let { runCatching { JSONObject(it) }.getOrNull() }
                val count = data?.getJSONArray("urls")?.length() ?: 0
                if (count > 0 && count == last) break
                last = count
                delay(1000)
            }
            val urls = data?.getJSONArray("urls")
            if (data == null || urls == null || urls.length() == 0) {
                status = tr("No pictures found. Open a template page.", "Картинки не найдены. Откройте страницу шаблона.") +
                    " (img ${data?.optInt("images") ?: 0}, ${data?.optString("page").orEmpty()})"
                job = null
                return@launch
            }
            val items = mutableListOf<Item>()
            for (n in 0 until urls.length()) {
                status = tr("Downloading ", "Загружаю ") + "${n + 1} / ${urls.length()}"
                grabPicture(c, view, urls.getString(n))?.let { items.add(it) }
            }
            job = null
            if (items.isEmpty()) status = tr("Could not download the pictures", "Не удалось скачать картинки")
            else {
                val found = data.getJSONArray("tiers")
                val tiers = List(found.length()) { k ->
                    val t = found.getJSONObject(k)
                    Tier(t.getString("n").take(4).ifBlank { "${k + 1}" }, colour(t.getString("c"), BASE[k % 5]))
                }.ifEmpty { listOf("S", "A", "B", "C", "D").mapIndexed { k, s -> Tier(s, BASE[k]) } }
                done(Board(uid(), data.getString("title").trim().take(60).ifEmpty { "TierMaker" }, tiers, items))
            }
        }
    }
    Column(Modifier.fillMaxSize().background(LocalSkin.current.solid).statusBarsPadding().navigationBarsPadding().imePadding().padding(8.dp),
        Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill(Modifier.size(48.dp), onClick = ::leave) { BackIcon() }
            Txt("TierMaker", 20, 800)
        }
        AndroidView({ context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                // Some checks refuse pages that say they are inside an app.
                settings.userAgentString = settings.userAgentString.replace("; wv", "")
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                var started = false
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        if (direct != null && !started && url.contains("/create/")) {
                            started = true
                            grab(true)
                        }
                    }
                }
                web = this
                if (link.isNotEmpty() && direct == null) status = tr("The link is not from tiermaker.com", "Ссылка не с tiermaker.com")
                loadUrl(direct ?: "https://tiermaker.com/categories/")
            }
        }, Modifier.fillMaxWidth().weight(1f), onRelease = { it.destroy() })
        if (status.isNotEmpty()) Txt(status, 13, color = LocalSkin.current.mut)
        Pill(Modifier.fillMaxWidth(), main = true, onClick = { if (job == null) grab(false) else stop() }) {
            Txt(if (job == null) tr("Import this template", "Импортировать этот шаблон") else tr("Cancel", "Отмена"), 15, 800, OnAccent)
        }
    }
}
