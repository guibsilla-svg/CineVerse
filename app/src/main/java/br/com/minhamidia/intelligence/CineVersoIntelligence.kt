package br.com.minhamidia.intelligence

import br.com.minhamidia.data.MediaItem
import br.com.minhamidia.data.TmdbResult
import java.text.Normalizer
import java.util.Locale
import kotlin.math.ln

/** Local, deterministic recommendation intelligence. The profile is derived from Room data and is never uploaded. */
data class CineTasteProfile(
    val genreWeights: Map<Int, Double>,
    val topicWeights: Map<String, Double>,
    val decadeWeights: Map<String, Double>,
    val preferredMediaType: String?,
    val ratedTitles: Int,
    val watchedTitles: Int,
    val favoriteTitles: Int,
    val hasEnoughSignal: Boolean,
    val genreWeightsByType: Map<String, Map<Int, Double>> = emptyMap()
)

data class IntelligentRecommendation(
    val item: TmdbResult,
    val score: Int,
    val reasons: List<String>
)

object CineVersoIntelligence {
    private val genreIds = mapOf(
        "acao" to 28, "aventura" to 12, "animacao" to 16, "comedia" to 35,
        "crime" to 80, "documentario" to 99, "drama" to 18, "familia" to 10751,
        "fantasia" to 14, "historia" to 36, "terror" to 27, "musica" to 10402,
        "misterio" to 9648, "romance" to 10749, "ficcao cientifica" to 878,
        "suspense" to 53, "guerra" to 10752, "faroeste" to 37,
        "acao e aventura" to 10759, "infantil" to 10762,
        "ficcao cientifica e fantasia" to 10765, "guerra e politica" to 10768
    )

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "").trim()

    private val stopWords = setOf("para", "como", "mais", "muito", "sobre", "quando", "onde", "depois", "antes", "entre", "essa", "esse", "pela", "pelo", "suas", "seus", "the", "with", "from", "that", "this", "into", "their", "they", "have", "will", "what", "when", "which", "while", "where", "after", "before", "about", "over", "under", "into", "through", "film", "movie", "series")

    private fun parseGenres(value: String): Set<Int> = value
        .split(Regex("[,;|/]"))
        .mapNotNull { token -> token.trim().toIntOrNull()?.takeIf { it > 0 } ?: genreIds[normalize(token)] }
        .toSet()

    private fun tokenize(value: String): List<String> = normalize(value)
        .split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.length >= 4 && it !in stopWords }

    fun buildProfile(items: List<MediaItem>, favoriteIds: Set<String>): CineTasteProfile {
        val signals = items.mapNotNull { item ->
            val isFavorite = item.id.toString() in favoriteIds
            val personalScore = when {
                item.personalRating > 0 -> item.personalRating.coerceIn(1, 10) / 10.0
                item.rating > 0 -> item.rating.coerceIn(1, 5) / 5.0
                item.status == "WATCHED" -> 0.68
                isFavorite -> 0.72
                else -> return@mapNotNull null
            }
            val strength = (0.35 + personalScore * 0.65) * if (isFavorite) 1.25 else 1.0
            Triple(item, strength, isFavorite)
        }
        val genreWeights = mutableMapOf<Int, Double>()
        val genreWeightsByType = mutableMapOf<String, MutableMap<Int, Double>>()
        val topicWeights = mutableMapOf<String, Double>()
        val decadeWeights = mutableMapOf<String, Double>()
        signals.forEach { (item, strength, _) ->
            parseGenres(item.genres).forEach { id ->
                genreWeights[id] = (genreWeights[id] ?: 0.0) + strength
                val typeWeights = genreWeightsByType.getOrPut(item.mediaType) { mutableMapOf() }
                typeWeights[id] = (typeWeights[id] ?: 0.0) + strength
            }
            tokenize("${item.title} ${item.overview}").distinct().forEach { token ->
                topicWeights[token] = (topicWeights[token] ?: 0.0) + strength
            }
            item.year.take(4).toIntOrNull()?.let { year ->
                val decade = "${(year / 10) * 10}s"
                decadeWeights[decade] = (decadeWeights[decade] ?: 0.0) + strength
            }
        }
        val typeCounts = signals.groupingBy { it.first.mediaType }.eachCount()
        val preferredType = typeCounts.maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.key
        return CineTasteProfile(
            genreWeights = genreWeights,
            topicWeights = topicWeights,
            decadeWeights = decadeWeights,
            preferredMediaType = preferredType,
            ratedTitles = signals.count { it.first.personalRating > 0 || it.first.rating > 0 },
            watchedTitles = items.count { it.status == "WATCHED" },
            favoriteTitles = items.count { it.id.toString() in favoriteIds },
            hasEnoughSignal = signals.size >= 2 && (genreWeights.isNotEmpty() || topicWeights.isNotEmpty()),
            genreWeightsByType = genreWeightsByType.mapValues { it.value.toMap() }
        )
    }

    fun rank(
        candidates: List<TmdbResult>,
        library: List<MediaItem>,
        profile: CineTasteProfile,
        limit: Int = 20,
        feedback: Map<String, String> = emptyMap()
    ): List<IntelligentRecommendation> {
        val savedIds = library.mapNotNull { media ->
            media.tmdbId?.let { "${it}:${media.mediaType}" }
        }.toSet()
        return candidates.asSequence()
            .filter { it.posterPath != null && "${it.id}:${it.type}" !in savedIds }
            .filter { feedback["${it.type}:${it.id}"] != "KNOWN" && feedback["${it.type}:${it.id}"] != "DISLIKE" }
            .map { item ->
                // TMDB movie and TV genre IDs belong to separate catalogs.
                // Never compare a candidate against another media type's genre profile.
                val itemGenreWeights = profile.genreWeightsByType[item.type]
                    ?: if (profile.genreWeightsByType.isEmpty()) profile.genreWeights else emptyMap()
                val matchedGenres = item.genreIds.mapNotNull { id ->
                    itemGenreWeights[id]?.let { id to it }
                }
                val totalWeight = itemGenreWeights.values.sum().coerceAtLeast(1.0)
                val genreAffinity = (matchedGenres.sumOf { it.second } / totalWeight).coerceIn(0.0, 1.0)
                val candidateTokens = tokenize("${item.title} ${item.overview}").toSet()
                val matchedTopics = profile.topicWeights.filterKeys { it in candidateTokens }
                val topicWeight = profile.topicWeights.values.sum().coerceAtLeast(1.0)
                val topicAffinity = (matchedTopics.values.sum() / topicWeight).coerceIn(0.0, 1.0)
                val candidateDecade = item.year.toIntOrNull()?.let { "${(it / 10) * 10}s" }
                val decadeMatch = candidateDecade?.let { profile.decadeWeights[it] } ?: 0.0
                val decadeWeight = profile.decadeWeights.values.sum().coerceAtLeast(1.0)
                val decadeAffinity = (decadeMatch / decadeWeight).coerceIn(0.0, 1.0)
                val voteConfidence = item.voteCount.toDouble() / (item.voteCount + 180.0)
                val quality = ((item.tmdbVoteAverage / 10.0) * voteConfidence +
                    0.65 * (1.0 - voteConfidence)).coerceIn(0.0, 1.0)
                val popularity = (ln(item.popularity.coerceAtLeast(0.0) + 1.0) / ln(101.0)).coerceIn(0.0, 1.0)
                val typeBonus = if (profile.preferredMediaType == item.type) 0.06 else 0.0
                val score = if (profile.hasEnoughSignal && itemGenreWeights.isNotEmpty()) {
                    (genreAffinity * 45.0 + topicAffinity * 8.0 + decadeAffinity * 15.0 + quality * 24.0 + popularity * 8.0 + typeBonus * 100.0)
                        .toInt().coerceIn(0, 100)
                } else if (profile.hasEnoughSignal) {
                    (topicAffinity * 50.0 + decadeAffinity * 18.0 + quality * 24.0 + popularity * 8.0 + typeBonus * 100.0)
                        .toInt().coerceIn(0, 100)
                } else {
                    (quality * 70.0 + popularity * 30.0).toInt().coerceIn(0, 100)
                }
                val userFeedback = feedback["${item.type}:${item.id}"]
                val adjustedScore = (score + if (userFeedback == "LIKE") 12 else 0).coerceIn(0, 100)
                val reasons = buildList {
                    if (userFeedback == "LIKE") add("Você demonstrou interesse em títulos semelhantes")
                    if (matchedGenres.isNotEmpty()) {
                        val best = matchedGenres.maxByOrNull { it.second }?.first
                        val genreName = genreIds.entries.firstOrNull { it.value == best }?.key
                        if (genreName != null) add("Combina com seu interesse em ${genreName.replaceFirstChar { it.uppercase() }}")
                    }
                    if (matchedTopics.isNotEmpty() && matchedGenres.isEmpty()) add("Temas próximos aos títulos que você curtiu")
                    if (decadeMatch > 0.0 && matchedGenres.isEmpty() && matchedTopics.isEmpty()) add("Década semelhante às suas escolhas")
                    if (profile.preferredMediaType == item.type) add(
                        if (item.type == "tv") "Você costuma acompanhar séries" else "Você costuma escolher filmes"
                    )
                    if (item.tmdbVoteAverage >= 7.0 && item.voteCount >= 100) add("Boa avaliação no TMDB")
                    if (isEmpty()) add("Uma descoberta para ampliar seu repertório")
                }.take(2)
                IntelligentRecommendation(item, adjustedScore, reasons)
            }
            .sortedWith(compareByDescending<IntelligentRecommendation> { it.score }
                .thenByDescending { it.item.popularity })
            .take(limit.coerceIn(1, 50))
            .toList()
    }
}
