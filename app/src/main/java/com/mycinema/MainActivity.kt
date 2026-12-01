package com.mycinema

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.UUID
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val Bg = Color(0xFF10090C)
private val Panel = Color(0xFF211116)
private val PanelElevated = Color(0xFF2B171E)
private val Burgundy = Color(0xFF741D32)
private val Gold = Color(0xFFE0AE68)
private val PineGreen = Color(0xFF1E4D2B)
private val SnowWhite = Color(0xFFF3F7FA)
private val SnowShadow = Color(0xFFD5E2EC)
private val TextMain = Color(0xFFF7EDE8)
private val Muted = Color(0xFFB9A5A5)

enum class NewYearStyle(val title: String, val shortLabel: String) {
    TREE_GARLAND("Ёлка и огоньки", "🎄 Ёлка"),
    AURORA("Северное сияние", "🌌 Сияние"),
    GOLDEN_SPARKS("Золотой праздник", "✨ Золото"),
    BLIZZARD("Метель и иней", "❄ Метель"),
    NONE("Без декора", "Обычный")
}

private val AdBlockedHosts = setOf(
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "adservice.google.com",
    "adservice.google.ru",
    "pagead2.googlesyndication.com",
    "tpc.googlesyndication.com",
    "imasdk.googleapis.com",
    "adsystem.com",
    "adnxs.com",
    "criteo.com",
    "criteo.net",
    "pubmatic.com",
    "rubiconproject.com",
    "openx.net",
    "taboola.com",
    "outbrain.com",
    "appsflyer.com",
    "adjust.com",
    "amplitude.com",
    "mixpanel.com",
    "hotjar.com",
    "top-fwz1.mail.ru",
    "tns-counter.ru",
    "mc.yandex.ru",
    "an.yandex.ru",
    "ads.yandex.ru"
)

private val AdBlockedPathPatterns = listOf(
    "/vast",
    "/vpaid",
    "/preroll",
    "/midroll",
    "/postroll",
    "/adfox",
    "/advert",
    "/banners/",
    "/counter/",
    "/pixel"
)

private fun isAdRequest(uri: Uri?): Boolean {
    if (uri == null) return false
    val host = uri.host?.lowercase().orEmpty()
    if (host.isEmpty()) return false

    if (host in AdBlockedHosts || AdBlockedHosts.any { host.endsWith(".$it") }) {
        return true
    }

    val full = uri.toString().lowercase()
    return AdBlockedPathPatterns.any { pattern -> full.contains(pattern) }
}

private fun emptyBlockedResponse(): WebResourceResponse {
    return WebResourceResponse(
        "text/plain",
        "UTF-8",
        204,
        "No Content",
        mapOf("Access-Control-Allow-Origin" to "*"),
        ByteArrayInputStream(ByteArray(0))
    )
}

data class VideoItem(
    val id: String,
    val title: String,
    val categories: List<String>,
    val type: String, // "film" или "episode"
    val description: String,
    val rutubeUrl: String,
    val posterUrl: String,
    val season: Int,
    val episode: Int,
    val seriesTitle: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("category", categories.firstOrNull() ?: "Фильмы")
        put("categories", JSONArray(categories))
        put("type", type)
        put("description", description)
        put("rutubeUrl", rutubeUrl)
        put("posterUrl", posterUrl)
        put("season", season)
        put("episode", episode)
        put("seriesTitle", seriesTitle)
    }

    companion object {
        fun fromJson(o: JSONObject): VideoItem {
            val cats = mutableListOf<String>()
            val arr = o.optJSONArray("categories")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val c = arr.optString(i).trim()
                    if (c.isNotEmpty() && c !in cats) cats.add(c)
                }
            }
            val singleCat = o.optString("category").trim()
            if (singleCat.isNotEmpty() && singleCat !in cats) cats.add(singleCat)
            if (cats.isEmpty()) cats.add("Фильмы")

            val title = o.optString("title")
            return VideoItem(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                title = title,
                categories = cats,
                type = o.optString("type", "film"),
                description = o.optString("description"),
                rutubeUrl = o.optString("rutubeUrl"),
                posterUrl = o.optString("posterUrl"),
                season = o.optInt("season", 0),
                episode = o.optInt("episode", 0),
                seriesTitle = o.optString("seriesTitle", title).ifBlank { title }
            )
        }
    }
}

data class GitHubConfig(
    val owner: String = "StolzAn",
    val repo: String = "mycinema-catalog",
    val path: String = "catalog.json",
    val branch: String = "main",
    val token: String = ""
) {
    val isValid: Boolean
        get() = owner.isNotBlank() && repo.isNotBlank() && path.isNotBlank() && token.isNotBlank()

    fun rawUrlFor(filePath: String): String =
        "https://raw.githubusercontent.com/${owner.trim()}/${repo.trim()}/${branch.trim().ifBlank { "main" }}/${filePath.trimStart('/')}"
}

private sealed class PosterTarget {
    abstract val label: String
    abstract val currentUrl: String

    data class SingleItem(val item: VideoItem) : PosterTarget() {
        override val label: String get() = item.title
        override val currentUrl: String get() = item.posterUrl
    }

    data class Series(
        val seriesName: String,
        val episodeIds: Set<String>,
        val posterKeyId: String,
        override val currentUrl: String
    ) : PosterTarget() {
        override val label: String get() = seriesName
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.statusBarColor = android.graphics.Color.rgb(16, 9, 12)
        window.navigationBarColor = android.graphics.Color.rgb(16, 9, 12)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContent { CinemaApp() }
    }
}

private fun isNewYearPeriod(date: LocalDate = LocalDate.now()): Boolean {
    return date.monthValue == 12 || (date.monthValue == 1 && date.dayOfMonth <= 10)
}

private fun normalizeSearch(s: String): String =
    s.lowercase().replace('ё', 'е').trim()

@Composable
fun CinemaApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("mycinema", 0) }
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isPhone = screenWidthDp < 600
    val isCompactHeader = screenWidthDp < 840

    var ghConfig by remember {
        mutableStateOf(
            GitHubConfig(
                owner = prefs.getString("gh_owner", "StolzAn") ?: "StolzAn",
                repo = prefs.getString("gh_repo", "mycinema-catalog") ?: "mycinema-catalog",
                path = prefs.getString("gh_path", "catalog.json") ?: "catalog.json",
                branch = prefs.getString("gh_branch", "main") ?: "main",
                token = prefs.getString("gh_token", "") ?: ""
            )
        )
    }

    var catalog by remember {
        mutableStateOf(loadInitialCatalog(context, prefs.getString("cached_catalog", null)))
    }
    var posterRevision by remember { mutableIntStateOf(0) }
    var posterDialogTarget by remember { mutableStateOf<PosterTarget?>(null) }
    var activeFilePickerTarget by remember { mutableStateOf<PosterTarget?>(null) }
    var editingItem by remember { mutableStateOf<VideoItem?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isSyncing by remember { mutableStateOf(false) }

    var selectedCategory by remember { mutableStateOf("Главная") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedSeries by remember { mutableStateOf<String?>(null) }
    var selectedVideo by remember { mutableStateOf<VideoItem?>(null) }
    var showAddScreen by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showBurgerMenu by remember { mutableStateOf(false) }
    var watched by remember {
        mutableStateOf(prefs.getStringSet("watched", emptySet())?.toSet() ?: emptySet())
    }

    val newYearPeriod = remember { isNewYearPeriod() }
    var nyStyle by remember {
        mutableStateOf(
            runCatching {
                NewYearStyle.valueOf(prefs.getString("ny_style", NewYearStyle.TREE_GARLAND.name)!!)
            }.getOrDefault(NewYearStyle.TREE_GARLAND)
        )
    }
    val activeStyle = if (newYearPeriod) nyStyle else NewYearStyle.NONE
    val showNewYearTab = newYearPeriod || activeStyle != NewYearStyle.NONE

    fun selectNewYearStyle(style: NewYearStyle) {
        nyStyle = style
        prefs.edit().putString("ny_style", style.name).apply()
    }

    val baseCategories = listOf("Главная", "Мультфильмы", "Мультсериалы", "Фильмы")
    val categories = remember(showNewYearTab) {
        if (showNewYearTab) listOf("Главная", "С Новым Годом!") + baseCategories.drop(1)
        else baseCategories
    }

    fun toggleWatched(id: String) {
        watched = if (id in watched) watched - id else watched + id
        prefs.edit().putStringSet("watched", watched).apply()
    }

    fun refreshFromGitHub() {
        if (ghConfig.owner.isBlank() || ghConfig.repo.isBlank()) {
            statusMessage = "Укажите owner и repo в настройках GitHub"
            return
        }
        scope.launch {
            isSyncing = true
            statusMessage = null
            try {
                val jsonText = withContext(Dispatchers.IO) {
                    val url = URL("${ghConfig.rawUrlFor(ghConfig.path)}?t=${System.currentTimeMillis()}")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 8000
                    }
                    conn.inputStream.bufferedReader().use { it.readText() }
                }
                val parsed = parseCatalogJson(jsonText)
                catalog = parsed
                posterRevision++
                prefs.edit().putString("cached_catalog", jsonText).apply()
                statusMessage = "Каталог обновлён (${parsed.size})"
            } catch (e: Exception) {
                statusMessage = "Ошибка загрузки: ${e.localizedMessage ?: "нет сети"}"
            } finally {
                isSyncing = false
            }
        }
    }

    fun applyPosterUpdate(target: PosterTarget, newUri: Uri?, directUrl: String?) {
        if (!ghConfig.isValid) {
            statusMessage = "Сначала заполните токен и настройки GitHub"
            return
        }
        scope.launch {
            isSyncing = true
            statusMessage = "Обновление постера в GitHub..."
            try {
                val updatedList = withContext(Dispatchers.IO) {
                    val finalUrl = when {
                        newUri != null -> {
                            val jpegBytes = compressPosterUri(context, newUri)
                            val posterPath = when (target) {
                                is PosterTarget.SingleItem -> "posters/${target.item.id}.jpg"
                                is PosterTarget.Series -> "posters/series_${target.posterKeyId}.jpg"
                            }
                            uploadBinaryFileToGitHub(
                                cfg = ghConfig,
                                filePath = posterPath,
                                bytes = jpegBytes,
                                commitMessage = "Update poster for ${target.label}"
                            )
                            ghConfig.rawUrlFor(posterPath)
                        }
                        directUrl != null -> directUrl.trim()
                        else -> return@withContext catalog
                    }

                    updateCatalogInGitHub(ghConfig, catalog) { items ->
                        when (target) {
                            is PosterTarget.SingleItem ->
                                items.map { if (it.id == target.item.id) it.copy(posterUrl = finalUrl) else it }
                            is PosterTarget.Series ->
                                items.map { if (it.id in target.episodeIds) it.copy(posterUrl = finalUrl) else it }
                        }
                    }
                }
                catalog = updatedList
                posterRevision++
                if (selectedVideo != null) {
                    selectedVideo = updatedList.find { it.id == selectedVideo!!.id }
                }
                val serialized = JSONArray(updatedList.map { it.toJson() }).toString()
                prefs.edit().putString("cached_catalog", serialized).apply()
                statusMessage = "Постер обновлён: ${target.label}"
            } catch (e: Exception) {
                statusMessage = "Ошибка обновления постера: ${e.localizedMessage ?: "ошибка"}"
            } finally {
                isSyncing = false
            }
        }
    }

    val existingPosterPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        val target = activeFilePickerTarget
        activeFilePickerTarget = null
        if (uri != null && target != null) {
            applyPosterUpdate(target, newUri = uri, directUrl = null)
        }
    }

    LaunchedEffect(ghConfig.owner, ghConfig.repo, ghConfig.path, ghConfig.branch) {
        if (ghConfig.owner.isNotBlank() && ghConfig.repo.isNotBlank()) {
            refreshFromGitHub()
        }
    }

    BackHandler(enabled = selectedVideo != null || selectedSeries != null || showAddScreen || editingItem != null) {
        when {
            selectedVideo != null -> selectedVideo = null
            editingItem != null -> editingItem = null
            showAddScreen -> showAddScreen = false
            selectedSeries != null -> selectedSeries = null
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Bg,
            surface = Panel,
            primary = Gold,
            secondary = if (activeStyle != NewYearStyle.NONE) PineGreen else Burgundy,
            onBackground = TextMain,
            onSurface = TextMain
        )
    ) {
        when {
            selectedVideo != null -> {
                val currentVideo = selectedVideo!!
                val nextEpisode = remember(currentVideo, catalog) {
                    if (currentVideo.type != "episode") null
                    else {
                        val allEps = catalog
                            .filter { it.type == "episode" && it.seriesTitle == currentVideo.seriesTitle }
                            .sortedWith(compareBy({ it.season }, { it.episode }))
                        val idx = allEps.indexOfFirst { it.id == currentVideo.id }
                        if (idx >= 0 && idx + 1 < allEps.size) allEps[idx + 1] else null
                    }
                }
                PlayerScreen(
                    item = currentVideo,
                    isWatched = currentVideo.id in watched,
                    nextEpisode = nextEpisode,
                    onNextEpisode = { next ->
                        if (currentVideo.id !in watched) toggleWatched(currentVideo.id)
                        selectedVideo = next
                    },
                    onBack = { selectedVideo = null },
                    onToggleWatched = { toggleWatched(currentVideo.id) }
                )
            }

            showAddScreen || editingItem != null -> {
                val itemToEdit = editingItem
                VideoFormScreen(
                    initialItem = itemToEdit,
                    existingCategories = (baseCategories.drop(1) + catalog.flatMap { it.categories }).distinct(),
                    existingSeries = catalog.filter { it.type == "episode" }.map { it.seriesTitle }.distinct(),
                    ghConfig = ghConfig,
                    isSaving = isSyncing,
                    onOpenSettings = { showSettingsDialog = true },
                    onBack = {
                        showAddScreen = false
                        editingItem = null
                    },
                    onDelete = if (itemToEdit != null) {
                        {
                            scope.launch {
                                isSyncing = true
                                try {
                                    val updatedList = withContext(Dispatchers.IO) {
                                        updateCatalogInGitHub(ghConfig, catalog) { items ->
                                            items.filterNot { it.id == itemToEdit.id }
                                        }
                                    }
                                    catalog = updatedList
                                    val serialized = JSONArray(updatedList.map { it.toJson() }).toString()
                                    prefs.edit().putString("cached_catalog", serialized).apply()
                                    statusMessage = "Удалено: ${itemToEdit.title}"
                                    editingItem = null
                                } catch (e: Exception) {
                                    statusMessage = "Ошибка удаления: ${e.localizedMessage}"
                                } finally {
                                    isSyncing = false
                                }
                            }
                        }
                    } else null,
                    onSaved = { savedItem, posterUri ->
                        scope.launch {
                            isSyncing = true
                            try {
                                val updatedList = withContext(Dispatchers.IO) {
                                    val finalPosterUrl = if (posterUri != null) {
                                        val jpegBytes = compressPosterUri(context, posterUri)
                                        val posterPath = "posters/${savedItem.id}.jpg"
                                        uploadBinaryFileToGitHub(
                                            cfg = ghConfig,
                                            filePath = posterPath,
                                            bytes = jpegBytes,
                                            commitMessage = "Upload poster for ${savedItem.title}"
                                        )
                                        ghConfig.rawUrlFor(posterPath)
                                    } else {
                                        savedItem.posterUrl
                                    }
                                    val itemWithPoster = savedItem.copy(posterUrl = finalPosterUrl)
                                    updateCatalogInGitHub(ghConfig, catalog) { items ->
                                        if (itemToEdit != null) {
                                            items.map { if (it.id == itemToEdit.id) itemWithPoster else it }
                                        } else {
                                            items + itemWithPoster
                                        }
                                    }
                                }
                                catalog = updatedList
                                posterRevision++
                                val serialized = JSONArray(updatedList.map { it.toJson() }).toString()
                                prefs.edit().putString("cached_catalog", serialized).apply()
                                statusMessage = if (itemToEdit != null) {
                                    "Обновлено: ${savedItem.title}"
                                } else {
                                    "Добавлено в GitHub: ${savedItem.title}"
                                }
                                showAddScreen = false
                                editingItem = null
                            } catch (e: Exception) {
                                statusMessage = "Ошибка сохранения в GitHub: ${e.localizedMessage}"
                            } finally {
                                isSyncing = false
                            }
                        }
                    }
                )
            }

            else -> {
                val sidePadding = if (isPhone) 12.dp else 20.dp
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Bg)
                ) {
                    AnimatedNewYearBackdrop(
                        style = activeStyle,
                        modifier = Modifier.fillMaxSize()
                    )

                    Column(
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(
                                start = sidePadding,
                                end = sidePadding,
                                top = 8.dp,
                                bottom = if (activeStyle != NewYearStyle.NONE) 22.dp else 8.dp
                            )
                    ) {
                        if (activeStyle == NewYearStyle.TREE_GARLAND) {
                            NewYearGarlandBar()
                            Spacer(Modifier.height(4.dp))
                        }

                        if (isPhone) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (activeStyle == NewYearStyle.TREE_GARLAND) {
                                    ChristmasTreeGraphic(modifier = Modifier.size(width = 24.dp, height = 30.dp))
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text("MY", color = Gold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(" CINEMA", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                Spacer(Modifier.weight(1f))
                                if (isSyncing) {
                                    Text("...", color = Gold, fontSize = 14.sp, modifier = Modifier.padding(end = 8.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Panel)
                                        .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                        .clickable { showBurgerMenu = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("☰", color = Gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                if (activeStyle == NewYearStyle.TREE_GARLAND) {
                                    ChristmasTreeGraphic(modifier = Modifier.size(width = 28.dp, height = 34.dp))
                                }
                                Text("MY", color = Gold, fontSize = 15.sp, fontWeight = FontWeight.Bold, softWrap = false)
                                Text(" CINEMA", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, softWrap = false)

                                if (!isCompactHeader) {
                                    Spacer(Modifier.width(8.dp))
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        placeholder = { Text("Поиск...", color = Muted, fontSize = 13.sp) },
                                        modifier = Modifier.width(200.dp)
                                    )
                                }

                                Button(
                                    onClick = { showAddScreen = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Burgundy, contentColor = TextMain)
                                ) {
                                    Text("+ Добавить", softWrap = false, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = { refreshFromGitHub() },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(if (isSyncing) "..." else "↻", color = Gold, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = { showSettingsDialog = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("GitHub", color = TextMain, softWrap = false, fontSize = 13.sp)
                                }
                                Button(
                                    onClick = {
                                        val pool = catalog.filter { it.rutubeUrl.isNotBlank() }
                                        if (pool.isNotEmpty()) selectedVideo = pool.random()
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (activeStyle != NewYearStyle.NONE) PineGreen else Burgundy,
                                        contentColor = TextMain
                                    )
                                ) {
                                    Text("↝ Случайно", color = TextMain, softWrap = false, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }

                                NewYearStyleSwitcher(
                                    currentStyle = activeStyle,
                                    onSelect = { selectNewYearStyle(it) }
                                )
                            }
                        }

                        if (isCompactHeader) {
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                placeholder = { Text("Поиск по фильмам, сериалам и категориям...", color = Muted, fontSize = 13.sp) },
                                trailingIcon = if (searchQuery.isNotEmpty()) {
                                    {
                                        Text(
                                            "✕",
                                            color = Muted,
                                            modifier = Modifier
                                                .clickable { searchQuery = "" }
                                                .padding(8.dp)
                                        )
                                    }
                                } else null,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (!isPhone && isCompactHeader) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Стиль:", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp))
                                NewYearStyleSwitcher(
                                    currentStyle = activeStyle,
                                    onSelect = { selectNewYearStyle(it) }
                                )
                            }
                        }

                        if (statusMessage != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(statusMessage!!, color = Gold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        Spacer(Modifier.height(8.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            categories.forEach { category ->
                                val active = selectedCategory == category && selectedSeries == null
                                val isNYTab = category == "С Новым Годом!"
                                Button(
                                    onClick = {
                                        selectedSeries = null
                                        selectedCategory = category
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = when {
                                            active && isNYTab -> PineGreen
                                            active -> Burgundy
                                            isNYTab -> Color(0xFF17311E)
                                            else -> Panel
                                        },
                                        contentColor = if (active || isNYTab) Gold else TextMain
                                    )
                                ) {
                                    Text(if (isNYTab) "❄ $category" else category, softWrap = false, fontSize = 13.sp)
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        val q = normalizeSearch(searchQuery)
                        val filtered = catalog.filter { item ->
                            val catOk = selectedCategory == "Главная" || selectedCategory in item.categories
                            val searchOk = q.isEmpty() ||
                                normalizeSearch(item.title).contains(q) ||
                                normalizeSearch(item.seriesTitle).contains(q) ||
                                normalizeSearch(item.description).contains(q) ||
                                item.categories.any { normalizeSearch(it).contains(q) }
                            catOk && searchOk
                        }

                        val gridColumns = if (isPhone) GridCells.Fixed(2) else GridCells.Adaptive(185.dp)
                        val gridSpacing = if (isPhone) 10.dp else 12.dp
                        val cardPosterHeight = if (isPhone) 170.dp else 148.dp

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            if (selectedSeries != null) {
                                val episodes = filtered
                                    .filter { it.type == "episode" && it.seriesTitle == selectedSeries }
                                    .sortedWith(compareBy({ it.season }, { it.episode }))
                                val watchedCount = episodes.count { it.id in watched }
                                val episodesBySeason = episodes.groupBy { it.season }.toSortedMap()

                                Column(Modifier.fillMaxSize()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Button(
                                            onClick = { selectedSeries = null },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) { Text("← Каталог", fontSize = 13.sp) }
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                selectedSeries!!,
                                                color = Gold,
                                                fontSize = if (isPhone) 17.sp else 19.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "Просмотрено: $watchedCount из ${episodes.size}",
                                                color = Muted,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                    if (episodes.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = { watchedCount.toFloat() / episodes.size.toFloat() },
                                            color = Gold,
                                            trackColor = Panel,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))

                                    LazyVerticalGrid(
                                        columns = gridColumns,
                                        horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                                        verticalArrangement = Arrangement.spacedBy(gridSpacing),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        episodesBySeason.forEach { (seasonNum, seasonEpisodes) ->
                                            if (episodesBySeason.size > 1 || seasonNum > 0) {
                                                item(
                                                    key = "season_header_$seasonNum",
                                                    span = { GridItemSpan(maxLineSpan) }
                                                ) {
                                                    Text(
                                                        text = if (seasonNum > 0) "Сезон $seasonNum" else "Серии",
                                                        color = Gold,
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                                    )
                                                }
                                            }
                                            items(seasonEpisodes, key = { it.id }) { ep ->
                                                val epWatched = ep.id in watched
                                                VideoCard(
                                                    title = ep.title.ifBlank { "Серия ${ep.episode}" },
                                                    subtitle = "С${ep.season} · Серия ${ep.episode}" + if (epWatched) "  ✓" else "",
                                                    posterUrl = ep.posterUrl,
                                                    posterHeight = cardPosterHeight,
                                                    posterRevision = posterRevision,
                                                    highlight = epWatched,
                                                    nyStyle = activeStyle,
                                                    onClick = { selectedVideo = ep },
                                                    onToggleWatched = { toggleWatched(ep.id) },
                                                    onEdit = { editingItem = ep },
                                                    onChangePoster = {
                                                        posterDialogTarget = PosterTarget.SingleItem(ep)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                val films = filtered.filter { it.type != "episode" }
                                val seriesGroups = filtered.filter { it.type == "episode" }
                                    .groupBy { it.seriesTitle }

                                Column(Modifier.fillMaxSize()) {
                                    Text(
                                        text = if (selectedCategory == "С Новым Годом!") "❄ С Новым Годом!" else selectedCategory,
                                        color = if (selectedCategory == "С Новым Годом!") Gold else TextMain,
                                        fontSize = if (isPhone) 17.sp else 19.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(8.dp))

                                    if (films.isEmpty() && seriesGroups.isEmpty()) {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text("Ничего не найдено. Нажмите «+ Добавить».", color = Muted)
                                        }
                                    } else {
                                        LazyVerticalGrid(
                                            columns = gridColumns,
                                            horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                                            verticalArrangement = Arrangement.spacedBy(gridSpacing),
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            items(seriesGroups.keys.toList(), key = { "series_$it" }) { seriesName ->
                                                val eps = seriesGroups[seriesName].orEmpty()
                                                val watchedCount = eps.count { it.id in watched }
                                                val seriesPoster = eps.firstOrNull { it.posterUrl.isNotBlank() }?.posterUrl.orEmpty()
                                                val keyId = eps.firstOrNull()?.id?.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                                    ?: seriesName.hashCode().toString()
                                                val progress = if (eps.isNotEmpty()) watchedCount.toFloat() / eps.size else 0f
                                                VideoCard(
                                                    title = seriesName,
                                                    subtitle = "Сериал · ${eps.size} сер. (✓ $watchedCount)",
                                                    posterUrl = seriesPoster,
                                                    posterHeight = cardPosterHeight,
                                                    posterRevision = posterRevision,
                                                    progress = progress,
                                                    highlight = watchedCount == eps.size && eps.isNotEmpty(),
                                                    nyStyle = activeStyle,
                                                    onClick = { selectedSeries = seriesName },
                                                    onChangePoster = {
                                                        posterDialogTarget = PosterTarget.Series(
                                                            seriesName = seriesName,
                                                            episodeIds = eps.map { it.id }.toSet(),
                                                            posterKeyId = keyId,
                                                            currentUrl = seriesPoster
                                                        )
                                                    }
                                                )
                                            }
                                            items(films, key = { it.id }) { film ->
                                                val filmWatched = film.id in watched
                                                VideoCard(
                                                    title = film.title,
                                                    subtitle = film.categories.joinToString(", ") + if (filmWatched) "  ✓" else "",
                                                    posterUrl = film.posterUrl,
                                                    posterHeight = cardPosterHeight,
                                                    posterRevision = posterRevision,
                                                    highlight = filmWatched,
                                                    nyStyle = activeStyle,
                                                    onClick = { selectedVideo = film },
                                                    onToggleWatched = { toggleWatched(film.id) },
                                                    onEdit = { editingItem = film },
                                                    onChangePoster = {
                                                        posterDialogTarget = PosterTarget.SingleItem(film)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (activeStyle == NewYearStyle.TREE_GARLAND || activeStyle == NewYearStyle.BLIZZARD) {
                        BottomSnowdrift(
                            deep = activeStyle == NewYearStyle.BLIZZARD,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(if (activeStyle == NewYearStyle.BLIZZARD) 32.dp else 24.dp)
                        )
                    }
                }
            }
        }

        if (showBurgerMenu) {
            MobileBurgerDialog(
                currentStyle = activeStyle,
                isSyncing = isSyncing,
                onDismiss = { showBurgerMenu = false },
                onAdd = {
                    showBurgerMenu = false
                    showAddScreen = true
                },
                onRandom = {
                    showBurgerMenu = false
                    val pool = catalog.filter { it.rutubeUrl.isNotBlank() }
                    if (pool.isNotEmpty()) selectedVideo = pool.random()
                },
                onSync = {
                    showBurgerMenu = false
                    refreshFromGitHub()
                },
                onOpenGitHub = {
                    showBurgerMenu = false
                    showSettingsDialog = true
                },
                onSelectStyle = { style ->
                    selectNewYearStyle(style)
                }
            )
        }

        posterDialogTarget?.let { target ->
            PosterChangeDialog(
                target = target,
                onDismiss = { posterDialogTarget = null },
                onPickFromDevice = {
                    activeFilePickerTarget = target
                    posterDialogTarget = null
                    existingPosterPicker.launch("image/*")
                },
                onSaveUrl = { url ->
                    posterDialogTarget = null
                    applyPosterUpdate(target, newUri = null, directUrl = url)
                }
            )
        }

        if (showSettingsDialog) {
            GitHubSettingsDialog(
                initial = ghConfig,
                onDismiss = { showSettingsDialog = false },
                onSave = { updated ->
                    ghConfig = updated
                    prefs.edit()
                        .putString("gh_owner", updated.owner.trim())
                        .putString("gh_repo", updated.repo.trim())
                        .putString("gh_path", updated.path.trim().ifBlank { "catalog.json" })
                        .putString("gh_branch", updated.branch.trim().ifBlank { "main" })
                        .putString("gh_token", updated.token.trim())
                        .apply()
                    showSettingsDialog = false
                }
            )
        }
    }
}

@Composable
private fun NewYearStyleSwitcher(
    currentStyle: NewYearStyle,
    onSelect: (NewYearStyle) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        NewYearStyle.entries.forEach { style ->
            val selected = currentStyle == style
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) Gold else Panel)
                    .border(
                        width = 1.dp,
                        color = if (selected) Gold else Gold.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable { onSelect(style) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = style.shortLabel,
                    color = if (selected) Bg else TextMain,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun MobileBurgerDialog(
    currentStyle: NewYearStyle,
    isSyncing: Boolean,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onRandom: () -> Unit,
    onSync: () -> Unit,
    onOpenGitHub: () -> Unit,
    onSelectStyle: (NewYearStyle) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Меню", color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                Text("✕", color = Muted, modifier = Modifier.clickable(onClick = onDismiss).padding(4.dp))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onAdd,
                    colors = ButtonDefaults.buttonColors(containerColor = Burgundy, contentColor = TextMain),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("+ Добавить видео", fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onRandom,
                    colors = ButtonDefaults.buttonColors(containerColor = PineGreen, contentColor = Gold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("↝ Случайный выбор", fontWeight = FontWeight.SemiBold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onSync, modifier = Modifier.weight(1f)) {
                        Text(if (isSyncing) "Синхр..." else "↻ Обновить", color = Gold, fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = onOpenGitHub, modifier = Modifier.weight(1f)) {
                        Text("GitHub", color = TextMain, fontSize = 12.sp)
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Text("Новогодний стиль", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)

                NewYearStyle.entries.forEach { style ->
                    val selected = currentStyle == style
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) PanelElevated else Color.Transparent)
                            .border(
                                1.dp,
                                if (selected) Gold.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.05f),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onSelectStyle(style) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = style.title,
                            color = if (selected) Gold else TextMain,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Text("✓", color = Gold, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть", color = Gold) }
        }
    )
}

@Composable
private fun AnimatedNewYearBackdrop(style: NewYearStyle, modifier: Modifier = Modifier) {
    if (style == NewYearStyle.NONE) return

    val infiniteTransition = rememberInfiniteTransition(label = "nyBackdrop")
    val drift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (style == NewYearStyle.BLIZZARD) 4200 else 7500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snowDrift"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAnim"
    )

    val particles = remember {
        List(28) { idx ->
            val x = ((idx * 37) % 100) / 100f
            val y0 = ((idx * 53) % 100) / 100f
            val radius = (2.5f + (idx % 4) * 1.4f)
            val speed = 0.6f + (idx % 5) * 0.22f
            Triple(x, y0, radius) to speed
        }
    }

    Canvas(modifier = modifier) {
        when (style) {
            NewYearStyle.AURORA -> {
                val auroraBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF14B8A6).copy(alpha = 0.16f * pulse),
                        Color(0xFF6366F1).copy(alpha = 0.11f * (1.35f - pulse)),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.45f
                )
                drawRect(brush = auroraBrush, size = Size(size.width, size.height * 0.45f))

                particles.take(18).forEachIndexed { i, (base, _) ->
                    val (rx, ry, r) = base
                    val cx = size.width * ((rx + sin(drift * Math.PI * 2 + i).toFloat() * 0.03f).coerceIn(0f, 1f))
                    val cy = size.height * ry
                    val alpha = (0.12f + 0.25f * sin(pulse * Math.PI + i).toFloat()).coerceIn(0.05f, 0.4f)
                    drawCircle(color = SnowWhite.copy(alpha = alpha), radius = r.dp.toPx(), center = Offset(cx, cy))
                }
            }

            NewYearStyle.GOLDEN_SPARKS -> {
                val glowBrush = Brush.radialGradient(
                    colors = listOf(
                        Gold.copy(alpha = 0.14f * pulse),
                        Burgundy.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.18f),
                    radius = size.maxDimension * 0.65f
                )
                drawRect(brush = glowBrush)

                particles.forEachIndexed { i, (base, speed) ->
                    val (rx, ry, r) = base
                    val yProg = (ry + drift * speed * 0.35f) % 1f
                    val xWobble = sin(drift * Math.PI * 2 * speed + i).toFloat() * 14.dp.toPx()
                    val cx = size.width * rx + xWobble
                    val cy = size.height * yProg
                    val sparkAlpha = (0.18f + 0.32f * cos(pulse * Math.PI + i).toFloat()).coerceIn(0.08f, 0.55f)
                    drawCircle(color = Gold.copy(alpha = sparkAlpha), radius = (r * 0.85f).dp.toPx(), center = Offset(cx, cy))
                }
            }

            NewYearStyle.TREE_GARLAND, NewYearStyle.BLIZZARD -> {
                val count = if (style == NewYearStyle.BLIZZARD) particles.size else 18
                val speedMul = if (style == NewYearStyle.BLIZZARD) 1.5f else 0.75f
                val windShift = if (style == NewYearStyle.BLIZZARD) 28.dp.toPx() else 10.dp.toPx()

                particles.take(count).forEachIndexed { i, (base, speed) ->
                    val (rx, ry, r) = base
                    val yProg = (ry + drift * speed * speedMul) % 1f
                    val xOffset = sin(drift * Math.PI * 2 + i).toFloat() * windShift
                    val cx = size.width * rx + xOffset
                    val cy = size.height * yProg
                    val flakeAlpha = if (style == NewYearStyle.BLIZZARD) 0.24f else 0.14f
                    drawCircle(color = SnowWhite.copy(alpha = flakeAlpha), radius = r.dp.toPx(), center = Offset(cx, cy))
                }
            }

            NewYearStyle.NONE -> Unit
        }
    }
}

@Composable
private fun PosterChangeDialog(
    target: PosterTarget,
    onDismiss: () -> Unit,
    onPickFromDevice: () -> Unit,
    onSaveUrl: (String) -> Unit
) {
    var urlInput by remember { mutableStateOf(target.currentUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Постер: ${target.label}",
                color = Gold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPickFromDevice,
                    colors = ButtonDefaults.buttonColors(containerColor = Burgundy, contentColor = Gold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Выбрать картинку с устройства", color = Gold, fontWeight = FontWeight.SemiBold)
                }
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Или прямая ссылка на изображение") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveUrl(urlInput) },
                enabled = urlInput.isNotBlank()
            ) {
                Text("Сохранить ссылку")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun rememberRemoteImage(url: String, revision: Int = 0): ImageBitmap? {
    var bitmap by remember(url, revision) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url, revision) {
        if (url.isBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val sep = if ('?' in url) '&' else '?'
                val finalUrl = if (revision > 0) "$url${sep}rev=$revision" else url
                val conn = (URL(finalUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                conn.inputStream.use { input ->
                    BitmapFactory.decodeStream(input)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }
    return bitmap
}

private fun compressPosterUri(context: Context, uri: Uri): ByteArray {
    val orientation = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            ExifInterface(input).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input)
    } ?: throw IllegalStateException("Не удалось прочитать выбранное изображение")

    val rotated = rotateBitmapByExif(decoded, orientation)
    if (rotated != decoded) decoded.recycle()

    val maxWidth = 640
    val scaled = if (rotated.width > maxWidth) {
        val ratio = maxWidth.toFloat() / rotated.width.toFloat()
        val newH = max(1, (rotated.height * ratio).toInt())
        Bitmap.createScaledBitmap(rotated, maxWidth, newH, true)
    } else {
        rotated
    }

    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
    if (scaled != rotated) scaled.recycle()
    rotated.recycle()
    return out.toByteArray()
}

private fun rotateBitmapByExif(bitmap: Bitmap, orientation: Int): Bitmap {
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return bitmap
    }
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

@Composable
private fun ChristmasTreeGraphic(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        drawRect(
            color = Color(0xFF5C3A21),
            topLeft = Offset(cx - w * 0.11f, h * 0.80f),
            size = Size(w * 0.22f, h * 0.18f)
        )
        val tier1 = Path().apply {
            moveTo(cx, h * 0.36f)
            lineTo(w * 0.06f, h * 0.82f)
            lineTo(w * 0.94f, h * 0.82f)
            close()
        }
        drawPath(tier1, color = Color(0xFF174525))

        val tier2 = Path().apply {
            moveTo(cx, h * 0.22f)
            lineTo(w * 0.14f, h * 0.62f)
            lineTo(w * 0.86f, h * 0.62f)
            close()
        }
        drawPath(tier2, color = Color(0xFF1F5C32))

        val tier3 = Path().apply {
            moveTo(cx, h * 0.10f)
            lineTo(w * 0.23f, h * 0.42f)
            lineTo(w * 0.77f, h * 0.42f)
            close()
        }
        drawPath(tier3, color = Color(0xFF28733F))

        drawCircle(color = Gold, radius = w * 0.10f, center = Offset(cx, h * 0.09f))
        drawCircle(color = Color(0xFFFFF3B0), radius = w * 0.05f, center = Offset(cx, h * 0.09f))
        drawCircle(color = Color(0xFFFF4D4D), radius = w * 0.06f, center = Offset(cx - w * 0.14f, h * 0.52f))
        drawCircle(color = Gold, radius = w * 0.06f, center = Offset(cx + w * 0.16f, h * 0.68f))
        drawCircle(color = Color(0xFF60A5FA), radius = w * 0.055f, center = Offset(cx - w * 0.22f, h * 0.74f))
        drawCircle(color = Color(0xFFF472B6), radius = w * 0.055f, center = Offset(cx + w * 0.10f, h * 0.36f))
    }
}

@Composable
private fun NewYearGarlandBar() {
    val bulbColors = listOf(
        Color(0xFFFF4D4D),
        Gold,
        Color(0xFF4ADE80),
        Color(0xFF60A5FA),
        Color(0xFFF472B6)
    )
    val infiniteTransition = rememberInfiniteTransition(label = "garland")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "garlandPhase"
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(18.dp)
    ) {
        val count = 20
        val step = size.width / count
        for (i in 0 until count) {
            val x = step * i + step / 2f
            val y = if (i % 2 == 0) 6.dp.toPx() else 12.dp.toPx()
            if (i > 0) {
                val prevX = step * (i - 1) + step / 2f
                val prevY = if ((i - 1) % 2 == 0) 6.dp.toPx() else 12.dp.toPx()
                drawLine(
                    color = Color(0xFF4E4246),
                    start = Offset(prevX, prevY - 3.dp.toPx()),
                    end = Offset(x, y - 3.dp.toPx()),
                    strokeWidth = 2.dp.toPx()
                )
            }
            val brightness = if (i % 2 == 0) (0.35f + 0.65f * phase) else (1f - 0.65f * phase)
            val baseColor = bulbColors[i % bulbColors.size]
            drawCircle(color = baseColor.copy(alpha = 0.25f * brightness), radius = 7.dp.toPx(), center = Offset(x, y))
            drawCircle(color = baseColor.copy(alpha = brightness), radius = 3.5.dp.toPx(), center = Offset(x, y))
        }
    }
}

@Composable
private fun BottomSnowdrift(deep: Boolean = false, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val backAlpha = if (deep) 0.9f else 0.72f
        val frontAlpha = if (deep) 0.98f else 0.88f

        val backDrift = Path().apply {
            moveTo(0f, h * 0.42f)
            quadraticTo(w * 0.18f, h * 0.05f, w * 0.38f, h * 0.36f)
            quadraticTo(w * 0.62f, h * 0.72f, w * 0.82f, h * 0.18f)
            quadraticTo(w * 0.92f, h * 0.04f, w, h * 0.30f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(backDrift, color = SnowShadow.copy(alpha = backAlpha))

        val frontDrift = Path().apply {
            moveTo(0f, h * 0.56f)
            quadraticTo(w * 0.25f, h * 0.85f, w * 0.50f, h * 0.40f)
            quadraticTo(w * 0.75f, h * 0.10f, w, h * 0.50f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(frontDrift, color = SnowWhite.copy(alpha = frontAlpha))
    }
}

@Composable
private fun CardSnowCap(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cap = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h * 0.55f)
            quadraticTo(w * 0.82f, h * 0.95f, w * 0.62f, h * 0.50f)
            quadraticTo(w * 0.42f, h * 0.15f, w * 0.22f, h * 0.68f)
            quadraticTo(w * 0.10f, h * 0.92f, 0f, h * 0.48f)
            close()
        }
        drawPath(cap, color = SnowWhite.copy(alpha = 0.92f))
    }
}

@Composable
private fun VideoCard(
    title: String,
    subtitle: String,
    posterUrl: String,
    posterHeight: androidx.compose.ui.unit.Dp = 148.dp,
    posterRevision: Int = 0,
    progress: Float? = null,
    highlight: Boolean,
    nyStyle: NewYearStyle,
    onClick: () -> Unit,
    onToggleWatched: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onChangePoster: (() -> Unit)? = null
) {
    val posterBitmap = rememberRemoteImage(posterUrl, posterRevision)
    val borderColor = when {
        highlight -> Gold.copy(alpha = 0.7f)
        nyStyle == NewYearStyle.GOLDEN_SPARKS -> Gold.copy(alpha = 0.35f)
        nyStyle == NewYearStyle.AURORA -> Color(0xFF38BDF8).copy(alpha = 0.28f)
        nyStyle == NewYearStyle.BLIZZARD -> SnowWhite.copy(alpha = 0.25f)
        else -> Color.White.copy(alpha = 0.06f)
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Panel)
            .border(
                width = 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .focusable()
    ) {
        Column(Modifier.padding(10.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(posterHeight)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Bg.copy(alpha = 0.8f)),
                contentAlignment = Alignment.Center
            ) {
                if (posterBitmap != null) {
                    Image(
                        bitmap = posterBitmap,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("▶", color = Gold, fontSize = 34.sp)
                }

                if (onToggleWatched != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (highlight) PineGreen else Bg.copy(alpha = 0.85f))
                            .border(1.dp, if (highlight) Gold else Muted.copy(alpha = 0.5f), CircleShape)
                            .clickable(onClick = onToggleWatched),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (highlight) "✓" else "○",
                            color = if (highlight) Gold else Muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    if (onEdit != null) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Bg.copy(alpha = 0.88f))
                                .border(1.dp, Gold.copy(alpha = 0.7f), CircleShape)
                                .clickable(onClick = onEdit),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✎", color = Gold, fontSize = 13.sp)
                        }
                    }
                    if (onChangePoster != null) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Bg.copy(alpha = 0.88f))
                                .border(1.dp, Gold.copy(alpha = 0.7f), CircleShape)
                                .clickable(onClick = onChangePoster),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🖼", fontSize = 12.sp)
                        }
                    }
                }
            }

            if (progress != null && progress > 0f) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = Gold,
                    trackColor = Bg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }

            Spacer(Modifier.height(7.dp))
            Text(
                title,
                color = TextMain,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                color = if (highlight) Gold else Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (nyStyle == NewYearStyle.TREE_GARLAND || nyStyle == NewYearStyle.BLIZZARD) {
            CardSnowCap(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(12.dp)
            )
        }
    }
}

@Composable
private fun VideoFormScreen(
    initialItem: VideoItem? = null,
    existingCategories: List<String>,
    existingSeries: List<String>,
    ghConfig: GitHubConfig,
    isSaving: Boolean,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSaved: (VideoItem, Uri?) -> Unit
) {
    val context = LocalContext.current
    val isEdit = initialItem != null
    var title by remember { mutableStateOf(initialItem?.title ?: "") }
    var description by remember { mutableStateOf(initialItem?.description ?: "") }
    var rutubeUrl by remember { mutableStateOf(initialItem?.rutubeUrl ?: "") }
    var posterUrl by remember { mutableStateOf(initialItem?.posterUrl ?: "") }
    var pickedPosterUri by remember { mutableStateOf<Uri?>(null) }
    var type by remember { mutableStateOf(initialItem?.type ?: "film") }
    var seriesTitle by remember { mutableStateOf(initialItem?.seriesTitle ?: existingSeries.firstOrNull() ?: "") }
    var seasonText by remember { mutableStateOf(if ((initialItem?.season ?: 0) > 0) initialItem!!.season.toString() else "1") }
    var episodeText by remember { mutableStateOf(if ((initialItem?.episode ?: 0) > 0) initialItem!!.episode.toString() else "1") }
    var customCategory by remember { mutableStateOf("") }
    var selectedCats by remember { mutableStateOf(initialItem?.categories?.toSet() ?: setOf("Фильмы")) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            pickedPosterUri = uri
        }
    }

    val pickedPreview by produceState<ImageBitmap?>(initialValue = null, key1 = pickedPosterUri) {
        value = pickedPosterUri?.let { uri ->
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        BitmapFactory.decodeStream(input)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
    }

    val allCategories = (existingCategories + listOf("С Новым Годом!")).distinct()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onBack, enabled = !isSaving) { Text("← Назад") }
                Spacer(Modifier.width(12.dp))
                Text(
                    if (isEdit) "Редактировать" else "Добавить в каталог",
                    color = Gold,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (onDelete != null) {
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        enabled = !isSaving
                    ) {
                        Text("Удалить", color = Color(0xFFFF6B6B), fontSize = 12.sp)
                    }
                }
            }
        }

        if (!ghConfig.isValid) {
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Panel)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Не заполнен токен или репозиторий GitHub.", color = Gold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onOpenSettings) { Text("Настроить") }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = type == "film",
                    onClick = { type = "film" },
                    label = { Text("Фильм / Ролик") }
                )
                FilterChip(
                    selected = type == "episode",
                    onClick = { type = "episode" },
                    label = { Text("Серия сериала") }
                )
            }
        }

        item {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Название *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (type == "episode") {
            item {
                OutlinedTextField(
                    value = seriesTitle,
                    onValueChange = { seriesTitle = it },
                    label = { Text("Название сериала *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = seasonText,
                        onValueChange = { seasonText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Сезон") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = episodeText,
                        onValueChange = { episodeText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Серия") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = rutubeUrl,
                onValueChange = { rutubeUrl = it },
                label = { Text("Ссылка на видео (RUTUBE) *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { imagePicker.launch("image/*") },
                    enabled = !isSaving
                ) {
                    Text(if (pickedPosterUri != null) "Другой постер" else "Выбрать постер с телефона", color = Gold)
                }
                if (pickedPosterUri != null) {
                    TextButton(onClick = { pickedPosterUri = null }) {
                        Text("Убрать файл", color = Muted)
                    }
                }
            }
            if (pickedPreview != null) {
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .size(width = 140.dp, height = 110.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Panel)
                ) {
                    Image(
                        bitmap = pickedPreview!!,
                        contentDescription = "Превью постера",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (pickedPosterUri == null) {
            item {
                OutlinedTextField(
                    value = posterUrl,
                    onValueChange = { posterUrl = it },
                    label = { Text("Или прямая ссылка на постер") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Описание") },
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Text("Категории:", color = TextMain, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                allCategories.forEach { cat ->
                    val checked = cat in selectedCats
                    FilterChip(
                        selected = checked,
                        onClick = {
                            selectedCats = if (checked) selectedCats - cat else selectedCats + cat
                        },
                        label = { Text(cat) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customCategory,
                    onValueChange = { customCategory = it },
                    label = { Text("Своя категория") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val c = customCategory.trim()
                    if (c.isNotEmpty()) {
                        selectedCats = selectedCats + c
                        customCategory = ""
                    }
                }) {
                    Text("+")
                }
            }
        }

        if (validationError != null) {
            item { Text(validationError!!, color = Color(0xFFFF6B6B)) }
        }

        item {
            Button(
                onClick = {
                    val finalTitle = title.trim()
                    val finalUrl = rutubeUrl.trim()
                    val finalSeries = if (type == "episode") seriesTitle.trim().ifBlank { finalTitle } else finalTitle
                    when {
                        finalTitle.isEmpty() -> validationError = "Введите название"
                        finalUrl.isEmpty() -> validationError = "Введите ссылку на видео"
                        !ghConfig.isValid -> validationError = "Сначала заполните настройки GitHub"
                        else -> {
                            validationError = null
                            val cats = if (selectedCats.isEmpty()) listOf("Фильмы") else selectedCats.toList()
                            onSaved(
                                VideoItem(
                                    id = initialItem?.id ?: "${type}-${System.currentTimeMillis()}",
                                    title = finalTitle,
                                    categories = cats,
                                    type = type,
                                    description = description.trim(),
                                    rutubeUrl = finalUrl,
                                    posterUrl = posterUrl.trim(),
                                    season = if (type == "episode") seasonText.toIntOrNull() ?: 1 else 0,
                                    episode = if (type == "episode") episodeText.toIntOrNull() ?: 1 else 0,
                                    seriesTitle = finalSeries
                                ),
                                pickedPosterUri
                            )
                        }
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = Burgundy, contentColor = Gold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isSaving) "Сохранение в GitHub..." else "Сохранить в GitHub",
                    color = Gold,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Удалить из каталога?", color = Gold) },
            text = { Text("«${initialItem?.title}» будет удалён из catalog.json в GitHub.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B1E1E))
                ) { Text("Удалить", color = SnowWhite) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun GitHubSettingsDialog(
    initial: GitHubConfig,
    onDismiss: () -> Unit,
    onSave: (GitHubConfig) -> Unit
) {
    var owner by remember { mutableStateOf(initial.owner) }
    var repo by remember { mutableStateOf(initial.repo) }
    var path by remember { mutableStateOf(initial.path) }
    var branch by remember { mutableStateOf(initial.branch) }
    var token by remember { mutableStateOf(initial.token) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройки GitHub", color = Gold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = owner, onValueChange = { owner = it }, label = { Text("Владелец (owner)") }, singleLine = true)
                OutlinedTextField(value = repo, onValueChange = { repo = it }, label = { Text("Репозиторий (repo)") }, singleLine = true)
                OutlinedTextField(value = path, onValueChange = { path = it }, label = { Text("Путь к файлу каталога") }, singleLine = true)
                OutlinedTextField(value = branch, onValueChange = { branch = it }, label = { Text("Ветка") }, singleLine = true)
                OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("Fine-grained токен (для записи)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onSave(GitHubConfig(owner, repo, path, branch, token)) }) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

private fun loadInitialCatalog(context: Context, cachedJson: String?): List<VideoItem> {
    if (!cachedJson.isNullOrBlank()) {
        runCatching { return parseCatalogJson(cachedJson) }
    }
    return runCatching {
        val raw = context.assets.open("catalog.json").bufferedReader().use { it.readText() }
        parseCatalogJson(raw)
    }.getOrDefault(emptyList())
}

private fun parseCatalogJson(raw: String): List<VideoItem> {
    val arr = JSONArray(raw)
    return (0 until arr.length()).map { i -> VideoItem.fromJson(arr.getJSONObject(i)) }
}

private fun getRemoteFileSha(cfg: GitHubConfig, filePath: String): String? {
    val apiUrl = "https://api.github.com/repos/${cfg.owner.trim()}/${cfg.repo.trim()}/contents/${filePath.trimStart('/')}"
    val getConn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        setRequestProperty("Authorization", "Bearer ${cfg.token.trim()}")
        setRequestProperty("Accept", "application/vnd.github+json")
        connectTimeout = 10000
        readTimeout = 10000
    }
    if (getConn.responseCode == 200) {
        val body = getConn.inputStream.bufferedReader().use { it.readText() }
        return JSONObject(body).optString("sha").takeIf { it.isNotBlank() }
    }
    return null
}

private fun uploadBinaryFileToGitHub(
    cfg: GitHubConfig,
    filePath: String,
    bytes: ByteArray,
    commitMessage: String
) {
    val cleanPath = filePath.trimStart('/')
    val apiUrl = "https://api.github.com/repos/${cfg.owner.trim()}/${cfg.repo.trim()}/contents/$cleanPath"
    val existingSha = getRemoteFileSha(cfg, cleanPath)
    val base64Content = Base64.encodeToString(bytes, Base64.NO_WRAP)

    val payload = JSONObject().apply {
        put("message", commitMessage)
        put("content", base64Content)
        put("branch", cfg.branch.trim().ifBlank { "main" })
        if (existingSha != null) put("sha", existingSha)
    }

    val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "PUT"
        doOutput = true
        setRequestProperty("Authorization", "Bearer ${cfg.token.trim()}")
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        connectTimeout = 12000
        readTimeout = 12000
    }
    conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

    val code = conn.responseCode
    if (code !in 200..299) {
        val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $code"
        throw IllegalStateException("GitHub poster upload: $err")
    }
}

private fun updateCatalogInGitHub(
    cfg: GitHubConfig,
    currentItems: List<VideoItem>,
    transform: (List<VideoItem>) -> List<VideoItem>
): List<VideoItem> {
    val cleanPath = cfg.path.trim().trimStart('/')
    val apiUrl = "https://api.github.com/repos/${cfg.owner.trim()}/${cfg.repo.trim()}/contents/$cleanPath"
    val getConn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        setRequestProperty("Authorization", "Bearer ${cfg.token.trim()}")
        setRequestProperty("Accept", "application/vnd.github+json")
        connectTimeout = 10000
        readTimeout = 10000
    }
    var sha: String? = null
    var remoteItems = currentItems
    if (getConn.responseCode == 200) {
        val body = getConn.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        sha = json.optString("sha").takeIf { it.isNotBlank() }
        val encodedContent = json.optString("content").replace("\n", "")
        if (encodedContent.isNotBlank()) {
            val decoded = String(Base64.decode(encodedContent, Base64.DEFAULT), Charsets.UTF_8)
            remoteItems = parseCatalogJson(decoded)
        }
    }

    val updatedList = transform(remoteItems)
    val updatedJson = JSONArray(updatedList.map { it.toJson() }).toString(2)
    val base64Content = Base64.encodeToString(updatedJson.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

    val putPayload = JSONObject().apply {
        put("message", "Update catalog.json")
        put("content", base64Content)
        put("branch", cfg.branch.trim().ifBlank { "main" })
        if (sha != null) put("sha", sha)
    }

    val putConn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "PUT"
        doOutput = true
        setRequestProperty("Authorization", "Bearer ${cfg.token.trim()}")
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        connectTimeout = 10000
        readTimeout = 10000
    }
    putConn.outputStream.use { it.write(putPayload.toString().toByteArray(Charsets.UTF_8)) }

    val code = putConn.responseCode
    if (code !in 200..299) {
        val err = putConn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $code"
        throw IllegalStateException("GitHub API: $err")
    }
    return updatedList
}

@Composable
fun PlayerScreen(
    item: VideoItem,
    isWatched: Boolean,
    nextEpisode: VideoItem? = null,
    onNextEpisode: (VideoItem) -> Unit = {},
    onBack: () -> Unit,
    onToggleWatched: () -> Unit
) {
    val context = LocalContext.current
    var reloadKey by remember(item.id, item.rutubeUrl) { mutableIntStateOf(0) }
    var adblockEnabled by remember { mutableStateOf(true) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    fun exitFullscreen() {
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        customFullscreenView = null
    }

    DisposableEffect(customFullscreenView) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (customFullscreenView != null) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    BackHandler(enabled = customFullscreenView != null) {
        exitFullscreen()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onBack,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) { Text("← Назад", softWrap = false, fontSize = 13.sp) }

                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        color = TextMain,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.type == "episode") {
                        Text(
                            "${item.seriesTitle} · Сезон ${item.season}, Серия ${item.episode}",
                            color = Gold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (item.description.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(item.description, color = Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }

            Spacer(Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Button(
                    onClick = onToggleWatched,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isWatched) PineGreen else Burgundy,
                        contentColor = Gold
                    )
                ) {
                    Text(
                        if (isWatched) "✓ Просмотрено" else "Отметить просмотренным",
                        softWrap = false,
                        fontSize = 13.sp
                    )
                }

                if (nextEpisode != null) {
                    Button(
                        onClick = { onNextEpisode(nextEpisode) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PanelElevated, contentColor = Gold)
                    ) {
                        Text(
                            "Следующая серия (С${nextEpisode.season}·${nextEpisode.episode}) →",
                            softWrap = false,
                            fontSize = 13.sp
                        )
                    }
                }

                Button(
                    onClick = {
                        adblockEnabled = !adblockEnabled
                        reloadKey++
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (adblockEnabled) PineGreen else Panel,
                        contentColor = if (adblockEnabled) Gold else Muted
                    )
                ) {
                    Text(
                        if (adblockEnabled) "AdBlock: ВКЛ" else "AdBlock: ВЫКЛ",
                        softWrap = false,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedButton(
                    onClick = { reloadKey++ },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("↻ Перезагрузить", color = Gold, softWrap = false, fontSize = 13.sp)
                }

                if (item.rutubeUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(item.rutubeUrl.trim()))
                                context.startActivity(intent)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Открыть в браузере", color = TextMain, softWrap = false, fontSize = 13.sp)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            if (item.rutubeUrl.isBlank()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Добавьте ссылку в каталоге", color = Gold)
                }
            } else {
                RutubeWebPlayer(
                    url = item.rutubeUrl,
                    adblockEnabled = adblockEnabled,
                    reloadKey = reloadKey,
                    onShowCustomView = { view, callback ->
                        customViewCallback?.onCustomViewHidden()
                        customFullscreenView = view
                        customViewCallback = callback
                    },
                    onHideCustomView = {
                        customFullscreenView = null
                        customViewCallback = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }

        if (customFullscreenView != null) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                update = { container ->
                    container.removeAllViews()
                    val v = customFullscreenView
                    if (v != null) {
                        (v.parent as? ViewGroup)?.removeView(v)
                        container.addView(
                            v,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RutubeWebPlayer(
    url: String,
    adblockEnabled: Boolean = true,
    reloadKey: Int = 0,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback?) -> Unit = { _, _ -> },
    onHideCustomView: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val embed = remember(url) { toRutubeEmbed(url) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> webViewRef?.onPause()
                Lifecycle.Event.ON_RESUME -> webViewRef?.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier.clip(RoundedCornerShape(8.dp)),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(android.graphics.Color.rgb(16, 9, 12))
                isFocusable = true
                isFocusableInTouchMode = true
                requestFocus(View.FOCUS_DOWN)

                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val block = view?.tag as? Boolean ?: adblockEnabled
                        if (block && isAdRequest(request?.url)) {
                            return emptyBlockedResponse()
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val block = view?.tag as? Boolean ?: adblockEnabled
                        if (block && isAdRequest(request?.url)) {
                            return true
                        }
                        val host = request?.url?.host ?: return true
                        return !(host == "rutube.ru" || host.endsWith(".rutube.ru") ||
                            host == "yandex.ru" || host.endsWith(".yandex.ru") ||
                            host == "rutube.video" || host.endsWith(".rutube.video"))
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        if (view != null) {
                            onShowCustomView(view, callback)
                        }
                    }

                    override fun onHideCustomView() {
                        onHideCustomView()
                    }
                }
                webViewRef = this
            }
        },
        update = { webView ->
            webView.tag = adblockEnabled
            val loadSignature = "$embed|$reloadKey|$adblockEnabled"
            if (webView.getTag(R.id.player_load_sig_tag) != loadSignature) {
                webView.setTag(R.id.player_load_sig_tag, loadSignature)
                if (embed == null) {
                    webView.loadDataWithBaseURL(
                        "https://rutube.ru",
                        "<html><body style='background:#10090c;color:#f7ede8;font:20px sans-serif;padding:24px'>Некорректная ссылка RUTUBE</body></html>",
                        "text/html",
                        "UTF-8",
                        null
                    )
                } else {
                    val extraHeaders = mapOf("Referer" to "https://rutube.ru/")
                    webView.loadUrl(embed, extraHeaders)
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
