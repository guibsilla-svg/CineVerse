package br.com.minhamidia

import android.content.Intent
import android.app.DownloadManager
import android.os.Environment
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import android.widget.Toast
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.withTransaction
import androidx.lifecycle.lifecycleScope
import br.com.minhamidia.data.AppDatabase
import br.com.minhamidia.data.MediaItem
import br.com.minhamidia.data.TmdbClient
import br.com.minhamidia.data.TmdbIntelligenceMetadata
import br.com.minhamidia.data.TmdbFranchise
import br.com.minhamidia.data.TmdbResult
import br.com.minhamidia.data.CineVersoBackup
import br.com.minhamidia.intelligence.CineVersoIntelligence
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.ensureActive
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

internal var activeThemeName = "Uva"
internal var activeThemeLight = false
internal fun cinePalette(name: String, light: Boolean = activeThemeLight): Triple<Color, Color, Color> {
    val accent = when (name) {
        "Safira" -> Color(0xFF2876C9)
        "Rubi" -> Color(0xFFB83250)
        "Esmeralda" -> Color(0xFF23865C)
        "Âmbar" -> Color(0xFF9A6A12)
        else -> Color(0xFF7839B5)
    }
    if (light) return Triple(Color(0xFFF6F7FA), Color(0xFFFFFFFF), accent)
    return when (name) {
        "Safira" -> Triple(Color(0xFF080D18), Color(0xFF121D32), Color(0xFF55A5FF))
        "Rubi" -> Triple(Color(0xFF10090C), Color(0xFF211116), Color(0xFFD34B68))
        "Esmeralda" -> Triple(Color(0xFF080F0D), Color(0xFF14221C), Color(0xFF52C795))
        "Âmbar" -> Triple(Color(0xFF0B0A08), Color(0xFF1D1912), Color(0xFFE5BC68))
        else -> Triple(Color(0xFF0B0910), Color(0xFF191321), Color(0xFF7839B5))
    }
}
private fun cineSecondary(name: String): Color = if (activeThemeLight) when (name) {
    "Safira" -> Color(0xFFDCEBFA)
    "Rubi" -> Color(0xFFF7E1E6)
    "Esmeralda" -> Color(0xFFDDF2E8)
    "Âmbar" -> Color(0xFFF5ECD8)
    else -> Color(0xFFEDE2F7)
} else when (name) {
    "Safira" -> Color(0xFF203D69)
    "Rubi" -> Color(0xFF542033)
    "Esmeralda" -> Color(0xFF20533E)
    "Âmbar" -> Color(0xFF5C4520)
    else -> Color(0xFF48216F)
}
private val Night get() = cinePalette(activeThemeName).first
internal val Panel get() = cinePalette(activeThemeName).second
internal val Purple get() = cinePalette(activeThemeName).third
private val PurpleSecondary get() = cineSecondary(activeThemeName)
internal val TextMain get() = if (activeThemeLight) Color(0xFF211B28) else Color(0xFFF7F3FF)
internal val Muted get() = if (activeThemeLight) Color(0xFF625B6B) else Color(0xFFB7AEC6)
internal val ThemeVariant get() = if (activeThemeLight) Color(0xFFECEAF0) else Color(0xFF292039)
private val AdaptiveContent get() = if (activeThemeLight) TextMain else Color.White
private val AdaptiveCompleted get() = if (activeThemeLight) Color(0xFF176B45) else Color(0xFF65D6A0)
private fun cineImageOverlayBrush() = androidx.compose.ui.graphics.Brush.verticalGradient(
    if (activeThemeLight) listOf(Color(0x11FFFFFF), Color(0xF5F6F7FA))
    else listOf(Color(0x22100D17), Color(0xF5100D17))
)


private fun markAllSeriesEpisodesWatched(progressJson: String): String {
    val seasons = runCatchingCancellable { JSONArray(progressJson) }.getOrElse { JSONArray() }
    for (i in 0 until seasons.length()) {
        val season = seasons.optJSONObject(i) ?: continue
        season.put("status", "WATCHED")
        val episodes = season.optJSONArray("episodeList") ?: continue
        for (j in 0 until episodes.length()) {
            episodes.optJSONObject(j)?.put("watched", true)
        }
    }
    return seasons.toString()
}

private fun mergeSavedSeasonProgress(importedJson: String, savedJson: String): String {
    val fresh = JSONArray(importedJson)
    val saved = runCatchingCancellable { JSONArray(savedJson) }.getOrNull() ?: return fresh.toString()
    for (i in 0 until fresh.length()) {
        val season = fresh.optJSONObject(i) ?: continue
        val oldSeason = (0 until saved.length()).mapNotNull { saved.optJSONObject(it) }
            .firstOrNull { it.optInt("number") == season.optInt("number") } ?: continue
        season.put("status", oldSeason.optString("status", "WATCHLIST"))
        val oldEpisodes = oldSeason.optJSONArray("episodeList") ?: continue
        val newEpisodes = season.optJSONArray("episodeList") ?: continue
        for (e in 0 until newEpisodes.length()) {
            val episode = newEpisodes.optJSONObject(e) ?: continue
            val oldEpisode = (0 until oldEpisodes.length()).mapNotNull { oldEpisodes.optJSONObject(it) }
                .firstOrNull { it.optInt("number") == episode.optInt("number") }
            if (oldEpisode != null) episode.put("watched", oldEpisode.optBoolean("watched", false))
        }
    }
    return fresh.toString()
}

/** Like runCatching, but never converts coroutine cancellation into an ordinary failure. */
private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Throwable) {
        Result.failure(failure)
    }

class MainActivity : ComponentActivity() {
    private fun installUpdateFile(file: File) {
        if (!file.exists()) {
            Toast.makeText(this, "O arquivo da atualização não foi encontrado. Tente novamente.", Toast.LENGTH_LONG).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            getSharedPreferences("cineverse_settings", MODE_PRIVATE).edit()
                .putString("pending_update_apk", file.absolutePath).apply()
            Toast.makeText(this, "Autorize a instalação do CineVerso nesta tela e volte ao aplicativo.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        runCatchingCancellable {
            val contentUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(installIntent)
        }.onFailure {
            Toast.makeText(this, "Não foi possível abrir o instalador. Verifique a permissão para instalar apps.", Toast.LENGTH_LONG).show()
        }
    }

    private fun downloadAndInstallUpdate(url: String, version: String) {
        Toast.makeText(this, "Baixando atualização $version.", Toast.LENGTH_LONG).show()
        lifecycleScope.launch {
            var installed = false
            var lastError = "falha de conexão"
            for (attempt in 1..3) {
                val destination = File(cacheDir, "updates/cineverso-update-$version.apk")
                destination.parentFile?.mkdirs()
                destination.delete()
                try {
                    withContext(Dispatchers.IO) {
                        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                            instanceFollowRedirects = true
                            connectTimeout = 20000
                            readTimeout = 120000
                            requestMethod = "GET"
                            setRequestProperty("User-Agent", "CineVerso-Android")
                            setRequestProperty("Accept", "application/octet-stream")
                            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                            setRequestProperty("Cache-Control", "no-cache")
                        }
                        try {
                            val responseCode = connection.responseCode
                            if (responseCode != HttpURLConnection.HTTP_OK) {
                                throw java.io.IOException("HTTP $responseCode")
                            }
                            connection.inputStream.use { input ->
                                destination.outputStream().buffered().use { output ->
                                    input.copyTo(output)
                                }
                            }
                            if (destination.length() < 1024L * 1024L) {
                                throw java.io.IOException("arquivo incompleto (${destination.length()} bytes)")
                            }
                            val signature = destination.inputStream().use { input ->
                                ByteArray(4).also { input.read(it) }
                            }
                            if (signature[0] != 0x50.toByte() || signature[1] != 0x4B.toByte()) {
                                throw java.io.IOException("resposta recebida não é um APK válido")
                            }
                        } finally {
                            connection.disconnect()
                        }
                    }
                    installUpdateFile(destination)
                    installed = true
                    break
                } catch (cancelled: CancellationException) {
                    destination.delete()
                    throw cancelled
                } catch (error: Exception) {
                    lastError = error.message ?: error.javaClass.simpleName
                    destination.delete()
                    val isServerError = lastError.contains("HTTP 5")
                    if (attempt < 3 && (isServerError || error is java.io.IOException)) {
                        delay(1500L * attempt)
                    } else {
                        break
                    }
                }
            }
            if (!installed) {
                Toast.makeText(
                    this@MainActivity,
                    "Não foi possível baixar a atualização após 3 tentativas: $lastError",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val prefs = getSharedPreferences("cineverse_settings", MODE_PRIVATE)
        prefs.edit().remove("rawg_key").apply()
        val pendingPath = prefs.getString("pending_update_apk", null) ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()) {
            prefs.edit().remove("pending_update_apk").apply()
            installUpdateFile(File(pendingPath))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = AppDatabase.get(this).mediaDao()
        val prefs = getSharedPreferences("cineverse_settings", MODE_PRIVATE)
        val alertWork = PeriodicWorkRequestBuilder<EpisodeAlertWorker>(12, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("cineverse_episode_alerts", ExistingPeriodicWorkPolicy.KEEP, alertWork)
        setContent {
            var notificationFeedback by remember { mutableStateOf("") }
            val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                notificationFeedback = if (granted) "Permissão do Android concedida. O CineVerso pode enviar notificações." else "Permissão negada. Ative as notificações do CineVerso nas configurações do Android."
            }
            LaunchedEffect(Unit) {
                val release = withContext(Dispatchers.IO) {
                    runCatchingCancellable {
                        val connection = (URL("https://api.github.com/repos/guibsilla-svg/CineVerse/releases?per_page=100").openConnection() as HttpURLConnection).apply {
                            connectTimeout = 15000
                            readTimeout = 20000
                            setRequestProperty("Accept", "application/vnd.github+json")
                            setRequestProperty("User-Agent", "CineVerso-Android")
                            setRequestProperty("Cache-Control", "no-cache")
                        }
                        try {
                            val releases = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
                            val newestRelease = (0 until releases.length())
                                .mapNotNull { releases.optJSONObject(it) }
                                .filter {
                                    it.optString("tag_name").removePrefix("v").startsWith("1.0.") &&
                                        !it.optBoolean("draft") && !it.optBoolean("prerelease")
                                }
                                .maxWithOrNull { a, b ->
                                    compareVersions(
                                        a.optString("tag_name").removePrefix("v"),
                                        b.optString("tag_name").removePrefix("v")
                                    )
                                }
                            val tag = newestRelease?.optString("tag_name")?.removePrefix("v").orEmpty()
                            val apk = newestRelease?.optJSONArray("assets")?.let { assets ->
                                (0 until assets.length()).map { assets.getJSONObject(it) }
                                    .firstOrNull { it.optString("name") == "cineverse.apk" }
                                    ?.optString("url")
                            }
                            if (tag.isNotBlank() && apk?.startsWith("https://api.github.com/") == true &&
                                compareVersions(tag, BuildConfig.VERSION_NAME) > 0
                            ) tag to apk else null
                        } finally { connection.disconnect() }
                    }.getOrNull()
                }
                if (release != null) {
                    downloadAndInstallUpdate(release.second, release.first)
                }
            }
            activeThemeName = "Uva"
            activeThemeLight = false
            val palette = cinePalette("Uva", false)
            var homeOrder by remember { mutableStateOf(prefs.getString("home_order", "Padrão") ?: "Padrão") }
            var featuredTitle by remember { mutableStateOf(prefs.getString("featured_title", "") ?: "") }
            var verifiedFeaturedKey by remember { mutableStateOf("") }
            var apiKey by remember { mutableStateOf(prefs.getString("tmdb_key", "")?.takeIf { it.isNotBlank() } ?: BuildConfig.TMDB_API_KEY) }
            var query by remember { mutableStateOf("") }
            var page by remember { mutableStateOf("Início") }
            var detailReturnPage by remember { mutableStateOf("Explorar") }
            val pageHistory = remember { mutableStateListOf<String>() }
            fun navigateTo(destination: String) {
                if (destination != page) {
                    if (destination == "Detalhes") detailReturnPage = page
                    pageHistory.add(page)
                    page = destination
                }
            }
            var filter by remember { mutableStateOf("Quero assistir") }
            var categoryFilter by remember { mutableStateOf("TODOS") }
            var yearFilter by remember { mutableStateOf("Todos") }
            var searchYearPeriod by remember { mutableStateOf("Todos") }
            var exploreYearPeriod by remember { mutableStateOf("Todos") }
            var detailCast by remember { mutableStateOf(emptyList<br.com.minhamidia.data.TmdbCastMember>()) }
            var detailCastLoading by remember { mutableStateOf(false) }
            var detailBackdropPath by remember { mutableStateOf<String?>(null) }
            var sortMode by remember { mutableStateOf("Inclusão (mais recente)") }
            var results by remember { mutableStateOf(emptyList<TmdbResult>()) }
            var detailItem by remember { mutableStateOf<TmdbResult?>(null) }
            fun returnFromDetails() {
                val destination = detailReturnPage
                if (pageHistory.lastOrNull() == destination) {
                    pageHistory.removeAt(pageHistory.lastIndex)
                }
                page = destination
            }
            var detailSeasons by remember { mutableStateOf("[]") }
            var detailLoading by remember { mutableStateOf(false) }
            var detailRuntimeMinutes by remember { mutableStateOf<Int?>(null) }
            var detailRuntimeLoading by remember { mutableStateOf(false) }
            var detailTrailer by remember { mutableStateOf<br.com.minhamidia.data.TmdbTrailer?>(null) }
            var detailTrailerLoading by remember { mutableStateOf(false) }
            var detailFranchise by remember { mutableStateOf<br.com.minhamidia.data.TmdbFranchise?>(null) }
            var detailFranchiseLoading by remember { mutableStateOf(false) }
            var personalRatingInput by remember { mutableIntStateOf(0) }
            var franchiseCollections by remember { mutableStateOf(emptyList<br.com.minhamidia.data.TmdbFranchise>()) }
            var myListFranchiseCollections by remember { mutableStateOf(emptyList<TmdbFranchise>()) }
            var franchiseView by remember { mutableStateOf("Em andamento") }
            var ignoredFranchiseIds by remember {
                mutableStateOf(prefs.getStringSet("ignored_franchise_ids", emptySet())?.toSet() ?: emptySet())
            }
            fun setFranchiseIgnored(id: Int, ignored: Boolean) {
                val key = id.toString()
                val updated = if (ignored) ignoredFranchiseIds + key else ignoredFranchiseIds - key
                ignoredFranchiseIds = updated
                prefs.edit().putStringSet("ignored_franchise_ids", updated).apply()
            }
            var lastNormalListFilter by remember { mutableStateOf("Quero assistir") }
            var recommendedMovies by remember { mutableStateOf(emptyList<TmdbResult>()) }
            var recommendedShows by remember { mutableStateOf(emptyList<TmdbResult>()) }
            var recommendationsLoading by remember { mutableStateOf(false) }
            var recommendationsError by remember { mutableStateOf("") }
            var message by remember { mutableStateOf("Sua próxima história começa aqui.") }
            var sharingRecommendation by remember { mutableStateOf(false) }
            var pendingSceneItem by remember { mutableStateOf<TmdbResult?>(null) }
            var pendingHeroUri by remember { mutableStateOf<Uri?>(null) }
            var pendingOriginalTitle by remember { mutableStateOf("") }
            var waitingForHeroSelection by remember { mutableStateOf(false) }
            var waitingForSceneSelection by remember { mutableStateOf(false) }
            val heroImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { selectedUri ->
                if (selectedUri != null) {
                    runCatchingCancellable {
                        contentResolver.takePersistableUriPermission(selectedUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    pendingHeroUri = selectedUri
                    waitingForHeroSelection = false
                    val selectedItem = pendingSceneItem
                    if (selectedItem != null) {
                        val sceneTitle = pendingOriginalTitle.ifBlank { selectedItem.title }
                        val sceneTerm = if (selectedItem.type == "tv") "episode screenshots" else "movie scenes screenshots"
                        val sceneSearchUrl = "https://www.google.com/search?tbm=isch&q=" +
                            Uri.encode("$sceneTitle $sceneTerm -poster -fanart -wallpaper -banner -logo")
                        waitingForSceneSelection = true
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sceneSearchUrl)))
                    }
                } else {
                    waitingForHeroSelection = false
                }
            }
            val sceneImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { selectedUris ->
                val selectedItem = pendingSceneItem
                waitingForSceneSelection = false
                if (selectedItem != null) {
                    if (selectedUris.size < 3) {
                        Toast.makeText(this@MainActivity, "Selecione três capturas de cenas para continuar.", Toast.LENGTH_LONG).show()
                        sharingRecommendation = false
                        pendingSceneItem = null
                    } else {
                        Toast.makeText(this@MainActivity, "Gerando seu card com as três cenas…", Toast.LENGTH_LONG).show()
                        sharingRecommendation = true
                        lifecycleScope.launch {
                            try {
                                val imageUri = createCineVersoShareCard(this@MainActivity, selectedItem, apiKey, selectedUris.take(3), pendingHeroUri)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, imageUri)
                                    clipData = android.content.ClipData.newUri(contentResolver, "Card CineVerso", imageUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                startActivity(Intent.createChooser(shareIntent, "Compartilhar recomendação"))
                            } catch (error: Exception) {
                                Toast.makeText(this@MainActivity, "Falha ao gerar o card: ${error.message ?: "verifique as imagens selecionadas"}", Toast.LENGTH_LONG).show()
                            } finally {
                                sharingRecommendation = false
                                pendingSceneItem = null
                                pendingHeroUri = null
                                pendingOriginalTitle = ""
                                waitingForHeroSelection = false
                                waitingForSceneSelection = false
                            }
                        }
                    }
                }
            }
            var showKey by remember { mutableStateOf(false) }
            var movieAlertsEnabled by remember { mutableStateOf(prefs.getBoolean("movie_release_alerts_enabled", true)) }
            var episodeAlertsEnabled by remember { mutableStateOf(prefs.getBoolean("episode_alerts_enabled", true)) }
            var updateChecking by remember { mutableStateOf(false) }
            var updateMessage by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            var roulettePick by remember { mutableStateOf<MediaItem?>(null) }
            var showRouletteDialog by remember { mutableStateOf(false) }
            var rouletteType by remember { mutableStateOf("movie") }
            var rouletteMode by remember { mutableStateOf("DISCOVER") }
            var rouletteSuggestion by remember { mutableStateOf<TmdbResult?>(null) }
            var rouletteSpinning by remember { mutableStateOf(false) }
            var rouletteGenre by remember { mutableStateOf("Todos") }
            var rouletteGenreMenu by remember { mutableStateOf(false) }
            var rouletteYear by remember { mutableStateOf("Todos") }
            var rouletteYearMenu by remember { mutableStateOf(false) }
            var rouletteCarouselItems by remember { mutableStateOf(emptyList<TmdbResult>()) }
            var rouletteError by remember { mutableStateOf("") }
            var exploreType by remember { mutableStateOf("movie") }
            var exploreCategory by remember { mutableStateOf("trending") }
            var previousExploreCategory by remember { mutableStateOf("trending") }
            var exploreGenre by remember { mutableStateOf("Todos") }
            var exploreQuery by remember { mutableStateOf("") }
            var explorePage by remember { mutableStateOf(1) }
            var exploreResults by remember { mutableStateOf(emptyList<TmdbResult>()) }
            var exploreLoading by remember { mutableStateOf(false) }
            var exploreError by remember { mutableStateOf("") }
            var exploreCanLoadMore by remember { mutableStateOf(true) }
            var exploreSearchLoadedKey by remember { mutableStateOf("") }
            var exploreCatalogLoadedKey by remember { mutableStateOf("") }
            var exploreFranchises by remember { mutableStateOf(emptyList<TmdbFranchise>()) }
            var selectedExploreFranchise by remember { mutableStateOf<TmdbFranchise?>(null) }
            var exploreFranchisesLoading by remember { mutableStateOf(false) }
            var exploreFranchisePage by remember { mutableStateOf(0) }
            var exploreFranchisesCanLoadMore by remember { mutableStateOf(true) }
            val exploreListState = rememberLazyListState()
            val homeScrollState = rememberScrollState()
            val exploreFranchiseCatalogState = rememberLazyListState()
            val exploreFranchiseMoviesState = rememberLazyListState()
            val searchResultsState = rememberLazyListState()
            val myListFranchiseState = rememberLazyListState()
            val statisticsState = rememberLazyListState()
            val calendarState = rememberLazyListState()
            val myListGridState = rememberLazyGridState()
            val rouletteWheelRotation = remember { Animatable(0f) }
            val rouletteScope = rememberCoroutineScope()
            var editingSeries by remember { mutableStateOf<MediaItem?>(null) }
            LaunchedEffect(page, detailItem?.id, detailItem?.type, apiKey) {
                val selected = detailItem
                if (page == "Detalhes" && selected != null && apiKey.isNotBlank()) {
                    detailCast = emptyList(); detailCastLoading = true
                    detailCast = runCatchingCancellable { TmdbClient.cast(selected.id, selected.type, apiKey).take(10) }.getOrDefault(emptyList())
                    detailCastLoading = false
                } else { detailCast = emptyList(); detailCastLoading = false }
            }
            LaunchedEffect(page, detailItem?.id, detailItem?.type, apiKey) {
                val selected = detailItem
                detailBackdropPath = if (page == "Detalhes" && selected != null && apiKey.isNotBlank()) {
                    runCatchingCancellable { TmdbClient.cinematicBackdrop(selected.id, selected.type, apiKey) }.getOrNull()
                } else null
            }
            LaunchedEffect(page, detailItem?.id, detailItem?.type, apiKey) {
                val selected = detailItem
                detailRuntimeMinutes = null
                if (page == "Detalhes" && selected != null && selected.type == "movie" && apiKey.isNotBlank()) {
                    detailRuntimeLoading = true
                    detailRuntimeMinutes = runCatchingCancellable {
                        TmdbClient.movieReleaseInfo(selected.id, apiKey).optInt("runtime", 0)
                    }.getOrNull()?.takeIf { it > 0 }
                    detailRuntimeLoading = false
                } else {
                    detailRuntimeLoading = false
                }
            }

            LaunchedEffect(page, detailItem?.id, detailItem?.type, apiKey) {
                val selected = detailItem
                if (page == "Detalhes" && selected != null && apiKey.isNotBlank()) {
                    detailTrailer = null
                    detailTrailerLoading = true
                    detailTrailer = runCatchingCancellable { TmdbClient.trailer(selected.id, selected.type, apiKey) }.getOrNull()
                    detailTrailerLoading = false
                } else {
                    detailTrailer = null
                    detailTrailerLoading = false
                }
            }

            LaunchedEffect(page, detailItem?.id, detailItem?.type, apiKey) {
                val selected = detailItem
                detailFranchise = null
                if (page == "Detalhes" && selected != null && selected.type == "movie" && apiKey.isNotBlank()) {
                    detailFranchiseLoading = true
                    detailFranchise = runCatchingCancellable {
                        TmdbClient.franchiseForMovie(selected.id, apiKey)
                    }.getOrNull()?.takeIf { it.parts.size > 1 }
                    detailFranchiseLoading = false
                } else {
                    detailFranchiseLoading = false
                }
            }

            // Always consume Android Back, including at the home screen, so the app
            // never exits accidentally. At the root with no previous destination, stay
            // on Início instead of delegating Back to the system.
            BackHandler(enabled = true) {
                when {
                    showKey -> showKey = false
                    editingSeries != null -> editingSeries = null
                    page == "Detalhes" -> returnFromDetails()
                    page == "Minha lista" && filter == "Franquias" -> filter = lastNormalListFilter
                    // A franquia aberta é uma tela interna de Explorar.
                    // O Back do Android deve fechá-la antes de navegar para fora da seção.
                    selectedExploreFranchise != null -> {
                        selectedExploreFranchise = null
                        if (page != "Explorar") {
                            pageHistory.removeAll { it == "Explorar" }
                            page = "Explorar"
                        }
                    }
                    page == "Explorar" && exploreCategory == "franchises" -> {
                        exploreCategory = previousExploreCategory
                        selectedExploreFranchise = null
                        exploreCatalogLoadedKey = ""
                    }
                    pageHistory.isNotEmpty() -> page = pageHistory.removeAt(pageHistory.lastIndex)
                    page != "Início" -> page = "Início"
                    else -> Unit
                }
            }
            var seasonInput by remember { mutableStateOf("") }
            var totalEpisodesInput by remember { mutableStateOf("") }
            var watchedEpisodesInput by remember { mutableStateOf("") }
            var seasonProgressInput by remember { mutableStateOf("") }
            var favorites by remember { mutableStateOf(prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()) }
            val all by dao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
            LaunchedEffect(all) {
                all.filter { it.mediaType == "movie" && it.status == "WATCHING" }.forEach { movie ->
                    dao.update(movie.copy(status = "WATCHLIST"))
                }
            }
            val selectedPersonalRating = detailItem?.let { selected ->
                all.firstOrNull { it.tmdbId == selected.id && it.mediaType == selected.type }?.personalRating
            } ?: 0
            val franchiseIds = all.mapNotNull { it.franchiseId?.takeIf { id -> id > 0 } }.distinct().sorted()
            val franchiseIdsKey = franchiseIds.joinToString(",")
            val tmdbItemCount = all.count { it.tmdbId != null }
            val movieTmdbIdsKey = all.asSequence()
                .filter { it.mediaType == "movie" && it.tmdbId != null }
                .mapNotNull { it.tmdbId }
                .distinct()
                .sorted()
                .joinToString(",")
            val tasteProfileKey = all.joinToString("|") { "${it.id}:${it.tmdbId}:${it.mediaType}:${it.status}:${it.title}:${it.overview}:${it.year}:${it.genres}:${it.rating}:${it.personalRating}" }
            var intelligenceItems by remember { mutableStateOf(emptyList<br.com.minhamidia.intelligence.IntelligentRecommendation>()) }
            var intelligenceMediaFilter by remember { mutableStateOf("Todos") }
            var intelligenceAffinityOnly by remember { mutableStateOf(false) }
            var intelligenceHighlyRatedOnly by remember { mutableStateOf(false) }
            var intelligenceRecentOnly by remember { mutableStateOf(false) }
            val visibleIntelligenceItems = remember(
                intelligenceItems, intelligenceMediaFilter, intelligenceAffinityOnly,
                intelligenceHighlyRatedOnly, intelligenceRecentOnly
            ) {
                intelligenceItems.filter { recommendation ->
                    val item = recommendation.item
                    val year = item.year.take(4).toIntOrNull() ?: 0
                    (intelligenceMediaFilter == "Todos" ||
                        (intelligenceMediaFilter == "Filmes" && item.type == "movie") ||
                        (intelligenceMediaFilter == "Séries" && item.type == "tv")) &&
                        (!intelligenceAffinityOnly || recommendation.personalized) &&
                        (!intelligenceHighlyRatedOnly || item.tmdbVoteAverage >= 7.0) &&
                        (!intelligenceRecentOnly || year >= 2020)
                }
            }
            var intelligenceCandidates by remember { mutableStateOf(emptyList<TmdbResult>()) }
            var intelligenceLoading by remember { mutableStateOf(false) }
            var intelligenceError by remember { mutableStateOf("") }
            var intelligenceRefreshToken by remember { mutableIntStateOf(0) }
            var homeRefreshTick by remember { mutableIntStateOf(0) }
            var intelligenceFeedback by remember { mutableStateOf(prefs.getStringSet("intelligence_feedback", emptySet())?.toSet().orEmpty()) }
            var intelligenceFeedbackMeta by remember { mutableStateOf(prefs.getStringSet("intelligence_feedback_meta", emptySet())?.toSet().orEmpty()) }
            val backupExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { destination ->
                if (destination != null) lifecycleScope.launch {
                    runCatchingCancellable {
                        val json = withContext(Dispatchers.Default) {
                            CineVersoBackup.create(
                                all, favorites, ignoredFranchiseIds, intelligenceFeedback,
                                intelligenceFeedbackMeta, homeOrder, featuredTitle
                            )
                        }
                        withContext(Dispatchers.IO) {
                            contentResolver.openOutputStream(destination)?.bufferedWriter()?.use { it.write(json) }
                                ?: throw java.io.IOException("Não foi possível gravar o arquivo.")
                        }
                    }.onSuccess {
                        Toast.makeText(this@MainActivity, "Backup CineVerso exportado com sucesso.", Toast.LENGTH_LONG).show()
                    }.onFailure { error ->
                        Toast.makeText(this@MainActivity, "Falha ao exportar backup: ${error.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
            val backupImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { source ->
                if (source != null) lifecycleScope.launch {
                    runCatchingCancellable {
                        val raw = withContext(Dispatchers.IO) {
                            val input = contentResolver.openInputStream(source)
                                ?: throw java.io.IOException("Não foi possível ler o arquivo.")
                            input.use { stream ->
                                val output = java.io.ByteArrayOutputStream()
                                val buffer = ByteArray(8192)
                                var total = 0
                                while (true) {
                                    val count = stream.read(buffer)
                                    if (count < 0) break
                                    total += count
                                    if (total > 25 * 1024 * 1024) throw java.io.IOException("O arquivo excede o limite de 25 MB.")
                                    output.write(buffer, 0, count)
                                }
                                output.toString(Charsets.UTF_8.name())
                            }
                        }
                        val backup = withContext(Dispatchers.Default) { CineVersoBackup.parse(raw) }
                        val restoredIds = mutableMapOf<Long, Long>()
                        var added = 0
                        var updated = 0
                        AppDatabase.get(this@MainActivity).withTransaction {
                            backup.items.forEach { imported ->
                                val existing = imported.tmdbId?.let { dao.findByTmdbId(it, imported.mediaType) }
                                    ?: if (imported.tmdbId == null) dao.findLocalByTitle(imported.title, imported.mediaType) else null
                                val actualId = if (existing != null) {
                                    dao.insert(imported.copy(id = existing.id))
                                    updated++
                                    existing.id
                                } else {
                                    dao.insert(imported.copy(id = 0L)).also { added++ }
                                }
                                if (imported.id > 0L) restoredIds[imported.id] = actualId
                            }
                        }
                        val restoredFavorites = backup.favorites.mapTo(mutableSetOf()) { key ->
                            key.toLongOrNull()?.let { restoredIds[it]?.toString() ?: key } ?: key
                        }
                        favorites = favorites + restoredFavorites
                        prefs.edit().putStringSet("favorites", favorites).apply()
                        ignoredFranchiseIds = ignoredFranchiseIds + backup.ignoredFranchiseIds
                        prefs.edit().putStringSet("ignored_franchise_ids", ignoredFranchiseIds).apply()
                        intelligenceFeedback = intelligenceFeedback + backup.intelligenceFeedback
                        prefs.edit().putStringSet("intelligence_feedback", intelligenceFeedback).apply()
                        intelligenceFeedbackMeta = intelligenceFeedbackMeta + backup.intelligenceFeedbackMeta
                        prefs.edit().putStringSet("intelligence_feedback_meta", intelligenceFeedbackMeta).apply()
                        backup.homeOrder?.let { homeOrder = it; prefs.edit().putString("home_order", it).apply() }
                        backup.featuredTitle?.let { featuredTitle = it; prefs.edit().putString("featured_title", it).apply() }
                        "Restaurados: $added novos e $updated atualizados."
                    }.onSuccess { summary ->
                        Toast.makeText(this@MainActivity, "Backup restaurado. $summary", Toast.LENGTH_LONG).show()
                    }.onFailure { error ->
                        Toast.makeText(this@MainActivity, "Não foi possível restaurar: ${error.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
            var showIntelligenceResetDialog by remember { mutableStateOf(false) }
            val intelligenceFeedbackCandidates = remember(intelligenceFeedbackMeta) {
                intelligenceFeedbackMeta.mapNotNull { raw ->
                    runCatchingCancellable {
                        val json = JSONObject(raw)
                        val genres = json.optJSONArray("genres") ?: JSONArray()
                        TmdbResult(
                            id = json.optInt("id"),
                            title = json.optString("title"),
                            type = json.optString("type"),
                            year = json.optString("year"),
                            posterPath = json.optString("poster").takeIf { it.isNotBlank() },
                            overview = json.optString("overview"),
                            releaseDate = json.optString("releaseDate"),
                            tmdbVoteAverage = json.optDouble("rating"),
                            voteCount = json.optInt("voteCount"),
                            popularity = json.optDouble("popularity"),
                            genreIds = (0 until genres.length()).map { genres.optInt(it) }.filter { it > 0 }
                        )
                    }.getOrNull()?.takeIf { it.id > 0 && it.title.isNotBlank() }
                }.distinctBy { "${it.type}:${it.id}" }
            }
            val updateIntelligenceFeedback: (TmdbResult, String) -> Unit = { item, value ->
                val key = "${item.type}:${item.id}"
                val updatedFeedback = intelligenceFeedback.filterNot { it.startsWith("$key=") }.toMutableSet()
                if (value.isNotBlank()) updatedFeedback.add("$key=$value")
                intelligenceFeedback = updatedFeedback
                prefs.edit().putStringSet("intelligence_feedback", updatedFeedback).apply()

                val updatedMeta = intelligenceFeedbackMeta.filterNot { raw ->
                    runCatchingCancellable {
                        val json = JSONObject(raw)
                        "${json.optString("type")}:${json.optInt("id")}" == key
                    }.getOrDefault(false)
                }.toMutableSet()
                if (value == "LIKE" || value == "DISLIKE") {
                    val genres = JSONArray().apply { item.genreIds.distinct().forEach { put(it) } }
                    val snapshot = JSONObject()
                        .put("id", item.id)
                        .put("type", item.type)
                        .put("title", item.title)
                        .put("year", item.year)
                        .put("poster", item.posterPath ?: "")
                        .put("overview", item.overview)
                        .put("releaseDate", item.releaseDate)
                        .put("rating", item.tmdbVoteAverage)
                        .put("voteCount", item.voteCount)
                        .put("popularity", item.popularity)
                        .put("genres", genres)
                        .put("updatedAt", System.currentTimeMillis())
                    updatedMeta.add(snapshot.toString())
                }
                // Keep local learning compact and deterministic on long-lived installations.
                val boundedMeta = updatedMeta
                    .sortedBy { raw -> runCatchingCancellable { JSONObject(raw).optLong("updatedAt", 0L) }.getOrDefault(0L) }
                    .takeLast(300)
                    .toSet()
                intelligenceFeedbackMeta = boundedMeta
                prefs.edit().putStringSet("intelligence_feedback_meta", boundedMeta).apply()
            }
            val intelligenceFeedbackMap = remember(intelligenceFeedback) {
                intelligenceFeedback.mapNotNull { entry ->
                    val parts = entry.split("=")
                    if (parts.size == 2) parts[0] to parts[1] else null
                }.toMap()
            }
            val intelligenceProfile = remember(all, favorites) { CineVersoIntelligence.buildProfile(all, favorites) }
            LaunchedEffect(detailItem?.id, detailItem?.type, selectedPersonalRating) {
                personalRatingInput = selectedPersonalRating
            }
            LaunchedEffect(apiKey, tmdbItemCount) {
                if (apiKey.isNotBlank()) {
                    all.filter { it.tmdbId != null && it.tmdbVoteAverage <= 0.0 }.forEach { media ->
                        runCatchingCancellable {
                            val score = TmdbClient.rating(media.tmdbId!!, media.mediaType, apiKey)
                            if (score > 0.0) dao.update(media.copy(tmdbVoteAverage = score))
                        }
                    }
                }
            }
            LaunchedEffect(apiKey, movieTmdbIdsKey) {
                if (apiKey.isNotBlank()) {
                    // Identify missing collections concurrently, with a small limit to avoid
                    // flooding TMDB and delaying the franchise suggestions screen.
                    val pendingMovies = all.filter {
                        it.mediaType == "movie" && it.tmdbId != null && (it.franchiseId == null || it.franchiseId <= 0)
                    }
                    val semaphore = kotlinx.coroutines.sync.Semaphore(4)
                    coroutineScope {
                        pendingMovies.map { media ->
                            async {
                                val franchise = semaphore.withPermit {
                                    try {
                                        TmdbClient.franchiseForMovie(media.tmdbId!!, apiKey)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        null
                                    }
                                }
                                if (franchise != null && franchise.id > 0) {
                                    dao.update(media.copy(franchiseId = franchise.id, franchiseName = franchise.name))
                                }
                            }
                        }.awaitAll()
                    }
                }
            }
            LaunchedEffect(page, apiKey, franchiseIdsKey) {
                if (page == "Franquias" && apiKey.isNotBlank()) {
                    val loadedCollections = franchiseIds.mapNotNull { id ->
                        try {
                            TmdbClient.franchiseCollection(id, apiKey)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                    }
                    franchiseCollections = loadedCollections
                } else if (page != "Franquias") franchiseCollections = emptyList()
            }
            LaunchedEffect(filter, apiKey, franchiseIdsKey) {
                if (filter == "Franquias" && apiKey.isNotBlank()) {
                    // Keep already loaded collections in memory when opening details.
                    // Fetch only missing collections, concurrently, and merge without duplicates.
                    val loadedIds = myListFranchiseCollections.map { it.id }.toSet()
                    val missingIds = franchiseIds.filterNot { it in loadedIds }
                    if (missingIds.isNotEmpty()) {
                        val semaphore = kotlinx.coroutines.sync.Semaphore(4)
                        val fetched = coroutineScope {
                            missingIds.map { id ->
                                async {
                                    semaphore.withPermit {
                                        try {
                                            TmdbClient.franchiseCollection(id, apiKey)
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            null
                                        }
                                    }
                                }
                            }.awaitAll().filterNotNull()
                        }
                        myListFranchiseCollections = (myListFranchiseCollections + fetched).distinctBy { it.id }
                    }
                }
            }

            LaunchedEffect(page, apiKey, tasteProfileKey, favorites, intelligenceRefreshToken) {
                if (page == "Início" || page == "Intelligence") {
                    if (apiKey.isBlank()) {
                        intelligenceLoading = false
                        intelligenceCandidates = emptyList()
                        intelligenceItems = emptyList()
                        intelligenceError = "Configure sua credencial TMDB em Mais > Config."
                    } else {
                        intelligenceLoading = true
                        intelligenceError = ""
                        // Movie and TV genre catalogs use different TMDB IDs for several categories.
                        // Keep their filters separate to avoid cross-contaminating discovery.
                        val topMovieGenres = CineVersoIntelligence.buildProfile(
                            all.filter { it.mediaType == "movie" }, favorites
                        ).genreWeights.entries.sortedByDescending { it.value }.take(3).map { it.key }
                        val topTvGenres = CineVersoIntelligence.buildProfile(
                            all.filter { it.mediaType == "tv" }, favorites
                        ).genreWeights.entries.sortedByDescending { it.value }.take(3).map { it.key }
                        runCatchingCancellable {
                            val tasteSources = all.asSequence()
                                .filter { it.tmdbId != null && (it.status == "WATCHED" || it.personalRating >= 7 || it.rating >= 4 || it.id.toString() in favorites) }
                                .sortedByDescending { maxOf(it.personalRating, it.rating * 2, if (it.id.toString() in favorites) 8 else 0) }
                                .take(6).toList()
                            // Fetch the small taste sample concurrently, with a strict limit to keep TMDB responsive.
                            val metadataSemaphore = kotlinx.coroutines.sync.Semaphore(3)
                            val metadataByType = coroutineScope {
                                tasteSources.map { media ->
                                    async {
                                        metadataSemaphore.withPermit {
                                            val cacheKey = "intelligence_meta_${media.mediaType}_${media.tmdbId}"
                                            val cached = prefs.getString(cacheKey, null)
                                            val value = if (cached != null) runCatchingCancellable {
                                                val json = JSONObject(cached)
                                                TmdbIntelligenceMetadata(
                                                    json.optString("language"),
                                                    json.optJSONArray("countries")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
                                                    json.optJSONArray("cast")?.let { a -> (0 until a.length()).map { a.optInt(it) } }.orEmpty(),
                                                    json.optJSONArray("directors")?.let { a -> (0 until a.length()).map { a.optInt(it) } }.orEmpty()
                                                )
                                            }.getOrNull() else runCatchingCancellable {
                                                val fetched = TmdbClient.intelligenceMetadata(media.tmdbId!!, media.mediaType, apiKey)
                                                val json = JSONObject().put("language", fetched.language)
                                                    .put("countries", JSONArray(fetched.countries))
                                                    .put("cast", JSONArray(fetched.castIds))
                                                    .put("directors", JSONArray(fetched.directorIds))
                                                prefs.edit().putString(cacheKey, json.toString()).apply()
                                                fetched
                                            }.getOrElse { error ->
                                                if (error is CancellationException) throw error
                                                null
                                            }
                                            value?.let { media.mediaType to it }
                                        }
                                    }
                                }.awaitAll().filterNotNull().groupBy({ it.first }, { it.second })
                            }
                            val types = listOf("movie", "tv")
                            val pools = coroutineScope {
                                types.map { type ->
                                    async {
                                        val typeMetadata = metadataByType[type].orEmpty()
                                        val languages = typeMetadata.map { it.language }.filter { it.length == 2 }
                                            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(2).map { it.key }
                                        val countries = typeMetadata.flatMap { it.countries }.groupingBy { it }.eachCount()
                                            .entries.sortedByDescending { it.value }.take(2).map { it.key }
                                        val castIds = typeMetadata.flatMap { it.castIds }.groupingBy { it }.eachCount()
                                            .entries.sortedByDescending { it.value }.take(5).map { it.key }
                                        val directorIds = typeMetadata.flatMap { it.directorIds }.groupingBy { it }.eachCount()
                                            .entries.sortedByDescending { it.value }.take(3).map { it.key }
                                        TmdbClient.discoverIntelligence(
                                            type, if (type == "tv") topTvGenres else topMovieGenres,
                                            languages, countries, castIds, directorIds, apiKey
                                        )
                                    }
                                }.awaitAll().flatten()
                            }
                            // Blend trends when personalized discovery is sparse, so one restrictive TMDB filter
                            // cannot leave the Intelligence screen with only a handful of suggestions.
                            val candidates = if (pools.size < 12) {
                                val streaming = coroutineScope {
                                    listOf(
                                        async { TmdbClient.availableOnStreaming("movie", apiKey) },
                                        async { TmdbClient.availableOnStreaming("tv", apiKey) }
                                    ).awaitAll().flatten()
                                }
                                (pools + streaming)
                            } else pools
                            candidates.distinctBy { "${it.type}:${it.id}" }
                        }.onSuccess { intelligenceCandidates = it }
                            .onFailure { error ->
                                if (error is CancellationException) throw error
                                intelligenceError = error.message ?: "Não foi possível montar suas recomendações."
                            }
                        intelligenceLoading = false
                    }
                }
            }
            // Feedback changes only rerank the cached candidate pool; they do not
            // repeat metadata and discovery requests to TMDB.
            LaunchedEffect(intelligenceCandidates, all, favorites, intelligenceFeedback, intelligenceFeedbackCandidates) {
                val profile = CineVersoIntelligence.buildProfile(all, favorites)
                intelligenceItems = CineVersoIntelligence.rank(
                    intelligenceCandidates, all, profile, 40, intelligenceFeedbackMap,
                    intelligenceFeedbackCandidates
                )
            }
            LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(6 * 60 * 60 * 1000L); homeRefreshTick++; intelligenceRefreshToken++ } }
            LaunchedEffect(apiKey, tasteProfileKey, favorites, homeOrder, homeRefreshTick) {
                if (apiKey.isNotBlank()) {
                    recommendationsLoading = true
                    recommendationsError = ""
                    val now = System.currentTimeMillis()
                    val lastUpdate = prefs.getLong("trending_last_update", 0L)
                    val cachedMovies = prefs.getString("trending_movies_cache", null)
                    val cachedShows = prefs.getString("trending_shows_cache", null)
                    // Older recommendation caches may contain zero ratings from before
                    // TMDB scores were displayed. Force one fresh fetch after this update.
                    val ratingCacheVersion = prefs.getInt("trending_rating_cache_version", 0)
                    // Refresh TMDB trending lists on every app launch; do not let a stale
                    // local cache make the Home screen look permanently unchanged.
                    val cacheValid = cachedMovies != null && cachedShows != null && lastUpdate > 0L && now - lastUpdate < 6 * 60 * 60 * 1000L

                    fun decodeCache(json: String?): List<TmdbResult> = runCatchingCancellable {
                        val array = JSONArray(json ?: "[]")
                        (0 until array.length()).mapNotNull { index ->
                            val item = array.optJSONObject(index) ?: return@mapNotNull null
                            TmdbResult(
                                id = item.optInt("id"),
                                title = item.optString("title"),
                                type = item.optString("type"),
                                year = item.optString("year"),
                                posterPath = item.optString("posterPath").takeIf { it.isNotBlank() && it != "null" },
                                overview = item.optString("overview"),
                                releaseDate = item.optString("releaseDate"),
                                tmdbVoteAverage = item.optDouble("tmdbVoteAverage", 0.0)
                            )
                        }
                    }.getOrDefault(emptyList())

                    if (cacheValid) {
                        recommendedMovies = decodeCache(cachedMovies)
                        recommendedShows = decodeCache(cachedShows)
                    } else {
                        // Keep the previous rows visible while refreshing to avoid a blank flash.
                        val movieResult = runCatchingCancellable {
                            TmdbClient.availableOnStreaming("movie", apiKey).filter { it.posterPath != null }
                        }
                        val showResult = runCatchingCancellable {
                            TmdbClient.availableOnStreaming("tv", apiKey).filter { it.posterPath != null }
                        }

                        val tasteProfile = all.filter { it.rating >= 4 || favorites.contains(it.id.toString()) }
                        fun personalized(items: List<TmdbResult>, mediaType: String): List<TmdbResult> {
                            if (homeOrder == "Descobertas primeiro" || tasteProfile.isEmpty()) return items.take(20)
                            val profile = tasteProfile.filter { it.mediaType == mediaType }
                            if (profile.isEmpty()) return items.take(20)
                            val tokens = profile.flatMap { (it.title + " " + it.overview + " " + it.genres).lowercase().split(Regex("[^\\p{L}\\p{N}]+")) }
                                .filter { it.length >= 4 }.groupingBy { it }.eachCount()
                            return items.sortedByDescending { candidate ->
                                val text = (candidate.title + " " + candidate.overview).lowercase()
                                tokens.entries.sumOf { (word, weight) -> if (text.contains(word)) weight * 2 else 0 } +
                                    if (profile.any { it.title.equals(candidate.title, ignoreCase = true) }) -100 else 0
                            }.take(20)
                        }
                        recommendedMovies = personalized(movieResult.getOrDefault(emptyList()), "movie")
                            .filterNot { candidate -> all.any { it.tmdbId == candidate.id && it.mediaType == candidate.type } }
                        recommendedShows = personalized(showResult.getOrDefault(emptyList()), "tv")
                            .filterNot { candidate -> all.any { it.tmdbId == candidate.id && it.mediaType == candidate.type } }

                        fun encodeCache(items: List<TmdbResult>) = JSONArray().apply {
                            items.forEach { item ->
                                put(JSONObject().put("id", item.id).put("title", item.title).put("type", item.type)
                                    .put("year", item.year).put("posterPath", item.posterPath)
                                     .put("overview", item.overview).put("releaseDate", item.releaseDate).put("tmdbVoteAverage", item.tmdbVoteAverage))
                            }
                        }.toString()
                        if (recommendedMovies.isNotEmpty() || recommendedShows.isNotEmpty()) {
                            prefs.edit()
                                .putString("trending_movies_cache", encodeCache(recommendedMovies))
                                .putString("trending_shows_cache", encodeCache(recommendedShows))
                                .putLong("trending_last_update", now)
                                .putInt("trending_rating_cache_version", 1)
                                .apply()
                        }
                        val errors = listOfNotNull(
                            movieResult.exceptionOrNull()?.message?.let { "Filmes: $it" },
                            showResult.exceptionOrNull()?.message?.let { "Séries: $it" }
                        )
                        recommendationsError = if (recommendedMovies.isEmpty() && recommendedShows.isEmpty())
                            errors.joinToString(" • ").ifBlank { "O TMDB não retornou títulos com pôsteres." }
                        else errors.joinToString(" • ")
                    }
                    recommendationsLoading = false
                } else {
                    recommendedMovies = emptyList()
                    recommendedShows = emptyList()
                    recommendationsError = ""
                    recommendationsLoading = false
                }
            }
            LaunchedEffect(featuredTitle, apiKey, all) {
                val candidate = all.firstOrNull {
                    it.title == featuredTitle && it.status == "WATCHLIST" && it.tmdbId != null
                }
                verifiedFeaturedKey = if (candidate != null && apiKey.isNotBlank() &&
                    candidate.releaseDate.isNotBlank() && candidate.releaseDate <= java.time.LocalDate.now().toString()
                ) {
                    val available = runCatchingCancellable {
                        TmdbClient.isAvailableOnStreaming(candidate.tmdbId!!, candidate.mediaType, apiKey)
                    }.getOrDefault(false)
                    if (available) "${candidate.mediaType}:${candidate.tmdbId}" else ""
                } else ""
            }
            LaunchedEffect(page, exploreQuery, exploreType, apiKey) {
                val searchKey = "${exploreQuery.trim()}|$exploreType|$apiKey"
                if (page == "Explorar" && exploreQuery.trim().isNotEmpty() && exploreSearchLoadedKey != searchKey) {
                    kotlinx.coroutines.delay(450)
                    if (apiKey.isBlank()) {
                        exploreError = "Configure sua credencial TMDB em Mais > Config."
                        exploreResults = emptyList()
                    } else {
                        exploreLoading = true
                        exploreError = ""
                        runCatchingCancellable { TmdbClient.search(exploreQuery.trim(), apiKey).filter { it.type == exploreType && it.posterPath != null && yearMatches(it.year, exploreYearPeriod) } }
                            .onSuccess { items -> exploreResults = items; exploreCanLoadMore = false; explorePage = 1; exploreSearchLoadedKey = searchKey }
                            .onFailure { exploreError = it.message ?: "Não foi possível pesquisar os títulos." }
                        exploreLoading = false
                    }
                }
            }
            LaunchedEffect(page, exploreType, exploreCategory, exploreGenre, exploreYearPeriod, apiKey, exploreQuery) {
                val catalogKey = "$exploreType|$exploreCategory|$exploreGenre|$exploreYearPeriod|$apiKey|${exploreQuery.trim()}"
                if (page == "Explorar" && exploreQuery.isBlank() && exploreCategory == "franchises" && exploreFranchisePage == 0 && !exploreFranchisesLoading) {
                    if (apiKey.isBlank()) exploreError = "Configure sua credencial TMDB em Mais > Config."
                    else {
                        exploreFranchisesLoading = true
                        exploreError = ""
                        runCatchingCancellable { TmdbClient.discoverFranchises(1, apiKey) }
                            .onSuccess { result ->
                                exploreFranchises = result.franchises
                                exploreFranchisePage = result.page
                                exploreFranchisesCanLoadMore = result.page < result.totalPages
                            }
                            .onFailure { exploreError = it.message ?: "Não foi possível carregar as franquias." }
                        exploreFranchisesLoading = false
                    }
                } else if (page == "Explorar" && exploreQuery.isBlank() && exploreCategory != "franchises" && exploreCatalogLoadedKey != catalogKey) {
                    explorePage = 1
                    exploreResults = emptyList()
                    exploreError = ""
                    exploreCanLoadMore = true
                    if (apiKey.isBlank()) exploreError = "Configure sua credencial TMDB em Mais > Config."
                    else {
                        exploreLoading = true
                        val genreId = if (exploreGenre == "Todos") null else exploreGenres(exploreType).firstOrNull { it.first == exploreGenre }?.second
                        runCatchingCancellable { TmdbClient.catalog(exploreType, exploreCategory, 1, genreId, apiKey, exploreYearPeriod).filter { it.posterPath != null } }
                            .onSuccess { items -> exploreResults = items; exploreCanLoadMore = items.size >= 20; exploreCatalogLoadedKey = catalogKey }
                            .onFailure { exploreError = it.message ?: "Não foi possível carregar o catálogo." }
                        exploreLoading = false
                    }
                }
            }
            val statusCounts = mapOf(
                "Quero assistir" to all.count { it.status == "WATCHLIST" || (it.mediaType == "movie" && it.status == "WATCHING") },
                "Tô assistindo" to all.count { it.mediaType == "tv" && it.status == "WATCHING" },
                "Já assisti" to all.count { it.status == "WATCHED" }
            )
            val statusMovieCounts = mapOf(
                "Quero assistir" to all.count { it.mediaType == "movie" && (it.status == "WATCHLIST" || it.status == "WATCHING") },
                "Tô assistindo" to 0,
                "Já assisti" to all.count { it.mediaType == "movie" && it.status == "WATCHED" }
            )
            val statusSeriesCounts = mapOf(
                "Quero assistir" to all.count { it.mediaType == "tv" && it.status == "WATCHLIST" },
                "Tô assistindo" to all.count { it.mediaType == "tv" && it.status == "WATCHING" },
                "Já assisti" to all.count { it.mediaType == "tv" && it.status == "WATCHED" }
            )
            val myListHeaderVisible =
                myListGridState.firstVisibleItemIndex == 0 && myListGridState.firstVisibleItemScrollOffset == 0
            val availableListDecades = all.mapNotNull { it.year.toIntOrNull()?.takeIf { year -> year > 0 } }
                .map { (it / 10) * 10 }.distinct().sortedDescending()
            val listDecadeOptions = listOf("Todos") + availableListDecades.map { decade -> "$decade–${decade + 9}" }
            val exploreHeaderVisible = when {
                selectedExploreFranchise != null ->
                    exploreFranchiseMoviesState.firstVisibleItemIndex == 0 && exploreFranchiseMoviesState.firstVisibleItemScrollOffset == 0
                exploreCategory == "franchises" ->
                    exploreFranchiseCatalogState.firstVisibleItemIndex == 0 && exploreFranchiseCatalogState.firstVisibleItemScrollOffset == 0
                else ->
                    exploreListState.firstVisibleItemIndex == 0 && exploreListState.firstVisibleItemScrollOffset == 0
            }
            val visibleUnsorted = all.filter { media ->
                val categoryMatches = when (categoryFilter) {
                    "FILMES" -> media.mediaType == "movie"
                    "SÉRIES" -> media.mediaType == "tv"
                    else -> true
                }
                val statusMatches = when (filter) {
                    "Quero assistir" -> media.status == "WATCHLIST" || (media.mediaType == "movie" && media.status == "WATCHING")
                    "Tô assistindo" -> media.mediaType == "tv" && media.status == "WATCHING"
                    "Já assisti" -> media.status == "WATCHED"
                    else -> true
                }
                yearMatches(media.year, yearFilter) && categoryMatches && statusMatches
            }
            val visible = when (sortMode) {
                "A–Z" -> visibleUnsorted.sortedBy { it.title.lowercase(java.util.Locale.ROOT) }
                "Ano (mais recente)" -> visibleUnsorted.sortedByDescending { it.year.toIntOrNull() ?: 0 }
                "Inclusão (mais antiga)" -> visibleUnsorted.sortedBy { it.id }
                else -> visibleUnsorted.sortedByDescending { it.id }
            }
            MaterialTheme(colorScheme = darkColorScheme(primary = palette.third, onPrimary = AdaptiveContent, secondary = PurpleSecondary, onSecondary = AdaptiveContent, secondaryContainer = PurpleSecondary, onSecondaryContainer = AdaptiveContent, tertiary = Color(0xFF39C99A), onTertiary = Color(0xFF07140F), background = palette.first, surface = palette.second, surfaceVariant = ThemeVariant, onBackground = TextMain, onSurface = TextMain, onSurfaceVariant = Muted)) {
                Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = palette.first) {
                    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                        if (page != "Minha lista" && page != "Detalhes" && (page != "Explorar" || exploreHeaderVisible) && (page != "Início" || homeScrollState.value == 0)) {
                            Box(
                                Modifier.fillMaxWidth().height(56.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.foundation.Image(
                                    painter = painterResource(id = R.drawable.cineverse_logo_horizontal),
                                    contentDescription = "CineVerso",
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                    modifier = Modifier.width(210.dp).height(52.dp)
                                )
                                Text(
                                    when (page) {
                                        "Início" -> "INÍCIO"
                                        "Explorar" -> "EXPLORAR"
                                        "Buscar" -> "BUSCAR"
                                        "Minha lista" -> "MINHA LISTA"
                                        "Detalhes" -> "DETALHES"
                                        "Intelligence" -> "INTELLIGENCE"
                                        "Insights" -> "CINEVERSO INSIGHTS"
                                        "Calendário" -> "CALENDÁRIO"
                                        "Franquias" -> "FRANQUIAS"
                                        "Roleta" -> "ROLETA"
                                        else -> "CONFIGURAÇÕES"
                                    },
                                    modifier = Modifier.align(Alignment.CenterEnd),
                                    color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                                )
                            }
                        }
                        when (page) {
                            "Explorar" -> {
                                Column(Modifier.weight(1f)) {
                                    if (exploreHeaderVisible) {
                                    OutlinedTextField(
                                        value = exploreQuery,
                                        onValueChange = { exploreQuery = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("Buscar filmes ou séries pelo título") },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                        trailingIcon = {
                                            if (exploreQuery.isNotEmpty()) Button(onClick = { exploreQuery = "" }) { Text("Limpar") }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = Purple,
                                            unfocusedBorderColor = PurpleSecondary,
                                            focusedContainerColor = ThemeVariant,
                                            unfocusedContainerColor = ThemeVariant
                                        )
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(if (exploreQuery.isBlank()) "DESCUBRA MAIS" else "RESULTADOS DA BUSCA", color = Purple, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 1.sp)
                                    Spacer(Modifier.height(7.dp))
                                    Row(
                                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf("Em alta" to "trending", "Populares" to "popular", "Mais bem avaliados" to "top_rated", "Em breve" to "upcoming", "Franquias" to "franchises").forEach { (label, value) ->
                                            val selected = exploreCategory == value
                                            Card(
                                                onClick = {
                                                    if (value == "franchises" && exploreCategory != "franchises") {
                                                        previousExploreCategory = exploreCategory
                                                        exploreFranchises = emptyList()
                                                        exploreFranchisePage = 0
                                                        exploreFranchisesCanLoadMore = true
                                                    }
                                                    exploreCategory = value
                                                    selectedExploreFranchise = null
                                                    exploreCatalogLoadedKey = ""
                                                },
                                                modifier = Modifier.width(if (label == "Mais bem avaliados") 132.dp else 104.dp).height(58.dp),
                                                shape = RoundedCornerShape(15.dp),
                                                colors = CardDefaults.cardColors(containerColor = if (selected) Purple else ThemeVariant),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Purple else PurpleSecondary)
                                            ) {
                                                Box(Modifier.fillMaxSize().padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
                                                    Text(label, color = if (selected) AdaptiveContent else Muted, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("Filmes" to "movie", "Séries" to "tv").forEach { (label, value) ->
                                            val selected = exploreType == value
                                            Card(
                                                onClick = { exploreType = value },
                                                modifier = Modifier.weight(1f).height(48.dp),
                                                shape = RoundedCornerShape(14.dp),
                                                colors = CardDefaults.cardColors(containerColor = if (selected) Purple else ThemeVariant),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Purple else PurpleSecondary)
                                            ) {
                                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    Text(label, color = if (selected) AdaptiveContent else Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                    var exploreGenreMenu by remember { mutableStateOf(false) }
                                    var exploreYearMenu by remember { mutableStateOf(false) }
                                    if (exploreCategory != "franchises") {
                                        Spacer(Modifier.height(12.dp))
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text("FILTROS", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Spacer(Modifier.weight(1f))
                                            Icon(Icons.Default.FilterList, contentDescription = null, tint = Purple, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(Modifier.height(7.dp))
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(Modifier.weight(1f)) {
                                                OutlinedButton(
                                                    onClick = { exploreYearMenu = true },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(14.dp),
                                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = ThemeVariant, contentColor = TextMain)
                                                ) { Text("Período: $exploreYearPeriod", fontSize = 10.sp, maxLines = 1) }
                                                DropdownMenu(expanded = exploreYearMenu, onDismissRequest = { exploreYearMenu = false }) {
                                                    listOf("Todos", "2020–atual", "2010–2019", "2000–2009", "1990–1999", "1980–1989", "Antes de 1980").forEach { period ->
                                                        DropdownMenuItem(text = { Text(period) }, onClick = { exploreYearPeriod = period; exploreYearMenu = false; exploreCatalogLoadedKey = ""; exploreSearchLoadedKey = "" })
                                                    }
                                                }
                                            }
                                            Box(Modifier.weight(1f)) {
                                                OutlinedButton(
                                                    onClick = { exploreGenreMenu = true },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(14.dp),
                                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = ThemeVariant, contentColor = TextMain)
                                                ) { Text("Gênero: $exploreGenre", fontSize = 10.sp, maxLines = 1) }
                                                DropdownMenu(expanded = exploreGenreMenu, onDismissRequest = { exploreGenreMenu = false }) {
                                                    exploreGenres(exploreType).forEach { (name, _) ->
                                                        DropdownMenuItem(text = { Text(name) }, onClick = { exploreGenre = name; exploreGenreMenu = false })
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    }
                                    if (exploreCategory == "franchises") {
                                        if (selectedExploreFranchise == null) {
                                            Button(onClick = { exploreCategory = previousExploreCategory; selectedExploreFranchise = null; exploreCatalogLoadedKey = "" }) {
                                                Text("‹ Voltar para Explorar", color = Purple)
                                            }
                                            Text("UNIVERSOS CINEMATOGRÁFICOS", color = Purple, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 1.sp)
                                            Text("Explore franquias", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                            Text("Conheça as sagas e descubra todos os filmes de cada universo.", color = Muted, fontSize = 12.sp)
                                            if (exploreFranchisesLoading && exploreFranchises.isEmpty()) {
                                                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Purple) }
                                            } else if (exploreError.isNotBlank() && exploreFranchises.isEmpty()) {
                                                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text(exploreError, color = Muted) }
                                            } else {
                                                LazyColumn(state = exploreFranchiseCatalogState, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(start = 2.dp, end = 2.dp, bottom = 22.dp)) {
                                                    items(exploreFranchises, key = { "franchise-${it.id}" }) { franchise ->
                                                        val today = java.time.LocalDate.now().toString()
                                                        val releasedParts = franchise.parts.filter { part ->
                                                            val date = part.releaseDate.ifBlank { part.year.takeIf { it.length >= 4 }?.let { "$it-12-31" }.orEmpty() }
                                                            date.isBlank() || date <= today
                                                        }
                                                        val watchedCount = releasedParts.count { part ->
                                                            all.any { it.tmdbId == part.id && it.mediaType == "movie" && it.status == "WATCHED" }
                                                        }
                                                        val progress = if (releasedParts.isEmpty()) 0 else watchedCount * 100 / releasedParts.size
                                                        Card(
                                                            onClick = { selectedExploreFranchise = franchise },
                                                            modifier = Modifier.fillMaxWidth(),
                                                            colors = CardDefaults.cardColors(containerColor = Panel),
                                                            shape = RoundedCornerShape(18.dp)
                                                        ) {
                                                            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                                                Box(Modifier.fillMaxWidth().height(132.dp)) {
                                                                    AsyncImage(
                                                                        model = franchise.backdropPath?.let { "https://image.tmdb.org/t/p/w780$it" } ?: franchise.posterPath?.let { "https://image.tmdb.org/t/p/w780$it" },
                                                                        contentDescription = franchise.name,
                                                                        modifier = Modifier.fillMaxSize(),
                                                                        contentScale = ContentScale.Crop
                                                                    )
                                                                    Box(Modifier.fillMaxSize().background(cineImageOverlayBrush()))
                                                                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                                        Text("UNIVERSO CINEMATOGRÁFICO", color = Purple, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                                                        Text(franchise.name, color = AdaptiveContent, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 2)
                                                                        Text("${franchise.parts.size} filmes • explorar universo  ›", color = AdaptiveContent.copy(alpha = .86f), fontSize = 11.sp)
                                                                    }
                                                                }
                                                                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                                        Text(if (releasedParts.isNotEmpty() && watchedCount == releasedParts.size) "Franquia concluída" else "$watchedCount de ${releasedParts.size} filmes assistidos", color = if (releasedParts.isNotEmpty() && watchedCount == releasedParts.size) AdaptiveCompleted else Purple, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                                                        Text("$progress%", color = TextMain, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                                                    }
                                                                    LinearProgressIndicator(
                                                                        progress = { progress / 100f },
                                                                        modifier = Modifier.fillMaxWidth().height(5.dp),
                                                                        color = if (releasedParts.isNotEmpty() && watchedCount == releasedParts.size) Color(0xFF45B982) else Purple,
                                                                        trackColor = ThemeVariant
                                                                    )
                                                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                                        items(franchise.parts.take(8), key = { it.id }) { part ->
                                                                            val saved = all.firstOrNull { it.tmdbId == part.id && it.mediaType == "movie" }
                                                                            Box(Modifier.width(52.dp).height(76.dp)) {
                                                                                AsyncImage(model = part.posterPath?.let { "https://image.tmdb.org/t/p/w185$it" }, contentDescription = part.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                                                                if (saved?.status == "WATCHED") Text("✓", color = AdaptiveContent, fontWeight = FontWeight.ExtraBold, modifier = Modifier.align(Alignment.TopEnd).background(if (activeThemeLight) Color(0xFFF0EAF6) else Color(0xDD08070D), RoundedCornerShape(50)).padding(horizontal = 5.dp, vertical = 1.dp))
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                    item {
                                                        if (exploreFranchisesCanLoadMore) {
                                                            Button(
                                                                onClick = {
                                                                    if (!exploreFranchisesLoading) rouletteScope.launch {
                                                                        exploreFranchisesLoading = true
                                                                        exploreError = ""
                                                                        val nextPage = exploreFranchisePage + 1
                                                                        runCatchingCancellable { TmdbClient.discoverFranchises(nextPage, apiKey) }
                                                                            .onSuccess { result ->
                                                                                exploreFranchises = (exploreFranchises + result.franchises).distinctBy { it.id }
                                                                                exploreFranchisePage = result.page
                                                                                exploreFranchisesCanLoadMore = result.page < result.totalPages
                                                                            }
                                                                            .onFailure { exploreError = it.message ?: "Não foi possível carregar mais franquias." }
                                                                        exploreFranchisesLoading = false
                                                                    }
                                                                },
                                                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                                                enabled = !exploreFranchisesLoading,
                                                                colors = ButtonDefaults.buttonColors(containerColor = Purple)
                                                            ) {
                                                                if (exploreFranchisesLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AdaptiveContent, strokeWidth = 2.dp)
                                                                else Text("Carregar mais franquias", color = AdaptiveContent, fontWeight = FontWeight.Bold)
                                                            }
                                                        } else {
                                                            Text("Você chegou ao fim das páginas disponíveis no TMDB.", color = Muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(12.dp))
                                                        }
                                                        if (exploreError.isNotBlank() && exploreFranchises.isNotEmpty()) Text(exploreError, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
                                                    }
                                                }
                                            }
                                        } else {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(onClick = { selectedExploreFranchise = null }) { Text("‹ Franquias", color = Purple) }
                                                Text(selectedExploreFranchise!!.name, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                                            }
                                            Text("FILMES EM ORDEM DE LANÇAMENTO", color = Muted, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.sp)
                                            LazyColumn(state = exploreFranchiseMoviesState, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(start = 2.dp, end = 2.dp, bottom = 22.dp)) {
                                                items(selectedExploreFranchise!!.parts.chunked(3), key = { row -> "franchise-films-${row.firstOrNull()?.id ?: 0}" }) { rowItems ->
                                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                                        rowItems.forEach { item ->
                                                            val savedMedia = all.firstOrNull { it.tmdbId == item.id && it.mediaType == "movie" }
                                                            ExploreMediaCard(item, savedMedia, Modifier.weight(1f)) {
                                                                detailItem = item
                                                                detailReturnPage = "Explorar"
                                                                navigateTo("Detalhes")
                                                            }
                                                        }
                                                        repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                    Text(when (exploreCategory) { "trending" -> "Em alta nesta semana"; "popular" -> "Os títulos mais populares"; "top_rated" -> "Os mais bem avaliados"; else -> if (exploreType == "movie") "Lançamentos futuros nos cinemas" else "Séries com estreia futura confirmada" }, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    if (exploreLoading && exploreResults.isEmpty()) {
                                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Purple) }
                                    } else if (exploreError.isNotBlank() && exploreResults.isEmpty()) {
                                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text(exploreError, color = Muted) }
                                    } else {
                                        LazyColumn(state = exploreListState, modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(start = 2.dp, end = 2.dp, bottom = 22.dp)) {
                                            items(exploreResults.chunked(3), key = { row -> "explore-" + (row.firstOrNull()?.id ?: 0) }) { rowItems ->
                                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                                    rowItems.forEach { item ->
                                                        val savedMedia = all.firstOrNull { it.tmdbId == item.id && it.mediaType == item.type }
                                                        ExploreMediaCard(item, savedMedia, Modifier.weight(1f)) {
                                                            detailItem = item
                                                            detailReturnPage = "Explorar"
                                                            navigateTo("Detalhes")
                                                            if (item.type == "tv" && apiKey.isNotBlank()) lifecycleScope.launch {
                                                                detailLoading = true
                                                                val imported = runCatchingCancellable { TmdbClient.seriesSeasons(item.id, apiKey) }.getOrDefault("[]")
                                                                val savedProgress = dao.findByTmdbId(item.id, "tv")?.seasonProgress.orEmpty()
                                                                detailSeasons = mergeSavedSeasonProgress(imported, savedProgress)
                                                                detailLoading = false
                                                            }
                                                        }
                                                    }
                                                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                                                }
                                            }
                                            if (exploreCanLoadMore) item {
                                                Button(onClick = { if (!exploreLoading) lifecycleScope.launch { exploreLoading = true; val nextPage = explorePage + 1; val genreId = if (exploreGenre == "Todos") null else exploreGenres(exploreType).firstOrNull { it.first == exploreGenre }?.second; runCatchingCancellable { TmdbClient.catalog(exploreType, exploreCategory, nextPage, genreId, apiKey, exploreYearPeriod).filter { it.posterPath != null } }.onSuccess { items -> val filteredItems = items.filter { yearMatches(it.year, exploreYearPeriod) }; val newItems = filteredItems.filter { candidate -> exploreResults.none { it.id == candidate.id && it.type == candidate.type } }; exploreResults = exploreResults + newItems; explorePage = nextPage; exploreCanLoadMore = items.size >= 20 }.onFailure { exploreError = it.message ?: "Falha ao carregar mais títulos." }; exploreLoading = false } }, modifier = Modifier.fillMaxWidth(), enabled = !exploreLoading) { if (exploreLoading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Text("Carregar mais títulos") }
                                            }
                                            if (exploreError.isNotBlank()) item { Text(exploreError, color = Color(0xFFFF8A8A), fontSize = 11.sp) }
                                        }
                                    }
                                    }
                                }
                            }
                            "Buscar" -> {
                                OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Nome do filme ou série") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = RoundedCornerShape(15.dp))
                                Spacer(Modifier.height(8.dp))
                                var searchPeriodMenu by remember { mutableStateOf(false) }
                                Box(Modifier.fillMaxWidth()) {
                                    Button(onClick = { searchPeriodMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Período: $searchYearPeriod  ▾") }
                                    DropdownMenu(expanded = searchPeriodMenu, onDismissRequest = { searchPeriodMenu = false }) {
                                        listOf("Todos", "2020–atual", "2010–2019", "2000–2009", "1990–1999", "1980–1989", "Antes de 1980").forEach { period -> DropdownMenuItem(text = { Text(period) }, onClick = { searchYearPeriod = period; searchPeriodMenu = false }) }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = {
                                    if (apiKey.isBlank()) showKey = true
                                    else { busy = true; lifecycleScope.launch {
                                        try { results = TmdbClient.search(query.trim(), apiKey); message = if (results.isEmpty()) "Nenhum título encontrado." else "${results.size} resultados encontrados." }
                                        catch (e: Exception) { message = e.message ?: "Falha na pesquisa." }
                                        finally { busy = false }
                                    } }
                                }, enabled = query.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth()) {
                                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Search, null)
                                    Spacer(Modifier.width(8.dp)); Text(if (busy) "Pesquisando..." else "Pesquisar no TMDB")
                                }
                                Text(message, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
                                LazyColumn(state = searchResultsState, modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                                    items(results.filter { yearMatches(it.year, searchYearPeriod) }, key = { "${it.type}-${it.id}" }) { item ->
                                        val saved = all.any { it.tmdbId == item.id && it.mediaType == item.type }
                                        SearchCard(item, onOpen = {
                                            detailItem = item
                                            navigateTo("Detalhes")
                                            if (item.type == "tv" && apiKey.isNotBlank()) lifecycleScope.launch {
                                                detailLoading = true
                                                val imported = runCatchingCancellable { TmdbClient.seriesSeasons(item.id, apiKey) }.getOrDefault("[]")
                                                val savedProgress = dao.findByTmdbId(item.id, "tv")?.seasonProgress.orEmpty()
                                                detailSeasons = mergeSavedSeasonProgress(imported, savedProgress)
                                                detailLoading = false
                                            }
                                        })
                                    }
                                }
                            }
                            "Detalhes" -> {
                                val selectedTitle = detailItem
                                if (selectedTitle != null) {
                                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                                        item {
                                            if (!detailBackdropPath.isNullOrBlank()) {
                                                Box(Modifier.fillMaxWidth().height(205.dp).background(Panel, RoundedCornerShape(18.dp))) {
                                                    AsyncImage(
                                                        model = "https://image.tmdb.org/t/p/w780$detailBackdropPath",
                                                        contentDescription = "Imagem cinematográfica de ${selectedTitle.title}",
                                                        modifier = Modifier.fillMaxWidth().height(205.dp),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                    Box(Modifier.fillMaxWidth().height(205.dp).background(cineImageOverlayBrush()))
                                                    Column(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Text(selectedTitle.title, color = AdaptiveContent, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                                                        Text("${if (selectedTitle.type == "tv") "SÉRIE" else "FILME"}  •  ${selectedTitle.year}", color = AdaptiveContent.copy(alpha = .88f), fontSize = 11.sp)
                                                         TmdbRatingLine(selectedTitle.tmdbVoteAverage)
                                                    }
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                                                if (!selectedTitle.posterPath.isNullOrBlank()) {
                                                    Column(Modifier.width(120.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Box(
                                                            modifier = Modifier.fillMaxWidth().height(178.dp)
                                                                .background(Panel, RoundedCornerShape(12.dp)).padding(6.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            AsyncImage(
                                                                model = "https://image.tmdb.org/t/p/w500${selectedTitle.posterPath}",
                                                                contentDescription = "Pôster completo de ${selectedTitle.title}",
                                                                modifier = Modifier.fillMaxSize(),
                                                                contentScale = ContentScale.Fit
                                                            )
                                                        }
                                                        Button(
                                                            onClick = {
                                                                if (!sharingRecommendation) {
                                                                    sharingRecommendation = true
                                                                    lifecycleScope.launch {
                                                                        try {
                                                                            val imageUri = createSimpleCineVersoShareCard(this@MainActivity, selectedTitle, apiKey)
                                                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                                                type = "image/png"
                                                                                putExtra(Intent.EXTRA_STREAM, imageUri)
                                                                                clipData = android.content.ClipData.newUri(contentResolver, "Recomendação CineVerso", imageUri)
                                                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                                            }
                                                                            startActivity(Intent.createChooser(shareIntent, "Compartilhar recomendação"))
                                                                        } catch (error: Exception) {
                                                                            Toast.makeText(this@MainActivity, "Falha ao gerar a indicação: ${error.message ?: "verifique sua conexão"}", Toast.LENGTH_LONG).show()
                                                                        } finally {
                                                                            sharingRecommendation = false
                                                                        }
                                                                    }
                                                                }
                                                            },
                                                            modifier = Modifier.fillMaxWidth().height(34.dp),
                                                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                                                            enabled = !sharingRecommendation,
                                                            colors = ButtonDefaults.buttonColors(containerColor = PurpleSecondary, contentColor = AdaptiveContent)
                                                        ) {
                                                            if (sharingRecommendation) CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 2.dp, color = AdaptiveContent)
                                                            else Text("RECOMENDAR", fontWeight = FontWeight.Bold, fontSize = 9.sp, maxLines = 1, softWrap = false)
                                                        }
                                                    }
                                                }
                                                Column(Modifier.weight(1f)) {
                                                    Text(selectedTitle.title, color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                                     TmdbRatingLine(selectedTitle.tmdbVoteAverage)
                                                    Text("${if (selectedTitle.type == "tv") "Série" else "Filme"} • ${selectedTitle.year}", color = Muted)
                                                    if (selectedTitle.type == "movie") {
                                                        val minutes = detailRuntimeMinutes
                                                        val durationLabel = when {
                                                            detailRuntimeLoading -> "Duração: carregando..."
                                                            minutes == null -> "Duração: indisponível"
                                                            minutes >= 60 && minutes % 60 > 0 -> "Duração: ${minutes / 60}h${minutes % 60}"
                                                            minutes >= 60 -> "Duração: ${minutes / 60}h"
                                                            else -> "Duração: ${minutes}min"
                                                        }
                                                        Text(durationLabel, color = Muted, fontSize = 12.sp)
                                                    }
                                                    
                                                    Spacer(Modifier.height(8.dp))
                                                    Text(selectedTitle.overview.ifBlank { "Sinopse indisponível." }, color = Muted, fontSize = 13.sp)
                                                }
                                            }
                                            Spacer(Modifier.height(12.dp))
                                            Text("ELENCO PRINCIPAL", color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            when {
                                                detailCastLoading -> CircularProgressIndicator(color = Purple, modifier = Modifier.size(22.dp))
                                                detailCast.isEmpty() -> Text("Elenco indisponível para este título.", color = Muted, fontSize = 12.sp)
                                                else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                    items(detailCast, key = { it.id }) { member ->
                                                        Column(Modifier.width(104.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                            AsyncImage(model = member.profilePath?.let { "https://image.tmdb.org/t/p/w185$it" }, contentDescription = member.name, modifier = Modifier.fillMaxWidth().height(132.dp).background(Panel, RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                                                            Text(member.name, color = TextMain, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                                                            Text(member.character.ifBlank { "Personagem não informado" }, color = Muted, fontSize = 10.sp, maxLines = 2)
                                                        }
                                                    }
                                                }
                                            }
                                            detailFranchise?.let { franchise ->
                                                val today = java.time.LocalDate.now().toString()
                                                val releasedParts = franchise.parts.filter { part ->
                                                    val date = part.releaseDate.ifBlank {
                                                        part.year.takeIf { it.length >= 4 }?.let { "${it}-12-31" }.orEmpty()
                                                    }
                                                    date.isBlank() || date <= today
                                                }.distinctBy { it.id }
                                                val watchedCount = releasedParts.count { part ->
                                                    all.any { it.tmdbId == part.id && it.mediaType == "movie" && it.status == "WATCHED" }
                                                }
                                                val progress = if (releasedParts.isEmpty()) 0 else
                                                    (watchedCount * 100 / releasedParts.size).coerceIn(0, 100)
                                                val completed = releasedParts.isNotEmpty() && watchedCount == releasedParts.size
                                                val relatedParts = releasedParts.filterNot { it.id == selectedTitle.id }
                                                if (relatedParts.isNotEmpty()) {
                                                    Column(
                                                        Modifier.fillMaxWidth()
                                                            .background(Panel, RoundedCornerShape(16.dp))
                                                            .padding(14.dp),
                                                        verticalArrangement = Arrangement.spacedBy(9.dp)
                                                    ) {
                                                        Text("ASSISTA TAMBÉM", color = Purple, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, letterSpacing = 1.sp)
                                                        Text(franchise.name, color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            Text(
                                                                if (completed) "Franquia concluída" else "${progress}% concluída",
                                                                color = if (completed) AdaptiveCompleted else Purple,
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                            Text("$watchedCount de ${releasedParts.size} filmes", color = Muted, fontSize = 11.sp)
                                                        }
                                                        LinearProgressIndicator(
                                                            progress = { progress / 100f },
                                                            modifier = Modifier.fillMaxWidth().height(5.dp),
                                                            color = if (completed) Color(0xFF45B982) else Purple,
                                                            trackColor = Panel.copy(alpha = .9f)
                                                        )
                                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                            items(relatedParts, key = { it.id }) { part ->
                                                                val saved = all.firstOrNull { it.tmdbId == part.id && it.mediaType == "movie" }
                                                                Column(
                                                                    Modifier.width(104.dp).clickable {
                                                                        detailItem = part
                                                                    },
                                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                                ) {
                                                                    Box {
                                                                        AsyncImage(
                                                                            model = part.posterPath?.let { "https://image.tmdb.org/t/p/w342$it" },
                                                                            contentDescription = part.title,
                                                                            modifier = Modifier.fillMaxWidth().height(148.dp)
                                                                                .background(Night, RoundedCornerShape(9.dp)),
                                                                            contentScale = ContentScale.Crop
                                                                        )
                                                                        if (saved?.status == "WATCHED") {
                                                                            Text(
                                                                                "✓",
                                                                                color = AdaptiveCompleted,
                                                                                fontSize = 15.sp,
                                                                                fontWeight = FontWeight.ExtraBold,
                                                                                modifier = Modifier.align(Alignment.TopEnd)
                                                                                    .padding(6.dp)
                                                                                    .background(Night.copy(alpha = .82f), RoundedCornerShape(50))
                                                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                                                            )
                                                                        }
                                                                    }
                                                                    Text(part.title, color = TextMain, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 2, minLines = 2)
                                                                    Text(part.year.ifBlank { "Ano indisponível" }, color = Muted, fontSize = 9.sp)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            if (detailFranchiseLoading && detailFranchise == null) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    CircularProgressIndicator(color = Purple, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                                    Text("Verificando franquia…", color = Muted, fontSize = 11.sp)
                                                }
                                            }
                                            Spacer(Modifier.height(12.dp))
Text("TRAILER", color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            when {
                                                detailTrailerLoading -> Box(
                                                    Modifier.fillMaxWidth().height(190.dp),
                                                    contentAlignment = Alignment.Center
                                                ) { CircularProgressIndicator(color = Purple) }
                                                detailTrailer != null -> {
                                                    val trailer = detailTrailer!!
                                                    Box(
                                                        Modifier.fillMaxWidth().height(190.dp)
                                                            .background(Panel, RoundedCornerShape(14.dp)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        AsyncImage(
                                                            model = "https://img.youtube.com/vi/${trailer.key}/hqdefault.jpg",
                                                            contentDescription = "Miniatura do trailer de ${selectedTitle.title}",
                                                            modifier = Modifier.fillMaxSize(),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                        Text(
                                                            "▶",
                                                            color = AdaptiveContent,
                                                            fontSize = 34.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            modifier = Modifier.background(Color(0xFFE50914), RoundedCornerShape(50)).clickable {
                                                                val youtubeUrl = "https://www.youtube.com/watch?v=${trailer.key}"
                                                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(youtubeUrl)))
                                                            }.padding(horizontal = 22.dp, vertical = 10.dp)
                                                        )
                                                    }
                                                    Text(trailer.name, color = Muted, fontSize = 11.sp, maxLines = 2)
                                                }
                                                else -> Text("Trailer não encontrado no TMDB para este título.", color = Muted, fontSize = 12.sp)
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            val savedTitle = all.firstOrNull { it.tmdbId == selectedTitle.id && it.mediaType == selectedTitle.type }
                                            if (savedTitle != null) {
                                                val statusOptions = if (selectedTitle.type == "tv") {
                                                    listOf("WATCHLIST" to "Quero assistir", "WATCHING" to "Tô assistindo", "WATCHED" to "Já assisti")
                                                } else {
                                                    listOf("WATCHLIST" to "Quero assistir", "WATCHED" to "Já assisti")
                                                }
                                                val currentStatusLabel = statusOptions.firstOrNull { it.first == savedTitle.status }?.second ?: "Na minha lista"
                                                var statusMenuExpanded by remember(selectedTitle.id) { mutableStateOf(false) }
                                                Box(Modifier.fillMaxWidth()) {
                                                    Button(
                                                        onClick = { statusMenuExpanded = true },
                                                        modifier = Modifier.fillMaxWidth(),
                                                        colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = AdaptiveContent)
                                                    ) {
                                                        Text(currentStatusLabel.uppercase(), fontWeight = FontWeight.Bold)
                                                        Spacer(Modifier.width(6.dp))
                                                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Alterar status")
                                                    }
                                                    DropdownMenu(
                                                        expanded = statusMenuExpanded,
                                                        onDismissRequest = { statusMenuExpanded = false }
                                                    ) {
                                                        statusOptions.forEach { (newStatus, label) ->
                                                            DropdownMenuItem(
                                                                text = { Text(if (savedTitle.status == newStatus) "$label • ATUAL" else label) },
                                                                onClick = {
                                                                    statusMenuExpanded = false
                                                                    lifecycleScope.launch {
                                                                        val existing = dao.findByTmdbId(selectedTitle.id, selectedTitle.type)
                                                                        var media = existing ?: selectedTitle.toMediaItem()
                                                                        if (selectedTitle.type == "tv" && newStatus == "WATCHED") {
                                                                            if (media.seasonProgress.isBlank() && apiKey.isNotBlank()) {
                                                                                val imported = runCatchingCancellable { TmdbClient.seriesSeasons(selectedTitle.id, apiKey) }.getOrDefault("[]")
                                                                                val seasons = JSONArray(imported)
                                                                                var episodes = 0
                                                                                for (i in 0 until seasons.length()) episodes += seasons.optJSONObject(i)?.optInt("episodes", 0) ?: 0
                                                                                media = media.copy(totalSeasons = (0 until seasons.length()).count { seasons.optJSONObject(it)?.optInt("number", 0) ?: 0 > 0 }, totalEpisodes = episodes, seasonProgress = imported)
                                                                            }
                                                                            val completedProgress = markAllSeriesEpisodesWatched(media.seasonProgress.ifBlank { detailSeasons })
                                                                            val completedSeasons = JSONArray(completedProgress)
                                                                            val seasonCount = (0 until completedSeasons.length()).count { (completedSeasons.optJSONObject(it)?.optInt("number") ?: 0) > 0 }
                                                                            val episodeCount = (0 until completedSeasons.length()).sumOf { completedSeasons.optJSONObject(it)?.optJSONArray("episodeList")?.length() ?: 0 }
                                                                            media = media.copy(
                                                                                totalSeasons = seasonCount,
                                                                                totalEpisodes = episodeCount,
                                                                                watchedEpisodes = episodeCount,
                                                                                seasonProgress = completedProgress
                                                                            )
                                                                            detailSeasons = completedProgress
                                                                        }
                                                                        dao.insert(media.copy(status = newStatus, watchedAt = if (newStatus == "WATCHED") System.currentTimeMillis() else media.watchedAt))
                                                                    }
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                                Button(
                                                    onClick = {
                                                        lifecycleScope.launch {
                                                            val existing = dao.findByTmdbId(selectedTitle.id, selectedTitle.type)
                                                            if (existing != null) dao.delete(existing)
                                                        }
                                                    },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    colors = ButtonDefaults.buttonColors(containerColor = ThemeVariant, contentColor = Purple)
                                                ) { Text("REMOVER DA MINHA LISTA", color = AdaptiveContent, fontWeight = FontWeight.Bold) }
                                            } else {
                                                Text("ADICIONAR À MINHA LISTA", color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                (if (selectedTitle.type == "tv") listOf("WATCHLIST" to "Quero assistir", "WATCHING" to "Tô assistindo", "WATCHED" to "Já assisti") else listOf("WATCHLIST" to "Quero assistir", "WATCHED" to "Já assisti")).forEach { (status, label) ->
                                                    Button(onClick = {
                                                        lifecycleScope.launch {
                                                            var media = selectedTitle.toMediaItem()
                                                            if (selectedTitle.type == "tv" && media.seasonProgress.isBlank() && apiKey.isNotBlank()) {
                                                                val imported = runCatchingCancellable { TmdbClient.seriesSeasons(selectedTitle.id, apiKey) }.getOrDefault("[]")
                                                                val seasons = JSONArray(imported)
                                                                var episodes = 0
                                                                for (i in 0 until seasons.length()) episodes += seasons.optJSONObject(i)?.optInt("episodes", 0) ?: 0
                                                                media = media.copy(totalSeasons = (0 until seasons.length()).count { seasons.optJSONObject(it)?.optInt("number", 0) ?: 0 > 0 }, totalEpisodes = episodes, seasonProgress = imported)
                                                            }
                                                            if (selectedTitle.type == "tv" && status == "WATCHED") {
                                                                val completedProgress = markAllSeriesEpisodesWatched(media.seasonProgress.ifBlank { detailSeasons })
                                                                val completedSeasons = JSONArray(completedProgress)
                                                                val seasonCount = (0 until completedSeasons.length()).count { (completedSeasons.optJSONObject(it)?.optInt("number") ?: 0) > 0 }
                                                                val episodeCount = (0 until completedSeasons.length()).sumOf { completedSeasons.optJSONObject(it)?.optJSONArray("episodeList")?.length() ?: 0 }
                                                                media = media.copy(
                                                                    totalSeasons = seasonCount,
                                                                    totalEpisodes = episodeCount,
                                                                    watchedEpisodes = episodeCount,
                                                                    seasonProgress = completedProgress
                                                                    )
                                                                    detailSeasons = completedProgress
                                                            }
                                                            dao.insert(media.copy(status = status, watchedAt = if (status == "WATCHED") System.currentTimeMillis() else media.watchedAt))
                                                            // Mantém a tela de detalhes aberta após salvar o status; o usuário volta manualmente.
                                                        }
                                                    }, modifier = Modifier.fillMaxWidth()) { Text(label) }
                                                }
                                            }
                                            if (savedTitle != null) {
                                                Divider(color = Muted.copy(alpha = .25f))
                                                Text("SUA NOTA", color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                Text(if (personalRatingInput == 0) "Ainda não avaliado" else "$personalRatingInput/10", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    (1..10).forEach { rating ->
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .height(42.dp)
                                                                .clickable {
                                                                    personalRatingInput = rating
                                                                    lifecycleScope.launch {
                                                                        dao.update(savedTitle.copy(personalRating = rating))
                                                                    }
                                                                },
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                "★",
                                                                color = if (rating <= personalRatingInput) Color(0xFFFFC857) else Muted.copy(alpha = .45f),
                                                                fontSize = 23.sp
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            if (selectedTitle.type == "tv") {
                                                Spacer(Modifier.height(8.dp))
                                                Text("TEMPORADAS", color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                if (detailLoading) CircularProgressIndicator()
                                                else {
                                                    val seasons = JSONArray(detailSeasons)
                                                    if (seasons.length() == 0) Text("Dados de temporadas indisponíveis. Confira a conexão e a credencial TMDB.", color = Muted, fontSize = 12.sp)
                                                    for (i in 0 until seasons.length()) {
                                                        val season = seasons.optJSONObject(i) ?: continue
                                                        if (season.optInt("number") == 0) continue
                                                        val seasonNumber = season.optInt("number")
                                                        var seasonMenu by remember(seasonNumber) { mutableStateOf(false) }
                                                        var seasonExpanded by remember(seasonNumber) { mutableStateOf(false) }
                                                        val seasonStatus = season.optString("status", "WATCHLIST")
                                                        val episodeList = season.optJSONArray("episodeList") ?: JSONArray()
                                                        val watchedInSeason = (0 until episodeList.length()).count { episodeList.optJSONObject(it)?.optBoolean("watched", false) == true }
                                                        val seasonLabel = when (seasonStatus) { "WATCHED" -> "JÁ ASSISTIDA"; "WATCHING" -> "EM ANDAMENTO"; else -> "QUERO ASSISTIR" }
                                                        val seasonAccent = AdaptiveContent
                                                        val seasonBackground = when (seasonStatus) { "WATCHING" -> PurpleSecondary; "WATCHED" -> Color(0xFF24143A); else -> Panel }
                                                        Column(Modifier.fillMaxWidth().background(seasonBackground, RoundedCornerShape(12.dp)).padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                                Column(Modifier.weight(1f).clickable { seasonExpanded = !seasonExpanded }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                                    Text(season.optString("name"), color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                                                    Text("${watchedInSeason}/${episodeList.length()} episódios • ${season.optString("airDate")}", color = AdaptiveContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                                    Text(seasonLabel, color = seasonAccent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.7.sp)
                                                                }
                                                                Button(onClick = { seasonExpanded = !seasonExpanded }) { Text(if (seasonExpanded) "Recolher" else "Episódios", color = AdaptiveContent, fontWeight = FontWeight.Bold) }
                                                                Box {
                                                                    Button(onClick = { seasonMenu = true }) { Text("Status", color = AdaptiveContent, fontWeight = FontWeight.Bold) }
                                                                    DropdownMenu(expanded = seasonMenu, onDismissRequest = { seasonMenu = false }) {
                                                                        listOf("WATCHLIST" to "Quero assistir", "WATCHING" to "Tô assistindo", "WATCHED" to "Já assisti").forEach { (newStatus, label) ->
                                                                            DropdownMenuItem(text = { Text(label, color = AdaptiveContent, fontWeight = FontWeight.Bold) }, onClick = {
                                                                                if (newStatus == "WATCHED") {
                                                                                    for (j in 0 until episodeList.length()) episodeList.optJSONObject(j)?.put("watched", true)
                                                                                }
                                                                                season.put("status", newStatus)
                                                                                season.put("episodeList", episodeList)
                                                                                detailSeasons = seasons.toString()
                                                                                seasonMenu = false
                                                                                lifecycleScope.launch {
                                                                                    val existing = dao.findByTmdbId(selectedTitle.id, selectedTitle.type)
                                                                                    val current = existing ?: selectedTitle.toMediaItem()
                                                                                    val imported = JSONArray(detailSeasons)
                                                                                    val count = (0 until imported.length()).count { (imported.optJSONObject(it)?.optInt("number") ?: 0) > 0 }
                                                                                    val total = (0 until imported.length()).sumOf { imported.optJSONObject(it)?.optJSONArray("episodeList")?.length() ?: 0 }
                                                                                    val watched = (0 until imported.length()).sumOf { s -> val eps = imported.optJSONObject(s)?.optJSONArray("episodeList"); if (eps == null) 0 else (0 until eps.length()).count { eps.optJSONObject(it)?.optBoolean("watched", false) == true } }
                                                                                    dao.insert(current.copy(totalSeasons = count, totalEpisodes = total, watchedEpisodes = watched, seasonProgress = detailSeasons))
                                                                                }
                                                                            })
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                            if (seasonExpanded) {
                                                                if (episodeList.length() == 0) Text("Lista de episódios indisponível.", color = AdaptiveContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                                for (j in 0 until episodeList.length()) {
                                                                    val episode = episodeList.optJSONObject(j) ?: continue
                                                                    val watched = episode.optBoolean("watched", false)
                                                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                                        Checkbox(checked = watched, onCheckedChange = { checked ->
                                                                            episode.put("watched", checked)
                                                                            val allWatched = episodeList.length() > 0 && (0 until episodeList.length()).all { episodeList.optJSONObject(it)?.optBoolean("watched", false) == true }
                                                                            season.put("episodeList", episodeList)
                                                                            season.put("status", if (allWatched) "WATCHED" else if (checked || watchedInSeason > 0) "WATCHING" else "WATCHLIST")
                                                                            detailSeasons = seasons.toString()
                                                                            lifecycleScope.launch {
                                                                                val existing = dao.findByTmdbId(selectedTitle.id, selectedTitle.type)
                                                                                val current = existing ?: selectedTitle.toMediaItem()
                                                                                val imported = JSONArray(detailSeasons)
                                                                                val count = (0 until imported.length()).count { (imported.optJSONObject(it)?.optInt("number") ?: 0) > 0 }
                                                                                val total = (0 until imported.length()).sumOf { imported.optJSONObject(it)?.optJSONArray("episodeList")?.length() ?: 0 }
                                                                                val totalWatched = (0 until imported.length()).sumOf { s -> val eps = imported.optJSONObject(s)?.optJSONArray("episodeList"); if (eps == null) 0 else (0 until eps.length()).count { eps.optJSONObject(it)?.optBoolean("watched", false) == true } }
                                                                                dao.insert(current.copy(totalSeasons = count, totalEpisodes = total, watchedEpisodes = totalWatched, seasonProgress = detailSeasons))
                                                                            }
                                                                        })
                                                                        Column(Modifier.weight(1f)) {
                                                                            Text("E${episode.optInt("number")} • ${episode.optString("name")}", color = AdaptiveContent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                                            if (episode.optString("airDate").isNotBlank()) Text(episode.optString("airDate"), color = AdaptiveContent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            "Intelligence" -> {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("CINEVERSO INTELLIGENCE", color = Purple, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 1.2.sp)
                                    Text("Seu gosto. Seu próximo filme.", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                                    Text(
                                        if (intelligenceProfile.hasEnoughSignal)
                                            "Analisamos sua coleção, suas avaliações e seus favoritos para encontrar títulos com mais afinidade."
                                        else
                                            "Adicione títulos à sua lista, marque favoritos e avalie o que assistiu. O Intelligence ficará mais preciso conforme conhecer suas preferências.",
                                        color = Muted, fontSize = 12.sp
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(
                                            "ASSISTIDOS" to intelligenceProfile.watchedTitles.toString(),
                                            "AVALIADOS" to intelligenceProfile.ratedTitles.toString(),
                                            "FAVORITOS" to intelligenceProfile.favoriteTitles.toString()
                                        ).forEach { (label, value) ->
                                            Column(Modifier.weight(1f).background(Panel, RoundedCornerShape(12.dp)).padding(10.dp)) {
                                                Text(value, color = Purple, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                                Text(label, color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text("RECOMENDAÇÕES PARA VOCÊ", color = Purple, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                                        Button(onClick = { showIntelligenceResetDialog = true }) {
                                            Text("Reiniciar", color = Muted, fontSize = 10.sp)
                                        }
                                        Button(onClick = { intelligenceRefreshToken++ }, enabled = !intelligenceLoading) {
                                            Text(if (intelligenceLoading) "Atualizando..." else "Atualizar", color = Purple, fontSize = 10.sp)
                                        }
                                    }
                                    if (showIntelligenceResetDialog) {
                                        AlertDialog(
                                            onDismissRequest = { showIntelligenceResetDialog = false },
                                            title = { Text("Reiniciar aprendizado?") },
                                            text = {
                                                Text("Isso apagará somente os sinais de Gostei, Não é para mim e Já conheço usados pelo Intelligence. Sua Minha Lista, avaliações, favoritos e progresso continuarão intactos.")
                                            },
                                            confirmButton = {
                                                Button(onClick = {
                                                    intelligenceFeedback = emptySet()
                                                    intelligenceFeedbackMeta = emptySet()
                                                    prefs.edit()
                                                        .remove("intelligence_feedback")
                                                        .remove("intelligence_feedback_meta")
                                                        .apply()
                                                    showIntelligenceResetDialog = false
                                                    intelligenceRefreshToken++
                                                }) { Text("Reiniciar", color = Purple) }
                                            },
                                            dismissButton = {
                                                Button(onClick = { showIntelligenceResetDialog = false }) {
                                                    Text("Cancelar", color = Muted)
                                                }
                                            },
                                            containerColor = Panel,
                                            titleContentColor = TextMain,
                                            textContentColor = Muted
                                        )
                                    }
                                    Row(
                                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf("Todos", "Filmes", "Séries").forEach { option ->
                                            CineFilterChip(
                                                selected = intelligenceMediaFilter == option,
                                                onClick = { intelligenceMediaFilter = option },
                                                label = { Text(option, fontSize = 10.sp) }
                                            )
                                        }
                                        CineFilterChip(
                                            selected = intelligenceAffinityOnly,
                                            onClick = { intelligenceAffinityOnly = !intelligenceAffinityOnly },
                                            label = { Text("Só afinidade", fontSize = 10.sp) }
                                        )
                                        CineFilterChip(
                                            selected = intelligenceHighlyRatedOnly,
                                            onClick = { intelligenceHighlyRatedOnly = !intelligenceHighlyRatedOnly },
                                            label = { Text("Nota 7+", fontSize = 10.sp) }
                                        )
                                        CineFilterChip(
                                            selected = intelligenceRecentOnly,
                                            onClick = { intelligenceRecentOnly = !intelligenceRecentOnly },
                                            label = { Text("2020+", fontSize = 10.sp) }
                                        )
                                    }
                                    if (intelligenceMediaFilter != "Todos" || intelligenceAffinityOnly || intelligenceHighlyRatedOnly || intelligenceRecentOnly) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            Button(onClick = {
                                                intelligenceMediaFilter = "Todos"
                                                intelligenceAffinityOnly = false
                                                intelligenceHighlyRatedOnly = false
                                                intelligenceRecentOnly = false
                                            }) {
                                                Text("Limpar filtros", color = Purple, fontSize = 10.sp)
                                            }
                                        }
                                    }
                                    when {
                                        intelligenceLoading && intelligenceItems.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Purple) }
                                        intelligenceItems.isEmpty() -> Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                            Text(intelligenceError.ifBlank {
                                                if (intelligenceProfile.hasEnoughSignal)
                                                    "Seu perfil já tem sinais suficientes. Tente atualizar para buscar novas combinações no catálogo."
                                                else
                                                    "Adicione títulos à sua lista, marque favoritos e avalie o que assistiu para começar a formar seu perfil."
                                            }, color = Muted, fontSize = 12.sp)
                                            Spacer(Modifier.height(12.dp))
                                            if (apiKey.isBlank()) {
                                                Button(onClick = { showKey = true }) { Text("Configurar TMDB") }
                                            } else {
                                                Button(onClick = { intelligenceRefreshToken++ }, enabled = !intelligenceLoading) { Text("Tentar novamente") }
                                            }
                                        }
                                        else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                                            if (intelligenceError.isNotBlank()) item {
                                                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Text(intelligenceError, color = Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                                                    Button(onClick = { intelligenceRefreshToken++ }, enabled = !intelligenceLoading) { Text("Tentar", color = Purple, fontSize = 10.sp) }
                                                }
                                            }
                                            if (visibleIntelligenceItems.isEmpty()) item {
                                                Text(
                                                    "Nenhuma recomendação corresponde aos filtros selecionados.",
                                                    color = Muted,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
                                                )
                                            }
                                            items(visibleIntelligenceItems, key = { "${it.item.type}-${it.item.id}" }) { recommendation ->
                                                Row(
                                                    Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp))
                                                        .clickable {
                                                            detailItem = recommendation.item
                                                            navigateTo("Detalhes")
                                                        }.padding(10.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(Modifier.width(72.dp).height(108.dp)) {
                                                        AsyncImage(
                                                            model = recommendation.item.posterPath?.let { "https://image.tmdb.org/t/p/w185$it" },
                                                            contentDescription = recommendation.item.title,
                                                            modifier = Modifier.fillMaxSize().background(Night, RoundedCornerShape(8.dp)),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                    }
                                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Text(recommendation.item.title, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, minLines = 2)
                                                         TmdbRatingLine(recommendation.item.tmdbVoteAverage)
                                                        Text("${if (recommendation.item.type == "tv") "Série" else "Filme"} • ${recommendation.item.year}", color = Muted, fontSize = 10.sp, maxLines = 1)
                                                        Text("${if (recommendation.personalized) "AFINIDADE" else "RELEVÂNCIA"} • ${recommendation.score}%", color = Purple, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp)
                                                        recommendation.reasons.forEach { reason ->
                                                            Text("• $reason", color = Muted, fontSize = 10.sp, maxLines = 2)
                                                        }
                                                        val feedbackKey = "${recommendation.item.type}:${recommendation.item.id}"
                                                        val currentFeedback = intelligenceFeedbackMap[feedbackKey]
                                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            Button(
                                                                onClick = {
                                                                    updateIntelligenceFeedback(
                                                                        recommendation.item,
                                                                        if (currentFeedback == "LIKE") "" else "LIKE"
                                                                    )
                                                                },
                                                                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)
                                                            ) { Text(if (currentFeedback == "LIKE") "Gostei ✓" else "Gostei", color = if (currentFeedback == "LIKE") Purple else Muted, fontSize = 9.sp) }
                                                            Button(
                                                                onClick = {
                                                                    updateIntelligenceFeedback(
                                                                        recommendation.item,
                                                                        if (currentFeedback == "DISLIKE") "" else "DISLIKE"
                                                                    )
                                                                },
                                                                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)
                                                            ) { Text(if (currentFeedback == "DISLIKE") "Não é para mim ✓" else "Não é para mim", color = if (currentFeedback == "DISLIKE") Purple else Muted, fontSize = 9.sp) }
                                                            Button(
                                                                onClick = {
                                                                    updateIntelligenceFeedback(
                                                                        recommendation.item,
                                                                        if (currentFeedback == "KNOWN") "" else "KNOWN"
                                                                    )
                                                                },
                                                                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)
                                                            ) { Text(if (currentFeedback == "KNOWN") "Já conheço ✓" else "Já conheço", color = if (currentFeedback == "KNOWN") Purple else Muted, fontSize = 9.sp) }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            "Minha lista" -> {
                                if (filter == "Franquias") {
                                    val franchiseGroups = all
                                        .filter { it.mediaType == "movie" && it.franchiseId != null && it.franchiseId!! > 0 }
                                        .groupBy { it.franchiseId!! }
                                        .toList()
                                    val today = java.time.LocalDate.now().toString()
                                    val franchiseRows = franchiseGroups.mapNotNull { group ->
                                        val savedMovies = group.second.sortedWith(
                                            compareBy<MediaItem> { it.year.toIntOrNull() ?: Int.MAX_VALUE }.thenBy { it.title }
                                        )
                                        val franchiseData = myListFranchiseCollections.firstOrNull { it.id == group.first }
                                        val allParts = franchiseData?.parts ?: savedMovies.map { media ->
                                            TmdbResult(media.tmdbId ?: 0, media.title, media.mediaType, media.year, media.posterPath, media.overview, media.releaseDate, media.tmdbVoteAverage)
                                        }
                                        val releasedParts = allParts.filter { part ->
                                            val releaseDate = part.releaseDate.ifBlank {
                                                part.year.takeIf { it.length >= 4 }?.let { "$it-12-31" }.orEmpty()
                                            }
                                            releaseDate.isBlank() || releaseDate <= today
                                        }.distinctBy { it.id }
                                        if (releasedParts.isEmpty()) null else {
                                            val completed = franchiseData != null && releasedParts.all { part ->
                                                all.firstOrNull { it.tmdbId == part.id && it.mediaType == "movie" }?.status == "WATCHED"
                                            }
                                            Triple(group, releasedParts, completed)
                                        }
                                    }.sortedBy { row ->
                                        row.first.second.firstOrNull()?.franchiseName?.lowercase().orEmpty()
                                    }
                                    val visibleRows = franchiseRows.filter { row ->
                                        val ignored = ignoredFranchiseIds.contains(row.first.first.toString())
                                        when (franchiseView) {
                                            "Concluídas" -> row.third && !ignored
                                            "Ignoradas" -> ignored
                                            else -> !row.third && !ignored
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Button(onClick = { filter = lastNormalListFilter }) { Text("← Voltar para minha lista", color = Purple) }
                                    }
                                    Text("FRANQUIAS DA MINHA LISTA", color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        modifier = Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 3.dp)
                                    ) {
                                        items(listOf("Em andamento", "Concluídas", "Ignoradas")) { option ->
                                            CineFilterChip(
                                                selected = franchiseView == option,
                                                onClick = { franchiseView = option },
                                                label = { Text(option, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                    Text(
                                        when (franchiseView) {
                                            "Concluídas" -> "Franquias com todos os filmes lançados já assistidos."
                                            "Ignoradas" -> "Franquias ocultadas por você. É possível reativá-las."
                                            else -> "Somente filmes já lançados; próximos lançamentos entram automaticamente na estreia."
                                        },
                                        color = Muted,
                                        fontSize = 10.sp
                                    )
                                    if (visibleRows.isEmpty()) {
                                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            Text(
                                                when {
                                                    apiKey.isBlank() -> "Configure o TMDB para identificar as franquias."
                                                    franchiseView == "Concluídas" -> "Nenhuma franquia concluída ainda."
                                                    franchiseView == "Ignoradas" -> "Você não tem franquias ignoradas."
                                                    else -> "Não há franquias em andamento. As concluídas ficam na aba Concluídas."
                                                },
                                                color = Muted,
                                                fontSize = 12.sp
                                            )
                                        }
                                    } else {
                                        LazyColumn(
                                            state = myListFranchiseState,
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                            contentPadding = PaddingValues(vertical = 12.dp)
                                        ) {
                                            items(visibleRows, key = { it.first.first }) { row ->
                                                val group = row.first
                                                val franchiseParts = row.second
                                                val completed = row.third
                                                val franchiseMovies = group.second
                                                val franchiseData = myListFranchiseCollections.firstOrNull { it.id == group.first }
                                                val ignored = ignoredFranchiseIds.contains(group.first.toString())
                                                Column(
                                                    Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            franchiseData?.name?.takeIf { it.isNotBlank() }
                                                                ?: franchiseMovies.firstOrNull()?.franchiseName?.takeIf { it.isNotBlank() }
                                                                ?: "Franquia",
                                                            color = TextMain,
                                                            fontSize = 16.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Button(
                                                            onClick = { setFranchiseIgnored(group.first, !ignored) },
                                                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)
                                                        ) {
                                                            Text(if (ignored) "Reativar" else "Ignorar", color = Purple, fontSize = 10.sp)
                                                        }
                                                    }
                                                    Text(
                                                        "${franchiseParts.size} filmes lançados • ordem de lançamento",
                                                        color = Purple,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                        items(franchiseParts, key = { it.id }) { part ->
                                                            val saved = all.firstOrNull { it.tmdbId == part.id && it.mediaType == "movie" }
                                                            Column(Modifier.width(104.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                                Box(
                                                                    Modifier.fillMaxWidth().height(148.dp)
                                                                        .background(if (completed) Color(0xFF302044) else Night, RoundedCornerShape(8.dp))
                                                                        .clickable {
                                                                            detailItem = part
                                                                            detailReturnPage = "Minha lista"
                                                                            detailSeasons = saved?.seasonProgress?.ifBlank { "[]" } ?: "[]"
                                                                            navigateTo("Detalhes")
                                                                        },
                                                                    contentAlignment = Alignment.TopEnd
                                                                ) {
                                                                    AsyncImage(
                                                                        model = part.posterPath?.let { "https://image.tmdb.org/t/p/w342$it" },
                                                                        contentDescription = part.title,
                                                                        modifier = Modifier.fillMaxSize().background(if (completed) Color(0xFF302044) else Night, RoundedCornerShape(8.dp)),
                                                                        contentScale = ContentScale.Crop
                                                                    )
                                                                    if (completed) {
                                                                        Text(
                                                                            "CONCLUÍDO",
                                                                            color = AdaptiveContent,
                                                                            fontSize = 7.sp,
                                                                            fontWeight = FontWeight.ExtraBold,
                                                                            modifier = Modifier.padding(4.dp)
                                                                                .background(Purple, RoundedCornerShape(5.dp))
                                                                                .padding(horizontal = 5.dp, vertical = 3.dp)
                                                                        )
                                                                    }
                                                                }
                                                                Text(part.title, color = TextMain, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 2, minLines = 2)
                                                                Text(part.year.ifBlank { "Ano indisponível" }, color = Muted, fontSize = 9.sp)
                                                                if (saved == null) {
                                                                    Button(
                                                                        onClick = {
                                                                            lifecycleScope.launch {
                                                                                if (dao.findByTmdbId(part.id, "movie") == null) {
                                                                                    dao.insert(MediaItem(
                                                                                        tmdbId = part.id, title = part.title, mediaType = "movie",
                                                                                        year = part.year, posterPath = part.posterPath, overview = part.overview,
                                                                                        status = "WATCHLIST", releaseDate = part.releaseDate,
                                                                                        tmdbVoteAverage = part.tmdbVoteAverage, franchiseId = group.first,
                                                                                        franchiseName = franchiseData?.name ?: franchiseMovies.firstOrNull()?.franchiseName.orEmpty()
                                                                                    ))
                                                                                }
                                                                            }
                                                                        },
                                                                        modifier = Modifier.fillMaxWidth().height(34.dp),
                                                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                                                    ) { Text("+ Adicionar", fontSize = 9.sp, maxLines = 1) }
                                                                } else {
                                                                    Text(
                                                                        when (saved.status) {
                                                                            "WATCHED" -> "JÁ ASSISTI"
                                                                            "WATCHING" -> "TÔ ASSISTINDO"
                                                                            else -> "QUERO ASSISTIR"
                                                                        },
                                                                        color = if (completed) Purple else Purple,
                                                                        fontSize = 8.sp,
                                                                        fontWeight = FontWeight.ExtraBold,
                                                                        maxLines = 1
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                if (myListHeaderVisible) {
                                    var filterMenu by remember { mutableStateOf(false) }
                                    val hasActiveFilters = yearFilter != "Todos" || categoryFilter != "TODOS" || sortMode != "Inclusão (mais recente)"
                                    Row(
                                        Modifier.fillMaxWidth().padding(top = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf(
                                            Triple("Quero assistir", "▣", statusCounts["Quero assistir"] ?: 0),
                                            Triple("Tô assistindo", "▶", statusCounts["Tô assistindo"] ?: 0),
                                            Triple("Já assisti", "✓", statusCounts["Já assisti"] ?: 0)
                                        ).forEach { (statusOption, symbol, count) ->
                                            val selectedStatusColor by animateColorAsState(
                                                targetValue = if (filter == statusOption) Purple else Panel,
                                                animationSpec = tween(180),
                                                label = "status-card"
                                            )
                                            val selected = filter == statusOption
                                            Column(
                                                Modifier.weight(1f)
                                                    .height(104.dp)
                                                    .background(selectedStatusColor, RoundedCornerShape(10.dp))
                                                    .clickable { lastNormalListFilter = statusOption; filter = statusOption }
                                                    .padding(horizontal = 3.dp, vertical = 7.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                if (statusOption == "Quero assistir") {
                                                    Icon(Icons.Filled.Bookmark, contentDescription = statusOption, tint = AdaptiveContent.copy(alpha = if (selected) 1f else 0.78f), modifier = Modifier.size(15.dp))
                                                } else {
                                                    Text(symbol, color = AdaptiveContent.copy(alpha = if (selected) 1f else 0.78f), fontSize = 13.sp, fontWeight = FontWeight.Bold, lineHeight = 15.sp)
                                                }
                                                Text(
                                                    when (statusOption) {
                                                        "Quero assistir" -> "Quero assistir"
                                                        "Tô assistindo" -> "Assistindo"
                                                        else -> "Assistidos"
                                                    },
                                                    color = if (selected) AdaptiveContent else Muted,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                                Text(count.toString(), color = AdaptiveContent, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 17.sp)
                                                Text(
                                                    "${statusMovieCounts[statusOption] ?: 0} filmes",
                                                    color = AdaptiveContent.copy(alpha = if (selected) 0.88f else 0.62f),
                                                    fontSize = 8.sp,
                                                    lineHeight = 10.sp,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    "${statusSeriesCounts[statusOption] ?: 0} séries",
                                                    color = AdaptiveContent.copy(alpha = if (selected) 0.88f else 0.62f),
                                                    fontSize = 8.sp,
                                                    lineHeight = 10.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        Box(
                                            Modifier.weight(1f)
                                                .height(94.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (hasActiveFilters) PurpleSecondary else ThemeVariant)
                                                .clickable { filterMenu = true }
                                                .padding(horizontal = 3.dp, vertical = 7.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                Icon(Icons.Filled.FilterList, contentDescription = "Abrir filtros", tint = Purple, modifier = Modifier.size(21.dp))
                                                Text("Filtros", color = AdaptiveContent, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                                                if (hasActiveFilters) {
                                                    Box(Modifier.size(6.dp).background(Purple, RoundedCornerShape(50)))
                                                }
                                            }
                                            DropdownMenu(expanded = filterMenu, onDismissRequest = { filterMenu = false }) {

                                                DropdownMenuItem(text = { Text("TIPO DE CONTEÚDO", color = Purple, fontWeight = FontWeight.Bold) }, onClick = {}, enabled = false)
                                                listOf("TODOS" to "Todos", "FILMES" to "Filmes", "SÉRIES" to "Séries").forEach { (value, label) ->
                                                    DropdownMenuItem(
                                                        text = { Text((if (categoryFilter == value) "✓ " else "") + label) },
                                                        onClick = { categoryFilter = value; filterMenu = false }
                                                    )
                                                }
                                                Divider()
                                                DropdownMenuItem(text = { Text("DÉCADA DE LANÇAMENTO", color = Purple, fontWeight = FontWeight.Bold) }, onClick = {}, enabled = false)
                                                listDecadeOptions.forEach { decade ->
                                                    DropdownMenuItem(
                                                        text = { Text((if (yearFilter == decade) "✓ " else "") + decade) },
                                                        onClick = { yearFilter = decade; filterMenu = false }
                                                    )
                                                }
                                                Divider()
                                                DropdownMenuItem(text = { Text("ORDENAR POR", color = Purple, fontWeight = FontWeight.Bold) }, onClick = {}, enabled = false)
                                                listOf("A–Z", "Ano (mais recente)", "Inclusão (mais recente)", "Inclusão (mais antiga)").forEach { mode ->
                                                    DropdownMenuItem(
                                                        text = { Text((if (sortMode == mode) "✓ " else "") + mode) },
                                                        onClick = { sortMode = mode; filterMenu = false }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                }

                                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),
                                    state = myListGridState,
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(start = 2.dp, top = 8.dp, end = 2.dp, bottom = 22.dp)
                                ) {
                                    items(visible, key = { it.id }) { media ->
                                        Box(Modifier.fillMaxWidth()) {
                                            CompactMediaCard(media, Modifier.fillMaxWidth(), onRemove = { lifecycleScope.launch { dao.delete(media) } }) {
                                                detailItem = TmdbResult(media.tmdbId ?: 0, media.title, media.mediaType, media.year, media.posterPath, media.overview, media.releaseDate, media.tmdbVoteAverage)
                                                detailReturnPage = "Minha lista"
                                                detailSeasons = media.seasonProgress.ifBlank { "[]" }
                                                navigateTo("Detalhes")
                                                if (media.mediaType == "tv" && apiKey.isNotBlank()) lifecycleScope.launch {
                                                    detailLoading = true
                                                    val imported = runCatchingCancellable { TmdbClient.seriesSeasons(media.tmdbId ?: 0, apiKey) }.getOrDefault("[]")
                                                    val saved = runCatchingCancellable { JSONArray(media.seasonProgress) }.getOrNull()
                                                    val fresh = JSONArray(imported)
                                                    if (saved != null) {
                                                        for (i in 0 until fresh.length()) {
                                                            val season = fresh.optJSONObject(i) ?: continue
                                                            for (j in 0 until saved.length()) {
                                                                val oldSeason = saved.optJSONObject(j) ?: continue
                                                                if (oldSeason.optInt("number") == season.optInt("number")) {
                                                                    season.put("status", oldSeason.optString("status", "WATCHLIST"))
                                                                    val oldEpisodes = oldSeason.optJSONArray("episodeList")
                                                                    val newEpisodes = season.optJSONArray("episodeList")
                                                                    if (oldEpisodes != null && newEpisodes != null) {
                                                                        for (e in 0 until newEpisodes.length()) {
                                                                            val newEpisode = newEpisodes.optJSONObject(e) ?: continue
                                                                            for (oe in 0 until oldEpisodes.length()) {
                                                                                val oldEpisode = oldEpisodes.optJSONObject(oe) ?: continue
                                                                                if (oldEpisode.optInt("number") == newEpisode.optInt("number")) {
                                                                                    newEpisode.put("watched", oldEpisode.optBoolean("watched", false))
                                                                                    break
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                    break
                                                                }
                                                            }
                                                        }
                                                    }
                                                    detailSeasons = fresh.toString()
                                                    detailLoading = false
                                                }
                                            }
                                        }
                                    }
                                }
                                
                                }
                            }
                            "Franquias" -> {
                                Column(Modifier.weight(1f)) {
                                    Text("UNIVERSOS DE FRANQUIAS", color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text("Filmes relacionados, organizados pela ordem de lançamento.", color = Muted, fontSize = 11.sp)
                                    if (franchiseCollections.isEmpty()) {
                                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            Text(
                                                when {
                                                    apiKey.isBlank() -> "Configure o TMDB para identificar as franquias."
                                                    all.none { it.mediaType == "movie" && it.tmdbId != null } -> "Adicione filmes à sua coleção para descobrir franquias."
                                                    all.any { it.mediaType == "movie" && it.tmdbId != null && it.franchiseId == null } -> "Identificando os universos dos seus filmes…"
                                                    else -> "Nenhuma franquia foi identificada nos filmes da sua coleção."
                                                },
                                                color = Muted,
                                                fontSize = 12.sp
                                            )
                                        }
                                    } else {
                                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                                            items(franchiseCollections, key = { it.id }) { franchise ->
                                                Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text(franchise.name, color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                                    Text("${franchise.parts.size} filmes • ordem de lançamento", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    if (franchise.overview.isNotBlank()) Text(franchise.overview, color = Muted, fontSize = 11.sp, maxLines = 3)
                                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                        items(franchise.parts, key = { it.id }) { part ->
                                                            val saved = all.firstOrNull { it.tmdbId == part.id && it.mediaType == "movie" }
                                                            Column(Modifier.width(104.dp).clickable {
                                                                detailItem = part
                                                                detailReturnPage = "Franquias"
                                                                navigateTo("Detalhes")
                                                            }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                                AsyncImage(model = part.posterPath?.let { "https://image.tmdb.org/t/p/w342$it" }, contentDescription = part.title, modifier = Modifier.fillMaxWidth().height(148.dp).background(Night, RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                                                                Text(part.title, color = TextMain, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 2, minLines = 2)
                                                                Text(part.year.ifBlank { "Ano indisponível" }, color = Muted, fontSize = 9.sp)
                                                                Text(if (saved == null) "NÃO ADICIONADO" else when (saved.status) {
                                                                    "WATCHED" -> "JÁ ASSISTI"
                                                                    "WATCHING" -> "TÔ ASSISTINDO"
                                                                    else -> "QUERO ASSISTIR"
                                                                }, color = if (saved == null) Muted else Purple, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            "Insights" -> {
                                CineVersoInsightsScreen(all, Modifier.weight(1f))
                            }
                            "Calendário" -> {
                                val watched = all.filter { it.status == "WATCHED" && it.watchedAt != null }.sortedByDescending { it.watchedAt }
                                Text("Histórico de títulos marcados como assistidos", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp))
                                if (watched.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("Seus títulos concluídos aparecerão aqui.", color = Muted) }
                                else LazyColumn(state = calendarState, modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(watched, key = { it.id }) { media ->
                                        val date = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault()).format(java.util.Date(media.watchedAt!!))
                                        Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) { Text(media.title, fontWeight = FontWeight.Bold); Text("Concluído em $date", color = Muted, fontSize = 12.sp) }
                                            Text(if (media.mediaType == "tv") "SÉRIE" else "FILME", color = Purple, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                            "Roleta" -> {
                                Spacer(Modifier.height(22.dp))
                                Box(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp)).padding(22.dp), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("O QUE VAMOS ASSISTIR?", color = Purple, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                        Spacer(Modifier.height(16.dp))
                                        if (roulettePick == null) Text("Deixe a sorte decidir.", color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                        else {
                                            if (!roulettePick!!.posterPath.isNullOrBlank()) AsyncImage(model = "https://image.tmdb.org/t/p/w342${roulettePick!!.posterPath}", contentDescription = roulettePick!!.title, modifier = Modifier.width(120.dp).height(175.dp))
                                            Text(roulettePick!!.title, color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                            Text(if (roulettePick!!.mediaType == "tv") "Série" else "Filme", color = Muted)
                                        }
                                        Spacer(Modifier.height(18.dp))
                                        Button(onClick = { roulettePick = all.filter { it.status != "WATCHED" }.randomOrNull() ?: all.randomOrNull(); if (roulettePick == null) message = "Adicione títulos à coleção primeiro." }, modifier = Modifier.fillMaxWidth()) { Text("Sortear título") }
                                        Button(onClick = { navigateTo("Buscar") }) { Text("Adicionar mais títulos") }
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                            }
                            "Config." -> {
                                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("ATUALIZAÇÕES DO CINEVERSO", color = palette.third, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text("Confira se existe uma nova versão do aplicativo. Suas listas e seus dados permanecem salvos durante a atualização.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
                                Button(
                                    onClick = {
                                        if (!updateChecking) {
                                            updateChecking = true
                                            updateMessage = "Verificando a versão mais recente..."
                                            lifecycleScope.launch {
                                                val result = withContext(Dispatchers.IO) {
                                                    runCatchingCancellable {
                                                        val connection = (URL("https://api.github.com/repos/guibsilla-svg/CineVerse/releases?per_page=100").openConnection() as HttpURLConnection).apply {
                                                            connectTimeout = 15000
                                                            readTimeout = 15000
                                                            setRequestProperty("Accept", "application/vnd.github+json")
                                                            setRequestProperty("User-Agent", "CineVerso-Android")
                                                        }
                                                        try {
                                                            val releases = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
                                                            val latest = (0 until releases.length())
                                                                .map { releases.getJSONObject(it) }
                                                                .filter {
                                                                    it.optString("tag_name").removePrefix("v").startsWith("1.0.") &&
                                                                        !it.optBoolean("draft") && !it.optBoolean("prerelease")
                                                                }
                                                                .maxWithOrNull { a, b ->
                                                                    compareVersions(
                                                                        a.optString("tag_name").removePrefix("v"),
                                                                        b.optString("tag_name").removePrefix("v")
                                                                    )
                                                                }
                                                            val tag = latest?.optString("tag_name")?.removePrefix("v").orEmpty()
                                                            val assets = latest?.optJSONArray("assets")
                                                            val apk = assets?.let { array ->
                                                                (0 until array.length()).map { array.getJSONObject(it) }
                                                                    .firstOrNull { it.optString("name") == "cineverse.apk" }
                                                                    ?.optString("browser_download_url")
                                                            }
                                                            if (tag.isBlank() || apk?.startsWith("https://") != true) {
                                                                throw IllegalStateException("Não foi possível localizar o APK da versão estável.")
                                                            }
                                                            if (compareVersions(tag, BuildConfig.VERSION_NAME) > 0) tag to apk else null
                                                        } finally {
                                                            connection.disconnect()
                                                        }
                                                    }
                                                }
                                                result.fold(
                                                    onSuccess = { release ->
                                                        if (release == null) {
                                                            updateMessage = "Seu CineVerso já está atualizado (versão ${BuildConfig.VERSION_NAME})."
                                                        } else {
                                                            updateMessage = "Versão ${release.first} disponível. Iniciando o download..."
                                                            downloadAndInstallUpdate(release.second, release.first)
                                                        }
                                                    },
                                                    onFailure = {
                                                        updateMessage = "Não foi possível verificar agora. Confira sua conexão e tente novamente."
                                                    }
                                                )
                                                updateChecking = false
                                            }
                                        }
                                    },
                                    enabled = !updateChecking,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (updateChecking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                    else Text("Verificar atualizações")
                                }
                                if (updateMessage.isNotBlank()) {
                                    Text(updateMessage, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
                                }
                                Divider(color = Muted.copy(alpha = .25f))
                                Text("INTEGRAÇÃO TMDB", color = palette.third, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text("A chave fica salva neste aparelho e é usada para buscar títulos, sinopses, pôsteres e avaliações.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                                Button(onClick = { showKey = true }, modifier = Modifier.fillMaxWidth()) { Text(if (apiKey.isBlank()) "Configurar chave TMDB" else "Alterar chave TMDB") }
                                Divider(color = Muted.copy(alpha = .25f))
                                Text("BACKUP", color = palette.third, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Button(
                                    onClick = { backupExportPicker.launch("cineverso-backup-${java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.ROOT).format(java.util.Date())}.json") },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Exportar backup completo") }
                                Button(
                                    onClick = { backupImportPicker.launch(arrayOf("application/json", "text/*")) },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Restaurar backup") }
                                Text("Inclui coleção, notas, status, progresso por episódio, favoritos, preferências e aprendizado do Intelligence. A restauração mescla os registros com os dados existentes, sem apagar sua coleção. A chave da API não é incluída.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                                Divider(color = Muted.copy(alpha = .25f))
                                Text("NOTIFICAÇÕES", color = palette.third, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text("Escolha quais avisos deseja receber. As estreias de filmes consideram a data de lançamento no Brasil e são avisadas 15 dias antes. Os episódios são acompanhados em todas as séries marcadas como Tô assistindo.", color = Muted, fontSize = 12.sp)
                                Text("ESTREIAS DE FILMES", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { movieAlertsEnabled = true; prefs.edit().putBoolean("movie_release_alerts_enabled", true).apply(); notificationFeedback = "Alertas de estreias de filmes ativados neste aparelho." },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = if (movieAlertsEnabled) Color(0xFF238653) else palette.second, contentColor = AdaptiveContent)
                                    ) { Text("Ativar") }
                                    Button(
                                        onClick = { movieAlertsEnabled = false; prefs.edit().putBoolean("movie_release_alerts_enabled", false).apply(); notificationFeedback = "Alertas de estreias de filmes desativados." },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = if (!movieAlertsEnabled) Color(0xFFB43B4B) else palette.second, contentColor = AdaptiveContent)
                                    ) { Text("Desativar") }
                                }
                                Text("NOVOS EPISÓDIOS", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { episodeAlertsEnabled = true; prefs.edit().putBoolean("episode_alerts_enabled", true).apply(); notificationFeedback = "Alertas de novos episódios ativados para as séries em Tô assistindo." },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = if (episodeAlertsEnabled) Color(0xFF238653) else palette.second, contentColor = AdaptiveContent)
                                    ) { Text("Ativar") }
                                    Button(
                                        onClick = { episodeAlertsEnabled = false; prefs.edit().putBoolean("episode_alerts_enabled", false).apply(); notificationFeedback = "Alertas de novos episódios desativados." },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = if (!episodeAlertsEnabled) Color(0xFFB43B4B) else palette.second, contentColor = AdaptiveContent)
                                    ) { Text("Desativar") }
                                }
                                Button(
                                    onClick = {
                                        if (android.os.Build.VERSION.SDK_INT >= 33) {
                                            if (androidx.core.content.ContextCompat.checkSelfPermission(this@MainActivity, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                                notificationFeedback = "Permissão do Android já concedida. As notificações do CineVerso estão autorizadas."
                                            } else notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            val enabled = androidx.core.app.NotificationManagerCompat.from(this@MainActivity).areNotificationsEnabled()
                                            notificationFeedback = if (enabled) "Notificações permitidas pelo Android neste aparelho." else "Notificações bloqueadas. Abrindo as configurações do aplicativo."
                                            if (!enabled) startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Permitir notificações no Android") }
                                Button(
                                    onClick = {
                                        val workManager = WorkManager.getInstance(this@MainActivity)
                                        val request = OneTimeWorkRequestBuilder<EpisodeAlertWorker>()
                                            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                                            .build()
                                        notificationFeedback = "Verificação iniciada. Aguarde a consulta ao TMDB."
                                        workManager.enqueue(request)
                                        lifecycleScope.launch {
                                            try {
                                                val info = withContext(Dispatchers.IO) {
                                                    var latest: androidx.work.WorkInfo? = null
                                                    repeat(240) {
                                                        latest = workManager.getWorkInfoById(request.id).get()
                                                        if (latest?.state?.isFinished == true) return@withContext latest
                                                        kotlinx.coroutines.delay(500)
                                                    }
                                                    latest
                                                }
                                                notificationFeedback = info?.outputData?.getString("message") ?: if (info?.state == androidx.work.WorkInfo.State.SUCCEEDED) "Verificação concluída." else "A verificação ainda não terminou. Confira a conexão e tente novamente."
                                            } catch (_: Exception) {
                                                notificationFeedback = "Não foi possível obter o resultado da verificação. Tente novamente."
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Verificar alertas agora") }
                                if (notificationFeedback.isNotBlank()) Text(notificationFeedback, color = Muted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                                }
                            }

                            else -> {
                                Column(
                                    Modifier.weight(1f).fillMaxWidth().verticalScroll(homeScrollState),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    val featured = all.firstOrNull { it.title == featuredTitle && it.status == "WATCHLIST" && it.tmdbId != null }
                                    val selectedFeature = featured?.takeIf { verifiedFeaturedKey == "${it.mediaType}:${it.tmdbId}" }?.let {
                                        TmdbResult(it.tmdbId ?: 0, it.title, it.mediaType, it.year, it.posterPath, it.overview, it.releaseDate, it.tmdbVoteAverage)
                                    }
                                    val heroTitle = selectedFeature ?: visibleIntelligenceItems.firstOrNull()?.item
                                        ?: recommendedMovies.firstOrNull() ?: recommendedShows.firstOrNull()

                                    fun openHomeTitle(item: TmdbResult) {
                                        detailItem = item
                                        detailReturnPage = "Início"
                                        navigateTo("Detalhes")
                                        if (item.type == "tv" && apiKey.isNotBlank()) lifecycleScope.launch {
                                            detailLoading = true
                                            val imported = runCatchingCancellable { TmdbClient.seriesSeasons(item.id, apiKey) }.getOrDefault("[]")
                                            val savedProgress = dao.findByTmdbId(item.id, "tv")?.seasonProgress.orEmpty()
                                            detailSeasons = mergeSavedSeasonProgress(imported, savedProgress)
                                            detailLoading = false
                                        }
                                    }

                                    Row(
                                        Modifier.fillMaxWidth()
                                            .background(
                                                androidx.compose.ui.graphics.Brush.linearGradient(listOf(PurpleSecondary, Color(0xFF171321))),
                                                RoundedCornerShape(20.dp)
                                            )
                                            .clickable { rouletteSuggestion = null; showRouletteDialog = true }
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            Modifier.size(76.dp).background(ThemeVariant, RoundedCornerShape(18.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Canvas(Modifier.size(58.dp)) {
                                                val wheelColors = listOf(
                                                    Color(0xFF7839B5), Color(0xFFFFC857), Color(0xFF342044), Color(0xFFE05B72),
                                                    Color(0xFF7839B5), Color(0xFFFFC857), Color(0xFF342044), Color(0xFFE05B72)
                                                )
                                                wheelColors.forEachIndexed { index, color ->
                                                    drawArc(color, -90f + index * 45f, 44f, true)
                                                }
                                                drawCircle(Color.White, style = Stroke(2.dp.toPx()))
                                                drawCircle(Color(0xFF171321), radius = size.minDimension * .13f)
                                                val pointer = androidx.compose.ui.graphics.Path().apply {
                                                    moveTo(size.width * .5f, size.height * .02f)
                                                    lineTo(size.width * .39f, size.height * .20f)
                                                    lineTo(size.width * .61f, size.height * .20f)
                                                    close()
                                                }
                                                drawPath(pointer, Color.White)
                                            }
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("ROLETA CINEVERSO", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                            Text("Deixe a escolha por nossa conta", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                                            Text("Sua lista ou uma descoberta aleatória no catálogo.", color = Muted, fontSize = 11.sp)
                                            Spacer(Modifier.height(7.dp))
                                            Text("GIRAR AGORA  →", color = AdaptiveContent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                    Text("SUA PRÓXIMA SESSÃO", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.3.sp)
                                    if (heroTitle != null) {
                                        Card(
                                            onClick = { openHomeTitle(heroTitle) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(20.dp),
                                            colors = CardDefaults.cardColors(containerColor = Panel)
                                        ) {
                                            Box(Modifier.fillMaxWidth().height(218.dp)) {
                                                if (!heroTitle.posterPath.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = "https://image.tmdb.org/t/p/w780${heroTitle.posterPath}",
                                                        contentDescription = heroTitle.title,
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                } else {
                                                    Box(Modifier.fillMaxSize().background(Panel))
                                                }
                                                Box(
                                                    Modifier.fillMaxSize().background(
                                                        cineImageOverlayBrush()
                                                    )
                                                )
                                                Column(
                                                    Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp),
                                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Text(heroTitle.title, color = AdaptiveContent, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                                                     TmdbRatingLine(heroTitle.tmdbVoteAverage)
                                                    Text(
                                                        "${if (heroTitle.type == "tv") "Série" else "Filme"} • ${heroTitle.year.ifBlank { "Ano indisponível" }}",
                                                        color = AdaptiveContent.copy(alpha = .88f), fontSize = 11.sp
                                                    )
                                                    Text("VER DETALHES  →", color = AdaptiveContent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                                }
                                            }
                                        }
                                    } else if (intelligenceLoading) {
                                        Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(color = Purple)
                                        }
                                    } else {
                                        Text("Suas próximas indicações aparecerão aqui conforme o CineVerso conhecer seus gostos.", color = Muted, fontSize = 12.sp)
                                    }

                                    val personalizedPicks = visibleIntelligenceItems
                                        .filter { it.personalized && it.item.id != heroTitle?.id }
                                        .take(10)
                                    Text("COMBINA COM VOCÊ", color = Purple, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                    Text("Indicações que consideram sua coleção, seus favoritos e suas avaliações.", color = Muted, fontSize = 11.sp)
                                    if (personalizedPicks.isNotEmpty()) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(personalizedPicks, key = { "home-personal-${it.item.type}-${it.item.id}" }) { recommendation ->
                                                RecommendationCard(recommendation.item, all.firstOrNull { it.tmdbId == recommendation.item.id && it.mediaType == recommendation.item.type }) { openHomeTitle(recommendation.item) }
                                            }
                                        }
                                    } else if (intelligenceLoading) {
                                        Text("Analisando seu perfil cinematográfico…", color = Muted, fontSize = 12.sp)
                                    } else {
                                        Text(
                                            if (all.isEmpty()) "Adicione alguns filmes e séries à sua lista para começar a receber indicações personalizadas."
                                            else "Continue avaliando e marcando títulos como assistidos para aprimorar suas recomendações.",
                                            color = Muted, fontSize = 12.sp
                                        )
                                    }

                                    val unexpectedPicks = visibleIntelligenceItems
                                        .filter { !it.personalized && it.item.id != heroTitle?.id }
                                        .take(10)
                                    Text("SAIA DO ROTEIRO", color = Purple, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                    Text("Descobertas fora do seu padrão habitual, para ampliar seus horizontes.", color = Muted, fontSize = 11.sp)
                                    if (unexpectedPicks.isNotEmpty()) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(unexpectedPicks, key = { "home-unexpected-${it.item.type}-${it.item.id}" }) { recommendation ->
                                                RecommendationCard(recommendation.item, all.firstOrNull { it.tmdbId == recommendation.item.id && it.mediaType == recommendation.item.type }) { openHomeTitle(recommendation.item) }
                                            }
                                        }
                                    } else {
                                        val fallbackDiscoveries = (recommendedMovies + recommendedShows)
                                            .filter { item ->
                                                item.id != heroTitle?.id &&
                                                    all.none { it.tmdbId == item.id && it.mediaType == item.type }
                                            }
                                            .distinctBy { "${it.type}:${it.id}" }
                                            .take(8)
                                        if (fallbackDiscoveries.isNotEmpty()) {
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                items(fallbackDiscoveries, key = { "home-discovery-${it.type}-${it.id}" }) { item ->
                                                    RecommendationCard(item, all.firstOrNull { it.tmdbId == item.id && it.mediaType == item.type }) { openHomeTitle(item) }
                                                }
                                            }
                                        } else if (intelligenceLoading) {
                                            Text("Buscando novas possibilidades…", color = Muted, fontSize = 12.sp)
                                        } else {
                                            Text("Novas descobertas aparecerão aqui.", color = Muted, fontSize = 12.sp)
                                        }
                                    }


                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .background(Panel)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("Início", "Explorar", "Minha Lista", "Ajustes").forEach { destination ->
                                val targetPage = when (destination) {
                                    "Minha Lista" -> "Minha lista"
                                    "Ajustes" -> "Config."
                                    else -> destination
                                }
                                val selected = page == targetPage
                                val icon = when (destination) {
                                    "Início" -> Icons.Default.Home
                                    "Explorar" -> Icons.Default.Explore
                                    "Minha Lista" -> Icons.Default.Bookmark
                                    else -> Icons.Default.Settings
                                }
                                Column(
                                    modifier = Modifier.weight(1f)
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) Purple else ThemeVariant)
                                        .clickable { navigateTo(targetPage) }
                                        .padding(horizontal = 2.dp, vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        icon,
                                        contentDescription = destination,
                                        tint = if (selected) AdaptiveContent else Muted,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Text(
                                        destination,
                                        modifier = Modifier.fillMaxWidth(),
                                        color = if (selected) AdaptiveContent else Muted,
                                        fontSize = 9.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
                if (showRouletteDialog) {
                    val collectionOptions = all.filter { it.mediaType == rouletteType && it.status != "WATCHED" && it.tmdbId != null && yearMatches(it.year, rouletteYear) }
                        .map { media -> TmdbResult(media.tmdbId!!, media.title, media.mediaType, media.year, media.posterPath, media.overview, media.releaseDate, media.tmdbVoteAverage) }
                    val options = if (rouletteMode == "LIST") collectionOptions else emptyList()
                    val genreOptions = if (rouletteType == "movie") listOf(
                        "Todos" to null, "Ação" to 28, "Aventura" to 12, "Animação" to 16, "Comédia" to 35,
                        "Crime" to 80, "Documentário" to 99, "Drama" to 18, "Família" to 10751, "Fantasia" to 14,
                        "Ficção científica" to 878, "Mistério" to 9648, "Romance" to 10749, "Terror" to 27,
                        "Suspense" to 53, "Musical" to 10402, "Guerra" to 10752, "Faroeste" to 37
                    ) else listOf(
                        "Todos" to null, "Ação e aventura" to 10759, "Animação" to 16, "Comédia" to 35,
                        "Crime" to 80, "Documentário" to 99, "Drama" to 18, "Família" to 10751,
                        "Infantil" to 10762, "Mistério" to 9648, "Notícias" to 10763, "Reality" to 10764,
                        "Ficção científica e fantasia" to 10765, "Novela" to 10766, "Talk show" to 10767,
                        "Guerra e política" to 10768, "Western" to 37
                    )
                    val selectedGenreId = genreOptions.firstOrNull { it.first == rouletteGenre }?.second
                    fun startRoulette() {
                        if (rouletteSpinning || (rouletteMode == "LIST" && options.isEmpty())) return
                        rouletteSpinning = true
                        rouletteError = ""
                        rouletteSuggestion = null
                        rouletteScope.launch {
                            try {
                                val pool: List<TmdbResult> = if (rouletteMode == "LIST") options else {
                                    TmdbClient.discoverRandom(
                                        rouletteType, selectedGenreId,
                                        rouletteYear.takeIf { it != "Todos" }, apiKey, originalLanguages = listOf("en", "es")
                                    ).filter { candidate ->
                                        all.none { it.mediaType == candidate.type && it.tmdbId == candidate.id }
                                    }
                                }
                                rouletteCarouselItems = pool.shuffled().take(8)
                                rouletteWheelRotation.animateTo(
                                    rouletteWheelRotation.value + 1440f + (360..720).random(),
                                    animationSpec = tween(durationMillis = 3800, easing = FastOutSlowInEasing)
                                )
                                if (pool.isEmpty()) {
                                    rouletteError = "Não encontrei títulos com esse filtro. Tente outro gênero."
                                } else {
                                    rouletteSuggestion = if (rouletteMode == "LIST") pool.random() else TmdbClient.pickRouletteTitle(pool)
                                }
                            } catch (error: Exception) {
                                rouletteError = error.message ?: "Não foi possível consultar o catálogo. Confira sua conexão e a chave TMDB."
                            } finally {
                                rouletteSpinning = false
                            }
                        }
                    }
                    AlertDialog(
                        onDismissRequest = { if (!rouletteSpinning) showRouletteDialog = false },
                        title = { Text(if (rouletteSuggestion != null && !rouletteSpinning) "A roleta escolheu!" else "Roleta CineVerso", color = TextMain, fontWeight = FontWeight.ExtraBold) },
                        text = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(11.dp)) {
                                if (rouletteSuggestion != null && !rouletteSpinning) {
                                    val picked = rouletteSuggestion!!
                                    if (!picked.posterPath.isNullOrBlank()) AsyncImage(model = "https://image.tmdb.org/t/p/w342${picked.posterPath}", contentDescription = picked.title, modifier = Modifier.width(132.dp).height(190.dp), contentScale = ContentScale.Crop)
                                    Text(picked.title, color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("${if (picked.type == "tv") "Série" else "Filme"} • ${picked.year.ifBlank { "Ano indisponível" }}", color = Muted)
                                    Text(if (rouletteMode == "LIST") "Sorteado da sua coleção" else "Descoberta aleatória • ${rouletteGenre}", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Text("Hoje quem escolhe é o acaso.", color = Muted, fontSize = 13.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        if (rouletteMode == "LIST") {
                                            Button(onClick = { rouletteMode = "LIST"; rouletteSuggestion = null }, modifier = Modifier.weight(1f)) { Text("Minha lista") }
                                            Button(onClick = { rouletteMode = "DISCOVER"; rouletteSuggestion = null }, modifier = Modifier.weight(1f)) { Text("Descobrir") }
                                        } else {
                                            Button(onClick = { rouletteMode = "LIST"; rouletteSuggestion = null }, modifier = Modifier.weight(1f)) { Text("Minha lista") }
                                            Button(onClick = { rouletteMode = "DISCOVER"; rouletteSuggestion = null }, modifier = Modifier.weight(1f)) { Text("Descobrir") }
                                        }
                                    }
                                    Text(if (rouletteMode == "LIST") "Títulos da sua coleção que ainda não foram assistidos." else "Catálogo completo do TMDB: sorteio em páginas aleatórias, sem ficar preso aos títulos em alta." , color = Muted, fontSize = 11.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        CineFilterChip(selected = rouletteType == "movie", onClick = { rouletteType = "movie"; rouletteGenre = "Todos"; rouletteSuggestion = null; rouletteCarouselItems = emptyList() }, enabled = !rouletteSpinning, label = { Text("Filme") })
                                        CineFilterChip(selected = rouletteType == "tv", onClick = { rouletteType = "tv"; rouletteGenre = "Todos"; rouletteSuggestion = null; rouletteCarouselItems = emptyList() }, enabled = !rouletteSpinning, label = { Text("Série") })
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Box(Modifier.weight(1f)) {
                                            Button(onClick = { rouletteYearMenu = true }, modifier = Modifier.fillMaxWidth(), enabled = !rouletteSpinning) { Text("Ano: $rouletteYear") }
                                            DropdownMenu(expanded = rouletteYearMenu, onDismissRequest = { rouletteYearMenu = false }) {
                                                listOf("Todos", "2020–atual", "2010–2019", "2000–2009", "1990–1999", "1980–1989", "Antes de 1980").forEach { period -> DropdownMenuItem(text = { Text(period) }, onClick = { rouletteYear = period; rouletteSuggestion = null; rouletteYearMenu = false }) }
                                            }
                                        }
                                    }
                                    if (rouletteMode == "DISCOVER") {
                                        Box {
                                            Button(onClick = { rouletteGenreMenu = true }, modifier = Modifier.fillMaxWidth(), enabled = !rouletteSpinning) {
                                                Text("Gênero: $rouletteGenre  ▾")
                                            }
                                            DropdownMenu(expanded = rouletteGenreMenu, onDismissRequest = { rouletteGenreMenu = false }) {
                                                genreOptions.forEach { (name, _) ->
                                                    DropdownMenuItem(text = { Text(name) }, onClick = { rouletteGenre = name; rouletteSuggestion = null; rouletteGenreMenu = false })
                                                }
                                            }
                                        }
                                    } else {
                                        Text("Gênero: não aplicado à coleção pessoal.", color = Muted, fontSize = 10.sp)
                                    }
                                    val wheelItems = (if (rouletteMode == "LIST") options else rouletteCarouselItems).take(8)
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(350.dp)) {
                                        Box(Modifier.size(320.dp), contentAlignment = Alignment.Center) {
                                            Canvas(Modifier.fillMaxSize()) {
                                                val colors = listOf(
                                                    Color(0xFF302044), Color(0xFF21182F), Color(0xFF3A2452), Color(0xFF241B35),
                                                    Color(0xFF342044), Color(0xFF20182D), Color(0xFF39234D), Color(0xFF251A38)
                                                )
                                                val diameter = size.minDimension
                                                val inset = 5.dp.toPx()
                                                colors.forEachIndexed { index, color ->
                                                    drawArc(color, -112.5f + index * 45f, 43f, true,
                                                        topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                                                        size = androidx.compose.ui.geometry.Size(diameter - inset * 2, diameter - inset * 2))
                                                }
                                                drawCircle(Purple, radius = diameter / 2 - 2.dp.toPx(), style = Stroke(3.dp.toPx()))
                                                drawCircle(PurpleSecondary, radius = diameter * .31f, style = Stroke(2.dp.toPx()))
                                                drawCircle(Color(0xFF1A1324), radius = diameter * .245f)
                                            }
                                            Box(Modifier.size(320.dp).graphicsLayer { rotationZ = rouletteWheelRotation.value },
                                                contentAlignment = Alignment.Center) {
                                                wheelItems.forEachIndexed { index, poster ->
                                                    val angle = (index * (360f / maxOf(wheelItems.size, 1)) - 90f) * (Math.PI / 180.0)
                                                    val dx = (108.0 * kotlin.math.cos(angle)).toFloat()
                                                    val dy = (108.0 * kotlin.math.sin(angle)).toFloat()
                                                    Column(
                                                        modifier = Modifier.offset(x = dx.dp, y = dy.dp).width(76.dp)
                                                            .background(ThemeVariant, RoundedCornerShape(9.dp))
                                                            .padding(3.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally
                                                    ) {
                                                        AsyncImage(
                                                            model = poster.posterPath?.let { "https://image.tmdb.org/t/p/w185$it" },
                                                            contentDescription = poster.title,
                                                            modifier = Modifier.fillMaxWidth().height(104.dp)
                                                                .background(ThemeVariant, RoundedCornerShape(6.dp)),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                        Text(poster.title, color = AdaptiveContent, fontSize = 7.sp,
                                                            maxLines = 1, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                            Box(
                                                Modifier.size(112.dp)
                                                    .background(ThemeVariant, RoundedCornerShape(56.dp))
                                                    .padding(5.dp)
                                                    .background(Panel, RoundedCornerShape(56.dp))
                                                    .clickable(enabled = !rouletteSpinning && (rouletteMode == "DISCOVER" || options.isNotEmpty())) {
                                                        startRoulette()
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                androidx.compose.foundation.Image(
                                                    painter = painterResource(id = R.drawable.cineverse_logo_horizontal),
                                                    contentDescription = "Girar roleta CineVerso",
                                                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp).height(42.dp)
                                                )
                                            }
                                        }
                                        if (wheelItems.isEmpty()) Text(
                                            if (rouletteMode == "LIST") "Adicione títulos à sua lista" else "Gire para descobrir um título",
                                            color = Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp)
                                        )
                                    }
                                    Text(if (rouletteSpinning) "A sorte está sendo lançada..." else "Toque em GIRAR e deixe a roleta decidir!", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    if (rouletteError.isNotBlank()) Text(rouletteError, color = Color(0xFFFF8A8A), fontSize = 11.sp)
                                }
                            }
                        },
                        confirmButton = {
                            if (rouletteSuggestion != null && !rouletteSpinning) {
                                Button(onClick = {
                                    val picked = rouletteSuggestion!!
                                    detailItem = picked
                                    detailReturnPage = "Início"
                                    showRouletteDialog = false
                                    navigateTo("Detalhes")
                                    if (picked.type == "tv" && apiKey.isNotBlank()) lifecycleScope.launch {
                                        detailLoading = true
                                        val imported = runCatchingCancellable { TmdbClient.seriesSeasons(picked.id, apiKey) }.getOrDefault("[]")
                                        val savedProgress = dao.findByTmdbId(picked.id, "tv")?.seasonProgress.orEmpty()
                                        detailSeasons = mergeSavedSeasonProgress(imported, savedProgress)
                                        detailLoading = false
                                    }
                                }) { Text("Ver detalhes") }
                            } else {
                                Button(enabled = !rouletteSpinning && (rouletteMode == "DISCOVER" || options.isNotEmpty()), onClick = {
                                    startRoulette()
                                }) { Text(if (rouletteSpinning) "Girando..." else "GIRAR A ROLETA") }
                            }
                        },
                        dismissButton = {
                            Button(onClick = {
                                if (!rouletteSpinning) {
                                    if (rouletteSuggestion != null) rouletteSuggestion = null else showRouletteDialog = false
                                }
                            }) { Text(if (rouletteSuggestion != null && !rouletteSpinning) "Sortear novamente" else "Fechar") }
                        },
                        containerColor = Panel
                    )
                }
                                if (editingSeries != null) {
                    val series = editingSeries!!
                    AlertDialog(onDismissRequest = { editingSeries = null },
                        title = { Text("Progresso da série") },
                        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(series.title, color = Purple, fontWeight = FontWeight.Bold)
                            OutlinedTextField(value = seasonInput, onValueChange = { seasonInput = it.filter(Char::isDigit).take(3) }, label = { Text("Total de temporadas") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                            OutlinedTextField(value = totalEpisodesInput, onValueChange = { totalEpisodesInput = it.filter(Char::isDigit).take(4) }, label = { Text("Total de episódios") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                            OutlinedTextField(value = watchedEpisodesInput, onValueChange = { watchedEpisodesInput = it.filter(Char::isDigit).take(4) }, label = { Text("Episódios assistidos") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                        } },
                        confirmButton = { Button(onClick = {
                            val total = totalEpisodesInput.toIntOrNull()?.coerceAtLeast(0) ?: 0
                            val watched = (watchedEpisodesInput.toIntOrNull() ?: 0).coerceIn(0, if (total > 0) total else 9999)
                            lifecycleScope.launch { dao.update(series.copy(totalSeasons = seasonInput.toIntOrNull()?.coerceAtLeast(0) ?: 0, totalEpisodes = total, watchedEpisodes = watched)) }
                            editingSeries = null
                        }) { Text("Salvar") } },
                        dismissButton = { Button(onClick = { editingSeries = null }) { Text("Cancelar") } })
                }
                if (showKey) {
                    AlertDialog(onDismissRequest = { showKey = false }, title = { Text("Credencial da API TMDB") },
                        text = { Column { Text("Cole a API Read Access Token (Bearer) ou a API Key v3. Ambas ficam em themoviedb.org/settings/api."); Spacer(Modifier.height(8.dp)); OutlinedTextField(value = apiKey, onValueChange = { apiKey = it.trim() }, label = { Text("Token Bearer ou API Key v3") }, singleLine = true) } },
                        confirmButton = { Button(onClick = { prefs.edit().putString("tmdb_key", apiKey.trim()).apply(); showKey = false; message = "Chave salva neste aparelho." }) { Text("Salvar") } },
                        dismissButton = { Button(onClick = { showKey = false }) { Text("Cancelar") } })
                }
            }
        }
    }
}


private fun yearMatches(year: String, period: String): Boolean {
    val value = year.toIntOrNull() ?: return period == "Todos"
    val current = java.time.Year.now().value
    return when (period) {
        "2020–atual" -> value in 2020..current
        "2020–2029" -> value in 2020..2029
        "1970–1979" -> value in 1970..1979
        "1960–1969" -> value in 1960..1969
        "1950–1959" -> value in 1950..1959
        "Antes de 1950" -> value < 1950
        "2010–2019" -> value in 2010..2019
        "2000–2009" -> value in 2000..2009
        "1990–1999" -> value in 1990..1999
        "1980–1989" -> value in 1980..1989
        "Antes de 1980" -> value < 1980
        else -> true
    }
}

private fun compareVersions(first: String, second: String): Int {
    val a = first.split(".").map { it.toIntOrNull() ?: 0 }
    val b = second.split(".").map { it.toIntOrNull() ?: 0 }
    for (index in 0 until maxOf(a.size, b.size)) {
        val comparison = a.getOrElse(index) { 0 }.compareTo(b.getOrElse(index) { 0 })
        if (comparison != 0) return comparison
    }
    return 0
}

private fun exploreGenres(type: String): List<Pair<String, Int?>> = if (type == "tv") listOf(
    "Todos" to null, "Ação e aventura" to 10759, "Animação" to 16, "Comédia" to 35, "Crime" to 80,
    "Documentário" to 99, "Drama" to 18, "Família" to 10751, "Infantil" to 10762, "Mistério" to 9648,
    "Ficção científica e fantasia" to 10765, "Novela" to 10766, "Reality" to 10764, "Guerra e política" to 10768
) else listOf(
    "Todos" to null, "Ação" to 28, "Aventura" to 12, "Animação" to 16, "Comédia" to 35, "Crime" to 80,
    "Documentário" to 99, "Drama" to 18, "Família" to 10751, "Fantasia" to 14, "História" to 36,
    "Terror" to 27, "Mistério" to 9648, "Romance" to 10749, "Ficção científica" to 878, "Suspense" to 53
)


@Composable
private fun TmdbRatingLine(value: Double, modifier: Modifier = Modifier) {
    if (value > 0.0) {
        Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("★", color = Color(0xFFFFC928), fontSize = 16.sp, lineHeight = 18.sp)
            Text("%.1f".format(java.util.Locale("pt", "BR"), value.coerceIn(0.0, 10.0)), color = TextMain, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CinematicCatalogCard(item: TmdbResult, savedMedia: MediaItem?, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    Column(modifier.clickable(onClick = onOpen), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!item.posterPath.isNullOrBlank()) {
            AsyncImage(
                model = "https://image.tmdb.org/t/p/w342${item.posterPath}",
                contentDescription = item.title,
                modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(9.dp)),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(Panel, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("CineVerso", color = Purple, fontSize = 11.sp)
            }
        }
        Box(Modifier.fillMaxWidth().height(18.dp).padding(start = 1.dp), contentAlignment = Alignment.CenterStart) {
            TmdbRatingLine(item.tmdbVoteAverage)
        }
        Text(item.title, color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 2, minLines = 2, lineHeight = 15.sp)
        Text(item.year.ifBlank { "Ano indisponível" }, color = Muted, fontSize = 10.sp, maxLines = 1)
        Box(Modifier.fillMaxWidth().height(27.dp), contentAlignment = Alignment.CenterStart) {
            if (savedMedia != null && savedMedia.personalRating > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text("SUA NOTA", color = Color(0xFFC58BFF), fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp, lineHeight = 9.sp)
                    Text("${savedMedia.personalRating}/10", color = Color(0xFFD5A5FF), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 15.sp)
                }
            } else if (savedMedia != null) {
                val label = when (savedMedia.status) {
                    "WATCHED" -> "JÁ ASSISTI"
                    "WATCHING" -> "TÔ ASSISTINDO"
                    else -> "QUERO ASSISTIR"
                }
                Text(label, color = Purple, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ExploreMediaCard(item: TmdbResult, savedMedia: MediaItem?, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    CinematicCatalogCard(item, savedMedia, modifier, onOpen)
}
@Composable
private fun CineFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    label: @Composable () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.height(32.dp),
        label = label,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = ThemeVariant,
            labelColor = TextMain,
            selectedContainerColor = Purple,
            selectedLabelColor = AdaptiveContent,
            disabledContainerColor = Panel,
            disabledLabelColor = Muted.copy(alpha = 0.55f)
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Purple else PurpleSecondary)
    )
}

@Composable
private fun CompactMediaCard(media: MediaItem, modifier: Modifier = Modifier, onRemove: () -> Unit, onOpen: () -> Unit) {
    var actionsExpanded by remember(media.id) { mutableStateOf(false) }
    Column(
        modifier.combinedClickable(onClick = onOpen, onLongClick = { actionsExpanded = true }),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (!media.posterPath.isNullOrBlank()) {
            AsyncImage(
                model = "https://image.tmdb.org/t/p/w342${media.posterPath}",
                contentDescription = media.title,
                modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(9.dp)),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(Panel, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                Text("CineVerso", color = Purple, fontSize = 11.sp)
            }
        }
        Row(Modifier.fillMaxWidth().height(18.dp).padding(start = 1.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (media.tmdbVoteAverage > 0.0) {
                Text("★", color = Color(0xFFFFC928), fontSize = 14.sp, lineHeight = 16.sp)
                Text("%.1f".format(java.util.Locale("pt", "BR"), media.tmdbVoteAverage.coerceIn(0.0, 10.0)), color = TextMain, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(media.title, color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 2, minLines = 2, lineHeight = 15.sp)
        Text(media.year.ifBlank { "Ano indisponível" }, color = Muted, fontSize = 10.sp, maxLines = 1)
        Box(Modifier.fillMaxWidth().height(27.dp), contentAlignment = Alignment.CenterStart) {
            if (media.personalRating > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text("SUA NOTA", color = Color(0xFFC58BFF), fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp, lineHeight = 9.sp)
                    Text("${media.personalRating}/10", color = Color(0xFFD5A5FF), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 15.sp)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp), contentAlignment = Alignment.TopEnd) {
            DropdownMenu(expanded = actionsExpanded, onDismissRequest = { actionsExpanded = false }) {
                DropdownMenuItem(
                    text = { Text("Remover conteúdo da lista") },
                    onClick = { actionsExpanded = false; onRemove() }
                )
            }
        }
    }
}
@Composable
private fun RecommendationCard(item: TmdbResult, savedMedia: MediaItem?, onOpen: () -> Unit) {
    CinematicCatalogCard(item, savedMedia, Modifier.width(116.dp), onOpen)
}

@Composable
private fun SearchCard(item: TmdbResult, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).clickable(onClick = onOpen).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!item.posterPath.isNullOrBlank()) {
            Box(Modifier.width(58.dp).height(84.dp)) {
                AsyncImage(model = "https://image.tmdb.org/t/p/w185${item.posterPath}", contentDescription = item.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = TextMain, fontWeight = FontWeight.Bold, maxLines = 2, minLines = 2)
             TmdbRatingLine(item.tmdbVoteAverage)
            Text("${if (item.type == "tv") "Série" else "Filme"} • ${item.year.ifBlank { "Ano indisponível" }}", color = Muted, fontSize = 12.sp, maxLines = 1)
            if (item.overview.isNotBlank()) Text(item.overview, color = Muted, fontSize = 11.sp, maxLines = 3)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("Detalhes", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MediaCard(media: MediaItem, favorite: Boolean, onFavorite: () -> Unit, onStatus: (String) -> Unit, onProgress: (Int) -> Unit, onEditProgress: () -> Unit, onDelete: () -> Unit, showStatusActions: Boolean = true) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            if (!media.posterPath.isNullOrBlank()) {
                Box(Modifier.width(76.dp).height(112.dp)) {
                    AsyncImage(model = "https://image.tmdb.org/t/p/w342${media.posterPath}", contentDescription = media.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(media.title, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2, minLines = 2)
                 TmdbRatingLine(media.tmdbVoteAverage)
                Text("${if (media.mediaType == "tv") "Série" else "Filme"} • ${media.year}", color = Muted, fontSize = 12.sp, maxLines = 1)
                if (media.personalRating > 0) Text("SUA NOTA • ${media.personalRating}/10", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                if (media.overview.isNotBlank()) Text(media.overview, color = Muted, fontSize = 12.sp, maxLines = 3, modifier = Modifier.padding(top = 4.dp))
                Button(onClick = onFavorite, contentPadding = PaddingValues(0.dp)) { Text(if (favorite) "♥ Favorito" else "♡ Favoritar", color = Purple) }
            }
        }
        if (media.mediaType == "tv") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("T${media.totalSeasons} • ${media.watchedEpisodes}${if (media.totalEpisodes > 0) "/${media.totalEpisodes}" else ""} episódios", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Button(onClick = onEditProgress) { Text("Editar") }
                Button(onClick = { onProgress(-1) }, enabled = media.watchedEpisodes > 0) { Text("−") }
                Button(onClick = { onProgress(1) }) { Text("+1") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val statusLabel = when {
                media.mediaType == "movie" && media.status == "WATCHING" -> "QUERO ASSISTIR"
                media.status == "WATCHLIST" -> "QUERO ASSISTIR"
                media.mediaType == "tv" && media.status == "WATCHING" -> "TÔ ASSISTINDO"
                media.status == "WATCHED" -> "JÁ ASSISTI"
                else -> "NA COLEÇÃO"
            }
            Text(statusLabel, color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp,
                modifier = Modifier.background(Night, RoundedCornerShape(20.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
            Spacer(Modifier.weight(1f))
            Button(onClick = onDelete, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("Excluir", color = Muted, fontSize = 11.sp) }
        }
        if (showStatusActions) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { onStatus("WATCHLIST") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 7.dp), colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = AdaptiveContent)) { Text("Quero assistir", fontSize = 10.sp) }
                if (media.mediaType == "tv") {
                    Button(onClick = { onStatus("WATCHING") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 7.dp), colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = AdaptiveContent)) { Text("Tô assistindo", fontSize = 10.sp) }
                }
                Button(onClick = { onStatus("WATCHED") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 7.dp), colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = AdaptiveContent)) { Text("Já assisti", fontSize = 10.sp) }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, detail: String) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(16.dp)) {
        Text(title.uppercase(), color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text(value, color = Purple, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        Text(detail, color = Muted, fontSize = 11.sp)
    }
}
