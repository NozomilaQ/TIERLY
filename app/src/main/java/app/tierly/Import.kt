package app.tierly

import android.content.Context
import org.json.JSONArray
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Semaphore
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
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
    (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(.3f)
    Column(Modifier.fillMaxWidth().heightIn(max = limit).clip(RoundedCornerShape(30.dp)).background(LocalSkin.current.pane).border(1.dp, LocalSkin.current.rim, RoundedCornerShape(30.dp)).padding(20.dp),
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

private fun direct(c: Context, url: String, headers: Map<String, String>): Item? =
    runCatching { bytes(url, headers) }.getOrNull()?.let { store(c, it) }

@Composable
fun TierMaker(link: String, close: () -> Unit, done: (Board) -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val address = remember {
        val full = if (link.startsWith("http")) link else "https://$link"
        val host = Uri.parse(full).host.orEmpty()
        if (link.isNotEmpty() && (host == "tiermaker.com" || host.endsWith(".tiermaker.com"))) full.replace("http://", "https://") else null
    }
    var web by remember { mutableStateOf<WebView?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var status by remember { mutableStateOf("") }
    // By link the site is never shown: only the loading card.
    var card by remember { mutableStateOf(address != null) }
    var count by remember { mutableStateOf(0) }
    var total by remember { mutableStateOf(0) }
    var missing by remember { mutableStateOf(0) }
    var urls by remember { mutableStateOf(emptyList<String>()) }
    var page by remember { mutableStateOf<JSONObject?>(null) }
    val got = remember { mutableMapOf<Int, Item>() }
    SideEffect { loading = card }
    DisposableEffect(Unit) { onDispose { loading = false } }
    fun leave() {
        job?.cancel()
        close()
    }
    fun finish() {
        val data = page ?: return
        val found = data.getJSONArray("tiers")
        val tiers = List(found.length()) { k ->
            val t = found.getJSONObject(k)
            Tier(t.getString("n").take(4).ifBlank { "${k + 1}" }, colour(t.getString("c"), BASE[k % 5]))
        }.ifEmpty { listOf("S", "A", "B", "C", "D").mapIndexed { k, s -> Tier(s, BASE[k]) } }
        done(Board(uid(), data.getString("title").trim().take(60).ifEmpty { "TierMaker" }, tiers, got.toSortedMap().values.toList()))
    }
    // Downloads what is still missing: six at a time, then through the page for anything refused.
    suspend fun download(view: WebView) {
        val agent = view.settings.userAgentString
        val referer = view.url ?: "https://tiermaker.com/"
        val wanted = urls.indices.filter { it !in got }
        missing = 0
        count = got.size
        val gate = Semaphore(6)
        coroutineScope {
            wanted.map { n ->
                async {
                    gate.withPermit {
                        val headers = mapOf("User-Agent" to agent, "Referer" to referer, "Cookie" to (CookieManager.getInstance().getCookie(urls[n]) ?: ""))
                        val item = withContext(Dispatchers.IO) { direct(c, urls[n], headers) }
                        if (item != null) { got[n] = item; count = got.size }
                    }
                }
            }.awaitAll()
        }
        val refused = urls.indices.filter { it !in got }
        if (refused.isNotEmpty()) {
            val list = JSONArray(refused.map { JSONArray(listOf(it, urls[it])) }).toString()
            view.eval("window.__r={};(function(q){function next(){var p=q.shift();if(!p)return;" +
                "function end(v){window.__r[p[0]]=v;next()}" +
                "fetch(p[1]).then(function(r){if(!r.ok)throw 0;return r.blob()}).then(function(b){var f=new FileReader();" +
                "f.onload=function(){end(f.result)};f.readAsDataURL(b)}).catch(function(){end('!')})}for(var i=0;i<6;i++)next()})($list);1")
            var left = refused.size
            var idle = 0
            while (left > 0 && idle < 150) {
                val answer = unquote(view.eval("(function(){for(var k in window.__r){var v=window.__r[k];delete window.__r[k];return k+'|'+v}return ''})()")).orEmpty()
                if (answer.isEmpty()) {
                    idle++
                    delay(100)
                    continue
                }
                idle = 0
                left--
                val data = answer.substringAfter('|')
                if (data.startsWith("data:")) {
                    val item = withContext(Dispatchers.IO) {
                        runCatching { Base64.decode(data.substringAfter(','), Base64.DEFAULT) }.getOrNull()?.let { store(c, it) }
                    }
                    if (item != null) { got[answer.substringBefore('|').toInt()] = item; count = got.size }
                }
            }
        }
        missing = urls.size - got.size
    }
    fun grab(wait: Boolean) {
        val view = web ?: return
        if (job != null) return
        card = true
        job = scope.launch {
            status = tr("Looking for pictures…", "Ищу картинки…")
            var data: JSONObject? = null
            var last = -1
            for (attempt in 0 until if (wait) 30 else 8) {
                view.eval("window.scrollTo(0,document.body.scrollHeight/3);1")
                data = unquote(view.eval(GRAB))?.let { runCatching { JSONObject(it) }.getOrNull() }
                val seen = data?.getJSONArray("urls")?.length() ?: 0
                if (seen > 0 && seen == last) break
                last = seen
                delay(500)
            }
            val list = data?.getJSONArray("urls")
            if (list == null || list.length() == 0) {
                status = tr("No pictures found. Open a template page.", "Картинки не найдены. Откройте страницу шаблона.")
                card = false
                job = null
                return@launch
            }
            page = data
            urls = List(list.length()) { list.getString(it) }
            total = urls.size
            got.clear()
            status = tr("Downloading", "Загружаю")
            download(view)
            job = null
            if (missing == 0) finish() else status = tr("Not downloaded: ", "Не скачалось: ") + missing
        }
    }
    BackHandler { if (card) leave() else if (web?.canGoBack() == true) web?.goBack() else leave() }
    val s = LocalSkin.current
    Box(Modifier.fillMaxSize()) {
        // The page stays alive behind the card (it does the loading) but is not shown.
        Column(Modifier.fillMaxSize().graphicsLayer { alpha = if (card) 0f else 1f }.background(s.solid).statusBarsPadding().navigationBarsPadding()
            .imePadding().padding(8.dp), Arrangement.spacedBy(8.dp)) {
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
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    var started = false
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            if (address != null && !started && url.contains("/create/")) {
                                started = true
                                grab(true)
                            }
                        }
                    }
                    web = this
                    if (link.isNotEmpty() && address == null) status = tr("The link is not from tiermaker.com", "Ссылка не с tiermaker.com")
                    loadUrl(address ?: "https://tiermaker.com/categories/")
                }
            }, Modifier.fillMaxWidth().weight(1f), onRelease = { it.destroy() })
            if (status.isNotEmpty()) Txt(status, 13, color = s.mut)
            Pill(Modifier.fillMaxWidth(), main = true, onClick = { grab(false) }) { Txt(tr("Import this template", "Импортировать этот шаблон"), 15, 800, OnAccent) }
        }
        if (card) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .3f)).pointerInput(Unit) { detectTapGestures { } }.padding(28.dp), Alignment.Center) {
            val shape = RoundedCornerShape(34.dp)
            Column(Modifier.fillMaxWidth().clip(shape).background(s.pane).border(1.dp, s.rim, shape).padding(22.dp), Arrangement.spacedBy(14.dp)) {
                Txt("TierMaker", 21, 800)
                Txt(status.ifEmpty { tr("Opening the template…", "Открываю шаблон…") }, 14, color = s.mut)
                val part by animateFloatAsState(if (total == 0) 0f else count.toFloat() / total, label = "progress")
                Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(s.glass)) {
                    Box(Modifier.fillMaxWidth(part).fillMaxHeight().clip(CircleShape).background(Accent))
                }
                if (total > 0) Txt("$count / $total", 14, 800)
                if (job == null && missing > 0) {
                    Pill(Modifier.fillMaxWidth(), main = true, onClick = {
                        val view = web
                        if (view != null) job = scope.launch {
                            status = tr("Downloading", "Загружаю")
                            download(view)
                            job = null
                            if (missing == 0) finish() else status = tr("Not downloaded: ", "Не скачалось: ") + missing
                        }
                    }) { Txt(tr("Retry", "Повторить"), 15, 800, OnAccent) }
                    if (got.isNotEmpty()) Pill(Modifier.fillMaxWidth(), onClick = ::finish) { Txt(tr("Continue without them", "Продолжить без них"), 14) }
                }
                Pill(Modifier.fillMaxWidth(), onClick = ::leave) { Txt(tr("Cancel", "Отмена"), 14) }
            }
        }
    }
}
