package eu.kanade.tachiyomi.extension.en.topmanga

import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Serializable
class CardDto(
    private val slug: String,
    private val title: String,
    private val cover: String?,
    private val lastChapter: String? = null,
) {
    /** [withChapter]: the latest chapter after the title ("Solo Hero · c.11"), the web card's chapter line. */
    fun toSManga(withChapter: Boolean = false) = SManga.create().apply {
        url = slug
        title = if (withChapter && lastChapter != null) "${this@CardDto.title} · c.$lastChapter" else this@CardDto.title
        thumbnail_url = cover
    }
}

@Serializable
class ListDto(
    private val items: List<CardDto>,
    private val hasNext: Boolean,
) {
    fun toMangasPage(withChapter: Boolean) = MangasPage(items.map { it.toSManga(withChapter) }, hasNext)
}

@Serializable
class GenreDto(val slug: String)

@Serializable
class ChapterDto(
    private val number: String,
    private val name: String,
    private val publishedAt: Long,
    private val isNew: Boolean = false,
) {
    fun toSChapter(slug: String) = SChapter.create().apply {
        url = "$slug/$number"
        name = this@ChapterDto.name
        chapter_number = number.toFloatOrNull() ?: -1f
        date_upload = publishedAt
        // The web's NEW badge (chapters of the last 3 days), shown next to the date.
        scanlator = if (isNew) "NEW" else null
    }
}

@Serializable
class RatingDto(val avg: Double, val count: Int)

@Serializable
class SeriesDto(
    private val slug: String,
    private val title: String,
    private val cover: String?,
    private val status: String,
    private val lastChapter: String?,
    private val altTitles: List<String>,
    private val description: String,
    private val type: String?,
    private val genres: List<String>,
    private val authors: List<String>,
    private val releaseYear: Int?,
    private val completedYear: Int? = null,
    private val rating: RatingDto? = null,
    private val chapterCount: Int = 0,
    private val lastAt: Long = 0,
    val chapters: List<ChapterDto>,
    val similar: List<CardDto> = emptyList(),
) {
    fun toSManga() = SManga.create().apply {
        url = slug
        title = this@SeriesDto.title
        thumbnail_url = cover
        author = authors.joinToString().ifEmpty { null }
        genre = (listOfNotNull(type?.replaceFirstChar { it.uppercase() }) + genres.map { it.toGenreName() }).joinToString()
        status = when (this@SeriesDto.status.lowercase()) {
            "ongoing" -> SManga.ONGOING
            "completed" -> SManga.COMPLETED
            "hiatus" -> SManga.ON_HIATUS
            "cancelled", "canceled" -> SManga.CANCELLED
            else -> SManga.UNKNOWN
        }
        // Laid out like the web's series header: rating and counts, the latest chapter, then the synopsis.
        description = buildString {
            val stats = listOfNotNull(
                rating?.takeIf { it.avg > 0 }?.let { "★ ${it.avg}" + if (it.count > 0) " (${it.count} votes)" else "" },
                chapterCount.takeIf { it > 0 }?.let { "$it chapters" },
                years(),
            )
            if (stats.isNotEmpty()) appendLine(stats.joinToString(" · "))
            if (lastChapter != null) {
                append("Latest: Chapter $lastChapter")
                if (lastAt > 0) append(" · ${DATE_FORMAT.format(Instant.ofEpochMilli(lastAt))}")
                appendLine()
            }
            if (isNotEmpty()) appendLine()
            append(this@SeriesDto.description.trim())
            if (altTitles.isNotEmpty()) {
                append("\n\nAlternative titles: ")
                append(altTitles.joinToString())
            }
        }.trim()
    }

    private fun years() = when {
        releaseYear != null && completedYear != null && completedYear != releaseYear -> "$releaseYear–$completedYear"
        releaseYear != null -> "$releaseYear"
        else -> null
    }
}

private val DATE_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH).withZone(ZoneOffset.UTC)

@Serializable
class PagesDto(private val pages: List<String>) {
    fun toPages() = pages.mapIndexed { i, url -> Page(i, imageUrl = url) }
}

/** "martial-arts" → "Martial Arts". */
fun String.toGenreName() = split('-').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
