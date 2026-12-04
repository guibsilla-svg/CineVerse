package br.com.minhamidia

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import coil.request.ImageRequest
import coil.imageLoader
import java.io.File
import java.io.InputStream
import br.com.minhamidia.data.TmdbClient
import br.com.minhamidia.data.TmdbResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.max

private fun openShareImageStream(url: String): InputStream? {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 7000
        readTimeout = 9000
        instanceFollowRedirects = true
    }
    return runCatching {
        object : java.io.FilterInputStream(connection.inputStream) {
            override fun close() {
                try { super.close() } finally { connection.disconnect() }
            }
        }
    }.getOrElse {
        connection.disconnect()
        null
    }
}

private fun decodeSampledShareImage(openStream: () -> InputStream?, maxWidth: Int, maxHeight: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openStream()?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxWidth * 2 || bounds.outHeight / sample > maxHeight * 2) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return openStream()?.use { BitmapFactory.decodeStream(it, null, options) }
}

// Read each selected URI once, then decode from seekable bytes.
// This supports non-seekable document providers and HEIF/AVIF on supported Android versions.
private fun decodeSelectedScene(context: Context, uri: Uri): Bitmap? {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: return null
    if (bytes.isEmpty()) return null

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
        var sample = 1
        while (bounds.outWidth / sample > 1440 || bounds.outHeight / sample > 840) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.let { return it }
    }

    if (android.os.Build.VERSION.SDK_INT >= 28) {
        return runCatching {
            val source = android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
            android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val width = info.size.width
                val height = info.size.height
                val scale = minOf(1f, 720f / width, 420f / height)
                decoder.setTargetSize(
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1)
                )
                decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull()
    }
    return null
}

private fun downloadShareImage(url: String): Bitmap? = runCatching {
    decodeSampledShareImage({ openShareImageStream(url) }, 1440, 960)
}.getOrNull()


private fun hasUsablePicture(bitmap: Bitmap, minRatio: Float = 1.25f): Boolean {
    if (bitmap.width < 300 || bitmap.height < 160) return false
    val ratio = bitmap.width.toFloat() / bitmap.height.toFloat()
    if (ratio < minRatio || ratio > 2.5f) return false
    return true
}

// User-selected scene captures can be dark, portrait, or smaller Google thumbnails.
// Do not reject real frames based on brightness or a narrow landscape ratio.
private fun hasUsableScene(bitmap: Bitmap): Boolean {
    if (bitmap.width < 120 || bitmap.height < 80) return false
    val ratio = bitmap.width.toFloat() / bitmap.height.toFloat()
    return ratio in 0.4f..3.5f
}

private fun drawContain(canvas: Canvas, image: Bitmap, target: RectF, paint: Paint) {
    val scale = minOf(target.width() / image.width, target.height() / image.height)
    val w = image.width * scale
    val h = image.height * scale
    canvas.drawBitmap(image, null, RectF(target.centerX() - w / 2f, target.centerY() - h / 2f,
        target.centerX() + w / 2f, target.centerY() + h / 2f), paint)
}

private fun wrapShareText(text: String, paint: Paint, maxWidth: Float): List<String> {
    val result = mutableListOf<String>()
    var line = ""
    text.split(Regex("\\s+")).forEach { word ->
        val candidate = if (line.isEmpty()) word else "$line $word"
        if (paint.measureText(candidate) > maxWidth && line.isNotEmpty()) {
            result.add(line)
            line = word
        } else line = candidate
    }
    if (line.isNotBlank()) result.add(line)
    return result
}

private fun drawCrop(canvas: Canvas, image: Bitmap, target: RectF, paint: Paint) {
    val scale = max(target.width() / image.width, target.height() / image.height)
    val w = image.width * scale
    val h = image.height * scale
    canvas.drawBitmap(image, null, RectF(target.centerX() - w / 2f, target.centerY() - h / 2f,
        target.centerX() + w / 2f, target.centerY() + h / 2f), paint)
}

private fun drawRoundedImage(canvas: Canvas, image: Bitmap?, rect: RectF, radius: Float, paint: Paint) {
    paint.color = 0xFF21152C.toInt()
    canvas.drawRoundRect(rect, radius, radius, paint)
    if (image != null) {
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
        drawCrop(canvas, image, rect, paint)
        canvas.restore()
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = 0xFFB94DFF.toInt()
        }
        canvas.drawRoundRect(rect, radius, radius, border)
        image.recycle()
    } else {
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = 0xFF7135A5.toInt()
        }
        canvas.drawRoundRect(rect, radius, radius, border)
    }
}

private fun drawCentered(canvas: Canvas, text: String, y: Float, paint: Paint, centerX: Float = 540f) {
    // Paint.Align.CENTER expects the supplied X to be the center, not the left edge.
    val x = if (paint.textAlign == Paint.Align.CENTER) centerX
        else centerX - paint.measureText(text) / 2f
    canvas.drawText(text, x, y, paint)
}

private fun drawStar(canvas: Canvas, cx: Float, cy: Float, outer: Float, inner: Float, paint: Paint) {
    val path = Path()
    for (i in 0 until 10) {
        val angle = Math.PI * i / 5.0 - Math.PI / 2.0
        val radius = if (i % 2 == 0) outer else inner
        val x = cx + (kotlin.math.cos(angle) * radius).toFloat()
        val y = cy + (kotlin.math.sin(angle) * radius).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    canvas.drawPath(path, paint)
}

private fun drawCinemaDivider(canvas: Canvas, centerY: Float, paint: Paint) {
    // Simple clapperboard-inspired divider built only from stable Canvas primitives.
    val centerX = 540f
    val iconWidth = 92f
    val iconHeight = 48f
    val left = centerX - iconWidth / 2f
    val right = centerX + iconWidth / 2f
    val top = centerY - iconHeight / 2f
    val bottom = centerY + iconHeight / 2f
    paint.shader = null
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 3.5f
    paint.color = 0xFFB96BEA.toInt()
    canvas.drawLine(76f, centerY, left - 28f, centerY, paint)
    canvas.drawLine(right + 28f, centerY, 1004f, centerY, paint)
    canvas.drawRoundRect(RectF(left, top + 8f, right, bottom), 8f, 8f, paint)
    canvas.drawRoundRect(RectF(left, top - 5f, right, top + 13f), 5f, 5f, paint)
    paint.strokeWidth = 4f
    for (index in 0..3) {
        val x = left + 15f + index * 19f
        canvas.drawLine(x, top - 3f, x + 9f, top + 11f, paint)
    }
    paint.style = Paint.Style.FILL
}


suspend fun createSimpleCineVersoShareCard(context: Context, item: TmdbResult, credential: String): Uri =
    withContext(Dispatchers.IO) {
        val info = try {
            TmdbClient.shareCardDetails(item.id, item.type, credential)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        // Use the exact TMDB image URL and Coil pipeline used by the app's poster views.
        // This avoids a separate raw-HTTP decoder behaving differently from AsyncImage.
        val posterPath = item.posterPath ?: info?.posterPath
        val poster = posterPath?.let { path ->
            val posterUrl = "https://image.tmdb.org/t/p/w500${if (path.startsWith("/")) path else "/$path"}"
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(posterUrl)
                    .allowHardware(false)
                    .build()
                context.imageLoader.execute(request).drawable?.toBitmap(config = Bitmap.Config.ARGB_8888)
            }.getOrNull()
        }
        val width = 1080
        val margin = 58f
        val top = 190f
        val posterWidth = 390f
        val posterHeight = 585f
        val textLeft = margin + posterWidth + 42f
        val textWidth = width - margin - textLeft
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val title = info?.localizedTitle?.takeIf { it.isNotBlank() } ?: item.title
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 66f
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        }
        var titleLines = wrapShareText(title, titlePaint, textWidth)
        while (titleLines.size > 4 && titlePaint.textSize > 42f) {
            titlePaint.textSize -= 3f
            titleLines = wrapShareText(title, titlePaint, textWidth)
        }
        val titleLineHeight = titlePaint.textSize * 1.06f
        val titleBottom = top + titleLines.size * titleLineHeight
        val genre = info?.genres.orEmpty().take(2).joinToString(" • ").ifBlank { "Cinema" }
        val rating = if (item.tmdbVoteAverage > 0.0) String.format(Locale("pt", "BR"), "%.1f", item.tmdbVoteAverage) else "—"
        val year = item.year.ifBlank { "—" }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2C9F4.toInt()
            textSize = 25f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val metaY = titleBottom + 54f
        val synopsis = item.overview.ifBlank { "Sinopse não disponível." }
        val synopsisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF1EDF5.toInt()
            textSize = 29f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val synopsisTop = metaY + 101f
        val synopsisLines = wrapShareText(synopsis, synopsisPaint, textWidth)
        val synopsisLineHeight = 41f
        val synopsisBottom = synopsisTop + synopsisLines.size * synopsisLineHeight
        val contentBottom = maxOf(top + posterHeight, synopsisBottom)
        val buttonTop = contentBottom + 62f
        val buttonBottom = buttonTop + 112f
        val footerY = buttonBottom + 72f
        val height = (footerY + 90f).toInt()

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        val canvas = Canvas(bitmap)
        paint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(0xFF08060D.toInt(), 0xFF1B1028.toInt(), 0xFF09060F.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = RadialGradient(180f, 330f, 620f, intArrayOf(0x443F1760, 0x003F1760), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null

        val logo = BitmapFactory.decodeResource(context.resources, R.drawable.cineverse_logo_horizontal)
        if (logo != null) {
            val scale = minOf(470f / logo.width, 105f / logo.height)
            val logoWidth = logo.width * scale
            val logoHeight = logo.height * scale
            canvas.drawBitmap(logo, null, RectF((width - logoWidth) / 2f, 38f, (width + logoWidth) / 2f, 38f + logoHeight), paint)
            logo.recycle()
        } else {
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = 66f
                typeface = Typeface.create("sans-serif", Typeface.BOLD); textAlign = Paint.Align.CENTER
            }
            canvas.drawText("CineVerso", width / 2f, 112f, brandPaint)
        }

        val posterRect = RectF(margin, top, margin + posterWidth, top + posterHeight)
        paint.color = 0xFF241333.toInt()
        canvas.drawRoundRect(posterRect, 22f, 22f, paint)
        if (poster != null) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(posterRect, 22f, 22f, Path.Direction.CW) })
            drawCrop(canvas, poster, posterRect, paint)
            canvas.restore()
            poster.recycle()
        }
        val posterBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 4f; color = 0xFF9D4EDD.toInt()
        }
        canvas.drawRoundRect(posterRect, 22f, 22f, posterBorder)

        titleLines.forEachIndexed { index, line ->
            canvas.drawText(line, textLeft, top + titlePaint.textSize + index * titleLineHeight, titlePaint)
        }
        val mediaTypeLabel = if (item.type == "tv") {
            val seasons = info?.seasonsCount ?: 0
            "SÉRIE" + if (seasons > 0) " • $seasons " + if (seasons == 1) "TEMPORADA" else "TEMPORADAS" else ""
        } else {
            val minutes = info?.runtimeMinutes ?: 0
            val duration = if (minutes > 0) {
                val hours = minutes / 60
                val remainingMinutes = minutes % 60
                when {
                    hours > 0 && remainingMinutes > 0 -> " • ${hours}h${remainingMinutes}"
                    hours > 0 -> " • ${hours}h"
                    else -> " • ${remainingMinutes}min"
                }
            } else ""
            "FILME$duration"
        }
        val metaText = "$genre  |  ★ $rating/10  |  $year"
        metaPaint.textSize = if (metaPaint.measureText(metaText) > textWidth) 19f else 25f
        canvas.drawText(metaText, textLeft, metaY, metaPaint)
        val starX = textLeft + metaPaint.measureText("$genre  |  ")
        drawStar(canvas, starX + 5f, metaY - 9f, 12f, 5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFC928.toInt() })
        val typePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD7A5F2.toInt()
            textSize = 23f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        canvas.drawText(mediaTypeLabel, textLeft, metaY + 39f, typePaint)
        synopsisLines.forEachIndexed { index, line ->
            canvas.drawText(line, textLeft, synopsisTop + index * synopsisLineHeight, synopsisPaint)
        }

        val button = RectF(230f, buttonTop, 850f, buttonBottom)
        paint.setShadowLayer(24f, 0f, 0f, 0xFF8D28D8.toInt())
        paint.shader = LinearGradient(button.left, button.top, button.right, button.bottom,
            intArrayOf(0xFF9B35D5.toInt(), 0xFF5B168F.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(button, 40f, 40f, paint)
        paint.shader = null
        paint.clearShadowLayer()
        canvas.drawRoundRect(button, 40f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 3f; color = 0xFFC77BEF.toInt()
        })
        val buttonText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 43f
            typeface = Typeface.create("sans-serif", Typeface.BOLD); textAlign = Paint.Align.CENTER
        }
        canvas.drawText("MINHA INDICAÇÃO", width / 2f, buttonTop + 69f, buttonText)
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB96BEA.toInt(); textSize = 24f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); textAlign = Paint.Align.CENTER
        }
        canvas.drawText("CINEVERSO  •  SEU UNIVERSO DO CINEMA", width / 2f, footerY, footerPaint)

        val shareDir = File(context.cacheDir, "shared_recommendations").apply { mkdirs() }
        shareDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }?.drop(2)?.forEach { it.delete() }
        val outputFile = File(shareDir, "cineverso_public_${item.type}_${item.id}_${System.currentTimeMillis()}.png")
        try {
            outputFile.outputStream().buffered().use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) throw IllegalStateException("Não foi possível salvar a imagem gerada")
            }
            bitmap.recycle()
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outputFile)
        } catch (error: Exception) {
            bitmap.recycle()
            outputFile.delete()
            throw error
        }
    }

suspend fun createCineVersoShareCard(context: Context, item: TmdbResult, credential: String, selectedSceneUris: List<Uri>, selectedHeroUri: Uri? = null): Uri =
    withContext(Dispatchers.IO) {
        val info = try {
            TmdbClient.shareCardDetails(item.id, item.type, credential)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        // Test every landscape hero source and reject blank/near-black artwork.
        // Avoid portrait posters as a cropped hero: they are only a contained fallback.
        val heroCandidates = listOfNotNull(
            info?.fanartBackgroundUrl,
            info?.backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" },
            info?.fanartBannerUrl
        ).distinct()
        require(selectedSceneUris.size >= 3) {
            "Selecione três capturas reais de cenas para gerar a indicação."
        }
        val (hero, posterFallback) = run {
            // A banner explicitly selected by the user always wins. Decode it from
            // the content URI in memory; do not copy it into shared/external storage.
            val manualHero = selectedHeroUri?.let { uri ->
                runCatching { decodeSelectedScene(context, uri) }.getOrNull()
            }?.let { bitmap ->
                if (hasUsablePicture(bitmap, minRatio = 1.15f)) bitmap
                else { bitmap.recycle(); null }
            }
            val remoteHero = if (manualHero == null) heroCandidates.firstNotNullOfOrNull { url ->
                downloadShareImage(url)?.let { bitmap ->
                    if (hasUsablePicture(bitmap)) bitmap else { bitmap.recycle(); null }
                }
            } else null
            val selectedHero = manualHero ?: remoteHero
            val poster = if (selectedHero == null) item.posterPath?.let {
                downloadShareImage("https://image.tmdb.org/t/p/w780$it")
            } else null
            selectedHero to poster
        }
        val sceneResults = selectedSceneUris.take(3).map { uri ->
            runCatching { decodeSelectedScene(context, uri) }
        }
        val stills = sceneResults.mapNotNull { it.getOrNull() }
        if (stills.size != 3) {
            stills.forEach { it.recycle() }
            hero?.recycle()
            posterFallback?.recycle()
            val failedIndex = sceneResults.indexOfFirst { it.isFailure }
            val reason = sceneResults.getOrNull(failedIndex)?.exceptionOrNull()?.javaClass?.simpleName
            throw IllegalStateException(
                "Não consegui decodificar a captura " + (failedIndex + 1) + " (" +
                    (reason ?: "formato não reconhecido") +
                    "). Abra a imagem no aparelho e salve como JPG ou PNG antes de selecioná-la."
            )
        }
        val invalidIndex = stills.indexOfFirst { !hasUsableScene(it) }
        if (invalidIndex >= 0) {
            stills.forEach { it.recycle() }
            hero?.recycle()
            posterFallback?.recycle()
            throw IllegalStateException("A captura " + (invalidIndex + 1) + " tem resolução insuficiente. Escolha uma imagem maior.")
        }

        val width = 1080
        val margin = 46f
        val contentWidth = width - margin * 2
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val synopsis = item.overview.ifBlank { "Uma história que merece entrar na sua lista." }
        val synopsisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF0EAF4.toInt()
            textSize = 29f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        // Keep the complete synopsis: the canvas grows vertically when more lines are needed.
        val synopsisLines = wrapShareText(synopsis, synopsisPaint, contentWidth - 42f)
        val synopsisTop = 850f
        val synopsisLineHeight = 39f
        val synopsisBottom = synopsisTop + synopsisLines.size * synopsisLineHeight
        val stillTop = maxOf(1000f, synopsisBottom + 45f)
        val stillHeight = 166f
        val buttonTop = stillTop + stillHeight + 48f
        val buttonBottom = buttonTop + 106f
        val dividerY = buttonBottom + 75f
        val height = (buttonBottom + 190f).toInt()

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        val canvas = Canvas(bitmap)
        paint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(0xFF050309.toInt(), 0xFF170B25.toInt(), 0xFF050309.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null

        val heroBottom = 720f
        if (hero != null) {
            drawCrop(canvas, hero, RectF(0f, 0f, width.toFloat(), heroBottom), paint)
            hero.recycle()
        } else if (posterFallback != null) {
            drawContain(canvas, posterFallback, RectF(250f, 35f, 830f, heroBottom - 20f), paint)
            posterFallback.recycle()
        }
        paint.shader = LinearGradient(0f, 0f, 0f, heroBottom,
            intArrayOf(0x55000000, 0x16000000, 0xF5050309.toInt()),
            floatArrayOf(0f, .42f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), heroBottom, paint)
        paint.shader = null
        paint.shader = LinearGradient(0f, 0f, width.toFloat(), 0f,
            intArrayOf(0x35000000, 0x00000000, 0x30200042),
            null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), heroBottom, paint)
        paint.shader = null

        // Brand only: the old slogan line has been removed.
        val brand = BitmapFactory.decodeResource(context.resources, R.drawable.cineverse_logo_horizontal)
        if (brand != null) {
            val scale = minOf(390f / brand.width, 92f / brand.height)
            val w = brand.width * scale
            val h = brand.height * scale
            canvas.drawBitmap(brand, null, RectF(54f, 28f, 54f + w, 28f + h), paint)
            brand.recycle()
        } else {
            paint.color = Color.WHITE
            paint.textSize = 56f
            paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            canvas.drawText("CineVerso", 58f, 92f, paint)
        }
        // No decorative purple underline beneath the CineVerso logo.

        // Brazilian Portuguese title is rendered as text instead of relying on
        // language-dependent Fanart logos, which are often supplied only in English.
        val title = (info?.localizedTitle?.takeIf { it.isNotBlank() } ?: item.title)
            .uppercase(Locale("pt", "BR"))
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFF302B.toInt()
            textSize = if (title.length > 20) 88f else 104f
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC)
            textAlign = Paint.Align.CENTER
            setShadowLayer(6f, 2f, 4f, 0xD0000000.toInt())
        }
        // Fit the complete Brazilian Portuguese title into the hero area.
        var titleLines = wrapShareText(title, titlePaint, 990f)
        while ((titleLines.size > 2 || titleLines.any { titlePaint.measureText(it) > 990f }) &&
            titlePaint.textSize > 42f) {
            titlePaint.textSize -= 3f
            titleLines = wrapShareText(title, titlePaint, 990f)
        }
        val titleLineHeight = titlePaint.textSize * 1.02f
        var titleY = if (titleLines.size == 1) 610f else 535f
        titleLines.forEach { line ->
            drawCentered(canvas, line, titleY, titlePaint)
            titleY += titleLineHeight
        }
        titlePaint.clearShadowLayer()

        // Metadata row with individually aligned genre, TMDB score and year.
        val genre = info?.genres.orEmpty().take(2).joinToString("  •  ").ifBlank { "Cinema" }
        val rating = if (item.tmdbVoteAverage > 0.0)
            String.format(Locale("pt", "BR"), "%.1f/10", item.tmdbVoteAverage) else "—/10"
        val year = item.year.ifBlank { "—" }
        val metaY = 775f
        val separatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB85BEB.toInt()
            strokeWidth = 2f
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 28f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val metaWidth = metaPaint.measureText(genre) + metaPaint.measureText(rating) +
            metaPaint.measureText(year) + 150f
        metaPaint.textSize = if (metaWidth > 950f) 23f else 28f
        val totalWidth = metaPaint.measureText(genre) + metaPaint.measureText(rating) +
            metaPaint.measureText(year) + 150f
        var x = (width - totalWidth) / 2f
        paint.color = 0xFFD58BFF.toInt()
        canvas.drawRoundRect(RectF(x, metaY - 27f, x + 32f, metaY + 5f), 5f, 5f, paint)
        canvas.drawRect(x + 1f, metaY - 37f, x + 32f, metaY - 28f, paint)
        x += 43f
        canvas.drawText(genre, x, metaY, metaPaint)
        x += metaPaint.measureText(genre) + 20f
        canvas.drawLine(x, metaY - 30f, x, metaY + 12f, separatorPaint)
        x += 20f
        drawStar(canvas, x + 13f, metaY - 10f, 17f, 8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFC928.toInt() })
        x += 36f
        canvas.drawText(rating, x, metaY, metaPaint)
        x += metaPaint.measureText(rating) + 20f
        canvas.drawLine(x, metaY - 30f, x, metaY + 12f, separatorPaint)
        x += 20f
        paint.color = 0xFFD58BFF.toInt()
        canvas.drawRoundRect(RectF(x, metaY - 29f, x + 31f, metaY + 3f), 5f, 5f, paint)
        paint.color = 0xFF38164D.toInt()
        canvas.drawRect(x + 4f, metaY - 17f, x + 27f, metaY - 13f, paint)
        x += 42f
        canvas.drawText(year, x, metaY, metaPaint)

        // Fully centered, dynamically sized synopsis; no arbitrary four-line truncation.
        synopsisLines.forEachIndexed { index, line ->
            drawCentered(canvas, line, synopsisTop + index * synopsisLineHeight, synopsisPaint)
        }

        // Exactly three validated frame captures are required; no poster, banner or
        // promotional artwork is ever substituted into the scene-thumbnail row.
        val gap = 16f
        val stillWidth = (contentWidth - gap * 2f) / 3f
        for (index in 0..2) {
            val left = margin + index * (stillWidth + gap)
            drawRoundedImage(canvas, stills.getOrNull(index),
                RectF(left, stillTop, left + stillWidth, stillTop + stillHeight), 18f, paint)
        }

        // Clean, reliable clapperboard divider replaces the fragile curved film reel.
        drawCinemaDivider(canvas, dividerY, paint)

        // Precisely centered play icon + label as one measured group.
        val button = RectF(190f, buttonTop, 890f, buttonBottom)
        paint.setShadowLayer(25f, 0f, 0f, 0xFF9E24FF.toInt())
        paint.shader = LinearGradient(button.left, button.top, button.left, button.bottom,
            intArrayOf(0xFFB82CFF.toInt(), 0xFF6500C9.toInt(), 0xFF35006E.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(button, 54f, 54f, paint)
        paint.shader = null
        paint.clearShadowLayer()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = 0xFFE5A8FF.toInt()
        canvas.drawRoundRect(button, 54f, 54f, paint)
        paint.style = Paint.Style.FILL
        val buttonTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 43f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val label = "Dica do Chefe"
        val playWidth = 34f
        val gapToLabel = 22f
        val groupWidth = playWidth + gapToLabel + buttonTextPaint.measureText(label)
        val groupLeft = (width - groupWidth) / 2f
        val play = Path().apply {
            moveTo(groupLeft, buttonTop + 34f)
            lineTo(groupLeft, buttonTop + 72f)
            lineTo(groupLeft + playWidth, buttonTop + 53f)
            close()
        }
        buttonTextPaint.color = Color.WHITE
        canvas.drawPath(play, buttonTextPaint)
        canvas.drawText(label, groupLeft + playWidth + gapToLabel, buttonTop + 67f, buttonTextPaint)

        paint.color = 0xFF9C35E8.toInt()
        paint.strokeWidth = 2f
        val footerY = buttonBottom + 145f
        canvas.drawLine(54f, footerY - 8f, 215f, footerY - 8f, paint)
        canvas.drawLine(865f, footerY - 8f, 1026f, footerY - 8f, paint)
        paint.color = 0xFFF6F0FA.toInt()
        paint.textSize = 25f
        paint.typeface = Typeface.create("sans-serif", Typeface.ITALIC)
        drawCentered(canvas, "Uma recomendação especial do CineVerso.", footerY, paint)

        // Cards ficam no cache privado do app, nunca na galeria. Mantém no máximo
        // três arquivos recentes e remove os antigos para evitar acúmulo no aparelho.
        val shareDir = File(context.cacheDir, "shared_recommendations").apply { mkdirs() }
        val oldCards = shareDir.listFiles()?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
        oldCards.drop(2).forEach { it.delete() }
        val outputFile = File(shareDir, "cineverso_${item.type}_${item.id}_${System.currentTimeMillis()}.png")
        try {
            outputFile.outputStream().buffered().use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    throw IllegalStateException("Não foi possível salvar a imagem gerada")
                }
            }
            bitmap.recycle()
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outputFile)
        } catch (error: Exception) {
            bitmap.recycle()
            outputFile.delete()
            throw error
        }
    }
