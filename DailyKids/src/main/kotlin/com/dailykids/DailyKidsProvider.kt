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

    // Daftar instance Piped API sebagai fallback jika salah satu sedang down.
    private val pipedInstances = listOf(
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.tokhmi.xyz",
        "https://pipedapi.moomoo.me",
        "https://piped-api.lunar.icu",
        "https://pipedapi.adminforge.de"
    )

    data class KidsItem(
        val id: String,
        val title: String,
        val category: String,
        val posterUrl: String,
        val description: String = "",
        val year: Int? = null,
        val directUrl: String? = null
    )

    // Daftar kurasi khusus anak preschool Bahasa Indonesia.
    // Ganti atau tambahkan ID video YouTube favorit anak kamu di sini.
    private val curatedCatalog: List<KidsItem> = listOf(
        // Uji coba pemutaran langsung (tanpa bergantung pada server ekstraktor)
        KidsItem(
            id = "aqz-KE-bpKQ",
            title = "Big Buck Bunny (Uji Coba Animasi)",
            category = "Animasi Anak",
            posterUrl = "https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg",
            description = "Film animasi pendek open-source untuk memastikan pemutar Daily Stream berjalan lancar.",
            directUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
        ),
        // Lagu Anak Indonesia (Preschool)
        KidsItem(
            id = "p0q8E3rW7mU",
            title = "Lagu Anak Indonesia — Lagu Anak TV",
            category = "Lagu Anak Indonesia",
            posterUrl = "https://i.ytimg.com/vi/p0q8E3rW7mU/hqdefault.jpg",
            description = "Kumpulan lagu anak Indonesia ceria untuk usia preschool."
        ),
        KidsItem(
            id = "h9n0Q2k1r0g",
            title = "Belajar & Bernyanyi — Balita Ceria",
            category = "Lagu Anak Indonesia",
            posterUrl = "https://i.ytimg.com/vi/h9n0Q2k1r0g/hqdefault.jpg",
            description = "Lagu dan irama ramah balita untuk bernyanyi bersama."
        ),
        // Edukasi Preschool Bahasa Indonesia
        KidsItem(
            id = "kJQP7kiw5Fk",
            title = "Belajar Huruf, Angka & Warna — Educa Studio",
            category = "Edukasi Preschool",
            posterUrl = "https://i.ytimg.com/vi/kJQP7kiw5Fk/hqdefault.jpg",
            description = "Pengenalan huruf ABC, angka, dan warna dalam Bahasa Indonesia (contoh ID — ganti dengan ID video pilihan)."
        ),
        KidsItem(
            id = "M7lc1UVf-VE",
            title = "Mengenal Hewan & Buah — Dunia Anak",
            category = "Edukasi Preschool",
            posterUrl = "https://i.ytimg.com/vi/M7lc1UVf-VE/hqdefault.jpg",
            description = "Belajar mengenal nama hewan dan buah untuk anak usia dini."
        ),
        // Dongeng & Cerita Anak
        KidsItem(
            id = "YE7VzlLtp-4",
            title = "Dongeng Sebelum Tidur — Cerita Anak Indonesia",
            category = "Dongeng & Cerita",
            posterUrl = "https://i.ytimg.com/vi/YE7VzlLtp-4/hqdefault.jpg",
            description = "Cerita pendek yang mendidik untuk anak sebelum tidur."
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

        // Jika item memiliki URL stream langsung (mis. uji coba Big Buck Bunny), putar langsung.
        curatedCatalog.firstOrNull { it.id == videoId }?.directUrl?.let { direct ->
            callback.invoke(
                newExtractorLink(
                    source = name,
                    name = "$name Direct MP4",
                    url = direct,
                    type = ExtractorLinkType.VIDEO
                ) {
                    this.referer = ""
                    this.quality = Qualities.P720.value
                }
            )
            return true
        }

        // Mencoba beberapa instance Piped API secara berurutan sebagai fallback.
        var found = false
        for (base in pipedInstances) {
            val apiUrl = "$base/streams/$videoId"
            val res = runCatching {
                app.get(apiUrl, timeout = 10).parsedSafe<PipedStreamResponse>()
            }.getOrNull() ?: continue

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

            if (found) break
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
