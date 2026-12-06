package br.com.minhamidia

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.minhamidia.data.MediaItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val InsightPanel get() = Panel
private val InsightPurple get() = if (activeThemeLight) Purple else when (activeThemeName) {
    "Safira" -> Color(0xFF55A5FF)
    "Rubi" -> Color(0xFFD34B68)
    "Esmeralda" -> Color(0xFF52C795)
    "Âmbar" -> Color(0xFFE5BC68)
    else -> Color(0xFFB58AFF)
}
private val InsightMuted get() = Muted
private val InsightText get() = TextMain
private val InsightTrack get() = ThemeVariant

@Composable
fun CineVersoInsightsScreen(items: List<MediaItem>, modifier: Modifier = Modifier) {
    val watched = items.filter { it.status == "WATCHED" }
    val movies = items.count { it.mediaType == "movie" }
    val shows = items.count { it.mediaType == "tv" }
    val watching = items.count { it.status == "WATCHING" }
    val watchlist = items.count { it.status == "WATCHLIST" }
    val rated = items.map { it.personalRating }.filter { it > 0 }
    val average = if (rated.isEmpty()) "—" else String.format(Locale.getDefault(), "%.1f", rated.average())
    val episodes = items.sumOf { it.watchedEpisodes }
    val totalRuntime = watched.sumOf { it.runtimeMinutes }
    val runtimeLabel = if (totalRuntime <= 0) "—" else {
        val hours = totalRuntime / 60
        if (hours >= 1) "${hours}h" else "${totalRuntime} min"
    }
    val monthFormat = SimpleDateFormat("MMM", Locale("pt", "BR"))
    val months = (5 downTo 0).map { offset ->
        val calendar = Calendar.getInstance().apply { add(Calendar.MONTH, -offset) }
        val key = SimpleDateFormat("yyyy-MM", Locale.ROOT).format(calendar.time)
        val label = monthFormat.format(calendar.time).replaceFirstChar { it.uppercase(Locale("pt", "BR")) }
        val count = watched.count { media ->
            val timestamp = media.watchedAt ?: return@count false
            SimpleDateFormat("yyyy-MM", Locale.ROOT).format(Date(timestamp)) == key
        }
        Triple(label, count, key)
    }
    val maxMonth = (months.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    val genreNames = mapOf(
        28 to "Ação", 12 to "Aventura", 16 to "Animação", 35 to "Comédia",
        80 to "Crime", 99 to "Documentário", 18 to "Drama", 10751 to "Família",
        14 to "Fantasia", 36 to "História", 27 to "Terror", 10402 to "Música",
        9648 to "Mistério", 10749 to "Romance", 878 to "Ficção científica",
        10770 to "Cinema TV", 53 to "Suspense", 10752 to "Guerra", 37 to "Faroeste",
        10759 to "Ação e aventura", 10762 to "Infantil", 10763 to "Notícias",
        10764 to "Reality", 10765 to "Sci-fi e fantasia", 10766 to "Novela",
        10767 to "Talk show", 10768 to "Guerra e política"
    )
    val topGenres = items.flatMap { media ->
        media.genres.split(",").mapNotNull { it.trim().toIntOrNull() }.distinct()
    }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5)

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("SEU UNIVERSO, EM NÚMEROS", color = InsightPurple, fontSize = 11.sp, letterSpacing = 1.5.sp)
            Text("CineVerso Insights", color = InsightText, fontSize = 23.sp)
            Text("Estatísticas calculadas localmente a partir da sua coleção.", color = InsightMuted, fontSize = 12.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InsightMetric("Na coleção", items.size.toString(), "Filmes e séries", Modifier.weight(1f))
            InsightMetric("Concluídos", watched.size.toString(), "Marcados como vistos", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InsightMetric("Filmes", movies.toString(), "Na sua coleção", Modifier.weight(1f))
            InsightMetric("Séries", shows.toString(), "Na sua coleção", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InsightMetric("Em andamento", watching.toString(), "Séries acompanhadas", Modifier.weight(1f))
            InsightMetric("Quero assistir", watchlist.toString(), "Na sua lista", Modifier.weight(1f))
        }
        InsightSection("RITMO DE ASSISTIDOS", "Títulos concluídos por mês")
        Card(colors = CardDefaults.cardColors(containerColor = InsightPanel), shape = RoundedCornerShape(18.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 18.dp).height(132.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                months.forEach { (label, count, _) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Text(count.toString(), color = InsightText, fontSize = 10.sp)
                        Spacer(Modifier.height(5.dp))
                        Box(
                            Modifier.fillMaxWidth().height((76f * count / maxMonth).coerceAtLeast(if (count == 0) 3f else 8f).dp)
                                .background(InsightPurple.copy(alpha = if (count == 0) .22f else .9f), RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(label, color = InsightMuted, fontSize = 9.sp)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InsightMetric("Nota média", average, "Sua avaliação pessoal", Modifier.weight(1f))
            InsightMetric("Episódios", episodes.toString(), "Progresso registrado", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InsightMetric("Tempo registrado", runtimeLabel, "Somente durações disponíveis", Modifier.weight(1f))
            InsightMetric("Avaliações", rated.size.toString(), "Títulos avaliados", Modifier.weight(1f))
        }
        InsightSection("SEUS GÊNEROS MAIS PRESENTES", "Baseado nos gêneros salvos na coleção")
        Card(colors = CardDefaults.cardColors(containerColor = InsightPanel), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (topGenres.isEmpty()) {
                    Text("Os gêneros aparecerão aqui conforme os títulos forem adicionados com metadados.", color = InsightMuted, fontSize = 12.sp)
                } else topGenres.forEachIndexed { index, entry ->
                    val name = genreNames[entry.key] ?: "Gênero ${entry.key}"
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, color = InsightText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text("${entry.value} títulos", color = InsightMuted, fontSize = 11.sp)
                        }
                        Box(Modifier.fillMaxWidth().height(6.dp).background(InsightTrack, RoundedCornerShape(9.dp))) {
                            Box(Modifier.fillMaxWidth(entry.value.toFloat() / topGenres.first().value.coerceAtLeast(1)).height(6.dp).background(InsightPurple.copy(alpha = 1f - index * .12f), RoundedCornerShape(9.dp)))
                        }
                    }
                }
            }
        }
        InsightSection("SUA JORNADA", "O que seus dados mostram hoje")
        Card(colors = CardDefaults.cardColors(containerColor = InsightPanel), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${watched.size} títulos concluídos", color = InsightText, fontSize = 15.sp)
                Text(
                    when {
                        items.isEmpty() -> "Adicione filmes e séries para começar a construir seu panorama cinematográfico."
                        watched.isEmpty() -> "Sua coleção já está organizada. Marque um título como assistido para iniciar sua linha do tempo."
                        else -> "Seu histórico é privado e permanece no aparelho. O gráfico considera apenas datas de conclusão registradas."
                    },
                    color = InsightMuted, fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun InsightMetric(title: String, value: String, detail: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = InsightPanel), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title.uppercase(Locale("pt", "BR")), color = InsightMuted, fontSize = 9.sp, letterSpacing = .7.sp)
            Text(value, color = InsightText, fontSize = 23.sp)
            Text(detail, color = InsightMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun InsightSection(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = InsightPurple, fontSize = 11.sp, letterSpacing = 1.2.sp)
        Text(subtitle, color = InsightMuted, fontSize = 11.sp)
    }
}
