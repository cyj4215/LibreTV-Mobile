package com.cyj4215.libretvmobile.data.api

data class LiveSourceConfig(
    val id: String,
    val key: String = "",
    val name: String,
    val url: String,
    val epg: String? = null,
    val enabled: Boolean = true,
    val origins: Set<SourceOrigin> = setOf(SourceOrigin.MANUAL),
    val sortOrder: Int = 0,
    val subscriptionUrl: String = "",
)

data class LiveChannel(
    val id: String,
    val name: String,
    val url: String,
    val logo: String = "",
    val group: String = "",
    val tvgId: String = "",
    val rawName: String = "",
    val sourceUrl: String = "",
    val epg: String? = null,
)

data class LivePlaylist(
    val name: String = "",
    val channels: List<LiveChannel>,
    val groups: List<String>,
)

data class EpgProgram(
    val channelId: String,
    val startMs: Long,
    val stopMs: Long,
    val title: String,
    val description: String = "",
)

data class LiveEpg(
    val channelId: String,
    val current: EpgProgram? = null,
    val next: EpgProgram? = null,
    val programs: List<EpgProgram> = emptyList(),
)

data class SourceListPayload(
    val sources: List<SourceConfig>,
    val liveSources: List<LiveSourceConfig>,
)
