package br.com.minhamidia.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class TmdbResult(
    val id: Int,
    val title: String,
    val type: String,
    val year: String,
    val posterPath: String?,
    val overview: String,
    val releaseDate: String,
    val tmdbVoteAverage: Double = 0.0,
    val voteCount: Int = 0,
    val popularity: Double = 0.0,
    val genreIds: List<Int> = emptyList()
) {
    fun toMediaItem() = MediaItem(
        tmdbId = id,
        title = title,
        mediaType = type,
        year = year,
        posterPath = posterPath,
        overview = overview,
        releaseDate = releaseDate,
        tmdbVoteAverage = tmdbVoteAverage,
        genres = genreIds.joinToString(",")
    )
}

data class TmdbTrailer(val key: String, val name: String, val language: String)

private suspend inline fun <T> suspendRunCatchingCancellable(crossinline block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }

data class TmdbFranchise(val id: Int, val name: String, val overview: String, val parts: List<TmdbResult>, val posterPath: String? = null, val backdropPath: String? = null)
data class TmdbFranchisePage(val franchises: List<TmdbFranchise>, val page: Int, val totalPages: Int)
data class TmdbCastMember(val id: Int, val name: String, val character: String, val profilePath: String?)
data class TmdbIntelligenceMetadata(
    val language: String,
    val countries: List<String>,
    val castIds: List<Int>,
    val directorIds: List<Int>
)


data class TmdbShareCardDetails(
    val leadActor: String,
    val genres: List<String>,
    val backdropPath: String?,
    val stillPaths: List<String>,
    val fanartBackgroundUrl: String? = null,
    val fanartLogoUrl: String? = null,
    val fanartPosterUrl: String? = null,
    val fanartBannerUrl: String? = null,
    val fanartStillUrls: List<String> = emptyList(),
    val localizedTitle: String = "",
    val originalTitle: String = "",
    val posterPath: String? = null,
    val seasonsCount: Int = 0,
    val runtimeMinutes: Int = 0
)

object TmdbClient {
    // TMDB genre IDs are stable across languages. This local dictionary is a
    // deterministic fallback whenever the API returns an untranslated genre.
    private fun portugueseGenreName(id: Int, apiName: String): String {
        val names = mapOf(
            28 to "Ação", 12 to "Aventura", 16 to "Animação", 35 to "Comédia",
            80 to "Crime", 99 to "Documentário", 18 to "Drama", 10751 to "Família",
            14 to "Fantasia", 36 to "História", 27 to "Terror", 10402 to "Música",
            9648 to "Mistério", 10749 to "Romance", 878 to "Ficção científica",
            10770 to "Cinema para TV", 53 to "Suspense", 10752 to "Guerra",
            37 to "Faroeste", 10759 to "Ação e aventura", 10762 to "Infantil",
            10763 to "Notícias", 10764 to "Reality show", 10765 to "Ficção científica e fantasia",
            10766 to "Novela", 10767 to "Talk show", 10768 to "Guerra e política"
        )
        return names[id] ?: apiName
    }

    suspend fun search(query: String, credential: String): List<TmdbResult> =
        request("/search/multi", credential, mapOf(
            "query" to query,
            "language" to "pt-BR",
            "include_adult" to "false"
        ))

    suspend fun trendingMovies(credential: String): List<TmdbResult> =
        request("/trending/movie/week", credential, mapOf("language" to "pt-BR"))

    suspend fun trendingShows(credential: String): List<TmdbResult> =
        request("/trending/tv/week", credential, mapOf("language" to "pt-BR"))

    /** Catalog titles with a published release date and availability in Brazil. */
    suspend fun availableOnStreaming(type: String, credential: String, page: Int = 1): List<TmdbResult> {
        val media = if (type == "tv") "tv" else "movie"
        val dateKey = if (media == "tv") "first_air_date" else "primary_release_date"
        val params = mutableMapOf(
            "language" to "pt-BR",
            "watch_region" to "BR",
            "with_watch_monetization_types" to "flatrate|free|ads|rent|buy",
            "sort_by" to "popularity.desc",
            "include_adult" to "false",
            "vote_count.gte" to "10",
            "page" to page.coerceIn(1, 500).toString(),
            "${dateKey}.lte" to java.time.LocalDate.now().toString()
        )
        return request("/discover/$media", credential, params)
    }

    suspend fun isAvailableOnStreaming(id: Int, type: String, credential: String, region: String = "BR"): Boolean {
        if (id <= 0) return false
        val media = if (type == "tv") "tv" else "movie"
        val country = requestObject("/$media/$id/watch/providers", credential, mapOf("language" to "pt-BR"))
            .optJSONObject("results")
            ?.optJSONObject(region)
            ?: return false
        return listOf("flatrate", "free", "ads", "rent", "buy").any { key ->
            (country.optJSONArray(key)?.length() ?: 0) > 0
        }
    }

    suspend fun popularMovies(credential: String): List<TmdbResult> =
        request("/movie/popular", credential, mapOf("language" to "pt-BR"))

    suspend fun popularShows(credential: String): List<TmdbResult> =
        request("/tv/popular", credential, mapOf("language" to "pt-BR"))



    suspend fun catalog(type: String, category: String, page: Int, genreId: Int?, credential: String, yearPeriod: String = "Todos"): List<TmdbResult> {
        val mediaType = if (type == "tv") "tv" else "movie"
        if (category == "upcoming") {
            val dateKey = if (mediaType == "tv") "first_air_date" else "primary_release_date"
            val futureParams = mutableMapOf(
                "language" to "pt-BR",
                "include_adult" to "false",
                "sort_by" to "popularity.desc",
                "page" to page.coerceIn(1, 500).toString(),
                "${dateKey}.gte" to java.time.LocalDate.now().plusDays(1).toString()
            )
            if (mediaType == "movie") {
                futureParams["region"] = "BR"
                futureParams["with_release_type"] = "2|3"
            }
            if (genreId != null) futureParams["with_genres"] = genreId.toString()
            return request("/discover/$mediaType", credential, futureParams)
        }
        val endpoint = when (category) {
            "popular" -> "/$mediaType/popular"
            "top_rated" -> "/$mediaType/top_rated"
            "recent" -> if (mediaType == "tv") "/tv/airing_today" else "/movie/now_playing"
            "upcoming" -> if (mediaType == "tv") "/tv/on_the_air" else "/movie/upcoming"
            else -> "/trending/$mediaType/week"
        }
        val params = mutableMapOf("language" to "pt-BR", "page" to page.coerceIn(1, 500).toString())
        val bounds = yearPeriodBounds(yearPeriod)
        if (bounds != null) {
            if (mediaType == "tv") { params["first_air_date.gte"] = bounds.first; params["first_air_date.lte"] = bounds.second }
            else { params["primary_release_date.gte"] = bounds.first; params["primary_release_date.lte"] = bounds.second }
        }
        if (genreId != null || bounds != null) {
            if (genreId != null) params["with_genres"] = genreId.toString()
            params["sort_by"] = if (category == "top_rated") "vote_average.desc" else "popularity.desc"
            params["vote_count.gte"] = "20"
            params["include_adult"] = "false"
            return request("/discover/$mediaType", credential, params)
        }
        return request(endpoint, credential, params)
    }

    suspend fun discoverRandom(type: String, genreId: Int?, year: String?, credential: String, originalLanguages: List<String> = emptyList()): List<TmdbResult> {
        val endpoint = if (type == "tv") "/discover/tv" else "/discover/movie"
        val base = mutableMapOf(
            "language" to "pt-BR",
            "include_adult" to "false",
            "sort_by" to "popularity.desc",
            "page" to "1"
        )
        if (genreId != null) base["with_genres"] = genreId.toString()
        if (!year.isNullOrBlank()) {
            val bounds = yearPeriodBounds(year)
            if (bounds != null) {
                if (type == "tv") { base["first_air_date.gte"] = bounds.first; base["first_air_date.lte"] = bounds.second }
                else { base["primary_release_date.gte"] = bounds.first; base["primary_release_date.lte"] = bounds.second }
            } else base[if (type == "tv") "first_air_date_year" else "primary_release_year"] = year
        }
        if (originalLanguages.isNotEmpty()) base["with_original_language"] = originalLanguages.joinToString("|")
        val firstPage = requestObject(endpoint, credential, base)
        val totalPages = firstPage.optInt("total_pages", 1).coerceIn(1, 500)
        // Amostra páginas espalhadas pelo catálogo: mantém o universo amplo sem depender só da primeira página.
        val sampledPages = (1..totalPages).shuffled().take(minOf(4, totalPages))
        return sampledPages.flatMap { page ->
            base["page"] = page.toString()
            request(endpoint, credential, base)
        }.filter { it.posterPath != null }.distinctBy { it.id }
    }

    fun pickRouletteTitle(pool: List<TmdbResult>): TmdbResult? {
        if (pool.isEmpty()) return null
        val highRelevance = mutableListOf<TmdbResult>()
        val goodRelevance = mutableListOf<TmdbResult>()
        val discoveries = mutableListOf<TmdbResult>()
        pool.forEach { item ->
            val votes = item.voteCount.coerceAtLeast(0)
            val confidence = votes.toDouble() / (votes + 250.0)
            val bayesianRating = confidence * item.tmdbVoteAverage + (1.0 - confidence) * 6.2
            when {
                (bayesianRating >= 7.0 && votes >= 150) || (bayesianRating >= 6.5 && item.popularity >= 25.0) ->
                    highRelevance.add(item)
                bayesianRating >= 6.0 || item.popularity >= 8.0 -> goodRelevance.add(item)
                else -> discoveries.add(item)
            }
        }
        // 70/20/10 orienta as chances; se uma faixa estiver vazia, as outras recebem a chance disponível.
        val available = listOf(highRelevance, goodRelevance, discoveries).filter { it.isNotEmpty() }
        val selectedBand = when {
            highRelevance.isNotEmpty() && goodRelevance.isNotEmpty() && discoveries.isNotEmpty() ->
                when ((0 until 100).random()) { in 0..69 -> highRelevance; in 70..89 -> goodRelevance; else -> discoveries }
            highRelevance.isNotEmpty() && goodRelevance.isNotEmpty() ->
                if ((0 until 100).random() < 78) highRelevance else goodRelevance
            highRelevance.isNotEmpty() -> highRelevance
            goodRelevance.isNotEmpty() -> goodRelevance
            else -> discoveries
        }
        return selectedBand.random()
    }

    suspend fun cinematicBackdrop(id: Int, type: String, credential: String): String? {
        val endpoint = if (type == "tv") "tv" else "movie"
        return requestObject("/$endpoint/$id", credential, mapOf("language" to "pt-BR"))
            .optString("backdrop_path").takeIf { it.startsWith("/") }
    }

    suspend fun shareCardDetails(id: Int, type: String, credential: String): TmdbShareCardDetails {
        val endpoint = if (type == "tv") "tv" else "movie"
        val (details, credits, images) = coroutineScope {
            val detailsTask = async { requestObject("/$endpoint/$id", credential, mapOf("language" to "pt-BR")) }
            val creditsTask = async { requestObject("/$endpoint/$id/credits", credential, mapOf("language" to "pt-BR")) }
            val imagesTask = async { requestObject("/$endpoint/$id/images", credential, mapOf("include_image_language" to "pt,null,en")) }
            Triple(detailsTask.await(), creditsTask.await(), imagesTask.await())
        }
        val genresJson = details.optJSONArray("genres")
        val genres = buildList {
            if (genresJson != null) for (i in 0 until genresJson.length()) {
                val genre = genresJson.optJSONObject(i) ?: continue
                val id = genre.optInt("id", -1)
                val apiName = genre.optString("name").trim()
                val translated = portugueseGenreName(id, apiName)
                if (translated.isNotBlank() && !contains(translated)) add(translated)
            }
        }
        val leadActor = credits.optJSONArray("cast")?.optJSONObject(0)?.optString("name").orEmpty()
        val backdrops = images.optJSONArray("backdrops")
        // Use the official TMDB detail backdrop first when available. The old
        // narrow filter could leave the hero empty for titles whose artwork had
        // a slightly different aspect ratio or resolution.
        val detailBackdrop = details.optString("backdrop_path").takeIf { it.startsWith("/") }
        val backdropCandidates = backdrops?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                val image = array.optJSONObject(index) ?: return@mapNotNull null
                val path = image.optString("file_path")
                val ratio = image.optDouble("aspect_ratio", 0.0)
                val width = image.optInt("width", 0)
                if (path.startsWith("/") && ratio >= 1.20 && width >= 500) {
                    Triple(path, image.optDouble("vote_average", 0.0), width)
                } else null
            }.sortedWith(
                compareByDescending<Triple<String, Double, Int>> { it.second }
                    .thenByDescending { it.third }
            )
        }.orEmpty()
        val backdropPath = detailBackdrop
            ?: backdropCandidates.firstOrNull()?.first
        // For series, collect episode stills from multiple real seasons. Never fall back
        // to series backdrops, posters, banners or logos for the three scene screenshots.
        val episodeStills: List<String> = if (type == "tv") suspendRunCatchingCancellable<List<String>> {
            val seasons = details.optJSONArray("seasons")
            val seasonNumbers: List<Int> = seasons?.let { array ->
                (0 until array.length()).mapNotNull { array.optJSONObject(it)?.optInt("season_number") }
                    .filter { it > 0 }.take(4)
            } ?: emptyList()
            coroutineScope {
                seasonNumbers.map { seasonNumber ->
                    async<List<String>> {
                        val episodes = requestObject("/tv/$id/season/$seasonNumber", credential, mapOf("language" to "pt-BR"))
                            .optJSONArray("episodes")
                        episodes?.let { array ->
                            (0 until array.length()).mapNotNull { array.optJSONObject(it)?.optString("still_path") }
                                .filter { it.startsWith("/") }.distinct()
                        } ?: emptyList()
                    }
                }.awaitAll().flatten().distinct().take(9)
            }
        }.getOrDefault(emptyList()) else emptyList()
        // Only actual episode stills are accepted from TMDB for series. Movie backdrops
        // are not treated as verified screenshots; movie frames come from the dedicated
        // image-search provider in ShareCard.
        val stillPaths = if (type == "tv") episodeStills else emptyList()
        val fanart = suspendRunCatchingCancellable { FanartClient.artwork(id, type) }.getOrNull()
        return TmdbShareCardDetails(
            leadActor, genres, backdropPath, stillPaths,
            localizedTitle = details.optString(if (type == "tv") "name" else "title").ifBlank { details.optString(if (type == "tv") "original_name" else "original_title") },
            originalTitle = details.optString(if (type == "tv") "original_name" else "original_title").ifBlank { details.optString(if (type == "tv") "name" else "title") },
            posterPath = details.optString("poster_path").takeIf { it.startsWith("/") },
            seasonsCount = if (type == "tv") {
                details.optJSONArray("seasons")?.let { seasons ->
                    (0 until seasons.length()).count { index ->
                        (seasons.optJSONObject(index)?.optInt("season_number") ?: 0) > 0
                    }
                } ?: 0
            } else 0,
            runtimeMinutes = if (type == "movie") details.optInt("runtime", 0) else 0,
            fanartBackgroundUrl = fanart?.backgroundUrl,
            fanartLogoUrl = fanart?.logoUrl,
            fanartPosterUrl = fanart?.posterUrl,
            fanartBannerUrl = fanart?.bannerUrl,
            fanartStillUrls = fanart?.stillUrls.orEmpty()
        )
    }


    suspend fun franchiseForMovie(id: Int, credential: String): TmdbFranchise? {
        val details = requestObject("/movie/$id", credential, mapOf("language" to "pt-BR"))
        val collection = details.optJSONObject("belongs_to_collection") ?: return null
        val collectionId = collection.optInt("id").takeIf { it > 0 } ?: return null
        return franchiseCollection(collectionId, credential)
    }

    // Descobre coleções oficiais percorrendo o catálogo de filmes do TMDB.
    // Cada página é convertida em franquias sem repetir coleções já encontradas.
    suspend fun discoverFranchises(page: Int, credential: String): TmdbFranchisePage = coroutineScope {
        val safePage = page.coerceIn(1, 500)
        val catalog = requestObject(
            "/discover/movie",
            credential,
            mapOf(
                "language" to "pt-BR",
                "sort_by" to "popularity.desc",
                "include_adult" to "false",
                "page" to safePage.toString(),
                "vote_count.gte" to "5"
            )
        )
        val totalPages = catalog.optInt("total_pages", safePage).coerceIn(1, 500)
        val results = catalog.optJSONArray("results")
        val movieIds = results?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.optInt("id")?.takeIf { it > 0 }
            }
        }.orEmpty()
        // Bound detail and collection lookups to avoid bursts of parallel requests
        // when a popular catalog page contains many standalone movies.
        val lookupSemaphore = kotlinx.coroutines.sync.Semaphore(4)
        val collectionIds = movieIds.distinct().map { movieId ->
            async<Int?> {
                lookupSemaphore.acquire()
                try {
                    try {
                        requestObject("/movie/$movieId", credential, mapOf("language" to "pt-BR"))
                            .optJSONObject("belongs_to_collection")?.optInt("id")?.takeIf { it > 0 }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                } finally {
                    lookupSemaphore.release()
                }
            }
        }.awaitAll().filterNotNull().distinct()
        val franchises = collectionIds.map { collectionId ->
            async<TmdbFranchise?> {
                lookupSemaphore.acquire()
                try {
                    try {
                        franchiseCollection(collectionId, credential)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                } finally {
                    lookupSemaphore.release()
                }
            }
        }.awaitAll().filterNotNull()
            .filter { it.parts.isNotEmpty() }
            .sortedBy { it.name.lowercase(java.util.Locale.ROOT) }
        TmdbFranchisePage(franchises, safePage, totalPages)
    }

    suspend fun franchiseCollection(collectionId: Int, credential: String): TmdbFranchise? {
        if (collectionId <= 0) return null
        val collection = requestObject("/collection/$collectionId", credential, mapOf("language" to "pt-BR"))
        val parts = collection.optJSONArray("parts")
        val titles = buildList {
            if (parts != null) for (i in 0 until parts.length()) {
                val item = parts.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                if (title.isBlank()) continue
                val date = item.optString("release_date")
                add(TmdbResult(
                    id = item.optInt("id"),
                    title = title,
                    type = "movie",
                    year = date.take(4),
                    posterPath = item.optString("poster_path").takeIf { it.startsWith("/") },
                    overview = item.optString("overview"),
                    releaseDate = date,
                    tmdbVoteAverage = item.optDouble("vote_average", 0.0),
                    voteCount = item.optInt("vote_count", 0),
                    popularity = item.optDouble("popularity", 0.0)
                ))
            }
        }.sortedWith(compareBy<TmdbResult> { it.releaseDate.ifBlank { "9999" } }.thenBy { it.title })
        return TmdbFranchise(
            id = collection.optInt("id", collectionId),
            name = collection.optString("name").ifBlank { "Franquia" },
            overview = collection.optString("overview"),
            parts = titles,
            posterPath = collection.optString("poster_path").takeIf { it.startsWith("/") } ?: titles.firstOrNull()?.posterPath,
            backdropPath = collection.optString("backdrop_path").takeIf { it.startsWith("/") }
        )
    }

    /** Small, bounded metadata sample used only to personalize catalog discovery. */
    suspend fun intelligenceMetadata(id: Int, type: String, credential: String): TmdbIntelligenceMetadata {
        val endpoint = if (type == "tv") "tv" else "movie"
        val (details, credits) = coroutineScope {
            val detailTask = async { requestObject("/$endpoint/$id", credential, mapOf("language" to "pt-BR")) }
            val creditTask = async { requestObject("/$endpoint/$id/credits", credential, mapOf("language" to "pt-BR")) }
            detailTask.await() to creditTask.await()
        }
        val countries = buildList {
            val source = if (type == "tv") details.optJSONArray("origin_country") else details.optJSONArray("production_countries")
            if (source != null) for (i in 0 until source.length()) {
                val value = if (type == "tv") source.optString(i) else source.optJSONObject(i)?.optString("iso_3166_1").orEmpty()
                if (value.length == 2 && value !in this) add(value)
            }
        }.take(3)
        val cast = credits.optJSONArray("cast")
        val castIds = cast?.let { array ->
            (0 until minOf(array.length(), 6)).mapNotNull { array.optJSONObject(it)?.optInt("id")?.takeIf { idValue -> idValue > 0 } }
        }.orEmpty()
        val crew = credits.optJSONArray("crew")
        val crewCreators = crew?.let { array ->
            (0 until array.length()).mapNotNull { array.optJSONObject(it) }
                .filter { person ->
                    val job = person.optString("job")
                    if (type == "tv") job in setOf("Director", "Creator", "Executive Producer")
                    else job == "Director"
                }
                .mapNotNull { it.optInt("id").takeIf { personId -> personId > 0 } }
        }.orEmpty()
        // TMDB exposes TV creators in details.created_by; aggregate crew credits may omit them.
        val seriesCreators = if (type == "tv") {
            details.optJSONArray("created_by")?.let { array ->
                (0 until array.length()).mapNotNull { array.optJSONObject(it)?.optInt("id") }
                    .filter { it > 0 }
            }.orEmpty()
        } else emptyList()
        val directors = (crewCreators + seriesCreators).distinct().take(4)
        return TmdbIntelligenceMetadata(details.optString("original_language"), countries, castIds, directors)
    }

    internal fun intelligenceDiscoverParameters(
        type: String,
        genreIds: List<Int>,
        languages: List<String>,
        countries: List<String>,
        castIds: List<Int>,
        directorIds: List<Int>
    ): Map<String, String> {
        val media = if (type == "tv") "tv" else "movie"
        val dateKey = if (media == "tv") "first_air_date" else "primary_release_date"
        val params = mutableMapOf(
            "language" to "pt-BR", "sort_by" to "popularity.desc",
            "include_adult" to "false", "vote_count.gte" to "10", "page" to "1",
            "watch_region" to "BR",
            "with_watch_monetization_types" to "flatrate|free|ads|rent|buy",
            "${dateKey}.lte" to java.time.LocalDate.now().toString()
        )
        if (genreIds.isNotEmpty()) params["with_genres"] = genreIds.distinct().take(3).joinToString("|")
        if (languages.isNotEmpty()) params["with_original_language"] = languages.distinct().take(3).joinToString("|")
        if (countries.isNotEmpty()) params["with_origin_country"] = countries.distinct().take(3).joinToString("|")
        // TMDB exposes movie cast and crew as separate filters, while TV discovery
        // uses the unified with_people parameter for actors, directors and creators.
        if (media == "tv") {
            val peopleIds = (castIds + directorIds).distinct().take(8)
            if (peopleIds.isNotEmpty()) params["with_people"] = peopleIds.joinToString("|")
        } else {
            if (castIds.isNotEmpty()) params["with_cast"] = castIds.distinct().take(5).joinToString("|")
            if (directorIds.isNotEmpty()) params["with_crew"] = directorIds.distinct().take(3).joinToString("|")
        }
        return params
    }

    internal fun intelligenceGenreOnlyParameters(params: Map<String, String>): Map<String, String> =
        params.toMutableMap().apply {
            keys.removeAll(
                setOf(
                    "with_original_language", "with_origin_country",
                    "with_cast", "with_crew", "with_people"
                )
            )
        }

    suspend fun discoverIntelligence(
        type: String,
        genreIds: List<Int>,
        languages: List<String>,
        countries: List<String>,
        castIds: List<Int>,
        directorIds: List<Int>,
        credential: String
    ): List<TmdbResult> {
        val media = if (type == "tv") "tv" else "movie"
        val params = intelligenceDiscoverParameters(type, genreIds, languages, countries, castIds, directorIds)

        // The complete intersection is the most personalized query, but it can be
        // too restrictive for smaller profiles. Relax only one layer at a time:
        // keep taste-defining genres, then preserve language/country before falling
        // back to genre-only discovery. The caller may still blend trending titles.
        val strict = request("/discover/$media", credential, params)
        if (strict.size >= 12) return strict.distinctBy { it.id }

        val withoutPeople = params.toMutableMap().apply {
            remove("with_cast")
            remove("with_crew")
            remove("with_people")
        }
        val regional = request("/discover/$media", credential, withoutPeople)
        val combined = (strict + regional).distinctBy { it.id }
        if (combined.size >= 12 || genreIds.isEmpty()) return combined

        val genreOnly = intelligenceGenreOnlyParameters(params)
        val broad = request("/discover/$media", credential, genreOnly)
        return (combined + broad).distinctBy { it.id }
    }

    suspend fun cast(id: Int, type: String, credential: String): List<TmdbCastMember> {
        val endpoint = if (type == "tv") "tv" else "movie"
        val cast = requestObject("/$endpoint/$id/credits", credential, mapOf("language" to "pt-BR")).optJSONArray("cast") ?: return emptyList()
        return buildList {
            for (i in 0 until cast.length()) {
                val person = cast.optJSONObject(i) ?: continue
                val name = person.optString("name").trim()
                if (name.isBlank()) continue
                add(TmdbCastMember(person.optInt("id"), name, person.optString("character"), person.optString("profile_path").takeIf { it.startsWith("/") }))
                if (size >= 10) break
            }
        }
    }

    suspend fun trailer(id: Int, type: String, credential: String): TmdbTrailer? {
        val endpoint = if (type == "tv") "tv" else "movie"
        val videos = requestObject("/$endpoint/$id/videos", credential, mapOf(
            "language" to "pt-BR",
            "include_video_language" to "pt-BR,en,null"
        )).optJSONArray("results") ?: return null
        val candidates = (0 until videos.length()).mapNotNull { videos.optJSONObject(it) }
            .filter { it.optString("site") == "YouTube" && it.optString("key").isNotBlank() && it.optString("type") == "Trailer" }
        val selected = candidates.sortedWith(
            compareByDescending<JSONObject> { it.optBoolean("official") }
                .thenBy { when (it.optString("iso_639_1")) { "pt" -> 0; "en" -> 1; else -> 2 } }
                .thenByDescending { it.optString("published_at") }
        ).firstOrNull() ?: return null
        return TmdbTrailer(selected.optString("key"), selected.optString("name"), selected.optString("iso_639_1"))
    }

    suspend fun imageBackdrops(id: Int, type: String, credential: String): List<String> {
        val endpoint = if (type == "tv") "tv" else "movie"
        val images = requestObject("/$endpoint/$id/images", credential, mapOf(
            "include_image_language" to "pt,null"
        )).optJSONArray("backdrops") ?: return emptyList()
        return buildList {
            for (i in 0 until images.length()) {
                val path = images.optJSONObject(i)?.optString("file_path").orEmpty()
                if (path.startsWith("/") && !contains(path)) add(path)
                if (size == 3) break
            }
        }
    }


    suspend fun rating(id: Int, type: String, credential: String): Double {
        val endpoint = if (type == "tv") "tv" else "movie"
        return requestObject("/$endpoint/$id", credential, mapOf("language" to "pt-BR"))
            .optDouble("vote_average", 0.0)
    }

    suspend fun nextEpisodeInfo(id: Int, credential: String): JSONObject =
        requestObject("/tv/$id", credential, mapOf("language" to "pt-BR"))

    suspend fun movieReleaseInfo(id: Int, credential: String): JSONObject =
        requestObject("/movie/$id", credential, mapOf("language" to "pt-BR"))

    suspend fun movieBrazilReleaseDate(id: Int, credential: String): String? {
        val results = requestObject("/movie/$id/release_dates", credential, emptyMap())
            .optJSONArray("results") ?: return null
        val brazil = (0 until results.length())
            .mapNotNull { results.optJSONObject(it) }
            .firstOrNull { it.optString("iso_3166_1") == "BR" }
            ?.optJSONArray("release_dates") ?: return null
        val releases = (0 until brazil.length()).mapNotNull { index ->
            val item = brazil.optJSONObject(index) ?: return@mapNotNull null
            val date = item.optString("release_date").take(10)
            val parsed = runCatching { java.time.LocalDate.parse(date) }.getOrNull() ?: return@mapNotNull null
            val type = item.optInt("type")
            val priority = when (type) { 3 -> 0; 2 -> 1; 4 -> 2; 5 -> 3; 6 -> 4; 1 -> 5; else -> 6 }
            Triple(priority, parsed, date)
        }
        return releases.minWithOrNull(compareBy<Triple<Int, java.time.LocalDate, String>> { it.first }.thenBy { it.second })?.third
    }

    suspend fun seriesSeasons(id: Int, credential: String): String {
        val seasons = requestObject("/tv/$id", credential, mapOf("language" to "pt-BR"))
            .optJSONArray("seasons") ?: return "[]"
        return org.json.JSONArray().apply {
            for (i in 0 until seasons.length()) {
                val season = seasons.optJSONObject(i) ?: continue
                val number = season.optInt("season_number")
                val episodeResults = suspendRunCatchingCancellable {
                    requestObject("/tv/$id/season/$number", credential, mapOf("language" to "pt-BR"))
                        .optJSONArray("episodes") ?: org.json.JSONArray()
                }.getOrDefault(org.json.JSONArray())
                val episodes = org.json.JSONArray().apply {
                    for (j in 0 until episodeResults.length()) {
                        val episode = episodeResults.optJSONObject(j) ?: continue
                        put(org.json.JSONObject()
                            .put("number", episode.optInt("episode_number"))
                            .put("name", episode.optString("name"))
                            .put("airDate", episode.optString("air_date"))
                            .put("watched", false))
                    }
                }
                put(org.json.JSONObject()
                    .put("number", number)
                    .put("name", season.optString("name"))
                    .put("episodes", season.optInt("episode_count"))
                    .put("airDate", season.optString("air_date"))
                    .put("episodeList", episodes)
                    .put("status", if (number == 0) "SPECIAL" else "WATCHLIST"))
            }
        }.toString()
    }

    private fun yearPeriodBounds(period: String): Pair<String, String>? = when (period) {
        "2020–atual" -> "2020-01-01" to "${java.time.Year.now().value}-12-31"
        "2010–2019" -> "2010-01-01" to "2019-12-31"
        "2000–2009" -> "2000-01-01" to "2009-12-31"
        "1990–1999" -> "1990-01-01" to "1999-12-31"
        "1980–1989" -> "1980-01-01" to "1989-12-31"
        "Antes de 1980" -> "1900-01-01" to "1979-12-31"
        else -> null
    }

    private suspend fun requestObject(path: String, credential: String, parameters: Map<String, String>): JSONObject =
        withContext(Dispatchers.IO) {
            require(credential.isNotBlank()) { "Configure seu token de acesso do TMDB nas configurações." }
            val bearer = credential.trim().count { it == '.' } == 2
            val query = parameters.entries.joinToString("&") { "${URLEncoder.encode(it.key, "UTF-8")}=${URLEncoder.encode(it.value, "UTF-8")}" }
            val auth = if (bearer) "" else "&api_key=" + URLEncoder.encode(credential.trim(), "UTF-8")
            val connection = (URL("https://api.themoviedb.org/3$path?$query$auth").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"; connectTimeout = 15000; readTimeout = 15000
                setRequestProperty("Accept", "application/json")
                if (bearer) setRequestProperty("Authorization", "Bearer ${credential.trim()}")
            }
            try {
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) throw IllegalStateException("Não foi possível importar as temporadas do TMDB ($code).")
                JSONObject(body)
            } finally { connection.disconnect() }
        }

    private suspend fun request(
        path: String,
        credential: String,
        parameters: Map<String, String>
    ): List<TmdbResult> = withContext(Dispatchers.IO) {
        require(credential.isNotBlank()) { "Configure seu token de acesso do TMDB nas configurações." }
        val isBearerToken = credential.trim().count { it == '.' } == 2
        val query = parameters.entries.joinToString("&") {
            "${URLEncoder.encode(it.key, "UTF-8")}=${URLEncoder.encode(it.value, "UTF-8")}"
        }
        val authQuery = if (isBearerToken) "" else {
            val separator = if (query.isBlank()) "" else "&"
            separator + "api_key=" + URLEncoder.encode(credential.trim(), "UTF-8")
        }
        val endpoint = "https://api.themoviedb.org/3$path" +
            (if (query.isNotBlank() || authQuery.isNotBlank()) "?" else "") + query + authQuery
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Accept", "application/json")
            if (isBearerToken) setRequestProperty("Authorization", "Bearer ${credential.trim()}")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(body).optString("status_message") }.getOrNull().orEmpty()
                val explanation = when (code) {
                    401 -> "Credencial TMDB inválida. Use a API Read Access Token (Bearer) ou a API Key v3."
                    403 -> "O TMDB recusou o acesso. Confira as permissões da credencial."
                    else -> "Erro TMDB ($code): ${detail.ifBlank { "não foi possível consultar o catálogo" }}"
                }
                throw IllegalStateException(explanation)
            }
            val results = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val type = item.optString("media_type").let {
                        if (it == "movie" || it == "tv") it
                        else if (path.contains("/movie/") || path.endsWith("/movie")) "movie"
                        else if (path.contains("/tv/") || path.endsWith("/tv")) "tv"
                        else ""
                    }
                    if (type != "movie" && type != "tv") continue
                    val title = item.optString(if (type == "movie") "title" else "name").trim()
                    if (title.isBlank()) continue
                    val date = item.optString(if (type == "movie") "release_date" else "first_air_date")
                    add(TmdbResult(
                        id = item.optInt("id"),
                        title = title,
                        type = type,
                        year = date.take(4),
                        posterPath = item.optString("poster_path").takeIf { it.isNotBlank() && it != "null" },
                        overview = item.optString("overview"),
                        releaseDate = date,
                        tmdbVoteAverage = item.optDouble("vote_average", 0.0),
                        voteCount = item.optInt("vote_count", 0),
                        popularity = item.optDouble("popularity", 0.0),
                        genreIds = item.optJSONArray("genre_ids")?.let { genres ->
                            (0 until genres.length()).map { index -> genres.optInt(index) }.filter { it > 0 }
                        } ?: emptyList()
                    ))
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}
