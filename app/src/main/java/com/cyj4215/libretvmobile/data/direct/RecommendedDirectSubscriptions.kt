package com.cyj4215.libretvmobile.data.direct

data class RecommendedDirectSubscription(
    val id: String,
    val name: String,
    val url: String,
    val note: String,
)

/**
 * 内置推荐订阅入口：只含第三方社区维护的 LibreTV-SourceList 订阅链接（jsDelivr 镜像），
 * 不含任何点播/直播源地址；添加时走现有 `addDirectSubscription` 流程。
 */
object RecommendedDirectSubscriptions {
    val entries: List<RecommendedDirectSubscription> = listOf(
        RecommendedDirectSubscription(
            id = "libretv-dual-sources",
            name = "LibreTV 双源合集",
            url = "https://cdn.jsdelivr.net/gh/haojun19980728-prog/libretv-source-list@main/libretv-sources.json",
            note = "约 41 个点播源 + 2 个直播源 · 第三方社区维护",
        ),
        RecommendedDirectSubscription(
            id = "libretv-available",
            name = "LibreTV 可用源订阅",
            url = "https://cdn.jsdelivr.net/gh/rss1126/libretv-sources@main/libretv-sources.json",
            note = "约 39 个点播源 + 8 个直播源 · 第三方社区维护",
        ),
    )
}
