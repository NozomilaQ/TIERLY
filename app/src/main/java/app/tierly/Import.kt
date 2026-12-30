package app.tierly

import android.content.Context
import android.net.Uri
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
document.querySelectorAll('.character, #create-image-carousel img, .draggable-items img').forEach(function(e){
var s=e.tagName==='IMG'?e.src:(getComputedStyle(e).backgroundImage.match(/url\(["']?(.*?)["']?\)/)||[])[1];
if(s&&s.indexOf('http')===0&&urls.indexOf(s)<0)urls.push(s);});
var tiers=[];
document.querySelectorAll('.tier-row').forEach(function(r){var l=r.querySelector('.label-holder')||r.querySelector('.label');
if(l)tiers.push({n:l.innerText.trim(),c:getComputedStyle(l).backgroundColor});});
var h=document.querySelector('h1');
return JSON.stringify({title:h?h.innerText:document.title,urls:urls.slice(0,300),tiers:tiers.slice(0,10)});})()"""

private fun colour(css: String, fallback: Long): Long {
    val n = Regex("\\d+").findAll(css).map { it.value.toLong() }.toList()
    return if (n.size < 3 || (n.size > 3 && n[3] == 0L)) fallback else 0xFF000000 or (n[0] shl 16) or (n[1] shl 8) or n[2]
}

@Composable
fun TierMaker(close: () -> Unit, done: (Board) -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var web by remember { mutableStateOf<WebView?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var status by remember { mutableStateOf("") }
    fun leave() {
        job?.cancel()
        close()
    }
    BackHandler { if (job != null) { job?.cancel(); job = null; status = "" } else if (web?.canGoBack() == true) web?.goBack() else leave() }
    fun grab() {
        val view = web ?: return
        view.evaluateJavascript(GRAB) { raw ->
            val data = runCatching { JSONObject(JSONTokener(raw).nextValue() as String) }.getOrNull()
            val urls = data?.getJSONArray("urls")
            if (data == null || urls == null || urls.length() == 0) {
                status = tr("No template pictures here. Open a template page first.", "Здесь нет картинок шаблона. Сначала откройте страницу шаблона.")
                return@evaluateJavascript
            }
            val headers = mapOf("User-Agent" to view.settings.userAgentString, "Referer" to (view.url ?: "https://tiermaker.com/"),
                "Cookie" to (CookieManager.getInstance().getCookie("https://tiermaker.com/") ?: ""))
            job = scope.launch {
                val items = mutableListOf<Item>()
                for (n in 0 until urls.length()) {
                    status = tr("Downloading ", "Загружаю ") + "${n + 1} / ${urls.length()}"
                    val item = withContext(Dispatchers.IO) {
                        runCatching {
                            val temp = File(c.cacheDir, "${uid()}.tmp")
                            temp.writeBytes(bytes(urls.getString(n), headers))
                            val made = importImage(c, Uri.fromFile(temp))
                            temp.delete()
                            made?.copy(name = "")
                        }.getOrNull()
                    }
                    if (item != null) items.add(item)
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
    }
    Column(Modifier.fillMaxSize().background(LocalSkin.current.solid).statusBarsPadding().navigationBarsPadding().padding(8.dp),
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
                webViewClient = WebViewClient()
                loadUrl("https://tiermaker.com/categories/")
                web = this
            }
        }, Modifier.fillMaxWidth().weight(1f), onRelease = { it.destroy() })
        if (status.isNotEmpty()) Txt(status, 13, color = LocalSkin.current.mut)
        Pill(Modifier.fillMaxWidth(), main = true, onClick = {
            if (job == null) grab() else { job?.cancel(); job = null; status = "" }
        }) { Txt(if (job == null) tr("Import this template", "Импортировать этот шаблон") else tr("Cancel", "Отмена"), 15, 800, OnAccent) }
    }
}
