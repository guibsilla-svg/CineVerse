package br.com.minhamidia.intelligence

import br.com.minhamidia.data.MediaItem
import br.com.minhamidia.data.TmdbResult
import br.com.minhamidia.data.TmdbClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CineVersoIntelligenceTest {


    @Test
    fun tvDiscoveryUsesUnifiedPeopleFilterInsteadOfMovieOnlyFilters() {
        val params = TmdbClient.intelligenceDiscoverParameters(
            type = "tv",
            genreIds = listOf(18),
            languages = listOf("pt"),
            countries = listOf("BR"),
            castIds = listOf(10, 11),
            directorIds = listOf(11, 12)
        )

        assertEquals("10|11|12", params["with_people"])
        assertTrue("with_cast" !in params)
        assertTrue("with_crew" !in params)
    }

    @Test
    fun movieDiscoveryKeepsSeparateCastAndCrewFilters() {
        val params = TmdbClient.intelligenceDiscoverParameters(
            type = "movie",
            genreIds = listOf(28),
            languages = listOf("en"),
            countries = listOf("US"),
            castIds = listOf(20, 21),
            directorIds = listOf(30)
        )

        assertEquals("20|21", params["with_cast"])
        assertEquals("30", params["with_crew"])
        assertTrue("with_people" !in params)
    }

    @Test
    fun genreOnlyFallbackRemovesEveryPersonalMetadataFilterIncludingTvPeople() {
        val params = TmdbClient.intelligenceDiscoverParameters(
            type = "tv",
            genreIds = listOf(18),
            languages = listOf("pt"),
            countries = listOf("BR"),
            castIds = listOf(10, 11),
            directorIds = listOf(12)
        )

        val relaxed = TmdbClient.intelligenceGenreOnlyParameters(params)

        assertEquals("18", relaxed["with_genres"])
        assertTrue("with_original_language" !in relaxed)
        assertTrue("with_origin_country" !in relaxed)
        assertTrue("with_people" !in relaxed)
        assertTrue("with_cast" !in relaxed)
        assertTrue("with_crew" !in relaxed)
    }

    @Test
    fun matchingGenreRanksAboveUnrelatedGenre() {
        val saved = MediaItem(
            id = 1,
            tmdbId = 100,
            title = "Aventura favorita",
            year = "2020",
            overview = "Uma jornada extraordinaria por lugares distantes",
            status = "WATCHED",
            rating = 5,
            genres = "12"
        )
        val secondSaved = saved.copy(id = 4, tmdbId = 102, title = "Outra aventura", overview = "Exploracao e viagens", year = "2018")
        val library = listOf(saved, secondSaved)
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val matching = candidate(201, "Outro universo", listOf(12))
        val unrelated = candidate(202, "Outra historia", listOf(35))

        val ranked = CineVersoIntelligence.rank(listOf(unrelated, matching), library, profile)

        assertEquals(201, ranked.first().item.id)
        assertTrue(ranked.first().score > ranked.last().score)
    }

    @Test
    fun matchingDecadeContributesToRecommendationScore() {
        val saved = MediaItem(
            id = 2,
            tmdbId = 101,
            title = "Drama marcante",
            year = "1996",
            overview = "Uma historia de familia e escolhas",
            status = "WATCHED",
            personalRating = 10,
            genres = "18"
        )
        val secondSaved = saved.copy(id = 5, tmdbId = 103, title = "Outro drama antigo", year = "1992")
        val library = listOf(saved, secondSaved)
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val sameDecade = candidate(203, "Drama dos anos noventa", listOf(18), year = "1999")
        val otherDecade = candidate(204, "Drama atual", listOf(18), year = "2024")

        val ranked = CineVersoIntelligence.rank(listOf(otherDecade, sameDecade), library, profile)

        assertEquals(203, ranked.first().item.id)
    }

    @Test
    fun titlesAlreadyInCollectionAreExcluded() {
        val saved = MediaItem(id = 3, tmdbId = 300, title = "Já salvo", status = "WATCHED")
        val profile = CineVersoIntelligence.buildProfile(listOf(saved), emptySet())

        val ranked = CineVersoIntelligence.rank(
            listOf(candidate(300, "Já salvo", listOf(28)), candidate(301, "Novo título", listOf(28))),
            listOf(saved),
            profile
        )

        assertTrue(ranked.none { it.item.id == 300 })
        assertTrue(ranked.any { it.item.id == 301 })
    }

    @Test
    fun explicitNegativeAndKnownFeedbackHideRecommendation() {
        val saved = MediaItem(id = 6, tmdbId = 600, title = "Drama visto", status = "WATCHED", genres = "18")
        val profile = CineVersoIntelligence.buildProfile(listOf(saved, saved.copy(id = 7, tmdbId = 601)), emptySet())
        val candidates = listOf(candidate(602, "Não gostei", listOf(18)), candidate(603, "Já conheço", listOf(18)))
        val feedback = mapOf("movie:602" to "DISLIKE", "movie:603" to "KNOWN")

        val ranked = CineVersoIntelligence.rank(candidates, listOf(saved), profile, feedback = feedback)

        assertTrue(ranked.isEmpty())
    }

    @Test
    fun positiveFeedbackImprovesRecommendationScore() {
        val saved = MediaItem(id = 8, tmdbId = 800, title = "Drama visto", status = "WATCHED", genres = "18")
        val library = listOf(saved, saved.copy(id = 9, tmdbId = 801))
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val candidate = candidate(802, "Novo drama", listOf(18))

        val baseline = CineVersoIntelligence.rank(listOf(candidate), library, profile).single()
        val liked = CineVersoIntelligence.rank(
            listOf(candidate), library, profile, feedback = mapOf("movie:802" to "LIKE")
        ).single()

        assertTrue(liked.score > baseline.score)
    }


    @Test
    fun twoFavoritesAreEnoughToBuildTasteSignals() {
        val first = MediaItem(
            id = 10, tmdbId = 910, title = "Favorito de ação",
            status = "WATCHLIST", genres = "28", year = "2010"
        )
        val second = MediaItem(
            id = 11, tmdbId = 911, title = "Outra ação favorita",
            status = "WATCHLIST", genres = "28", year = "2012"
        )

        val profile = CineVersoIntelligence.buildProfile(
            listOf(first, second), setOf("10", "11")
        )

        assertTrue(profile.hasEnoughSignal)
        assertEquals(2, profile.favoriteTitles)
        assertTrue((profile.genreWeights[28] ?: 0.0) > 0.0)
    }

    @Test
    fun oneWatchedTitleIsNotEnoughToClaimPersonalization() {
        val onlyTitle = MediaItem(
            id = 12, tmdbId = 912, title = "Único título",
            status = "WATCHED", genres = "18"
        )

        val profile = CineVersoIntelligence.buildProfile(listOf(onlyTitle), emptySet())

        assertTrue(!profile.hasEnoughSignal)
    }

    @Test
    fun candidatesWithoutPosterAreNotDisplayed() {
        val first = MediaItem(id = 13, tmdbId = 913, title = "Drama visto", status = "WATCHED", genres = "18")
        val library = listOf(first, first.copy(id = 14, tmdbId = 914))
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val withoutPoster = candidate(915, "Sem cartaz", listOf(18)).copy(posterPath = null)
        val withPoster = candidate(916, "Com cartaz", listOf(18))

        val ranked = CineVersoIntelligence.rank(listOf(withoutPoster, withPoster), library, profile)

        assertEquals(listOf(916), ranked.map { it.item.id })
    }

    @Test
    fun feedbackIsScopedToMediaTypeWhenTmdbIdsMatch() {
        val watched = MediaItem(
            id = 15, tmdbId = 920, title = "Drama visto",
            status = "WATCHED", genres = "18", mediaType = "movie"
        )
        val library = listOf(watched, watched.copy(id = 16, tmdbId = 921))
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val movie = candidate(922, "Mesmo identificador", listOf(18))
        val series = movie.copy(type = "tv")

        val ranked = CineVersoIntelligence.rank(
            listOf(movie, series),
            library,
            profile,
            feedback = mapOf("movie:922" to "DISLIKE")
        )

        assertEquals(listOf("tv"), ranked.map { it.item.type })
    }

    @Test
    fun recommendationLimitIsRespected() {
        val watched = MediaItem(
            id = 17, tmdbId = 930, title = "Drama visto",
            status = "WATCHED", genres = "18"
        )
        val library = listOf(watched, watched.copy(id = 18, tmdbId = 931))
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val candidates = (940..949).map { candidate(it, "Drama $it", listOf(18)) }

        val ranked = CineVersoIntelligence.rank(candidates, library, profile, limit = 3)

        assertEquals(3, ranked.size)
    }

    @Test
    fun movieAndTvGenreProfilesRemainSeparate() {
        val movieOne = MediaItem(
            id = 19, tmdbId = 950, title = "Ação no cinema",
            status = "WATCHED", genres = "28", mediaType = "movie"
        )
        val movieTwo = movieOne.copy(id = 20, tmdbId = 951, title = "Outra ação", year = "2021")
        val tvOne = MediaItem(
            id = 21, tmdbId = 952, title = "Série de ação e aventura",
            status = "WATCHED", genres = "10759", mediaType = "tv"
        )
        val tvTwo = tvOne.copy(id = 22, tmdbId = 953, title = "Outra série de aventura")
        val profile = CineVersoIntelligence.buildProfile(
            listOf(movieOne, movieTwo, tvOne, tvTwo), emptySet()
        )

        assertTrue((profile.genreWeightsByType["movie"]?.get(28) ?: 0.0) > 0.0)
        assertTrue((profile.genreWeightsByType["tv"]?.get(10759) ?: 0.0) > 0.0)
        assertTrue(profile.genreWeightsByType["movie"]?.containsKey(10759) != true)
        assertTrue(profile.genreWeightsByType["tv"]?.containsKey(28) != true)
    }

    @Test
    fun tvRecommendationsDoNotBorrowMovieGenreAffinity() {
        val first = MediaItem(
            id = 23, tmdbId = 960, title = "Ação favorita",
            status = "WATCHED", genres = "28", mediaType = "movie"
        )
        val second = first.copy(id = 24, tmdbId = 961, title = "Outra ação favorita")
        val library = listOf(first, second)
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val movieCandidate = candidate(962, "Novo filme de ação", listOf(28))
        val tvCandidate = movieCandidate.copy(type = "tv")

        val ranked = CineVersoIntelligence.rank(
            listOf(movieCandidate, tvCandidate), library, profile
        ).associateBy { it.item.type }

        assertTrue(ranked.getValue("movie").score > ranked.getValue("tv").score)
        assertTrue(ranked.getValue("tv").reasons.none { it.contains("interesse em Acao") })
    }

    @Test
    fun duplicateCatalogEntriesWithSameTitleTypeAndYearAppearOnlyOnce() {
        val watched = MediaItem(
            id = 25, tmdbId = 970, title = "Drama visto",
            status = "WATCHED", genres = "18"
        )
        val library = listOf(watched, watched.copy(id = 26, tmdbId = 971))
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val first = candidate(972, "O Mesmo Filme", listOf(18), year = "2022")
        val duplicate = first.copy(id = 973, title = "o mesmo filme", popularity = 99.0)

        val ranked = CineVersoIntelligence.rank(listOf(first, duplicate), library, profile)

        assertEquals(1, ranked.size)
    }

    @Test
    fun recommendationListLimitsDominantGenreWhenAlternativesExist() {
        val watched = MediaItem(
            id = 27, tmdbId = 980, title = "Ação vista",
            status = "WATCHED", genres = "28"
        )
        val library = listOf(watched, watched.copy(id = 28, tmdbId = 981))
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val actionCandidates = (982..986).map {
            candidate(it, "Ação $it", listOf(28)).copy(popularity = 50.0)
        }
        val alternative = candidate(987, "Outra proposta", listOf(35)).copy(popularity = 50.0)

        val ranked = CineVersoIntelligence.rank(
            actionCandidates + alternative, library, profile, limit = 6
        )

        assertTrue(ranked.count { 28 in it.item.genreIds } <= 3)
        assertTrue(ranked.any { 35 in it.item.genreIds })
    }

    @Test
    fun genreExplanationsUseLocalizedDisplayNames() {
        val watched = MediaItem(
            id = 29, tmdbId = 990, title = "Ação vista",
            status = "WATCHED", genres = "28"
        )
        val library = listOf(watched, watched.copy(id = 30, tmdbId = 991))
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val recommendation = candidate(992, "Nova aventura", listOf(28))

        val result = CineVersoIntelligence.rank(listOf(recommendation), library, profile).single()

        assertTrue(result.reasons.any { it.contains("Ação") })
    }

    @Test
    fun candidatesWithInvalidIdentityOrBlankTitleAreDiscarded() {
        val watched = MediaItem(
            id = 31, tmdbId = 993, title = "Drama visto",
            status = "WATCHED", genres = "18"
        )
        val library = listOf(watched, watched.copy(id = 32, tmdbId = 994))
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val invalidId = candidate(0, "Sem identificador", listOf(18))
        val blankTitle = candidate(995, " ", listOf(18))
        val valid = candidate(996, "Título válido", listOf(18))

        val ranked = CineVersoIntelligence.rank(
            listOf(invalidId, blankTitle, valid), library, profile
        )

        assertEquals(listOf(996), ranked.map { it.item.id })
    }

    @Test
    fun duplicateNormalizationIgnoresAccentsAndLetterCase() {
        val watched = MediaItem(
            id = 33, tmdbId = 997, title = "Drama visto",
            status = "WATCHED", genres = "18"
        )
        val library = listOf(watched, watched.copy(id = 34, tmdbId = 998))
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val first = candidate(999, "A Última Ação", listOf(18), year = "2021")
        val duplicate = first.copy(id = 1000, title = "a ultima ação")

        val ranked = CineVersoIntelligence.rank(listOf(first, duplicate), library, profile)

        assertEquals(1, ranked.size)
    }

    @Test
    fun insufficientProfileDoesNotClaimPersonalizedAffinity() {
        val onlyTitle = MediaItem(
            id = 35, tmdbId = 1001, title = "Único título",
            status = "WATCHED", genres = "18"
        )
        val profile = CineVersoIntelligence.buildProfile(listOf(onlyTitle), emptySet())
        val result = CineVersoIntelligence.rank(
            listOf(candidate(1002, "Descoberta", listOf(18))),
            listOf(onlyTitle),
            profile
        ).single()

        assertTrue(!result.personalized)
        assertTrue(result.reasons.none { it.contains("interesse em") })
    }

    @Test
    fun positiveFeedbackImprovesAffinityForSimilarTitles() {
        val first = MediaItem(
            id = 36, tmdbId = 1003, title = "Drama favorito",
            status = "WATCHED", genres = "18"
        )
        val library = listOf(first, first.copy(id = 37, tmdbId = 1004))
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val liked = candidate(1005, "Nova aventura espacial", listOf(28), year = "2020")
        val similar = candidate(1006, "Outra aventura espacial", listOf(28), year = "2021")
        val unrelated = candidate(1007, "Comédia romântica", listOf(35), year = "2021")

        val baseline = CineVersoIntelligence.rank(
            listOf(similar, unrelated), library, profile
        ).associateBy { it.item.id }
        val learned = CineVersoIntelligence.rank(
            listOf(liked, similar, unrelated), library, profile,
            feedback = mapOf("movie:1005" to "LIKE")
        ).associateBy { it.item.id }

        assertTrue(learned.getValue(1006).score > baseline.getValue(1006).score)
        assertTrue(learned.getValue(1006).reasons.any { it.contains("interesse em") })
    }

    @Test
    fun negativeFeedbackReducesAffinityForSimilarCandidates() {
        val watched = MediaItem(
            id = 38, tmdbId = 1008, title = "Drama visto",
            status = "WATCHED", genres = "18"
        )
        val library = listOf(watched, watched.copy(id = 39, tmdbId = 1009))
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val disliked = candidate(1010, "Drama que não gostei", listOf(18), year = "2020")
        val similar = candidate(1011, "Outro drama parecido", listOf(18), year = "2021")
        val unrelated = candidate(1012, "Comédia diferente", listOf(35), year = "2021")

        val baseline = CineVersoIntelligence.rank(
            listOf(similar, unrelated), library, profile
        ).associateBy { it.item.id }
        val learned = CineVersoIntelligence.rank(
            listOf(disliked, similar, unrelated), library, profile,
            feedback = mapOf("movie:1010" to "DISLIKE")
        ).associateBy { it.item.id }

        assertTrue(learned.getValue(1011).score < baseline.getValue(1011).score)
        assertTrue(learned.getValue(1011).reasons.any { it.contains("evitar características") })
    }

    @Test
    fun negativeGenreLearningDoesNotLeakAcrossMovieAndTvCatalogs() {
        val movieOne = MediaItem(
            id = 40, tmdbId = 1013, title = "Ação favorita",
            status = "WATCHED", genres = "28", mediaType = "movie"
        )
        val movieTwo = movieOne.copy(id = 41, tmdbId = 1014)
        val library = listOf(movieOne, movieTwo)
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val dislikedMovie = candidate(1015, "Ação rejeitada", listOf(28))
        val tvCandidate = dislikedMovie.copy(id = 1016, type = "tv")

        val baseline = CineVersoIntelligence.rank(listOf(tvCandidate), library, profile).single()
        val learned = CineVersoIntelligence.rank(
            listOf(dislikedMovie, tvCandidate), library, profile,
            feedback = mapOf("movie:1015" to "DISLIKE")
        ).single()

        assertEquals(baseline.score, learned.score)
    }

    @Test
    fun persistedPositiveFeedbackKeepsTeachingAfterCandidateLeavesDiscoveryPool() {
        val likedSnapshot = candidate(1090, "Aventura espacial favorita", listOf(878), year = "2020")
        val similar = candidate(1091, "Outra aventura espacial", listOf(878), year = "2021")
        val unrelated = candidate(1092, "Comédia romântica", listOf(10749), year = "2021")

        val baseline = CineVersoIntelligence.rank(
            listOf(similar, unrelated), emptyList(),
            CineVersoIntelligence.buildProfile(emptyList(), emptySet())
        ).associateBy { it.item.id }
        val learned = CineVersoIntelligence.rank(
            listOf(similar, unrelated), emptyList(),
            CineVersoIntelligence.buildProfile(emptyList(), emptySet()),
            feedback = mapOf("movie:1090" to "LIKE"),
            feedbackItems = listOf(likedSnapshot)
        ).associateBy { it.item.id }

        assertTrue(learned.getValue(1091).score > baseline.getValue(1091).score)
        assertTrue(learned.getValue(1091).personalized)
    }

    @Test
    fun persistedNegativeFeedbackKeepsReducingSimilarCandidatesAcrossDiscoveryPools() {
        val watched = MediaItem(
            id = 42, tmdbId = 1017, title = "Drama visto",
            status = "WATCHED", genres = "18"
        )
        val library = listOf(watched, watched.copy(id = 43, tmdbId = 1018))
        val profile = CineVersoIntelligence.buildProfile(library, emptySet())
        val dislikedSnapshot = candidate(1093, "Drama rejeitado", listOf(18), year = "2020")
        val similar = candidate(1094, "Outro drama semelhante", listOf(18), year = "2021")

        val baseline = CineVersoIntelligence.rank(listOf(similar), library, profile).single()
        val learned = CineVersoIntelligence.rank(
            listOf(similar), library, profile,
            feedback = mapOf("movie:1093" to "DISLIKE"),
            feedbackItems = listOf(dislikedSnapshot)
        ).single()

        assertTrue(learned.score < baseline.score)
    }

    @Test
    fun movieTopicAffinityDoesNotLeakIntoTvRecommendations() {
        val movieOne = MediaItem(
            id = 44, tmdbId = 1101, title = "Aventura espacial",
            status = "WATCHED", genres = "28", mediaType = "movie", year = "1984",
            overview = "Exploração espacial com mistérios e jornadas"
        )
        val movieTwo = movieOne.copy(
            id = 45, tmdbId = 1102, title = "Jornada espacial",
            year = "1987"
        )
        val movieProfile = CineVersoIntelligence.buildProfile(listOf(movieOne, movieTwo), emptySet())
        val emptyProfile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())
        val tvCandidate = candidate(1103, "Aventura espacial", listOf(10759), year = "2022")
            .copy(type = "tv", overview = "Exploração espacial com mistérios e jornadas")

        val withMovieTaste = CineVersoIntelligence.rank(
            listOf(tvCandidate), emptyList(), movieProfile
        ).single()
        val withoutTaste = CineVersoIntelligence.rank(
            listOf(tvCandidate), emptyList(), emptyProfile
        ).single()

        assertEquals(withoutTaste.score, withMovieTaste.score)
        assertTrue(movieProfile.topicWeightsByType["movie"].orEmpty().isNotEmpty())
        assertTrue(movieProfile.topicWeightsByType["tv"].orEmpty().isEmpty())
    }

    @Test
    fun movieDecadeAffinityDoesNotLeakIntoTvRecommendations() {
        val movieOne = MediaItem(
            id = 46, tmdbId = 1104, title = "Drama clássico",
            status = "WATCHED", genres = "18", mediaType = "movie", year = "1982"
        )
        val movieTwo = movieOne.copy(id = 47, tmdbId = 1105, title = "Outro drama clássico", year = "1988")
        val movieProfile = CineVersoIntelligence.buildProfile(listOf(movieOne, movieTwo), emptySet())
        val emptyProfile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())
        val tvCandidate = candidate(1106, "Drama contemporâneo", listOf(18), year = "2022")
            .copy(type = "tv")

        val withMovieTaste = CineVersoIntelligence.rank(
            listOf(tvCandidate), emptyList(), movieProfile
        ).single()
        val withoutTaste = CineVersoIntelligence.rank(
            listOf(tvCandidate), emptyList(), emptyProfile
        ).single()

        assertEquals(withoutTaste.score, withMovieTaste.score)
        assertTrue(movieProfile.decadeWeightsByType["movie"].orEmpty().containsKey("1980s"))
        assertTrue(movieProfile.decadeWeightsByType["tv"].orEmpty().isEmpty())
    }

    @Test
    fun movieProfileDoesNotPersonalizeTvCandidatesWithoutTvSignals() {
        val first = MediaItem(
            id = 48, tmdbId = 1110, title = "Aventura espacial",
            status = "WATCHED", genres = "28", mediaType = "movie", year = "1984",
            overview = "Exploração espacial com mistérios e jornadas"
        )
        val second = first.copy(id = 49, tmdbId = 1111, title = "Jornada espacial", year = "1988")
        val profile = CineVersoIntelligence.buildProfile(listOf(first, second), emptySet())
        val candidateTv = candidate(1112, "Drama contemporâneo", listOf(18), year = "2022").copy(type = "tv")
        val result = CineVersoIntelligence.rank(listOf(candidateTv), listOf(first, second), profile).single()

        assertTrue(!result.personalized)
        assertTrue(result.reasons.none { it.contains("interesse em") || it.contains("temas próximos") })
    }

    @Test
    fun moviePositiveFeedbackDoesNotPersonalizeTvCandidates() {
        val likedMovie = candidate(1113, "Aventura espacial favorita", listOf(878), year = "1980")
        val tvCandidate = candidate(1114, "Aventura espacial em série", listOf(10759), year = "2022")
            .copy(type = "tv", overview = likedMovie.overview)
        val emptyProfile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())

        val result = CineVersoIntelligence.rank(
            listOf(tvCandidate), emptyList(), emptyProfile,
            feedback = mapOf("movie:1113" to "LIKE"),
            feedbackItems = listOf(likedMovie)
        ).single()

        assertTrue(!result.personalized)
        assertTrue(result.reasons.none { it.contains("interesse em") || it.contains("temas próximos") })
    }

    @Test
    fun rankingIsStableWhenCandidateInputOrderChanges() {
        val first = candidate(1341, "Zeta aventura", listOf(12)).copy(popularity = 15.0)
        val second = candidate(1342, "Alpha aventura", listOf(12)).copy(popularity = 15.0)
        val third = candidate(1343, "Beta mistério", listOf(9648)).copy(popularity = 15.0)
        val profile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())

        val forward = CineVersoIntelligence.rank(
            listOf(first, second, third), emptyList(), profile, limit = 3
        ).map { it.item.id }
        val reversed = CineVersoIntelligence.rank(
            listOf(third, second, first), emptyList(), profile, limit = 3
        ).map { it.item.id }

        assertEquals(forward, reversed)
    }

    @Test
    fun diversityAccountsForAllGenresInsteadOfOnlyTheFirstGenre() {
        val repeated = (1..5).map { id ->
            candidate(1300 + id, "Ação e drama $id", listOf(28, 18))
                .copy(popularity = 100.0 - id)
        }
        val alternative = candidate(1310, "Drama e mistério", listOf(18, 9648))
            .copy(popularity = 1.0)
        val profile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())

        val ranked = CineVersoIntelligence.rank(
            repeated + alternative, emptyList(), profile, limit = 6
        )

        assertTrue(ranked.any { it.item.id == 1310 })
    }

    @Test
    fun diversityKeepsMovieAndTvGenreCountsIndependent() {
        val movies = (1..4).map { id ->
            candidate(1320 + id, "Filme de ação $id", listOf(28))
        }
        val series = (1..2).map { id ->
            candidate(1330 + id, "Série de ação $id", listOf(10759)).copy(type = "tv")
        }
        val profile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())

        val ranked = CineVersoIntelligence.rank(
            movies + series, emptyList(), profile, limit = 6
        )

        assertTrue(ranked.count { it.item.type == "tv" } >= 1)
        assertTrue(ranked.count { it.item.type == "movie" } >= 1)
    }

    @Test
    fun narrowSingleGenreCatalogStillFillsRequestedRecommendationLimit() {
        val candidates = (1..10).map { id ->
            candidate(1400 + id, "Drama disponível $id", listOf(18))
                .copy(popularity = 50.0 - id)
        }
        val profile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())

        val ranked = CineVersoIntelligence.rank(
            candidates, emptyList(), profile, limit = 8
        )

        assertEquals(8, ranked.size)
        assertEquals(8, ranked.map { it.item.id }.distinct().size)
        assertTrue(ranked.all { it.item.genreIds == listOf(18) })
    }

    @Test
    fun rankingRespectsRequestedLimitAndKeepsScoresInRange() {
        val candidates = (1..12).map { id ->
            candidate(1200 + id, "Descoberta $id", listOf(if (id % 2 == 0) 18 else 28))
        }
        val profile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())

        val ranked = CineVersoIntelligence.rank(candidates, emptyList(), profile, limit = 5)

        assertEquals(5, ranked.size)
        assertTrue(ranked.all { it.score in 0..100 })
    }

    @Test
    fun rankingExcludesCandidatesWithoutUsablePosterOrTitle() {
        val valid = candidate(1220, "Título válido", listOf(18))
        val noPoster = valid.copy(id = 1221, posterPath = null)
        val noTitle = valid.copy(id = 1222, title = "   ")
        val profile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())

        val ranked = CineVersoIntelligence.rank(
            listOf(valid, noPoster, noTitle), emptyList(), profile
        )

        assertEquals(listOf(1220), ranked.map { it.item.id })
    }

    @Test
    fun rankingDoesNotRecommendTitlesAlreadySavedForTheSameMediaType() {
        val saved = MediaItem(
            id = 55, tmdbId = 1223, title = "Já está na lista",
            status = "WATCHED", mediaType = "movie"
        )
        val movie = candidate(1223, "Já está na lista", listOf(18))
        val tvWithSameTmdbId = movie.copy(type = "tv")

        val ranked = CineVersoIntelligence.rank(
            listOf(movie, tvWithSameTmdbId), listOf(saved),
            CineVersoIntelligence.buildProfile(listOf(saved), emptySet())
        )

        assertEquals(listOf("tv"), ranked.map { it.item.type })
    }

    @Test
    fun knownAndDislikedFeedbackRemoveOnlyTheirExactCandidate() {
        val known = candidate(1230, "Título já conhecido", listOf(18))
        val disliked = candidate(1231, "Título não desejado", listOf(28))
        val alternative = candidate(1232, "Outra descoberta", listOf(12))
        val profile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())

        val ranked = CineVersoIntelligence.rank(
            listOf(known, disliked, alternative), emptyList(), profile,
            feedback = mapOf("movie:1230" to "KNOWN", "movie:1231" to "DISLIKE")
        )

        assertEquals(listOf(1232), ranked.map { it.item.id })
    }

    @Test
    fun duplicateCandidatesAreCollapsedByMediaTypeAndTmdbId() {
        val first = candidate(1233, "Primeiro nome", listOf(18))
        val duplicate = first.copy(title = "Nome alternativo")
        val profile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())

        val ranked = CineVersoIntelligence.rank(
            listOf(first, duplicate), emptyList(), profile
        )

        assertEquals(1, ranked.count { it.item.id == 1233 && it.item.type == "movie" })
    }

    @Test
    fun movieDislikeDoesNotPenalizeTvRecommendations() {
        val dislikedMovie = candidate(1240, "Drama rejeitado", listOf(18), year = "2020")
        val tvCandidate = candidate(1241, "Drama em série", listOf(18), year = "2021")
            .copy(type = "tv")
        val emptyProfile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())

        val baseline = CineVersoIntelligence.rank(
            listOf(tvCandidate), emptyList(), emptyProfile
        ).single()
        val withMovieDislike = CineVersoIntelligence.rank(
            listOf(tvCandidate), emptyList(), emptyProfile,
            feedback = mapOf("movie:1240" to "DISLIKE"),
            feedbackItems = listOf(dislikedMovie)
        ).single()

        assertEquals(baseline.score, withMovieDislike.score)
        assertEquals(baseline.reasons, withMovieDislike.reasons)
    }

    @Test
    fun singleGenreCatalogsDoNotConstrainEachOtherAcrossMediaTypes() {
        val movies = (1..5).map { id ->
            candidate(1400 + id, "Filme de ação $id", listOf(28))
                .copy(popularity = 100.0 - id)
        }
        val series = (1..5).map { id ->
            candidate(1500 + id, "Série dramática $id", listOf(18))
                .copy(type = "tv", popularity = 100.0 - id)
        }
        val profile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())

        val ranked = CineVersoIntelligence.rank(
            movies + series, emptyList(), profile, limit = 10
        )

        assertEquals(10, ranked.size)
        assertEquals(5, ranked.count { it.item.type == "movie" })
        assertEquals(5, ranked.count { it.item.type == "tv" })
    }

    @Test
    fun diversityTieBreakUsesSameAlphabeticalOrderAsPrimaryRanking() {
        val zulu = candidate(1601, "Zulu descoberta", listOf(18))
            .copy(popularity = 20.0, tmdbVoteAverage = 7.0, voteCount = 1000)
        val alpha = candidate(1602, "Alpha descoberta", listOf(18))
            .copy(popularity = 20.0, tmdbVoteAverage = 7.0, voteCount = 1000)
        val profile = CineVersoIntelligence.buildProfile(emptyList(), emptySet())

        val ranked = CineVersoIntelligence.rank(
            listOf(zulu, alpha), emptyList(), profile, limit = 2
        )

        assertEquals(listOf("Alpha descoberta", "Zulu descoberta"), ranked.map { it.item.title })
    }

    private fun candidate(
        id: Int,
        title: String,
        genres: List<Int>,
        year: String = "2020"
    ) = TmdbResult(
        id = id,
        title = title,
        type = "movie",
        year = year,
        posterPath = "/poster.jpg",
        overview = "Uma narrativa original com personagens e acontecimentos inesperados",
        releaseDate = "$year-01-01",
        tmdbVoteAverage = 7.5,
        voteCount = 1000,
        popularity = 30.0,
        genreIds = genres
    )
}
