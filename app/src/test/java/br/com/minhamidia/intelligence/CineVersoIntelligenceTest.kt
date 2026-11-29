package br.com.minhamidia.intelligence

import br.com.minhamidia.data.MediaItem
import br.com.minhamidia.data.TmdbResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CineVersoIntelligenceTest {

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
