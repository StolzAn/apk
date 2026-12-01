package com.mycinema

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Base64
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

private val Bg = Color(0xFF10090C)
private val Panel = Color(0xFF211116)
private val Burgundy = Color(0xFF741D32)
private val Gold = Color(0xFFE0AE68)
private val PineGreen = Color(0xFF1E4D2B)
private val SnowWhite = Color(0xFFF3F7FA)
private val SnowShadow = Color(0xFFD5E2EC)
private val TextMain = Color(0xFFF7EDE8)
private val Muted = Color(0xFFB9A5A5)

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
    val owner: String = "",
    val repo: String = "",
    val path: String = "catalog.json",
    val branch: String = "main",
    val token: String = ""
) {
    val isValid: Boolean
        get() = owner.isNotBlank() && repo.isNotBlank() && path.isNotBlank() && token.isNotBlank()

    val rawUrl: String
        get() = "https://raw.githubusercontent.com/$owner/$repo/$branch/$path"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(16, 9, 12)
        window.navigationBarColor = android.graphics.Color.rgb(16, 9, 12)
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

    var ghConfig by remember {
        mutableStateOf(
            GitHubConfig(
                owner = prefs.getString("gh_owner", "") ?: "",
                repo = prefs.getString("gh_repo", "") ?: "",
                path = prefs.getString("gh_path", "catalog.json") ?: "catalog.json",
                branch = prefs.getString("gh_branch", "main") ?: "main",
                token = prefs.getString("gh_token", "") ?: ""
            )
        )
    }

    var catalog by remember {
        mutableStateOf(loadInitialCatalog(context, prefs.getString("cached_catalog", null)))
    }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isSyncing by remember { mutableStateOf(false) }

    var selectedCategory by remember { mutableStateOf("Главная") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedSeries by remember { mutableStateOf<String?>(null) }
    var selectedVideo by remember { mutableStateOf<VideoItem?>(null) }
    var showAddScreen by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var watched by remember {
        mutableStateOf(prefs.getStringSet("watched", emptySet())?.toSet() ?: emptySet())
    }

    val newYearActive = remember { isNewYearPeriod() }
    val baseCategories = listOf("Главная", "Мультфильмы", "Мультсериалы", "Фильмы")
    val categories = remember(newYearActive) {
        if (newYearActive) listOf("Главная", "С Новым Годом!") + baseCategories.drop(1)
        else baseCategories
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
                    val url = URL("${ghConfig.rawUrl}?t=${System.currentTimeMillis()}")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 8000
                    }
                    conn.inputStream.bufferedReader().use { it.readText() }
                }
                val parsed = parseCatalogJson(jsonText)
                catalog = parsed
                prefs.edit().putString("cached_catalog", jsonText).apply()
                statusMessage = "Каталог обновлён (${parsed.size})"
            } catch (e: Exception) {
                statusMessage = "Ошибка загрузки: ${e.localizedMessage ?: "нет сети"}"
            } finally {
                isSyncing = false
            }
        }
    }

    LaunchedEffect(ghConfig.owner, ghConfig.repo) {
        if (ghConfig.owner.isNotBlank() && ghConfig.repo.isNotBlank()) {
            refreshFromGitHub()
        }
    }

    BackHandler(enabled = selectedVideo != null || selectedSeries != null || showAddScreen) {
        when {
            selectedVideo != null -> selectedVideo = null
            selectedSeries != null -> selectedSeries = null
            showAddScreen -> showAddScreen = false
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Bg,
            surface = Panel,
            primary = Gold,
            secondary = if (newYearActive) PineGreen else Burgundy,
            onBackground = TextMain,
            onSurface = TextMain
        )
    ) {
        when {
            selectedVideo != null -> {
                PlayerScreen(
                    item = selectedVideo!!,
                    onBack = { selectedVideo = null },
                    onWatched = {
                        watched = watched + selectedVideo!!.id
                        prefs.edit().putStringSet("watched", watched).apply()
                    }
                )
            }

            showAddScreen -> {
                AddVideoScreen(
                    existingCategories = (baseCategories.drop(1) + catalog.flatMap { it.categories }).distinct(),
                    existingSeries = catalog.filter { it.type == "episode" }.map { it.seriesTitle }.distinct(),
                    ghConfig = ghConfig,
                    onOpenSettings = { showSettingsDialog = true },
                    onBack = { showAddScreen = false },
                    onSaved = { newItem ->
                        scope.launch {
                            isSyncing = true
                            try {
                                val updatedList = withContext(Dispatchers.IO) {
                                    pushNewItemToGitHub(ghConfig, catalog, newItem)
                                }
                                catalog = updatedList
                                val serialized = JSONArray(updatedList.map { it.toJson() }).toString()
                                prefs.edit().putString("cached_catalog", serialized).apply()
                                statusMessage = "Добавлено в GitHub: ${newItem.title}"
                                showAddScreen = false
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
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Bg)
                ) {
                    // Фоновые снежинки на весь экран
                    if (newYearActive) {
                        SnowflakesBackground(modifier = Modifier.fillMaxSize())
                    }

                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(
                                start = 28.dp,
                                end = 28.dp,
                                top = 14.dp,
                                bottom = if (newYearActive) 34.dp else 18.dp
                            )
                    ) {
                        if (newYearActive) {
                            NewYearGarlandBar()
                            Spacer(Modifier.height(6.dp))
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (newYearActive) {
                                ChristmasTreeGraphic(
                                    modifier = Modifier
                                        .size(width = 34.dp, height = 42.dp)
                                        .padding(end = 8.dp)
                                )
                            }
                            Text("MY", color = Gold, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(" CINEMA", color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)

                            Spacer(Modifier.width(16.dp))
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                placeholder = { Text("Поиск...", color = Muted, fontSize = 14.sp) },
                                modifier = Modifier.width(220.dp)
                            )

                            Spacer(Modifier.weight(1f))

                            Button(
                                onClick = { showAddScreen = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Burgundy)
                            ) {
                                Text("+ Добавить")
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(onClick = { refreshFromGitHub() }) {
                                Text(if (isSyncing) "..." else "↻", color = Gold)
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(onClick = { showSettingsDialog = true }) {
                                Text("GitHub", color = TextMain)
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val pool = catalog.filter { it.rutubeUrl.isNotBlank() }
                                    if (pool.isNotEmpty()) selectedVideo = pool.random()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (newYearActive) PineGreen else Burgundy
                                )
                            ) {
                                Text("↝ Случайно")
                            }
                        }

                        if (statusMessage != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(statusMessage!!, color = Gold, fontSize = 13.sp)
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            categories.forEach { category ->
                                val active = selectedCategory == category && selectedSeries == null
                                val isNYTab = category == "С Новым Годом!"
                                Button(
                                    onClick = {
                                        selectedSeries = null
                                        selectedCategory = category
                                    },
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
                                    Text(if (isNYTab) "❄ $category" else category)
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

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

                        if (selectedSeries != null) {
                            val episodes = filtered
                                .filter { it.type == "episode" && it.seriesTitle == selectedSeries }
                                .sortedWith(compareBy({ it.season }, { it.episode }))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Button(onClick = { selectedSeries = null }) { Text("← К каталогу") }
                                Spacer(Modifier.width(12.dp))
                                Text(selectedSeries!!, color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(12.dp))
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(210.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(episodes) { ep ->
                                    VideoCard(
                                        title = ep.title.ifBlank { "Серия ${ep.episode}" },
                                        subtitle = "Сезон ${ep.season} · Серия ${ep.episode}" +
                                            if (ep.id in watched) "  ✓" else "",
                                        highlight = ep.id in watched,
                                        newYearMode = newYearActive,
                                        onClick = { selectedVideo = ep }
                                    )
                                }
                            }
                        } else {
                            val films = filtered.filter { it.type != "episode" }
                            val seriesGroups = filtered.filter { it.type == "episode" }
                                .groupBy { it.seriesTitle }

                            Text(
                                text = if (selectedCategory == "С Новым Годом!") "❄ С Новым Годом!" else selectedCategory,
                                color = if (selectedCategory == "С Новым Годом!") Gold else TextMain,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(10.dp))

                            if (films.isEmpty() && seriesGroups.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Ничего не найдено. Нажмите «+ Добавить» для пополнения каталога.", color = Muted)
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(210.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(seriesGroups.keys.toList()) { seriesName ->
                                        val eps = seriesGroups[seriesName].orEmpty()
                                        val watchedCount = eps.count { it.id in watched }
                                        VideoCard(
                                            title = seriesName,
                                            subtitle = "Сериал · ${eps.size} сер. (просмотрено $watchedCount)",
                                            highlight = watchedCount == eps.size && eps.isNotEmpty(),
                                            newYearMode = newYearActive,
                                            onClick = { selectedSeries = seriesName }
                                        )
                                    }
                                    items(films) { film ->
                                        VideoCard(
                                            title = film.title,
                                            subtitle = film.categories.joinToString(", ") +
                                                if (film.id in watched) "  ✓" else "",
                                            highlight = film.id in watched,
                                            newYearMode = newYearActive,
                                            onClick = { selectedVideo = film }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Нижний сугроб по краю экрана
                    if (newYearActive) {
                        BottomSnowdrift(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(34.dp)
                        )
                    }
                }
            }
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

/**
 * Векторная ёлочка на Canvas со звездой и шариками
 */
@Composable
private fun ChristmasTreeGraphic(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // Ствол
        drawRect(
            color = Color(0xFF5C3A21),
            topLeft = Offset(cx - w * 0.11f, h * 0.80f),
            size = androidx.compose.ui.geometry.Size(w * 0.22f, h * 0.18f)
        )

        // Нижний ярус хвои
        val tier1 = Path().apply {
            moveTo(cx, h * 0.36f)
            lineTo(w * 0.06f, h * 0.82f)
            lineTo(w * 0.94f, h * 0.82f)
            close()
        }
        drawPath(tier1, color = Color(0xFF174525))

        // Средний ярус хвои
        val tier2 = Path().apply {
            moveTo(cx, h * 0.22f)
            lineTo(w * 0.14f, h * 0.62f)
            lineTo(w * 0.86f, h * 0.62f)
            close()
        }
        drawPath(tier2, color = Color(0xFF1F5C32))

        // Верхний ярус хвои
        val tier3 = Path().apply {
            moveTo(cx, h * 0.10f)
            lineTo(w * 0.23f, h * 0.42f)
            lineTo(w * 0.77f, h * 0.42f)
            close()
        }
        drawPath(tier3, color = Color(0xFF28733F))

        // Звезда на макушке
        drawCircle(color = Gold, radius = w * 0.10f, center = Offset(cx, h * 0.09f))
        drawCircle(color = Color(0xFFFFF3B0), radius = w * 0.05f, center = Offset(cx, h * 0.09f))

        // Ёлочные шарики
        drawCircle(color = Color(0xFFFF4D4D), radius = w * 0.06f, center = Offset(cx - w * 0.14f, h * 0.52f))
        drawCircle(color = Gold, radius = w * 0.06f, center = Offset(cx + w * 0.16f, h * 0.68f))
        drawCircle(color = Color(0xFF60A5FA), radius = w * 0.055f, center = Offset(cx - w * 0.22f, h * 0.74f))
        drawCircle(color = Color(0xFFF472B6), radius = w * 0.055f, center = Offset(cx + w * 0.10f, h * 0.36f))
    }
}

/**
 * Мерцающая гирлянда вверху экрана
 */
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
            animation = tween(durationMillis = 1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "garlandPhase"
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
    ) {
        val count = 20
        val step = size.width / count
        for (i in 0 until count) {
            val x = step * i + step / 2f
            val y = if (i % 2 == 0) 9.dp.toPx() else 15.dp.toPx()
            if (i > 0) {
                val prevX = step * (i - 1) + step / 2f
                val prevY = if ((i - 1) % 2 == 0) 9.dp.toPx() else 15.dp.toPx()
                drawLine(
                    color = Color(0xFF4E4246),
                    start = Offset(prevX, prevY - 4.dp.toPx()),
                    end = Offset(x, y - 4.dp.toPx()),
                    strokeWidth = 2.dp.toPx()
                )
            }
            val isEven = i % 2 == 0
            val brightness = if (isEven) (0.35f + 0.65f * phase) else (1f - 0.65f * phase)
            val baseColor = bulbColors[i % bulbColors.size]

            // Ореол свечения
            drawCircle(
                color = baseColor.copy(alpha = 0.25f * brightness),
                radius = 9.dp.toPx(),
                center = Offset(x, y)
            )
            // Сама лампочка
            drawCircle(
                color = baseColor.copy(alpha = brightness),
                radius = 4.5.dp.toPx(),
                center = Offset(x, y)
            )
        }
    }
}

/**
 * Кристаллические снежинки на фоне
 */
@Composable
private fun SnowflakesBackground(modifier: Modifier = Modifier) {
    val flakes = remember {
        listOf(
            Triple(0.06f, 0.14f, 11f),
            Triple(0.18f, 0.34f, 8f),
            Triple(0.28f, 0.18f, 13f),
            Triple(0.42f, 0.28f, 9f),
            Triple(0.55f, 0.15f, 12f),
            Triple(0.68f, 0.36f, 10f),
            Triple(0.81f, 0.20f, 14f),
            Triple(0.92f, 0.32f, 9f),
            Triple(0.11f, 0.62f, 12f),
            Triple(0.25f, 0.76f, 9f),
            Triple(0.39f, 0.58f, 11f),
            Triple(0.52f, 0.72f, 8f),
            Triple(0.66f, 0.60f, 13f),
            Triple(0.79f, 0.78f, 10f),
            Triple(0.90f, 0.64f, 12f)
        )
    }

    Canvas(modifier = modifier) {
        val flakeColor = SnowWhite.copy(alpha = 0.14f)
        flakes.forEach { (rx, ry, radiusDp) ->
            val cx = size.width * rx
            val cy = size.height * ry
            val r = radiusDp.dp.toPx()

            for (arm in 0 until 3) {
                val angle = Math.toRadians((arm * 60).toDouble())
                val dx = (cos(angle) * r).toFloat()
                val dy = (sin(angle) * r).toFloat()
                drawLine(
                    color = flakeColor,
                    start = Offset(cx - dx, cy - dy),
                    end = Offset(cx + dx, cy + dy),
                    strokeWidth = 1.5.dp.toPx()
                )
            }
        }
    }
}

/**
 * Волнистый сугроб вдоль нижнего края экрана
 */
@Composable
private fun BottomSnowdrift(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val backDrift = Path().apply {
            moveTo(0f, h * 0.45f)
            quadraticTo(w * 0.18f, h * 0.05f, w * 0.38f, h * 0.38f)
            quadraticTo(w * 0.62f, h * 0.72f, w * 0.82f, h * 0.20f)
            quadraticTo(w * 0.92f, h * 0.05f, w, h * 0.32f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(backDrift, color = SnowShadow.copy(alpha = 0.75f))

        val frontDrift = Path().apply {
            moveTo(0f, h * 0.58f)
            quadraticTo(w * 0.25f, h * 0.85f, w * 0.50f, h * 0.42f)
            quadraticTo(w * 0.75f, h * 0.12f, w, h * 0.52f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(frontDrift, color = SnowWhite.copy(alpha = 0.92f))
    }
}

/**
 * Снежная шапочка (сугроб) сверху на карточке
 */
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
    highlight: Boolean,
    newYearMode: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Panel)
            .border(
                width = 1.dp,
                color = if (highlight) Gold.copy(alpha = 0.6f) else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .focusable()
    ) {
        Column(Modifier.padding(14.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    .background(Burgundy),
                contentAlignment = Alignment.Center
            ) {
                Text("▶", color = Gold, fontSize = 36.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(title, color = TextMain, fontWeight = FontWeight.Bold, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = if (highlight) Gold else Muted, fontSize = 12.sp)
        }

        if (newYearMode) {
            CardSnowCap(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(14.dp)
            )
        }
    }
}

@Composable
private fun AddVideoScreen(
    existingCategories: List<String>,
    existingSeries: List<String>,
    ghConfig: GitHubConfig,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    onSaved: (VideoItem) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var rutubeUrl by remember { mutableStateOf("") }
    var posterUrl by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("film") }
    var seriesTitle by remember { mutableStateOf(existingSeries.firstOrNull() ?: "") }
    var seasonText by remember { mutableStateOf("1") }
    var episodeText by remember { mutableStateOf("1") }
    var customCategory by remember { mutableStateOf("") }
    var selectedCats by remember { mutableStateOf(setOf("Фильмы")) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val allCategories = (existingCategories + listOf("С Новым Годом!")).distinct()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onBack) { Text("← Назад") }
                Spacer(Modifier.width(14.dp))
                Text("Добавить видео в GitHub", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (!ghConfig.isValid) {
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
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
                label = { Text("Ссылка RUTUBE *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            OutlinedTextField(
                value = posterUrl,
                onValueChange = { posterUrl = it },
                label = { Text("Ссылка на постер (опционально)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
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
                                    id = "${type}-${System.currentTimeMillis()}",
                                    title = finalTitle,
                                    categories = cats,
                                    type = type,
                                    description = description.trim(),
                                    rutubeUrl = finalUrl,
                                    posterUrl = posterUrl.trim(),
                                    season = if (type == "episode") seasonText.toIntOrNull() ?: 1 else 0,
                                    episode = if (type == "episode") episodeText.toIntOrNull() ?: 1 else 0,
                                    seriesTitle = finalSeries
                                )
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Burgundy),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Сохранить в GitHub", color = Gold, fontWeight = FontWeight.Bold)
            }
        }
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
                OutlinedTextField(value = path, onValueChange = { path = it }, label = { Text("Путь к файлу") }, singleLine = true)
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

private fun loadInitialCatalog(context: android.content.Context, cachedJson: String?): List<VideoItem> {
    if (!cachedJson.isNullOrBlank()) {
        runCatching { return parseCatalogJson(cachedJson) }
    }
    val raw = context.assets.open("catalog.json").bufferedReader().use { it.readText() }
    return parseCatalogJson(raw)
}

private fun parseCatalogJson(raw: String): List<VideoItem> {
    val arr = JSONArray(raw)
    return (0 until arr.length()).map { i -> VideoItem.fromJson(arr.getJSONObject(i)) }
}

private fun pushNewItemToGitHub(
    cfg: GitHubConfig,
    currentItems: List<VideoItem>,
    newItem: VideoItem
): List<VideoItem> {
    val apiUrl = "https://api.github.com/repos/${cfg.owner.trim()}/${cfg.repo.trim()}/contents/${cfg.path.trim()}"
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

    val updatedList = remoteItems + newItem
    val updatedJson = JSONArray(updatedList.map { it.toJson() }).toString(2)
    val base64Content = Base64.encodeToString(updatedJson.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

    val putPayload = JSONObject().apply {
        put("message", "Add ${newItem.title}")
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
fun PlayerScreen(item: VideoItem, onBack: () -> Unit, onWatched: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onBack) { Text("← Назад") }
            Spacer(Modifier.width(18.dp))
            Text(item.title, color = TextMain, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        }
        if (item.description.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(item.description, color = Muted, fontSize = 14.sp)
        }
        Spacer(Modifier.height(8.dp))
        if (item.type == "episode") {
            Button(
                onClick = onWatched,
                colors = ButtonDefaults.buttonColors(containerColor = Burgundy)
            ) {
                Text("Отметить серию просмотренной", color = Gold)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (item.rutubeUrl.isBlank()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Добавьте RUTUBE-ссылку в каталоге", color = Gold)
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
        modifier = Modifier
            .fillMaxWidth()
            .height(400.dp),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val host = request?.url?.host ?: return true
                        return !(host == "rutube.ru" || host.endsWith(".rutube.ru") ||
                            host == "yandex.ru" || host.endsWith(".yandex.ru"))
                    }
                }
                webChromeClient = WebChromeClient()
                val embed = toRutubeEmbed(url)
                if (embed == null) {
                    loadData(
                        "<html><body style='background:#10090c;color:white;font:24px sans-serif'>Некорректная ссылка RUTUBE</body></html>",
                        "text/html",
                        "UTF-8"
                    )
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
