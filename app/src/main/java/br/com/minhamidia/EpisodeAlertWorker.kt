package br.com.minhamidia

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import br.com.minhamidia.data.AppDatabase
import br.com.minhamidia.data.TmdbClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

class EpisodeAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = applicationContext.getSharedPreferences("cineverse_settings", Context.MODE_PRIVATE)
        val episodeAlertsEnabled = prefs.getBoolean("episode_alerts_enabled", true)
        val movieAlertsEnabled = prefs.getBoolean("movie_release_alerts_enabled", true)
        if (!episodeAlertsEnabled && !movieAlertsEnabled) return@withContext Result.success(workDataOf("message" to "Nenhum alerta está ativado. Ative filmes ou episódios para iniciar o acompanhamento."))

        val credential = prefs.getString("tmdb_key", null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.TMDB_API_KEY
        if (credential.isBlank()) return@withContext Result.success(workDataOf("message" to "Configure uma chave TMDB nas configurações para consultar estreias e episódios."))

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return@withContext Result.success(workDataOf("message" to "Permissão de notificações negada pelo Android. Autorize o CineVerso nas configurações do aparelho."))
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) {
            return@withContext Result.success(workDataOf("message" to "As notificações do CineVerso estão bloqueadas nas configurações do Android. Autorize o aplicativo e tente novamente."))
        }

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "cineverse_episodes"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channelId, "Estreias e episódios", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Avisos sobre episódios e estreias dos títulos acompanhados"
            })
        }

        return@withContext try {
            val today = LocalDate.now()
            var showsChecked = 0
            var moviesChecked = 0
            var notificationsSent = 0
            if (episodeAlertsEnabled) {
                val tracked = AppDatabase.get(applicationContext).mediaDao().getTrackedShows()
                showsChecked = tracked.size
                for (show in tracked) {
                    val tmdbId = show.tmdbId ?: continue
                    val next = TmdbClient.nextEpisodeInfo(tmdbId, credential).optJSONObject("next_episode_to_air") ?: continue
                    val dateText = next.optString("air_date")
                    val airDate = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: continue
                    if (airDate.isBefore(today) || airDate.isAfter(today.plusDays(2))) continue

                    val episodeKey = "episode_alert_${tmdbId}_${dateText}_${next.optInt("episode_number")}"
                    if (prefs.getBoolean(episodeKey, false)) continue

                    val season = next.optInt("season_number")
                    val episode = next.optInt("episode_number")
                    val episodeName = next.optString("name").takeIf { it.isNotBlank() }
                    val title = "${show.title}: temporada $season, episódio $episode"
                    val detail = if (episodeName != null) "$episodeName • $dateText" else "Lançamento previsto para $dateText"
                    val notification = NotificationCompat.Builder(applicationContext, channelId)
                        .setSmallIcon(R.mipmap.ic_launcher)
                        .setContentTitle("Novo episódio próximo")
                        .setContentText("$title • $detail")
                        .setStyle(NotificationCompat.BigTextStyle().bigText("$title\n$detail"))
                        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                        .setAutoCancel(true)
                        .build()
                    NotificationManagerCompat.from(applicationContext).notify(tmdbId, notification)
                    notificationsSent++
                    prefs.edit().putBoolean(episodeKey, true).apply()
                }
            }

            if (movieAlertsEnabled) {
                val movies = AppDatabase.get(applicationContext).mediaDao().getWatchlistMovies()
                moviesChecked = movies.size
                val targetDate = today.plusDays(15)
                for (movie in movies) {
                    val tmdbId = movie.tmdbId ?: continue
                    val dateText = TmdbClient.movieBrazilReleaseDate(tmdbId, credential) ?: continue
                    val releaseDate = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: continue
                    if (releaseDate != targetDate) continue

                    val releaseKey = "movie_release_alert_${tmdbId}_${dateText}"
                    if (prefs.getBoolean(releaseKey, false)) continue

                    val formattedDate = runCatching {
                        java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy").format(releaseDate)
                    }.getOrDefault(dateText)
                    val notification = NotificationCompat.Builder(applicationContext, channelId)
                        .setSmallIcon(R.mipmap.ic_launcher)
                        .setContentTitle("Estreia de filme em 15 dias")
                        .setContentText("${movie.title} • estreia no Brasil em $formattedDate")
                        .setStyle(NotificationCompat.BigTextStyle().bigText("${movie.title} estreia no Brasil em $formattedDate."))
                        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                        .setAutoCancel(true)
                        .build()
                    NotificationManagerCompat.from(applicationContext).notify(tmdbId + 100000000, notification)
                    notificationsSent++
                    prefs.edit().putBoolean(releaseKey, true).apply()
                }
            }
            val message = if (notificationsSent > 0) {
                "Verificação concluída: " + notificationsSent + " notificação(ões) enviada(s). Séries acompanhadas: " + showsChecked + "; filmes na lista: " + moviesChecked + "."
            } else {
                "Verificação concluída. Nenhum episódio previsto para os próximos 2 dias ou estreia brasileira exatamente daqui a 15 dias foi encontrado. Séries consultadas: " + showsChecked + "; filmes consultados: " + moviesChecked + "."
            }
            Result.success(workDataOf("message" to message))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: SecurityException) {
            Result.success(workDataOf("message" to "O Android bloqueou o envio das notificações. Confira as permissões do aplicativo."))
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
