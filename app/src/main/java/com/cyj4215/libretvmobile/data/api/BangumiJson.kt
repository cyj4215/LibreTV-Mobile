package com.cyj4215.libretvmobile.data.api

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * 解析 Bangumi 公开接口数据（日历、条目详情与类型浏览）。
 *
 * 字段以实际返回为准，容忍缺字段：条目缺标题才丢弃；缺封面/评分/简介保留并在 UI 侧降级。
 */
object BangumiJson {
    fun parseCalendar(body: String): List<AnimeCalendarDay> {
        val root = runCatching { JSONArray(body) }.getOrElse { error ->
            throw LibreTvParseException("番剧放送表解析失败", error)
        }
        return buildList {
            for (index in 0 until root.length()) {
                val day = root.optJSONObject(index) ?: continue
                val weekday = day.optJSONObject("weekday")?.optInt("id", -1)?.let(::normalizeWeekday)
                    ?: normalizeWeekday(day.optInt("weekday", -1))
                    ?: continue
                val items = parseCalendarItems(day.optJSONArray("items"), weekday)
                add(AnimeCalendarDay(weekday = weekday, items = items))
            }
        }
    }

    fun parseSubject(id: String, body: String): AnimeDetail {
        val root = runCatching { JSONObject(body) }.getOrElse { error ->
            throw LibreTvParseException("番剧资料解析失败", error)
        }
        val parsedId = root.optSubjectId() ?: id.takeIf(BangumiEndpoints::isSubjectId)
            ?: throw LibreTvParseException("番剧资料缺少编号")
        val nameCn = root.optString("name_cn").trim()
        val name = root.optString("name").trim()
        if (nameCn.isEmpty() && name.isEmpty()) {
            throw LibreTvParseException("番剧资料缺少标题")
        }
        val infobox = parseInfobox(root.optJSONArray("infobox"))
        val rating = root.optJSONObject("rating")
        return AnimeDetail(
            id = parsedId,
            nameCn = nameCn,
            name = name,
            cover = coverOf(root.optJSONObject("images")).orEmpty(),
            summary = root.optString("summary").trim(),
            airDate = root.optString("date").trim().ifBlank {
                infobox["放送开始"].orEmpty().firstOrNull().orEmpty()
            },
            weekday = infobox["放送星期"].orEmpty().firstNotNullOfOrNull(::weekdayNumber),
            weekdayText = infobox["放送星期"].orEmpty().firstOrNull().orEmpty().trim(),
            score = scoreOf(rating),
            rank = rating?.optInt("rank", 0)?.takeIf { it > 0 },
            episodes = episodesOf(infobox, root.optInt("total_episodes", 0)),
            aliases = aliasesOf(infobox["别名"].orEmpty(), nameCn, name),
            tags = tagsOf(root.optJSONArray("tags")),
        )
    }

    /** 解析分类浏览（`POST /v0/search/subjects`）的一页结果。 */
    fun parseSearchSubjects(body: String): AnimeBrowsePage {
        val root = runCatching { JSONObject(body) }.getOrElse { error ->
            throw LibreTvParseException("番剧列表解析失败", error)
        }
        val data = root.optJSONArray("data") ?: throw LibreTvParseException("番剧列表缺少数据")
        val items = buildList {
            for (index in 0 until data.length()) {
                val item = data.optJSONObject(index) ?: continue
                parseSummary(item, defaultWeekday = null)?.let(::add)
            }
        }
        val total = root.optInt("total", items.size).coerceAtLeast(items.size)
        return AnimeBrowsePage(items = items, total = total)
    }

    internal fun normalizeImageUrl(raw: String): String {
        val url = raw.trim()
        if (!url.startsWith("http://", ignoreCase = true)) return url
        val host = url.substringAfter("://").substringBefore('/').lowercase(Locale.ROOT)
        return if (host == "bgm.tv" || host.endsWith(".bgm.tv")) {
            "https://" + url.substring("http://".length)
        } else {
            url
        }
    }

    internal fun normalizeWeekday(value: Int): Int? = value.takeIf { it in 1..7 }

    internal fun weekdayNumber(label: String): Int? {
        val text = label.trim()
        if (text.isEmpty()) return null
        val key = text.removePrefix("星期").removePrefix("周")
        return when (key) {
            "一", "1" -> 1
            "二", "2" -> 2
            "三", "3" -> 3
            "四", "4" -> 4
            "五", "5" -> 5
            "六", "6" -> 6
            "日", "天", "7" -> 7
            else -> null
        }
    }

    private fun parseCalendarItems(items: JSONArray?, defaultWeekday: Int): List<AnimeSummary> {
        if (items == null) return emptyList()
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                parseSummary(item, defaultWeekday)?.let(::add)
            }
        }
    }

    private fun parseSummary(item: JSONObject, defaultWeekday: Int?): AnimeSummary? {
        val id = item.optSubjectId() ?: return null
        val nameCn = item.optString("name_cn").trim()
        val name = item.optString("name").trim()
        if (nameCn.isEmpty() && name.isEmpty()) return null
        return AnimeSummary(
            id = id,
            nameCn = nameCn,
            name = name,
            cover = coverOf(item.optJSONObject("images")).orEmpty(),
            summary = item.optString("summary").trim(),
            airDate = item.optString("air_date").trim().ifBlank { item.optString("date").trim() },
            weekday = normalizeWeekday(item.optInt("air_weekday", -1)) ?: defaultWeekday,
            score = scoreOf(item.optJSONObject("rating")),
            genres = AnimeGenres.displayGenres(tagNames(item.optJSONArray("tags"))),
        )
    }

    private fun JSONObject.optSubjectId(): String? {
        val raw = opt("id") ?: return null
        val text = raw.toString().trim()
        return text.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
    }

    private fun coverOf(images: JSONObject?): String? {
        if (images == null) return null
        val raw = listOf("large", "common", "medium", "grid", "small")
            .map { images.optString(it).trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: return null
        return normalizeImageUrl(raw)
    }

    private fun scoreOf(rating: JSONObject?): String? {
        val raw = rating?.opt("score") ?: return null
        val score = when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.trim().toDoubleOrNull()
            else -> null
        } ?: return null
        if (score.isNaN() || score.isInfinite() || score <= 0.0) return null
        return String.format(Locale.US, "%.1f", score)
    }

    private fun parseInfobox(array: JSONArray?): Map<String, List<String>> {
        if (array == null) return emptyMap()
        val result = LinkedHashMap<String, MutableList<String>>()
        for (index in 0 until array.length()) {
            val entry = array.optJSONObject(index) ?: continue
            val key = entry.optString("key").trim()
            if (key.isEmpty()) continue
            val values = infoboxValues(entry.opt("value"))
            if (values.isEmpty()) continue
            result.getOrPut(key) { mutableListOf() }.addAll(values)
        }
        return result
    }

    private fun infoboxValues(value: Any?): List<String> = when (value) {
        null -> emptyList()
        is JSONArray -> buildList {
            for (index in 0 until value.length()) addAll(infoboxValues(value.opt(index)))
        }
        is JSONObject -> listOfNotNull(value.optString("v").trim().takeIf { it.isNotEmpty() })
        else -> listOf(value.toString().trim()).filter { it.isNotEmpty() }
    }

    private fun episodesOf(infobox: Map<String, List<String>>, totalEpisodes: Int): String {
        val raw = infobox["话数"].orEmpty().firstOrNull().orEmpty().trim()
        return when {
            raw.isNotEmpty() && raw != "*" -> raw
            totalEpisodes > 0 -> totalEpisodes.toString()
            else -> ""
        }
    }

    private fun aliasesOf(rawAliases: List<String>, nameCn: String, name: String): List<String> {
        val seen = mutableSetOf<String>()
        val titles = listOf(nameCn.trim(), name.trim()).filter { it.isNotEmpty() }
        return rawAliases.mapNotNull { raw ->
            val alias = raw.trim()
            if (alias.isEmpty() || alias.length > 40) return@mapNotNull null
            if (alias.startsWith("http://", ignoreCase = true) || alias.startsWith("https://", ignoreCase = true)) {
                return@mapNotNull null
            }
            if (titles.any { it.equals(alias, ignoreCase = true) }) return@mapNotNull null
            if (!seen.add(alias.lowercase(Locale.ROOT))) return@mapNotNull null
            alias
        }
    }

    private fun tagsOf(array: JSONArray?): List<String> {
        return tagNames(array).take(MAX_TAGS)
    }

    private fun tagNames(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val seen = mutableSetOf<String>()
        return buildList {
            for (index in 0 until array.length()) {
                val tag = array.optJSONObject(index)?.optString("name")?.trim()
                    ?: array.optString(index).trim()
                if (tag.isNullOrEmpty()) continue
                if (seen.add(tag.lowercase(Locale.ROOT))) add(tag)
            }
        }
    }

    private const val MAX_TAGS = 6
}
