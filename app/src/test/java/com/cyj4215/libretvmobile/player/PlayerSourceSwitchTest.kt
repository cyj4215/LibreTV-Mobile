package com.cyj4215.libretvmobile.player

import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerSourceSwitchTest {
    @Test
    fun sourceSwitchEpisodeIndex_keepsIndexWhenAvailable() {
        assertEquals(1, sourceSwitchEpisodeIndex(currentIndex = 1, episodeCount = 2))
    }

    @Test
    fun sourceSwitchEpisodeIndex_outOfRangeUsesFirstEpisode() {
        assertEquals(0, sourceSwitchEpisodeIndex(currentIndex = 2, episodeCount = 2))
        assertEquals(0, sourceSwitchEpisodeIndex(currentIndex = -1, episodeCount = 2))
    }

    @Test
    fun sourceAlternativesAfterSwitch_keepsPreviousSource() {
        val current = request(
            title = "测试剧集",
            cover = "https://img.example.com/cover.jpg",
            sourceKey = "a",
            vodId = "1",
        )
        val selected = source("源 B", "b", "2")
        val remaining = source("源 C", "c", "3")

        val result = sourceAlternativesAfterSwitch(
            currentRequest = current.copy(alternatives = listOf(selected, remaining)),
            selected = selected,
        )

        assertEquals(
            listOf(
                source("源 A", "a", "1", name = "测试剧集", pic = "https://img.example.com/cover.jpg"),
                remaining,
            ),
            result,
        )
    }

    @Test
    fun sourceAlternativesAfterSwitch_preservesPreviousItemMetadata() {
        val previous = source("源 A", "a", "1").copy(
            typeName = "剧情",
            year = "2026",
            area = "中国大陆",
            remarks = "更新中",
        )
        val current = request(
            title = "测试剧集",
            cover = "https://img.example.com/cover.jpg",
            sourceKey = "a",
            vodId = "1",
        ).copy(currentItem = previous)
        val selected = source("源 B", "b", "2")

        val result = sourceAlternativesAfterSwitch(
            currentRequest = current,
            selected = selected,
        )

        val rebuilt = result.single { it.sourceKey == "a" }
        assertEquals(previous.typeName, rebuilt.typeName)
        assertEquals(previous.year, rebuilt.year)
        assertEquals(previous.area, rebuilt.area)
        assertEquals(previous.remarks, rebuilt.remarks)
        // Identity fields keep following the playback request, not the cached search item.
        assertEquals(current.title, rebuilt.name)
        assertEquals(current.cover, rebuilt.pic)
    }

    @Test
    fun sourceAlternativesAfterSwitch_prefersCurrentItemSourceKey() {
        val current = request(
            title = "测试剧集",
            cover = "https://img.example.com/cover.jpg",
            sourceKey = "a",
            vodId = "1",
        ).copy(
            source = SourceConfig(
                id = "hash-of-a",
                key = "",
                name = "源 A",
                url = "https://a.example.com/api.php/provide/vod",
                origins = setOf(SourceOrigin.SERVER_DEFAULT),
            ),
            currentItem = source("源 A", "a", "1"),
        )
        val selected = source("源 B", "b", "2")

        val result = sourceAlternativesAfterSwitch(currentRequest = current, selected = selected)

        assertEquals(listOf("a"), result.map { it.sourceKey })
    }

    @Test
    fun findSourceAlternatives_matchesTitleAndExcludesCurrentSource() {
        val current = request(
            title = "测试剧集",
            cover = "https://img.example.com/cover.jpg",
            sourceKey = "a",
            vodId = "1",
        ).copy(currentItem = source("源 A", "a", "1"))
        val alternative = source("源 B", "b", "2")
        val unrelated = source("源 C", "c", "3", name = "另一部剧")

        val result = findSourceAlternatives(
            request = current,
            items = listOf(source("源 A", "a", "1"), alternative, unrelated),
        )

        assertEquals(listOf(alternative), result)
    }

    @Test
    fun findSourceAlternatives_historyRequestWithoutCurrentItemMatchesByNameAndVodId() {
        val current = request(
            title = "测试剧集",
            cover = "",
            sourceKey = "a",
            vodId = "1",
        )
        val alternative = source("源 B", "b", "2")

        val result = findSourceAlternatives(
            request = current,
            items = listOf(source("源 A", "a", "1"), alternative),
        )

        assertEquals(listOf(alternative), result)
    }

    @Test
    fun findSourceAlternatives_prefersKnownYearGroup() {
        val current = request(
            title = "同名剧集",
            cover = "",
            sourceKey = "a",
            vodId = "1",
        ).copy(currentItem = source("源 A", "a", "1").copy(name = "同名剧集", year = "2026"))
        val sameYear = source("源 B", "b", "2", name = "同名剧集").copy(year = "2026")
        val otherYear = source("源 C", "c", "3", name = "同名剧集").copy(year = "2020")

        val result = findSourceAlternatives(
            request = current,
            items = listOf(source("源 A", "a", "1"), otherYear, sameYear),
        )

        assertEquals(listOf(sameYear), result)
    }

    @Test
    fun findSourceAlternatives_noMatchingTitleReturnsEmpty() {
        val current = request(
            title = "测试剧集",
            cover = "",
            sourceKey = "a",
            vodId = "1",
        )

        val result = findSourceAlternatives(
            request = current,
            items = listOf(source("源 B", "b", "2", name = "完全不同")),
        )

        assertEquals(emptyList<SearchItem>(), result)
    }

    private fun request(
        title: String,
        cover: String,
        sourceKey: String,
        vodId: String,
    ): PlaybackRequest.Vod = PlaybackRequest.Vod(
        title = title,
        cover = cover,
        source = SourceConfig(
            id = "source-$sourceKey",
            key = sourceKey,
            name = "源 ${sourceKey.uppercase()}",
            url = "https://$sourceKey.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        ),
        vodId = vodId,
        episodes = listOf("https://cdn.example.com/1.m3u8"),
        initialIndex = 0,
    )

    private fun source(
        sourceName: String,
        sourceKey: String,
        vodId: String,
        name: String = "测试剧集",
        pic: String = "https://img.example.com/post.jpg",
    ): SearchItem = SearchItem(
        sourceKey = sourceKey,
        sourceName = sourceName,
        sourceUrl = "https://$sourceKey.example.com/api.php/provide/vod",
        vodId = vodId,
        name = name,
        pic = pic,
        typeName = "",
        year = "",
        area = "",
        remarks = "",
    )
}
