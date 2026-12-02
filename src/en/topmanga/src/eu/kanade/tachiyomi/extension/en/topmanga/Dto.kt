package eu.kanade.tachiyomi.extension.en.topmanga

import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.serialization.Serializable

@Serializable
class CardDto(
    private val slug: String,
    private val title: String,
    private val cover: String?,
) {
    fun toSManga() = SManga.create().apply {
        url = slug
        title = this@CardDto.title
        thumbnail_url = cover
    }
}

@Serializable
class ListDto(
    private val items: List<CardDto>,
    private val hasNext: Boolean,
) {
    fun toMangasPage() = MangasPage(items.map { it.toSManga() }, hasNext)
}

@Serializable
class GenreDto(val slug: String)

@Serializable
class ChapterDto(
    private val number: String,
    private val name: String,
    private val publishedAt: Long,
) {
    fun toSChapter(slug: String) = SChapter.create().apply {
        url = "$slug/$number"
        name = this@ChapterDto.name
        chapter_number = number.toFloatOrNull() ?: -1f
        date_upload = publishedAt
    }
}

@Serializable
class SeriesDto(
    private val slug: String,
    private val title: String,
    private val cover: String?,
    private val status: String,
    private val altTitles: List<String>,
    private val description: String,
    private val type: String?,
    private val genres: List<String>,
    private val authors: List<String>,
    private val releaseYear: Int?,
    val chapters: List<ChapterDto>,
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
        description = buildString {
            append(this@SeriesDto.description)
            if (altTitles.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append("Alternative titles: ")
                append(altTitles.joinToString())
            }
            if (releaseYear != null) {
                if (isNotEmpty()) append("\n")
                append("Released: $releaseYear")
            }
        }
    }
}

@Serializable
class PagesDto(private val pages: List<String>) {
    fun toPages() = pages.mapIndexed { i, url -> Page(i, imageUrl = url) }
}

/** "martial-arts" → "Martial Arts". */
fun String.toGenreName() = split('-').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
