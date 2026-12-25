package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.VideoDetail
import com.cyj4215.libretvmobile.data.api.VideoInfo
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object CmsParser {
    private val LONG_INT_VALUE = Regex("""("(?:[^"\\]|\\.)*")\s*:\s*(-?\d{16,})(?=\s*[,}\]])""")
    private const val M3U8_QUERY_CHAR = "(?:[A-Za-z0-9\\-._~!&*+,;=:@/?%#\\[\\]()]|\\$(?!https?://))"
    private const val M3U8_QUERY = "(?:[?#]$M3U8_QUERY_CHAR+)?"
    private val M3U8_PATTERN = Regex("\\\$https?://[^\"'\\s]+?\\.m3u8$M3U8_QUERY")
    private val DETAIL_PAGE_M3U8 = Regex("\\$(https?://[^\"'\\s]+?\\.m3u8$M3U8_QUERY)")
    private val DETAIL_PAGE_SPECIAL = Regex("\\$(https?://[^\"'\\s]+?/\\d{8}/\\d+_[a-f0-9]+/index\\.m3u8)")
    private val H1_PATTERN = Regex("<h1[^>]*>([^<]+)</h1>")
    private val SKETCH_PATTERN = Regex("<div[^>]*class=[\"']sketch[\"'][^>]*>([\\s\\S]*?)</div>")
    private val TRAILING_EMPTY_QUERY = Regex("[?#]+$")
    private val PUNCT_SPACE = Regex("[\\s\\p{P}\\p{S}]+")
    private val HTML_TAG = Regex("<[^>]+>")
    private val EXPLICIT_SEASON = Regex("^(.*?)\\s*第\\s*([1-9]\\d?|[一二两三四五六七八九十]{1,3})\\s*季$")
    private val EXPLICIT_SEASON_ANNOTATED = Regex("^(.*?)\\s*第\\s*([1-9]\\d?|[一二两三四五六七八九十]{1,3})\\s*季.*$")
    private val BARE_SEASON_WITH_SPACE = Regex("^(.*?)\\s+([1-9]\\d?)$")
    private val BARE_SEASON_NO_SPACE = Regex("^(.*?)\\s*([1-9]\\d?)$")
    private val CHINESE_ONE_DIGIT = Regex("^[一二三四五六七八九]$")
    private val CHINESE_TENS = Regex("^[一二三四五六七八九]?十[一二三四五六七八九]?$")

    fun parseJson(text: String): JSONObject {
        val safe = LONG_INT_VALUE.replace(text) { match ->
            "${match.groupValues[1]}:\"${match.groupValues[2]}\""
        }
        return try {
            JSONObject(safe)
        } catch (error: Exception) {
            throw IllegalArgumentException("API返回的数据格式无效", error)
        }
    }

    fun parseSearchList(data: JSONObject, source: SourceConfig): List<SearchItem> {
        val listValue = data.opt("list")
        if (listValue == null || listValue == JSONObject.NULL) return emptyList()
        if (listValue !is JSONArray) throw IllegalArgumentException("API返回的数据格式无效")
        return buildList {
            for (index in 0 until listValue.length()) {
                val vod = listValue.optJSONObject(index) ?: continue
                val vodId = vod.valueString("vod_id")
                if (vodId.isEmpty()) continue
                add(
                    SearchItem(
                        sourceKey = source.key.ifBlank { source.id },
                        sourceName = source.name,
                        sourceUrl = source.url,
                        vodId = vodId,
                        name = vod.valueString("vod_name"),
                        pic = vod.valueString("vod_pic"),
                        typeName = vod.valueString("type_name"),
                        year = vod.valueString("vod_year"),
                        area = vod.valueString("vod_area"),
                        remarks = vod.valueString("vod_remarks"),
                    ),
                )
            }
        }
    }

    fun pageCount(data: JSONObject): Int =
        data.valueString("pagecount").toIntOrNull()?.coerceAtLeast(1) ?: 1

    fun parseDetail(data: JSONObject, source: SourceConfig): VideoDetail {
        val list = data.optJSONArray("list") ?: throw IllegalArgumentException("获取到的详情内容无效")
        val vod = list.optJSONObject(0) ?: throw IllegalArgumentException("获取到的详情内容无效")
        var episodes = extractEpisodesFromPlayUrl(vod.valueString("vod_play_url"))
        if (episodes.isEmpty()) episodes = extractM3u8FromContent(vod.valueString("vod_content"))
        return VideoDetail(
            episodes = episodes,
            info = VideoInfo(
                title = vod.valueString("vod_name"),
                cover = vod.valueString("vod_pic"),
                description = vod.valueString("vod_content"),
                remarks = vod.valueString("vod_remarks"),
                year = vod.valueString("vod_year"),
                area = vod.valueString("vod_area"),
                actor = vod.valueString("vod_actor"),
            ),
        )
    }

    fun extractEpisodesFromPlayUrl(playUrl: String): List<String> {
        if (playUrl.isEmpty()) return emptyList()
        val groups = playUrl.split("$$$").map { group ->
            group.split('#').mapNotNull { episode ->
                val parts = episode.split('$')
                if (parts.size <= 1) return@mapNotNull null
                parts.drop(1)
                    .map { it.trim() }
                    .firstOrNull { it.startsWith("http://") || it.startsWith("https://") }
            }
        }.filter { it.isNotEmpty() }
        if (groups.isEmpty()) return emptyList()
        return groups.firstOrNull { episodes -> episodes.any { it.contains(".m3u8") } } ?: groups.first()
    }

    fun extractM3u8FromContent(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        return M3U8_PATTERN.findAll(text).map { match ->
            match.value.removePrefix("$").replace(TRAILING_EMPTY_QUERY, "")
        }.toList()
    }

    fun parseDetailPageHtml(html: String, source: SourceConfig): VideoDetail {
        val general = DETAIL_PAGE_M3U8.findAll(html).map { it.groupValues[1] }.toList()
        val links = if (general.isNotEmpty()) {
            general
        } else {
            DETAIL_PAGE_SPECIAL.findAll(html).map { it.groupValues[1] }.toList()
        }
        val episodes = links.map { raw ->
            var url = raw
            val parenIndex = url.indexOf('(')
            if (parenIndex > 0) url = url.substring(0, parenIndex)
            url.replace(TRAILING_EMPTY_QUERY, "")
        }.distinct()
        val title = H1_PATTERN.find(html)?.groupValues?.get(1)?.trim().orEmpty()
        val desc = SKETCH_PATTERN.find(html)?.groupValues?.get(1)
            ?.replace(HTML_TAG, " ")?.trim().orEmpty()
        return VideoDetail(
            episodes = episodes,
            info = VideoInfo(
                title = title,
                cover = "",
                description = desc,
                remarks = "",
                year = "",
                area = "",
                actor = "",
            ),
        )
    }

    fun normalizeTitle(input: String): String =
        input.lowercase(Locale.ROOT).replace(PUNCT_SPACE, "")

    fun filterRelevantResults(items: List<SearchItem>, keyword: String): List<SearchItem> {
        val query = prepareQuery(keyword) ?: return items
        return items.filter { isRelevantPrepared(it.name, query) }
    }

    fun isRelevant(name: String, keyword: String): Boolean {
        val query = prepareQuery(keyword) ?: return true
        return isRelevantPrepared(name, query)
    }

    private data class SeasonSuffix(
        val base: String,
        val season: Int,
        val explicit: Boolean,
    )

    private data class PreparedQuery(
        val normalized: String,
        val season: SeasonSuffix?,
        val tokens: List<String>,
    )

    private fun prepareQuery(keyword: String): PreparedQuery? {
        val normalized = normalizeTitle(keyword)
        if (normalized.isEmpty()) return null
        return PreparedQuery(
            normalized = normalized,
            season = parseSeasonSuffix(keyword, allowAnnotations = false, bareNeedsSpace = false),
            tokens = keyword.trim().split(Regex("\\s+")).map(::normalizeTitle).filter { it.isNotEmpty() },
        )
    }

    private fun matchesPrepared(name: String, query: PreparedQuery): Boolean {
        val normalizedName = normalizeTitle(name)
        if (includesKeyword(normalizedName, query.normalized)) return true
        return query.tokens.size > 1 && query.tokens.all { includesKeyword(normalizedName, it) }
    }

    private fun isRelevantPrepared(name: String, query: PreparedQuery): Boolean {
        val normalizedName = normalizeTitle(name)
        if (normalizedName.isEmpty()) return false
        val titleSeason = parseSeasonSuffix(name, allowAnnotations = true, bareNeedsSpace = true)
        if (query.season != null && titleSeason != null) {
            if (query.season.season != titleSeason.season) return false
            if (query.season.explicit || titleSeason.explicit) {
                val baseQuery = prepareQuery(query.season.base)
                if (baseQuery != null) return matchesPrepared(titleSeason.base, baseQuery)
            }
        }
        return matchesPrepared(normalizedName, query)
    }

    private fun parseSeasonSuffix(
        title: String,
        allowAnnotations: Boolean,
        bareNeedsSpace: Boolean,
    ): SeasonSuffix? {
        val trimmed = title.trim()
        val explicitPattern = if (allowAnnotations) EXPLICIT_SEASON_ANNOTATED else EXPLICIT_SEASON
        val barePattern = if (bareNeedsSpace) BARE_SEASON_WITH_SPACE else BARE_SEASON_NO_SPACE
        val explicitMatch = explicitPattern.matchEntire(trimmed)
        val bareMatch = if (explicitMatch == null) barePattern.matchEntire(trimmed) else null
        val match = explicitMatch ?: bareMatch ?: return null
        val base = match.groupValues[1]
        if (normalizeTitle(base).isEmpty()) return null
        val season = parseSeasonNumber(match.groupValues[2]) ?: return null
        return SeasonSuffix(base = base, season = season, explicit = explicitMatch != null)
    }

    private fun parseSeasonNumber(value: String): Int? {
        value.toIntOrNull()?.let { return it }
        val digits = "零一二三四五六七八九"
        val chinese = value.replace('两', '二')
        if (CHINESE_ONE_DIGIT.matches(chinese)) return digits.indexOf(chinese)
        if (CHINESE_TENS.matches(chinese)) {
            val parts = chinese.split('十')
            val tens = parts.getOrNull(0).orEmpty()
            val units = parts.getOrNull(1).orEmpty()
            val tensValue = if (tens.isEmpty()) 1 else digits.indexOf(tens)
            val unitsValue = if (units.isEmpty()) 0 else digits.indexOf(units)
            return tensValue * 10 + unitsValue
        }
        return null
    }

    private fun includesKeyword(title: String, keyword: String): Boolean {
        if (title.isEmpty() || keyword.isEmpty()) return false
        var index = title.indexOf(keyword)
        while (index >= 0) {
            val before = title.getOrNull(index - 1)
            val after = title.getOrNull(index + keyword.length)
            val beforeOk = !(keyword.first().isDigit() && before?.isDigit() == true)
            val afterOk = !(keyword.last().isDigit() && after?.isDigit() == true)
            if (beforeOk && afterOk) return true
            index = title.indexOf(keyword, index + 1)
        }
        return false
    }

    private fun JSONObject.valueString(key: String): String {
        val value = opt(key) ?: return ""
        return when (value) {
            JSONObject.NULL -> ""
            is String -> value.trim()
            is Number, is Boolean -> value.toString()
            else -> ""
        }
    }
}
