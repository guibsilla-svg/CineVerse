package br.com.minhamidia.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CineVersoBackupTest {
    @Test
    fun roundTripPreservesMediaAndPreferences() {
        val item = MediaItem(
            id = 42L,
            tmdbId = 550,
            title = "Clube da Luta",
            mediaType = "movie",
            status = "WATCHED",
            rating = 5,
            personalRating = 9,
            seasonProgress = "S1:E2"
        )
        val json = CineVersoBackup.create(
            items = listOf(item),
            favorites = setOf("42"),
            ignoredFranchiseIds = setOf("123"),
            intelligenceFeedback = setOf("like:movie:550"),
            intelligenceFeedbackMeta = setOf("movie:550:genre:18"),
            homeOrder = "Recentes",
            featuredTitle = "Clube da Luta"
        )

        val restored = CineVersoBackup.parse(json)

        assertEquals(listOf(item), restored.items)
        assertEquals(setOf("42"), restored.favorites)
        assertEquals(setOf("123"), restored.ignoredFranchiseIds)
        assertEquals(setOf("like:movie:550"), restored.intelligenceFeedback)
        assertEquals(setOf("movie:550:genre:18"), restored.intelligenceFeedbackMeta)
        assertEquals("Recentes", restored.homeOrder)
        assertEquals("Clube da Luta", restored.featuredTitle)
    }

    @Test
    fun rejectsTamperedBackup() {
        val json = CineVersoBackup.create(
            items = emptyList(),
            favorites = emptySet(),
            ignoredFranchiseIds = emptySet(),
            intelligenceFeedback = emptySet(),
            intelligenceFeedbackMeta = emptySet(),
            homeOrder = "Padrão",
            featuredTitle = ""
        ).replace("\"createdAt\":", "\"createdAt\":")
        val tampered = json.replace("\"items\": []", "\"items\": [{\"title\":\"Alterado\",\"mediaType\":\"movie\"}]")

        assertThrows(IllegalArgumentException::class.java) {
            CineVersoBackup.parse(tampered)
        }
    }
}
