package eu.kanade.tachiyomi.extension.en.topmanga

import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import keiyoushi.annotation.Source
import keiyoushi.network.Fetch
import keiyoushi.network.get
import keiyoushi.network.rateLimit
import keiyoushi.source.KeiSource
import keiyoushi.source.SMangaUpdate
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.parseAs
import keiyoushi.utils.toJsonElement
import kotlinx.serialization.json.JsonElement
import okhttp3.CacheControl
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.util.UUID
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@Source
abstract class Topmanga :
    KeiSource(),
    ConfigurableSource {

    private val apiUrl get() = "$baseUrl/api/app/v1"

    private val preferences by getPreferencesLazy()

    /** A random id kept by this install: the site counts it as one reader and limits how fast it reads. */
    private val installId: String by lazy {
        preferences.getString(INSTALL_ID_PREF, null) ?: UUID.randomUUID().toString().also {
            preferences.edit().putString(INSTALL_ID_PREF, it).apply()
        }
    }

    override fun Headers.Builder.configureHeaders(): Headers.Builder = add("X-App-Install", installId)

    // The site allows 12 chapters a minute per reader: chapter page lists are spaced out so downloads queue
    // instead of failing. Everything else is cached by the site and only needs a gentle limit.
    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder = rateLimit(permits = 10, period = 1.minutes) { it.isChapterApi() }
        .rateLimit(permits = 3, period = 1.seconds) { it.encodedPath.startsWith("/api/app/") }

    private fun HttpUrl.isChapterApi() = encodedPath.startsWith("/api/app/v1/series/") && pathSize == 6

    // ============================== Popular ===============================

    override suspend fun getPopularManga(page: Int): MangasPage = getList("sort=popular", page)

    // =============================== Latest ===============================

    override suspend fun getLatestUpdates(page: Int): MangasPage = getList("sort=latest", page)

    // =============================== Search ===============================

    override suspend fun getSearchMangaList(page: Int, query: String, filters: FilterList): MangasPage {
        if (query.isNotBlank()) {
            val url = "$apiUrl/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", query.trim())
                .addQueryParameter("page", page.toString())
                .build()
            return client.get(url, Fetch.XHR).parseAs<ListDto>().toMangasPage(showChapter)
        }
        val kind = filters.firstInstanceOrNull<KindFilter>()?.toUriPart().orEmpty()
        if (kind.isNotEmpty()) return getList("kind=$kind", page)
        val sort = filters.firstInstanceOrNull<SortFilter>()?.toUriPart() ?: "popular"
        val genre = filters.firstInstanceOrNull<GenreFilter>()?.toUriPart().orEmpty()
        return getList(if (genre.isNotEmpty() && sort !in SINGLE_LIST_SORTS) "sort=$sort&genre=$genre" else "sort=$sort", page)
    }

    override suspend fun getMangaByUrl(url: HttpUrl): SManga? {
        if (url.host != baseUrl.toHttpUrl().host) return null
        val segments = url.pathSegments
        if (segments.size < 2 || segments[0] != "manga" || segments[1].isEmpty()) return null
        return getSeries(segments[1]).toSManga()
    }

    private suspend fun getList(params: String, page: Int): MangasPage = client.get("$apiUrl/list?$params&page=$page", Fetch.XHR).parseAs<ListDto>().toMangasPage(showChapter)

    // Off by default (owner, 2026-12-02): Mihon keeps a library entry's title as it was when added, so a series added
    // from a browse list keeps its "· c.11" for good.
    private val showChapter get() = preferences.getBoolean(SHOW_CHAPTER_PREF, false)

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        SwitchPreferenceCompat(screen.context).apply {
            key = SHOW_CHAPTER_PREF
            title = "Show the latest chapter in lists"
            summary = "Adds it after each title while browsing, e.g. \"Solo Hero · c.11\". Add series to your library from " +
                "their page: one added straight from a list keeps the chapter in its title."
            setDefaultValue(false)
        }.also(screen::addPreference)
    }

    // =========================== Manga Details ============================

    override fun getMangaUrl(manga: SManga): String = "$baseUrl/manga/${manga.url}"

    // Details and chapters come in one answer.
    override suspend fun fetchMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val series = getSeries(manga.url)
        return SMangaUpdate(series.toSManga(), series.chapters.map { it.toSChapter(manga.url) })
    }

    // The web's "series like this one" (Komikku shows them under the details).
    override val supportsRelatedMangas = true

    override suspend fun fetchRelatedMangaList(manga: SManga): List<SManga> = getSeries(manga.url).similar.map { it.toSManga() }

    private suspend fun getSeries(slug: String): SeriesDto = client.get("$apiUrl/series/$slug", Fetch.XHR, CacheControl.FORCE_NETWORK).parseAs<SeriesDto>()

    // ============================== Chapters ==============================

    override fun getChapterUrl(chapter: SChapter): String {
        val slug = chapter.url.substringBefore('/')
        val number = chapter.url.substringAfter('/')
        return "$baseUrl/manga/$slug/chapter-${number.replace('.', '-')}"
    }

    // =============================== Pages ================================

    override suspend fun getPageList(chapter: SChapter): List<Page> = client.get("$apiUrl/series/${chapter.url}", Fetch.XHR.from(getChapterUrl(chapter)), CacheControl.FORCE_NETWORK)
        .parseAs<PagesDto>()
        .toPages()

    // ============================== Filters ===============================

    override val supportsFilterFetching = true

    override suspend fun fetchFilterData(): JsonElement = client.get("$apiUrl/genres", Fetch.XHR).parseAs<List<GenreDto>>().map { it.slug }.toJsonElement()

    override fun getFilterList(data: JsonElement?): FilterList {
        val genres = data?.let { runCatching { it.parseAs<List<String>>() }.getOrNull() }.orEmpty()
        return FilterList(
            Filter.Header("Search text ignores the filters. Coming soon, Featured and Top are single lists without genre"),
            SortFilter(),
            if (genres.isEmpty()) Filter.Header("Genres load after the first visit") else GenreFilter(genres),
            Filter.Separator(),
            Filter.Header("Type ignores the sort and genre"),
            KindFilter(),
        )
    }

    private inline fun <reified T> FilterList.firstInstanceOrNull(): T? = filterIsInstance<T>().firstOrNull()

    companion object {
        private const val INSTALL_ID_PREF = "install_id"
        private const val SHOW_CHAPTER_PREF = "show_latest_chapter"
    }
}
