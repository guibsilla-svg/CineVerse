package br.com.minhamidia.data

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class CineVersoBackupData(
    val items: List<MediaItem>,
    val favorites: Set<String>,
    val ignoredFranchiseIds: Set<String>,
    val intelligenceFeedback: Set<String>,
    val intelligenceFeedbackMeta: Set<String>,
    val homeOrder: String?,
    val featuredTitle: String?
)

object CineVersoBackup {
    private const val FORMAT = "cineverso-backup"
    private const val VERSION = 1

    fun create(
        items: List<MediaItem>,
        favorites: Set<String>,
        ignoredFranchiseIds: Set<String>,
        intelligenceFeedback: Set<String>,
        intelligenceFeedbackMeta: Set<String>,
        homeOrder: String,
        featuredTitle: String
    ): String {
        val payload = JSONObject()
            .put("createdAt", System.currentTimeMillis())
            .put("items", JSONArray().apply { items.forEach { put(it.toJson()) } })
            .put("preferences", JSONObject()
                .put("favorites", JSONArray(favorites.sorted()))
                .put("ignoredFranchiseIds", JSONArray(ignoredFranchiseIds.sorted()))
                .put("intelligenceFeedback", JSONArray(intelligenceFeedback.sorted()))
                .put("intelligenceFeedbackMeta", JSONArray(intelligenceFeedbackMeta.sorted()))
                .put("homeOrder", homeOrder)
                .put("featuredTitle", featuredTitle))
        val root = JSONObject()
            .put("format", FORMAT)
            .put("schemaVersion", VERSION)
            .put("sha256", sha256(canonicalJson(payload)))
            .put("payload", payload)
        return root.toString(2)
    }

    fun parse(raw: String): CineVersoBackupData {
        require(raw.length <= 25 * 1024 * 1024) { "O arquivo excede o limite de 25 MB." }
        val root = JSONObject(raw)
        require(root.optString("format") == FORMAT) { "Este arquivo não é um backup do CineVerso." }
        val version = root.optInt("schemaVersion", -1)
        require(version in 1..VERSION) { "Versão de backup incompatível: $version." }
        val payload = root.optJSONObject("payload") ?: throw IllegalArgumentException("Conteúdo do backup ausente.")
        require(root.optString("sha256") == sha256(canonicalJson(payload))) { "A integridade do backup não confere. O arquivo pode estar corrompido." }
        val array = payload.optJSONArray("items") ?: throw IllegalArgumentException("Backup sem coleção.")
        require(array.length() <= 100_000) { "O backup contém registros demais." }
        val items = (0 until array.length()).map { index ->
            val json = array.optJSONObject(index) ?: throw IllegalArgumentException("Registro inválido na posição $index.")
            json.toMediaItem()
        }
        val prefs = payload.optJSONObject("preferences") ?: JSONObject()
        return CineVersoBackupData(
            items = items,
            favorites = prefs.stringSet("favorites"),
            ignoredFranchiseIds = prefs.stringSet("ignoredFranchiseIds"),
            intelligenceFeedback = prefs.stringSet("intelligenceFeedback"),
            intelligenceFeedbackMeta = prefs.stringSet("intelligenceFeedbackMeta"),
            homeOrder = prefs.optString("homeOrder").takeIf { it.isNotBlank() },
            featuredTitle = prefs.optString("featuredTitle").takeIf { it.isNotBlank() }
        )
    }

    private fun canonicalJson(value: Any?): String = when (value) {
        is JSONObject -> value.keys().asSequence().toList().sorted().joinToString(
            prefix = "{", postfix = "}"
        ) { key -> JSONObject.quote(key) + ":" + canonicalJson(value.get(key)) }
        is JSONArray -> (0 until value.length()).joinToString(prefix = "[", postfix = "]") {
            canonicalJson(value.get(it))
        }
        JSONObject.NULL -> "null"
        is String -> JSONObject.quote(value)
        is Number -> value.toString().toBigDecimal().stripTrailingZeros().toPlainString()
        else -> value.toString()
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }

    private fun JSONObject.stringSet(key: String): Set<String> {
        val array = optJSONArray(key) ?: return emptySet()
        return (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }.toSet()
    }

    private fun MediaItem.toJson() = JSONObject()
        .put("id", id).put("tmdbId", tmdbId ?: JSONObject.NULL)
        .put("title", title).put("mediaType", mediaType).put("year", year)
        .put("posterPath", posterPath ?: JSONObject.NULL).put("overview", overview)
        .put("status", status).put("rating", rating).put("watchedAt", watchedAt ?: JSONObject.NULL)
        .put("runtimeMinutes", runtimeMinutes).put("genres", genres).put("totalSeasons", totalSeasons)
        .put("watchedEpisodes", watchedEpisodes).put("totalEpisodes", totalEpisodes)
        .put("releaseDate", releaseDate).put("seasonProgress", seasonProgress).put("sortOrder", sortOrder)
        .put("tmdbVoteAverage", tmdbVoteAverage).put("imdbRating", imdbRating)
        .put("personalRating", personalRating).put("franchiseId", franchiseId ?: JSONObject.NULL)
        .put("franchiseName", franchiseName)

    private fun JSONObject.toMediaItem(): MediaItem {
        val title = optString("title").trim()
        val type = optString("mediaType", "movie")
        require(title.isNotBlank()) { "Há um título sem nome no backup." }
        require(type == "movie" || type == "tv") { "Tipo de mídia inválido para $title." }
        return MediaItem(
            id = optLong("id", 0L).coerceAtLeast(0L),
            tmdbId = nullableInt("tmdbId"), title = title, mediaType = type,
            year = optString("year"), posterPath = nullableString("posterPath"),
            overview = optString("overview"), status = optString("status", "WATCHLIST"),
            rating = optInt("rating").coerceIn(0, 5), watchedAt = nullableLong("watchedAt"),
            runtimeMinutes = optInt("runtimeMinutes").coerceAtLeast(0), genres = optString("genres"),
            totalSeasons = optInt("totalSeasons").coerceAtLeast(0),
            watchedEpisodes = optInt("watchedEpisodes").coerceAtLeast(0),
            totalEpisodes = optInt("totalEpisodes").coerceAtLeast(0),
            releaseDate = optString("releaseDate"), seasonProgress = optString("seasonProgress"),
            sortOrder = optLong("sortOrder"), tmdbVoteAverage = optDouble("tmdbVoteAverage").coerceIn(0.0, 10.0),
            imdbRating = optDouble("imdbRating").coerceIn(0.0, 10.0),
            personalRating = optInt("personalRating").coerceIn(0, 10),
            franchiseId = nullableInt("franchiseId"), franchiseName = optString("franchiseName")
        )
    }

    private fun JSONObject.nullableInt(key: String): Int? =
        if (isNull(key) || !has(key)) null else optInt(key).takeIf { it > 0 }

    private fun JSONObject.nullableLong(key: String): Long? =
        if (isNull(key) || !has(key)) null else optLong(key).takeIf { it > 0L }

    private fun JSONObject.nullableString(key: String): String? =
        if (isNull(key) || !has(key)) null else optString(key).takeIf { it.isNotBlank() }
}
