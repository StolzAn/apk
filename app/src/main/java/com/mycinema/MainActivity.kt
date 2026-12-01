package com.mycinema

import androidx.compose.foundation.layout.height
import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import java.time.LocalDate

private val Bg = Color(0xFF10090C)
private val Panel = Color(0xFF211116)
private val Burgundy = Color(0xFF741D32)
private val Gold = Color(0xFFE0AE68)
private val TextMain = Color(0xFFF7EDE8)
private val Muted = Color(0xFFB9A5A5)

data class VideoItem(
    val id: String, val title: String, val category: String, val type: String,
    val description: String, val rutubeUrl: String, val posterUrl: String,
    val season: Int, val episode: Int, val seriesTitle: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(16, 9, 12)
        window.navigationBarColor = android.graphics.Color.rgb(16, 9, 12)
        setContent { CinemaApp() }
    }
}

@Composable
fun CinemaApp() {
    val context = LocalContext.current
    val items = remember {
        val raw = context.assets.open("catalog.json").bufferedReader().use { it.readText() }
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            VideoItem(
                o.optString("id"), o.optString("title"), o.optString("category"),
                o.optString("type"), o.optString("description"), o.optString("rutubeUrl"),
                o.optString("posterUrl"), o.optInt("season"), o.optInt("episode"),
                o.optString("seriesTitle", o.optString("title"))
            )
        }
    }
    val prefs = remember { context.getSharedPreferences("mycinema", 0) }
    var selectedCategory by remember { mutableStateOf("Главная") }
    var selected by remember { mutableStateOf<VideoItem?>(null) }
    var randomMode by remember { mutableStateOf(false) }
    var watched by remember { mutableStateOf(prefs.getStringSet("watched", emptySet())?.toSet() ?: emptySet()) }
    val today = LocalDate.now()
    val christmas = (today.monthValue == 12 && today.dayOfMonth >= 10) ||
            (today.monthValue == 1 && today.dayOfMonth <= 10)
    val categories = listOf("Главная", "Мультфильмы", "Мультсериалы", "Фильмы") +
            if (christmas) listOf("С Новым Годом!") else emptyList()

    BackHandler(enabled = selected != null) { selected = null }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Panel, primary = Gold, secondary = Burgundy,
        onBackground = TextMain, onSurface = TextMain
    )) {
        if (selected != null) {
            PlayerScreen(selected!!, onBack = { selected = null }, onWatched = {
                watched = watched + selected!!.id
                prefs.edit().putStringSet("watched", watched).apply()
            })
        } else {
            Column(Modifier.fillMaxSize().background(Bg).padding(horizontal = 34.dp, vertical = 22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("MY", color = Gold, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(" CINEMA", color = TextMain, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.weight(1f))
                    if (christmas) Text("✦ НОВОГОДНЕЕ НАСТРОЕНИЕ ✦", color = Gold, fontSize = 14.sp)
                    Button(onClick = {
                        val pool = items.filter { it.rutubeUrl.isNotBlank() }
                        if (pool.isNotEmpty()) selected = pool.random()
                    }, colors = ButtonDefaults.buttonColors(containerColor = Burgundy)) {
                        Text("↝  СЛУЧАЙНО")
                    }
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    categories.forEach { category ->
                        val active = selectedCategory == category
                        Button(
                            onClick = { selectedCategory = category },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) Burgundy else Panel,
                                contentColor = if (active) Gold else TextMain
                            )
                        ) { Text(category) }
                    }
                }
                Spacer(Modifier.height(18.dp))
                val visible = when (selectedCategory) {
                    "Главная" -> items
                    "С Новым Годом!" -> items.filter { it.category == "С Новым Годом!" }
                    else -> items.filter { it.category == selectedCategory }
                }
                Text(selectedCategory, color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                if (visible.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Здесь пока пусто. Добавьте видео в catalog.json", color = Muted)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(210.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(visible) { video ->
                            Column(
                                Modifier.background(Panel).clickable { selected = video }
                                    .focusable().padding(15.dp)
                            ) {
                                Box(
                                    Modifier.fillMaxWidth().height(112.dp).background(Burgundy),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("▶", color = Gold, fontSize = 38.sp)
                                }
                                Spacer(Modifier.height(9.dp))
                                Text(video.title, color = TextMain, fontWeight = FontWeight.Bold, maxLines = 2)
                                Text(
                                    if (video.type == "episode")
                                        "Сезон ${video.season} · Серия ${video.episode}" +
                                                if (video.id in watched) "  ✓ Просмотрено" else ""
                                    else video.category,
                                    color = if (video.id in watched) Gold else Muted,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerScreen(item: VideoItem, onBack: () -> Unit, onWatched: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onBack) { Text("← Назад") }
            Spacer(Modifier.width(18.dp))
            Text(item.title, color = TextMain, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        if (item.type == "episode") {
            Button(onClick = onWatched, colors = ButtonDefaults.buttonColors(containerColor = Burgundy)) {
                Text("Отметить серию просмотренной", color = Gold)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (item.rutubeUrl.isBlank()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Добавьте RUTUBE-ссылку в app/src/main/assets/catalog.json", color = Gold)
            }
        } else {
            RutubeWebPlayer(item.rutubeUrl)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RutubeWebPlayer(url: String) {
    AndroidView(
        modifier = Modifier.fillMaxWidth().height(400.dp),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val host = request?.url?.host ?: return true
                        return !(host == "rutube.ru" || host.endsWith(".rutube.ru") ||
                                host == "yandex.ru" || host.endsWith(".yandex.ru"))
                    }
                }
                webChromeClient = WebChromeClient()
                val embed = toRutubeEmbed(url)
                if (embed == null) {
                    loadData("<html><body style='background:#10090c;color:white;font:24px sans-serif'>Некорректная ссылка RUTUBE</body></html>", "text/html", "UTF-8")
                } else {
                    loadUrl(embed)
                }
            }
        }
    )
}

private fun toRutubeEmbed(input: String): String? {
    val clean = input.trim()
    val id = Regex("""rutube\.ru/video/([a-fA-F0-9]+)""").find(clean)?.groupValues?.get(1)
        ?: Regex("""rutube\.ru/play/embed/([a-fA-F0-9]+)""").find(clean)?.groupValues?.get(1)
        ?: return null
    val key = Regex("""[?&]p=([^&]+)""").find(clean)?.groupValues?.get(1)
    return "https://rutube.ru/play/embed/$id" + (key?.let { "?p=$it" } ?: "")
}
