package com.dailykids

import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*

/**
 * Ekstensi kurasi khusus anak-anak untuk Daily Stream / Cloudstream.
 *
 * Struktur katalog diambil dari daftar kurasi lokal di bawah ini.
 * Kamu bisa menggantinya dengan fetch JSON dari repo GitHub kamu sendiri
 * agar daftar video bisa diperbarui tanpa harus compile ulang `.cs3`.
 */
class DailyKidsProvider : MainAPI() {
    override var mainUrl = "https://www.youtubekids.com"
    override var name = "DailyKids"
    override val hasMainPage = true
    override var lang = "id"
    override val supportedTypes = setOf(
        TvType.Movie,
        TvType.TvSeries,
        TvType.Others
    )

    // Ganti dengan instance Piped / Invidious pilihanmu untuk ekstraksi link stream.
    private val pipedApiBase = "https://pipedapi.kavin.rocks"

    data class KidsItem(
        val id: String,
        val title: String,
        val category: String,
        val posterUrl: String,
        val description: String = "",
        val year: Int? = null
    )

    // Contoh daftar kurasi awal — silakan sesuaikan dengan video/channel anak pilihanmu.
    private val curatedCatalog: List<KidsItem> = listOf(
        KidsItem(
            id = "dQw4w9WgXcQ",
            title = "Contoh Video Edukasi Anak",
            category = "Edukasi Anak",
            posterUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            description = "Ganti ID video ini dengan video edukasi anak pilihanmu."
        ),
        KidsItem(
            id = "aqz-KE-bpKQ",
            title = "Big Buck Bunny (Contoh Film Animasi)",
            category = "Dongeng & Animasi",
            posterUrl = "https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg",
            description = "Film animasi pendek open-source untuk uji coba pemutaran."
        )
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val grouped = curatedCatalog.groupBy { it.category }
        val homeList = grouped.map { (category, items) ->
            HomePageList(
                name = category,
                list = items.map { it.toSearchResponse() }
            )
        }
        return newHomePageResponse(homeList)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return curatedCatalog
            .filter {
                it.title.lowercase().contains(q) ||
                    it.category.lowercase().contains(q) ||
                    it.description.lowercase().contains(q)
            }
            .map { it.toSearchResponse() }
    }

    override suspend fun load(url: String): LoadResponse? {
        val videoId = url.substringAfterLast("/").substringBefore("?")
        val item = curatedCatalog.firstOrNull { it.id == videoId } ?: return null
        return newMovieLoadResponse(
            name = item.title,
            url = url,
            type = TvType.Movie,
            dataUrl = item.id
        ) {
            this.posterUrl = item.posterUrl
            this.plot = item.description
            this.year = item.year
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val videoId = data.trim()
        if (videoId.isEmpty()) return false

        // Mengambil stream via Piped API sebagai contoh ekstraktor.
        // Kamu dapat mengganti endpoint atau menambahkan fallback Invidious.
        val apiUrl = "$pipedApiBase/streams/$videoId"
        val res = app.get(apiUrl).parsedSafe<PipedStreamResponse>() ?: return false

        var found = false

        res.hls?.takeIf { it.isNotBlank() }?.let { hlsUrl ->
            callback.invoke(
                newExtractorLink(
                    source = name,
                    name = "$name HLS",
                    url = hlsUrl,
                    type = ExtractorLinkType.M3U8
                ) {
                    this.referer = ""
                    this.quality = Qualities.Unknown.value
                }
            )
            found = true
        }

        res.videoStreams
            ?.filter { it.videoOnly == false && !it.url.isNullOrBlank() }
            ?.forEach { stream ->
                val qualityNum = stream.quality?.filter { it.isDigit() }?.toIntOrNull()
                    ?: Qualities.Unknown.value
                callback.invoke(
                    newExtractorLink(
                        source = name,
                        name = "$name ${stream.quality ?: ""}".trim(),
                        url = stream.url!!,
                        type = ExtractorLinkType.VIDEO
                    ) {
                        this.referer = ""
                        this.quality = qualityNum
                    }
                )
                found = true
            }

        return found
    }

    private fun KidsItem.toSearchResponse(): SearchResponse {
        return newMovieSearchResponse(
            name = title,
            url = "$mainUrl/watch/$id",
            type = TvType.Movie
        ) {
            this.posterUrl = this@toSearchResponse.posterUrl
        }
    }

    private data class PipedStreamResponse(
        @JsonProperty("hls") val hls: String? = null,
        @JsonProperty("videoStreams") val videoStreams: List<PipedVideoStream>? = null
    )

    private data class PipedVideoStream(
        @JsonProperty("url") val url: String? = null,
        @JsonProperty("quality") val quality: String? = null,
        @JsonProperty("videoOnly") val videoOnly: Boolean? = null
    )
}
