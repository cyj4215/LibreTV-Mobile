package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.SourceConfig

data class DirectSourceList(
    val name: String? = null,
    val sources: List<SourceConfig> = emptyList(),
    val liveIgnored: Int = 0,
    val duplicates: Int = 0,
    val invalid: Int = 0,
)

data class DirectImportSummary(
    val subscriptionName: String? = null,
    val imported: Int = 0,
    val duplicates: Int = 0,
    val invalid: Int = 0,
    val liveIgnored: Int = 0,
    val subscriptionUrl: String? = null,
) {
    fun summaryText(): String = buildString {
        append("已导入 ").append(imported).append(" 个点播源")
        val skipped = buildList {
            if (duplicates > 0) add("跳过 $duplicates 个重复源")
            if (invalid > 0) add("跳过 $invalid 个无效地址")
            if (liveIgnored > 0) add("未导入 $liveIgnored 个直播源")
        }
        if (skipped.isNotEmpty()) append("，").append(skipped.joinToString("、"))
        append("。")
    }
}

data class DirectSubscription(
    val url: String,
    val name: String = "",
    val lastSyncedAt: Long = 0L,
) {
    companion object {
        private val EMPTY_QUERY_OR_FRAGMENT = Regex("[?#]+$")
        private val TRAILING_SLASHES = Regex("/+$")

        /** 与 LibreTV normalizeSubscriptionUrl 一致：trim、去尾部空 ?/#、去尾部 /。 */
        fun normalizeUrl(raw: String): String =
            raw.trim()
                .replace(EMPTY_QUERY_OR_FRAGMENT, "")
                .replace(TRAILING_SLASHES, "")
    }
}
