package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceConfig

enum class DirectImportFormat { LIBRETV, TVBOX, SOURCE_CATALOG }

enum class DirectSkipReason(val label: String) {
    SPIDER("Spider 引擎"),
    XML("XML 接口"),
    UNSEARCHABLE("不支持搜索"),
    NON_M3U_LIVE("非 M3U 直播"),
    DISABLED("已停用"),
}

/** 跳过原因明细，按服务端 `tvbox-parser.ts` 顺序；「地址不可用」不进入 skippedByReason，按 invalid 计数。 */
internal fun skipReasonBreakdown(reasons: Map<DirectSkipReason, Int>, invalid: Int): String = buildList {
    for (reason in DirectSkipReason.entries) {
        val count = reasons[reason] ?: 0
        if (count > 0) add("${reason.label} $count")
    }
    if (invalid > 0) add("地址不可用 $invalid")
}.joinToString("、")

internal fun skippedSamplesSuffix(samples: List<String>): String =
    if (samples.isEmpty()) "" else "，如" + samples.joinToString("") { "「$it」" }

data class DirectSourceList(
    val name: String? = null,
    val sources: List<SourceConfig> = emptyList(),
    val liveSources: List<LiveSourceConfig> = emptyList(),
    val format: DirectImportFormat = DirectImportFormat.LIBRETV,
    val duplicates: Int = 0,
    val invalid: Int = 0,
    val skippedByReason: Map<DirectSkipReason, Int> = emptyMap(),
    val truncated: Int = 0,
    val skippedSamples: List<String> = emptyList(),
)

data class DirectImportSummary(
    val subscriptionName: String? = null,
    val imported: Int = 0,
    val importedLive: Int = 0,
    val duplicates: Int = 0,
    val invalid: Int = 0,
    val skippedByReason: Map<DirectSkipReason, Int> = emptyMap(),
    val truncated: Int = 0,
    val subscriptionUrl: String? = null,
) {
    fun summaryText(): String {
        val importedParts = buildList {
            if (imported > 0) add("已导入 $imported 个点播源")
            if (importedLive > 0) add("已导入 $importedLive 个直播源")
        }
        val skipped = buildList {
            if (duplicates > 0) add("跳过 $duplicates 个重复源")
            if (invalid > 0) add("跳过 $invalid 个无效地址")
            val skippedTotal = skippedByReason.values.sum()
            if (skippedTotal > 0) {
                val detail = skipReasonBreakdown(skippedByReason, invalid = 0)
                add(
                    if (detail.isEmpty()) {
                        "跳过 $skippedTotal 个不可用条目"
                    } else {
                        "跳过 $skippedTotal 个不可用条目（$detail）"
                    },
                )
            }
            if (truncated > 0) add("超出上限截断 $truncated 条")
        }
        return buildString {
            val segments = buildList {
                if (importedParts.isNotEmpty()) add(importedParts.joinToString("、"))
                addAll(skipped)
            }
            append(segments.joinToString("，"))
            if (isNotEmpty()) append("。")
        }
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
