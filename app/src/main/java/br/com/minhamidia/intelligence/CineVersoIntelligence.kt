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
    val genreWeightsByType: Map<String, Map<Int, Double>> = emptyMap(),
    val topicWeightsByType: Map<String, Map<String, Double>> = emptyMap(),
    val decadeWeightsByType: Map<String, Map<String, Double>> = emptyMap()
)

data class IntelligentRecommendation(
    val item: TmdbResult,
    val score: Int,
    val reasons: List<String>,
    val personalized: Boolean = true
)

object CineVersoIntelligence {
    private val genreLabels = mapOf(
        28 to "Ação", 12 to "Aventura", 16 to "Animação", 35 to "Comédia",
        80 to "Crime", 99 to "Documentário", 18 to "Drama", 10751 to "Família",
        14 to "Fantasia", 36 to "História", 27 to "Terror", 10402 to "Música",
        9648 to "Mistério", 10749 to "Romance", 878 to "Ficção científica",
        53 to "Suspense", 10752 to "Guerra", 37 to "Faroeste",
        10759 to "Ação e aventura", 10762 to "Infantil",
        10765 to "Ficção científica e fantasia", 10768 to "Guerra e política"
    )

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
        val topicWeightsByType = mutableMapOf<String, MutableMap<String, Double>>()
        val decadeWeightsByType = mutableMapOf<String, MutableMap<String, Double>>()
        signals.forEach { (item, strength, _) ->
            parseGenres(item.genres).forEach { id ->
                genreWeights[id] = (genreWeights[id] ?: 0.0) + strength
                val typeWeights = genreWeightsByType.getOrPut(item.mediaType) { mutableMapOf() }
                typeWeights[id] = (typeWeights[id] ?: 0.0) + strength
            }
            tokenize("${item.title} ${item.overview}").distinct().forEach { token ->
                topicWeights[token] = (topicWeights[token] ?: 0.0) + strength
                val typeTopics = topicWeightsByType.getOrPut(item.mediaType) { mutableMapOf() }
                typeTopics[token] = (typeTopics[token] ?: 0.0) + strength
            }
            item.year.take(4).toIntOrNull()?.let { year ->
                val decade = "${(year / 10) * 10}s"
                decadeWeights[decade] = (decadeWeights[decade] ?: 0.0) + strength
                val typeDecades = decadeWeightsByType.getOrPut(item.mediaType) { mutableMapOf() }
                typeDecades[decade] = (typeDecades[decade] ?: 0.0) + strength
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
            genreWeightsByType = genreWeightsByType.mapValues { it.value.toMap() },
            topicWeightsByType = topicWeightsByType.mapValues { it.value.toMap() },
            decadeWeightsByType = decadeWeightsByType.mapValues { it.value.toMap() }
        )
    }

    fun rank(
        candidates: List<TmdbResult>,
        library: List<MediaItem>,
        profile: CineTasteProfile,
        limit: Int = 20,
        feedback: Map<String, String> = emptyMap(),
        feedbackItems: List<TmdbResult> = emptyList()
    ): List<IntelligentRecommendation> {
        val savedIds = library.mapNotNull { media ->
            media.tmdbId?.let { "${it}:${media.mediaType}" }
        }.toSet()
        // Positive feedback becomes a local taste signal for future similar titles,
        // not merely a boost to the exact card that received the action.
        // Keep lightweight local snapshots of explicit feedback so learning survives
        // when TMDB rotates the current discovery page or the app is reopened.
        val feedbackPool = (candidates + feedbackItems).distinctBy { "${it.type}:${it.id}" }
        val likedCandidates = feedbackPool.filter { feedback["${it.type}:${it.id}"] == "LIKE" }
        val dislikedCandidates = feedbackPool.filter { feedback["${it.type}:${it.id}"] == "DISLIKE" }
        val feedbackGenres = profile.genreWeightsByType.mapValues { it.value.toMutableMap() }.toMutableMap()
        val feedbackTopicsByType = profile.topicWeightsByType.mapValues { it.value.toMutableMap() }.toMutableMap()
        val feedbackDecadesByType = profile.decadeWeightsByType.mapValues { it.value.toMutableMap() }.toMutableMap()
        val negativeGenres = mutableMapOf<String, MutableMap<Int, Double>>()
        val negativeTopics = mutableMapOf<String, MutableMap<String, Double>>()
        val negativeDecades = mutableMapOf<String, MutableMap<String, Double>>()
        dislikedCandidates.forEach { disliked ->
            val typeWeights = negativeGenres.getOrPut(disliked.type) { mutableMapOf() }
            disliked.genreIds.distinct().forEach { id ->
                typeWeights[id] = (typeWeights[id] ?: 0.0) + 1.0
            }
            val typeTopics = negativeTopics.getOrPut(disliked.type) { mutableMapOf() }
            tokenize("${disliked.title} ${disliked.overview}").distinct().forEach { token ->
                typeTopics[token] = (typeTopics[token] ?: 0.0) + 0.65
            }
            disliked.year.take(4).toIntOrNull()?.let { year ->
                val decade = "${(year / 10) * 10}s"
                val typeDecades = negativeDecades.getOrPut(disliked.type) { mutableMapOf() }
                typeDecades[decade] = (typeDecades[decade] ?: 0.0) + 0.75
            }
        }
        likedCandidates.forEach { liked ->
            val typeWeights = feedbackGenres.getOrPut(liked.type) { mutableMapOf() }
            liked.genreIds.distinct().forEach { id ->
                typeWeights[id] = (typeWeights[id] ?: 0.0) + 1.0
            }
            val typeTopics = feedbackTopicsByType.getOrPut(liked.type) { mutableMapOf() }
            tokenize("${liked.title} ${liked.overview}").distinct().forEach { token ->
                typeTopics[token] = (typeTopics[token] ?: 0.0) + 0.65
            }
            liked.year.take(4).toIntOrNull()?.let { year ->
                val decade = "${(year / 10) * 10}s"
                val typeDecades = feedbackDecadesByType.getOrPut(liked.type) { mutableMapOf() }
                typeDecades[decade] = (typeDecades[decade] ?: 0.0) + 0.75
            }
        }
        val tasteProfile = profile.copy(
            topicWeights = feedbackTopicsByType.values.flatMap { it.entries }.groupBy { it.key }
                .mapValues { (_, entries) -> entries.sumOf { it.value } },
            decadeWeights = feedbackDecadesByType.values.flatMap { it.entries }.groupBy { it.key }
                .mapValues { (_, entries) -> entries.sumOf { it.value } },
            topicWeightsByType = feedbackTopicsByType.mapValues { it.value.toMap() },
            decadeWeightsByType = feedbackDecadesByType.mapValues { it.value.toMap() },
            hasEnoughSignal = profile.hasEnoughSignal || likedCandidates.isNotEmpty(),
            genreWeightsByType = feedbackGenres.mapValues { it.value.toMap() }
        )
        val scored = candidates.asSequence()
            // TMDB IDs are unique inside each media catalog; discard duplicate payloads
            // before ranking so alternate titles/metadata cannot create repeated cards.
            .distinctBy { "${it.type}:${it.id}" }
            .filter { it.posterPath?.isNotBlank() == true && it.id > 0 && it.title.isNotBlank() && "${it.id}:${it.type}" !in savedIds }
            .filter { feedback["${it.type}:${it.id}"] != "KNOWN" && feedback["${it.type}:${it.id}"] != "DISLIKE" }
            .map { item ->
                // TMDB movie and TV genre IDs belong to separate catalogs.
                // Never compare a candidate against another media type's genre profile.
                val itemGenreWeights = tasteProfile.genreWeightsByType[item.type]
                    ?: if (tasteProfile.genreWeightsByType.isEmpty()) tasteProfile.genreWeights else emptyMap()
                val matchedGenres = item.genreIds.mapNotNull { id ->
                    itemGenreWeights[id]?.let { id to it }
                }
                val totalWeight = itemGenreWeights.values.sum().coerceAtLeast(1.0)
                val genreAffinity = (matchedGenres.sumOf { it.second } / totalWeight).coerceIn(0.0, 1.0)
                val candidateTokens = tokenize("${item.title} ${item.overview}").toSet()
                val itemTopicWeights = tasteProfile.topicWeightsByType[item.type]
                    ?: if (tasteProfile.topicWeightsByType.isEmpty()) tasteProfile.topicWeights else emptyMap()
                val matchedTopics = itemTopicWeights.filterKeys { it in candidateTokens }
                val topicWeight = itemTopicWeights.values.sum().coerceAtLeast(1.0)
                val topicAffinity = (matchedTopics.values.sum() / topicWeight).coerceIn(0.0, 1.0)
                val candidateDecade = item.year.toIntOrNull()?.let { "${(it / 10) * 10}s" }
                val itemDecadeWeights = tasteProfile.decadeWeightsByType[item.type]
                    ?: if (tasteProfile.decadeWeightsByType.isEmpty()) tasteProfile.decadeWeights else emptyMap()
                val decadeMatch = candidateDecade?.let { itemDecadeWeights[it] } ?: 0.0
                val decadeWeight = itemDecadeWeights.values.sum().coerceAtLeast(1.0)
                val decadeAffinity = (decadeMatch / decadeWeight).coerceIn(0.0, 1.0)
                // A strong profile for one catalog must not personalize the other catalog.
                val hasTypeSignal = (tasteProfile.hasEnoughSignal &&
                    (itemGenreWeights.isNotEmpty() || itemTopicWeights.isNotEmpty() || itemDecadeWeights.isNotEmpty())) ||
                    likedCandidates.any { it.type == item.type }
                val negativeGenreWeights = negativeGenres[item.type].orEmpty()
                val negativeGenreTotal = negativeGenreWeights.values.sum().coerceAtLeast(1.0)
                val negativeGenreAffinity = (item.genreIds.distinct().sumOf { negativeGenreWeights[it] ?: 0.0 } / negativeGenreTotal).coerceIn(0.0, 1.0)
                val typeNegativeTopics = negativeTopics[item.type].orEmpty()
                val negativeTopicTotal = typeNegativeTopics.values.sum().coerceAtLeast(1.0)
                val negativeTopicAffinity = (candidateTokens.sumOf { typeNegativeTopics[it] ?: 0.0 } / negativeTopicTotal).coerceIn(0.0, 1.0)
                val typeNegativeDecades = negativeDecades[item.type].orEmpty()
                val negativeDecade = candidateDecade?.let { typeNegativeDecades[it] } ?: 0.0
                val negativeDecadeTotal = typeNegativeDecades.values.sum().coerceAtLeast(1.0)
                val negativeDecadeAffinity = (negativeDecade / negativeDecadeTotal).coerceIn(0.0, 1.0)
                val voteConfidence = item.voteCount.toDouble() / (item.voteCount + 180.0)
                val quality = ((item.tmdbVoteAverage / 10.0) * voteConfidence +
                    0.65 * (1.0 - voteConfidence)).coerceIn(0.0, 1.0)
                val popularity = (ln(item.popularity.coerceAtLeast(0.0) + 1.0) / ln(101.0)).coerceIn(0.0, 1.0)
                val typeBonus = if (tasteProfile.preferredMediaType == item.type) 0.06 else 0.0
                val score = if (hasTypeSignal && itemGenreWeights.isNotEmpty()) {
                    (genreAffinity * 45.0 + topicAffinity * 8.0 + decadeAffinity * 15.0 + quality * 24.0 + popularity * 8.0 + typeBonus * 100.0)
                        .toInt().coerceIn(0, 100)
                } else if (hasTypeSignal) {
                    (topicAffinity * 50.0 + decadeAffinity * 18.0 + quality * 24.0 + popularity * 8.0 + typeBonus * 100.0)
                        .toInt().coerceIn(0, 100)
                } else {
                    (quality * 70.0 + popularity * 30.0).toInt().coerceIn(0, 100)
                }
                val userFeedback = feedback["${item.type}:${item.id}"]
                val positiveBoost = if (userFeedback == "LIKE") 12 else 0
                // Negative feedback teaches the local ranker what to avoid, with a bounded penalty.
                val negativePenalty = (negativeGenreAffinity * 12.0 +
                    negativeTopicAffinity * 4.0 + negativeDecadeAffinity * 2.0).toInt().coerceIn(0, 18)
                val adjustedScore = (score + positiveBoost - negativePenalty).coerceIn(0, 100)
                val reasons = buildList {
                    if (userFeedback == "LIKE") add("Você marcou este título como gostei")
                    if (negativePenalty >= 3) add("Ajustado para evitar características que você não curtiu")
                    if (hasTypeSignal && matchedGenres.isNotEmpty()) {
                        val best = matchedGenres.maxByOrNull { it.second }?.first
                        val genreName = best?.let { genreLabels[it] }
                        if (genreName != null) add("Combina com seu interesse em $genreName")
                    }
                    if (hasTypeSignal && matchedTopics.isNotEmpty() && matchedGenres.isEmpty()) add("Temas próximos aos títulos que você curtiu")
                    if (hasTypeSignal && decadeMatch > 0.0 && matchedGenres.isEmpty() && matchedTopics.isEmpty()) add("Década semelhante às suas escolhas")
                    if (tasteProfile.hasEnoughSignal && tasteProfile.preferredMediaType == item.type) add(
                        if (item.type == "tv") "Você costuma acompanhar séries" else "Você costuma escolher filmes"
                    )
                    if (item.tmdbVoteAverage >= 7.0 && item.voteCount >= 100) add("Boa avaliação no TMDB")
                    if (isEmpty()) add("Uma descoberta para ampliar seu repertório")
                }.take(2)
                IntelligentRecommendation(item, adjustedScore, reasons, personalized = hasTypeSignal)
            }
            .sortedWith(compareByDescending<IntelligentRecommendation> { it.score }
                .thenByDescending { it.item.popularity }
                .thenBy { normalize(it.item.title) }
                .thenBy { it.item.type }
                .thenBy { it.item.id })
            .distinctBy { recommendation ->
                val item = recommendation.item
                "${item.type}:${normalize(item.title)}:${item.year.take(4)}"
            }
            .toList()

        // Greedy diversity pass: keep strong matches, but avoid filling the screen
        // with one genre or only one media format when alternatives are available.
        val remaining = scored.toMutableList()
        val selected = mutableListOf<IntelligentRecommendation>()
        val genreCounts = mutableMapOf<Pair<String, Int>, Int>()
        val typeCounts = mutableMapOf<String, Int>()
        // Diversity alternatives are catalog-specific: movie genre IDs and TV genre IDs
        // belong to separate TMDB catalogs, so one catalog must not constrain the other.
        val hasGenreAlternativesByType = scored.groupBy { it.item.type }.mapValues { (_, recommendations) ->
            recommendations.flatMap { it.item.genreIds.distinct() }.distinct().size > 1
        }
        val target = limit.coerceIn(1, 50)
        while (remaining.isNotEmpty() && selected.size < target) {
            val diverseEligible = remaining.filter { recommendation ->
                val item = recommendation.item
                val genres = item.genreIds.distinct()
                genres.isEmpty() || hasGenreAlternativesByType[item.type] != true ||
                    genres.any { (genreCounts[item.type to it] ?: 0) < 3 }
            }
            // Relax the cap only for a media catalog whose entire candidate pool has one genre.
            // Other catalogs keep their own diversity ceiling when genuine alternatives exist.
            val eligible = diverseEligible
            if (eligible.isEmpty()) break
            val next = eligible.sortedWith(
                compareByDescending<IntelligentRecommendation> { recommendation ->
                    val item = recommendation.item
                    val genres = item.genreIds.distinct()
                    val genreCountsForItem = genres.map { genreCounts[item.type to it] ?: 0 }
                    val leastUsedGenre = genreCountsForItem.minOrNull() ?: 0
                    val mostUsedGenre = genreCountsForItem.maxOrNull() ?: 0
                    val typeCount = typeCounts[item.type] ?: 0
                    val availableTypes = scored.map { it.item.type }.distinct().size
                    val mediaBalanceBonus = if (availableTypes > 1 && typeCount < (selected.size + 1) / availableTypes) 4 else 0
                    val genreNoveltyBonus = when (leastUsedGenre) { 0 -> 5; 1 -> 2; else -> 0 }
                    val repetitionPenalty = mostUsedGenre.coerceAtMost(3) * 2
                    recommendation.score + mediaBalanceBonus + genreNoveltyBonus - repetitionPenalty
                }
                    .thenByDescending { it.item.popularity }
                    .thenBy { normalize(it.item.title) }
                    .thenBy { it.item.type }
                    .thenBy { it.item.id }
            ).firstOrNull() ?: break
            selected.add(next)
            remaining.remove(next)
            next.item.genreIds.distinct().forEach { id ->
                val key = next.item.type to id
                genreCounts[key] = (genreCounts[key] ?: 0) + 1
            }
            typeCounts[next.item.type] = (typeCounts[next.item.type] ?: 0) + 1
        }
        return selected
    }
}
