package com.dailykids

import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import java.net.URLEncoder

/**
 * Ekstensi khusus anak preschool Bahasa Indonesia berbasis API (Piped API dengan fallback).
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

    // Daftar instance Piped API sebagai fallback jika salah satu sedang down.
    private val pipedInstances = listOf(
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.tokhmi.xyz",
        "https://pipedapi.moomoo.me",
        "https://piped-api.lunar.icu",
        "https://pipedapi.adminforge.de"
    )

    // Kategori halaman utama khusus anak preschool Bahasa Indonesia.
    override val mainPage = mainPageOf(
        "lagu anak indonesia preschool" to "Lagu Anak Indonesia",
        "belajar huruf angka warna anak bahasa indonesia" to "Edukasi Preschool",
        "dongeng cerita anak bahasa indonesia" to "Dongeng & Cerita",
        "kartun edukasi balita bahasa indonesia" to "Animasi Anak"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val encoded = URLEncoder.encode(request.data, "UTF-8")
        val items = fetchSearch(encoded)
        return newHomePageResponse(
            list = HomePageList(name = request.name, list = items),
            hasNext = false
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val encoded = URLEncoder.encode("$q anak indonesia", "UTF-8")
        return fetchSearch(encoded)
    }

    override suspend fun load(url: String): LoadResponse? {
        val videoId = url.substringAfterLast("/").substringBefore("?").trim()
        if (videoId.isEmpty()) return null

        val details = fetchStreams(videoId)
        val title = details?.title ?: "Video Anak"
        return newMovieLoadResponse(
            name = title,
            url = url,
            type = TvType.Movie,
            dataUrl = videoId
        ) {
            this.posterUrl = details?.thumbnailUrl ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            this.plot = details?.description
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

        val res = fetchStreams(videoId) ?: return false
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

    private suspend fun fetchSearch(encodedQuery: String): List<SearchResponse> {
        for (base in pipedInstances) {
            val apiUrl = "$base/search?q=$encodedQuery&filter=videos"
            val res = runCatching {
                app.get(apiUrl, timeout = 10).parsedSafe<PipedSearchResponse>()
            }.getOrNull() ?: continue

            val mapped = res.items.orEmpty().mapNotNull { item ->
                val id = item.url?.substringAfter("v=")?.substringBefore("&")
                    ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = item.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                newMovieSearchResponse(
                    name = title,
                    url = "$mainUrl/watch/$id",
                    type = TvType.Movie
                ) {
                    this.posterUrl = item.thumbnail ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                }
            }
            if (mapped.isNotEmpty()) return mapped
        }
        return emptyList()
    }

    private suspend fun fetchStreams(videoId: String): PipedStreamResponse? {
        for (base in pipedInstances) {
            val apiUrl = "$base/streams/$videoId"
            val res = runCatching {
                app.get(apiUrl, timeout = 10).parsedSafe<PipedStreamResponse>()
            }.getOrNull()
            if (res != null && (!res.hls.isNullOrBlank() || !res.videoStreams.isNullOrEmpty())) {
                return res
            }
        }
        return null
    }

    private data class PipedSearchResponse(
        @JsonProperty("items") val items: List<PipedSearchItem>? = null
    )

    private data class PipedSearchItem(
        @JsonProperty("url") val url: String? = null,
        @JsonProperty("title") val title: String? = null,
        @JsonProperty("thumbnail") val thumbnail: String? = null
    )

    private data class PipedStreamResponse(
        @JsonProperty("title") val title: String? = null,
        @JsonProperty("description") val description: String? = null,
        @JsonProperty("thumbnailUrl") val thumbnailUrl: String? = null,
        @JsonProperty("hls") val hls: String? = null,
        @JsonProperty("videoStreams") val videoStreams: List<PipedVideoStream>? = null
    )

    private data class PipedVideoStream(
        @JsonProperty("url") val url: String? = null,
        @JsonProperty("quality") val quality: String? = null,
        @JsonProperty("videoOnly") val videoOnly: Boolean? = null
    )
}
