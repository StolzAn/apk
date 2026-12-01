package com.mycinema

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class NyTheme(val title: String, val glyph: String, val isFestive: Boolean) {
    SNOWFALL("Снегопад", "❄", true),
    AURORA("Северное сияние", "✦", true),
    CLASSIC("Классика", "🎬", false)
}

private val NyGold = Color(0xFFE0AE68)
private val NySnow = Color(0xFFF3F7FA)
private val NySnowShadow = Color(0xFFD5E2EC)

@Composable
internal fun rememberAnimTime(maxFps: Int = 30): State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        val minStep = 1f / maxFps
        while (true) {
            withFrameNanos { now ->
                val s = (now - start) / 1_000_000_000f
                if (s - time.floatValue >= minStep) time.floatValue = s
            }
        }
    }
    return time
}

private class Flake(
    val x: Float,
    val y0: Float,
    val size: Float,
    val speed: Float,
    val sway: Float,
    val phase: Float
)

private fun makeFlakes(
    n: Int,
    seed: Int,
    sizeMin: Float,
    sizeMax: Float,
    speedMin: Float,
    speedMax: Float
): List<Flake> {
    val r = Random(seed)
    return List(n) {
        Flake(
            x = r.nextFloat(),
            y0 = r.nextFloat(),
            size = sizeMin + r.nextFloat() * (sizeMax - sizeMin),
            speed = speedMin + r.nextFloat() * (speedMax - speedMin),
            sway = 8f + r.nextFloat() * 26f,
            phase = r.nextFloat() * 6.28f
        )
    }
}

private fun DrawScope.drawFlakes(flakes: List<Flake>, t: Float, color: Color) {
    val w = size.width
    val h = size.height
    val pad = 12.dp.toPx()
    for (f in flakes) {
        val prog = (f.y0 + t * f.speed) % 1f
        val y = prog * (h + pad * 2) - pad
        val x = f.x * w + sin(t * 0.8f + f.phase) * f.sway.dp.toPx()
        drawCircle(color, f.size.dp.toPx(), Offset(x, y))
    }
}

private class Star(val x: Float, val y: Float, val r: Float, val phase: Float, val rate: Float)

private fun makeStars(n: Int, seed: Int, yMax: Float): List<Star> {
    val r = Random(seed)
    return List(n) {
        Star(
            x = r.nextFloat(),
            y = r.nextFloat() * yMax,
            r = 0.6f + r.nextFloat() * 1.3f,
            phase = r.nextFloat() * 6.28f,
            rate = 0.8f + r.nextFloat() * 2.2f
        )
    }
}

private fun DrawScope.drawStars(stars: List<Star>, t: Float, maxAlpha: Float = 0.9f) {
    val w = size.width
    val h = size.height
    for (s in stars) {
        val a = (0.2f + 0.8f * (0.5f + 0.5f * sin(t * s.rate + s.phase))) * maxAlpha
        drawCircle(Color.White.copy(alpha = a), s.r.dp.toPx(), Offset(s.x * w, s.y * h))
    }
}

private fun DrawScope.drawHills(back: Color, front: Color) {
    val w = size.width
    val h = size.height
    val base = h - 18.dp.toPx()
    val p1 = Path().apply {
        moveTo(0f, base + 8.dp.toPx())
        quadraticTo(w * 0.20f, base - 10.dp.toPx(), w * 0.42f, base + 4.dp.toPx())
        quadraticTo(w * 0.68f, base + 16.dp.toPx(), w * 0.88f, base - 4.dp.toPx())
        quadraticTo(w * 0.95f, base - 10.dp.toPx(), w, base + 2.dp.toPx())
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(p1, back)
    val p2 = Path().apply {
        moveTo(0f, base + 14.dp.toPx())
        quadraticTo(w * 0.28f, base + 24.dp.toPx(), w * 0.52f, base + 8.dp.toPx())
        quadraticTo(w * 0.78f, base - 6.dp.toPx(), w, base + 12.dp.toPx())
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(p2, front)
}

@Composable
internal fun NyBackground(theme: NyTheme, modifier: Modifier = Modifier) {
    when (theme) {
        NyTheme.SNOWFALL -> SnowfallBackground(modifier)
        NyTheme.AURORA -> AuroraBackground(modifier)
        NyTheme.CLASSIC -> Unit
    }
}

@Composable
internal fun NyCardDecor(theme: NyTheme, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (theme) {
            NyTheme.SNOWFALL -> {
                val cap = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h * 0.55f)
                    quadraticTo(w * 0.82f, h * 0.95f, w * 0.62f, h * 0.50f)
                    quadraticTo(w * 0.42f, h * 0.15f, w * 0.22f, h * 0.68f)
                    quadraticTo(w * 0.10f, h * 0.92f, 0f, h * 0.48f)
                    close()
                }
                drawPath(cap, NySnow.copy(alpha = 0.92f))
            }
            NyTheme.AURORA -> drawRect(
                Brush.horizontalGradient(listOf(Color(0xFF2EE6A6), Color(0xFF38B6FF), Color(0xFFB36BFF))),
                size = Size(w, 3.dp.toPx()),
                alpha = 0.85f
            )
            NyTheme.CLASSIC -> Unit
        }
    }
}

@Composable
private fun AuroraBackground(modifier: Modifier) {
    val time = rememberAnimTime()
    val stars = remember { makeStars(70, 11, 0.55f) }
    val flakes = remember { makeFlakes(30, 5, 1.0f, 2.2f, 0.025f, 0.06f) }
    Canvas(modifier = modifier) {
        val t = time.value
        drawRect(Brush.verticalGradient(listOf(Color(0xFF040F1F), Color(0xFF0A1D2E), Color(0xFF10090C))))
        drawStars(stars, t)
        drawAurora(t)
        drawShootingStar(t)
        drawHills(NySnowShadow.copy(alpha = 0.55f), NySnow.copy(alpha = 0.9f))
        drawFlakes(flakes, t, NySnow.copy(alpha = 0.55f))
    }
}

private fun DrawScope.drawAurora(t: Float) {
    val w = size.width
    val h = size.height
    val bands = listOf(
        Triple(0.20f, Color(0xFF2EE6A6), 0.0f),
        Triple(0.30f, Color(0xFF38B6FF), 1.9f),
        Triple(0.25f, Color(0xFFB36BFF), 3.4f)
    )
    val steps = 32
    val ys = FloatArray(steps + 1)
    for ((idx, b) in bands.withIndex()) {
        val baseY = h * b.first
        val amp = h * (0.045f + 0.012f * idx)
        val curtain = h * 0.20f
        for (i in 0..steps) {
            val fx = i / steps.toFloat()
            ys[i] = baseY +
                sin(fx * 5.2f + t * (0.30f + 0.08f * idx) + b.third) * amp +
                sin(fx * 11f - t * 0.55f + b.third) * amp * 0.35f
        }
        val path = Path().apply {
            moveTo(0f, ys[0] - curtain)
            for (i in 1..steps) lineTo(w * i / steps, ys[i] - curtain)
            for (i in steps downTo 0) lineTo(w * i / steps, ys[i])
            close()
        }
        val pulse = 0.30f + 0.10f * sin(t * 0.7f + b.third)
        drawPath(
            path,
            Brush.verticalGradient(
                listOf(b.second.copy(alpha = 0f), b.second.copy(alpha = pulse)),
                startY = baseY - curtain - amp,
                endY = baseY + amp
            )
        )
    }
}

private fun DrawScope.drawShootingStar(t: Float) {
    val p = (t % 11f) / 1.2f
    if (p in 0f..1f) {
        val head = Offset(size.width * (0.85f - 0.35f * p), size.height * (0.06f + 0.22f * p))
        val tail = Offset(head.x + 70.dp.toPx(), head.y - 30.dp.toPx())
        drawLine(Color.White.copy(alpha = (1f - p) * 0.9f), tail, head, 2.dp.toPx())
        drawCircle(Color.White.copy(alpha = 1f - p), 2.5.dp.toPx(), head)
    }
}

private class Pine(val x: Float, val hDp: Float, val phase: Float)

private fun makePines(n: Int, seed: Int): List<Pine> {
    val r = Random(seed)
    return List(n) { i ->
        Pine(
            x = (i + 0.2f + r.nextFloat() * 0.6f) / n,
            hDp = 22f + r.nextFloat() * 14f,
            phase = r.nextFloat() * 6.28f
        )
    }
}

private val PineLights = listOf(
    Color(0xFFFF4D4D),
    NyGold,
    Color(0xFF60A5FA),
    Color(0xFF4ADE80)
)

private fun DrawScope.drawPines(pines: List<Pine>, t: Float) {
    val w = size.width
    val ground = size.height - 10.dp.toPx()
    for ((i, p) in pines.withIndex()) {
        val cx = p.x * w
        val ph = p.hDp.dp.toPx()
        for (k in 0..2) {
            val topY = ground - ph + k * ph * 0.24f
            val botY = topY + ph * 0.42f
            val halfW = ph * (0.20f + 0.10f * k)
            val tri = Path().apply {
                moveTo(cx, topY)
                lineTo(cx - halfW, botY)
                lineTo(cx + halfW, botY)
                close()
            }
            drawPath(tri, Color(0xFF0E2A1C))
            val blink = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 2.2f + p.phase + k * 1.3f))
            drawCircle(
                PineLights[(i + k) % PineLights.size].copy(alpha = blink),
                1.8.dp.toPx(),
                Offset(cx + (k - 1) * halfW * 0.45f, botY - 3.dp.toPx())
            )
        }
    }
}

@Composable
private fun SnowfallBackground(modifier: Modifier) {
    val time = rememberAnimTime()
    val far = remember { makeFlakes(30, 1, 0.8f, 1.4f, 0.02f, 0.035f) }
    val mid = remember { makeFlakes(22, 2, 1.5f, 2.6f, 0.04f, 0.07f) }
    val near = remember { makeFlakes(12, 3, 2.8f, 4.5f, 0.07f, 0.12f) }
    val pines = remember { makePines(18, 9) }
    Canvas(modifier = modifier) {
        val t = time.value
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0B1730), Color(0xFF16263F), Color(0xFF10090C))))
        drawFlakes(far, t, NySnow.copy(alpha = 0.30f))
        drawPines(pines, t)
        drawHills(NySnowShadow.copy(alpha = 0.8f), NySnow.copy(alpha = 0.95f))
        drawFlakes(mid, t, NySnow.copy(alpha = 0.55f))
        drawFlakes(near, t, NySnow.copy(alpha = 0.85f))
    }
}
```[cite: 2]

---

### 2. Фоновая музыка из `StolzAn/mycinema-catalog/music` (по кругу + загрузка из админки)

Создай файл `BackgroundMusicManager.kt`. Он:
1. Запрашивает список файлов из `[https://api.github.com/repos/](https://api.github.com/repos/){owner}/{repo}/contents/music?ref={branch}` и фильтрует аудиофайлы (`.mp3`, `.m4a`, `.aac`, `.ogg`, `.wav`).
2. Проигрывает треки по очереди на небольшой громкости (`0.14f`), а когда доходит до конца списка — автоматически начинает **второй, третий и последующие круги** (`index = (index + 1) % tracks.size`).
3. Автоматически ставит музыку на паузу, когда открыт видеоплеер или приложение ушло в фон, и мягко возобновляет при возврате на главный экран.
4. Умеет загружать выбранный аудиофайл с устройства прямо в папку `music/<имя_файла>` репозитория GitHub через Contents API.

```kotlin
package com.mycinema

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object BackgroundMusicManager {
    private var mediaPlayer: MediaPlayer? = null
    private var trackUrls: List<String> = emptyList()
    private var currentIndex: Int = 0
    private var shouldPlay: Boolean = false
    private var isPrepared: Boolean = false
    private var baseVolume: Float = 0.14f

    private val audioExtensions = setOf(".mp3", ".m4a", ".aac", ".ogg", ".wav")

    suspend fun fetchPlaylistFromGitHub(cfg: GitHubConfig, musicFolder: String = "music"): List<String> =
        withContext(Dispatchers.IO) {
            val owner = cfg.owner.trim()
            val repo = cfg.repo.trim()
            val folder = musicFolder.trim().trim('/')
            val branch = cfg.branch.trim().ifBlank { "main" }
            if (owner.isBlank() || repo.isBlank()) return@withContext emptyList()

            val encodedBranch = URLEncoder.encode(branch, "UTF-8")
            val apiUrl = "https://api.github.com/repos/$owner/$repo/contents/$folder?ref=$encodedBranch"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                if (cfg.token.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${cfg.token.trim()}")
                }
                connectTimeout = 8000
                readTimeout = 8000
            }

            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("GitHub music list HTTP ${conn.responseCode}")
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            val result = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("type") != "file") continue
                val name = obj.optString("name")
                val lower = name.lowercase()
                if (audioExtensions.any { lower.endsWith(it) }) {
                    val rawUrl = obj.optString("download_url")
                        .ifBlank { cfg.rawUrlFor("$folder/$name") }
                    result.add(rawUrl)
                }
            }
            result
        }

    fun setPlaylist(urls: List<String>, active: Boolean) {
        val changed = urls != trackUrls
        trackUrls = urls
        shouldPlay = active && urls.isNotEmpty()
        if (changed) {
            currentIndex = 0
            stopInternal()
            if (shouldPlay) playIndex(0)
        } else if (!shouldPlay) {
            pause()
        } else if (isPrepared) {
            resume()
        } else if (urls.isNotEmpty()) {
            playIndex(currentIndex)
        }
    }

    fun setActive(active: Boolean) {
        shouldPlay = active && trackUrls.isNotEmpty()
        if (!shouldPlay) {
            pause()
        } else if (isPrepared) {
            resume()
        } else if (trackUrls.isNotEmpty()) {
            playIndex(currentIndex)
        }
    }

    fun pause() {
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        }
    }

    fun resume() {
        if (!shouldPlay || trackUrls.isEmpty()) return
        runCatching {
            if (isPrepared && mediaPlayer != null) {
                mediaPlayer?.setVolume(baseVolume, baseVolume)
                mediaPlayer?.start()
            } else {
                playIndex(currentIndex)
            }
        }
    }

    fun release() {
        shouldPlay = false
        stopInternal()
    }

    private fun stopInternal() {
        isPrepared = false
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    private fun playIndex(idx: Int) {
        if (trackUrls.isEmpty()) return
        currentIndex = ((idx % trackUrls.size) + trackUrls.size) % trackUrls.size
        val url = trackUrls[currentIndex]

        stopInternal()
        val mp = MediaPlayer()
        mediaPlayer = mp
        try {
            mp.setDataSource(url)
            mp.setVolume(baseVolume, baseVolume)
            mp.isLooping = trackUrls.size == 1
            mp.setOnPreparedListener { player ->
                isPrepared = true
                player.setVolume(baseVolume, baseVolume)
                if (shouldPlay) player.start()
            }
            mp.setOnCompletionListener {
                if (trackUrls.size > 1 && shouldPlay) {
                    playIndex((currentIndex + 1) % trackUrls.size)
                }
            }
            mp.setOnErrorListener { _, _, _ ->
                if (trackUrls.size > 1 && shouldPlay) {
                    playIndex((currentIndex + 1) % trackUrls.size)
                    true
                } else {
                    false
                }
            }
            mp.prepareAsync()
        } catch (_: Exception) {
            if (trackUrls.size > 1 && shouldPlay) {
                playIndex((currentIndex + 1) % trackUrls.size)
            }
        }
    }

    fun resolveAudioFileName(context: Context, uri: Uri): String {
        var displayName: String? = null
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (col >= 0) displayName = cursor.getString(col)
                }
            }
        val cleaned = (displayName ?: "track_${System.currentTimeMillis()}.mp3")
            .trim()
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .replace(Regex("\\s+"), "_")
        return if (audioExtensions.any { cleaned.lowercase().endsWith(it) }) cleaned else "$cleaned.mp3"
    }

    suspend fun uploadAudioToGitHub(
        context: Context,
        cfg: GitHubConfig,
        uri: Uri,
        musicFolder: String = "music"
    ): String = withContext(Dispatchers.IO) {
        if (!cfg.isValid) throw IllegalStateException("Заполните токен и настройки GitHub")
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Не удалось прочитать аудиофайл")
        if (bytes.isEmpty()) throw IllegalStateException("Аудиофайл пустой")

        val fileName = resolveAudioFileName(context, uri)
        val path = "${musicFolder.trim().trim('/')}/$fileName"
        val apiUrl = "https://api.github.com/repos/${cfg.owner.trim()}/${cfg.repo.trim()}/contents/$path"

        val existingSha = runCatching {
            val getConn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer ${cfg.token.trim()}")
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 10000
                readTimeout = 10000
            }
            if (getConn.responseCode == 200) {
                val body = getConn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(body).optString("sha").takeIf { it.isNotBlank() }
            } else null
        }.getOrNull()

        val payload = JSONObject().apply {
            put("message", "Add background music $fileName")
            put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
            put("branch", cfg.branch.trim().ifBlank { "main" })
            if (existingSha != null) put("sha", existingSha)
        }

        val putConn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            doOutput = true
            setRequestProperty("Authorization", "Bearer ${cfg.token.trim()}")
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connectTimeout = 20000
            readTimeout = 20000
        }
        putConn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

        val code = putConn.responseCode
        if (code !in 200..299) {
            val err = putConn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $code"
            throw IllegalStateException("Ошибка загрузки трека: $err")
        }
        fileName
    }
}
