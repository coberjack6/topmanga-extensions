package eu.kanade.tachiyomi.extension.en.topmanga

import eu.kanade.tachiyomi.source.model.Filter

open class UriPartFilter(name: String, private val parts: List<Pair<String, String>>) : Filter.Select<String>(name, parts.map { it.first }.toTypedArray()) {
    fun toUriPart() = parts[state].second
}

class SortFilter :
    UriPartFilter(
        "Sort",
        listOf(
            "Latest updates" to "latest",
            "Hot" to "hot",
            "Popular" to "popular",
            "Completed" to "completed",
            "Coming soon" to "upcoming",
        ),
    )

class KindFilter :
    UriPartFilter(
        "Type",
        listOf(
            "All" to "",
            "Manhwa" to "manhwa",
            "Manhua" to "manhua",
            "Manga" to "manga",
            "Adult" to "adult",
        ),
    )

class GenreFilter(genres: List<String>) : UriPartFilter("Genre", listOf("All" to "") + genres.map { it.toGenreName() to it })
