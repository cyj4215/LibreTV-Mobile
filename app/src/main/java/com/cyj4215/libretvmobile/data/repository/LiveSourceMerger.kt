package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer

object LiveSourceMerger {
    fun merge(
        current: List<LiveSourceConfig>,
        serverDefaults: List<LiveSourceConfig>,
        subscriptionSources: List<LiveSourceConfig>,
        manual: List<LiveSourceConfig>,
        direct: List<LiveSourceConfig> = emptyList(),
    ): List<LiveSourceConfig> {
        val currentByUrl = current.associateBy(::canonicalKey)
        val manualByUrl = manual.associateBy(::canonicalKey)
        val directByUrl = direct.associateBy(::canonicalKey)
        val mergedServer = (serverDefaults + subscriptionSources)
            .distinctBy(::canonicalKey)
            .filterNot { SourceOrigin.DIRECT in it.origins && it.origins.size == 1 }
            .map { server ->
                val key = canonicalKey(server)
                val existing = currentByUrl[key]
                val origins = buildSet {
                    addAll(server.origins.filterNot { it == SourceOrigin.DIRECT })
                    existing?.origins?.filterNot { it == SourceOrigin.DIRECT }?.let(::addAll)
                    if (manualByUrl.containsKey(key)) add(SourceOrigin.MANUAL)
                    if (directByUrl.containsKey(key)) add(SourceOrigin.DIRECT)
                }
                val canonicalId = UrlNormalizer.sourceId(key)
                server.copy(
                    id = canonicalId,
                    key = if (SourceOrigin.DIRECT in origins) canonicalId else server.key,
                    enabled = existing?.enabled ?: server.enabled,
                    sortOrder = existing?.sortOrder ?: server.sortOrder,
                    epg = server.epg ?: existing?.epg,
                    origins = origins,
                    subscriptionUrl = if (SourceOrigin.DIRECT in origins) {
                        existing?.subscriptionUrl.orEmpty().ifBlank { directByUrl[key]?.subscriptionUrl.orEmpty() }
                    } else {
                        ""
                    },
                )
            }

        val serverKeys = mergedServer.map(::canonicalKey).toSet()
        val mergedLocal = (manual + direct)
            .distinctBy(::canonicalKey)
            .filterNot { canonicalKey(it) in serverKeys }
            .map { source ->
                val key = canonicalKey(source)
                val existing = currentByUrl[key]
                val base = existing ?: source
                val isManual = manualByUrl.containsKey(key)
                val isDirect = directByUrl.containsKey(key)
                val origins = buildSet {
                    addAll(base.origins.filterNot { it == SourceOrigin.DIRECT })
                    if (isManual) add(SourceOrigin.MANUAL)
                    if (isDirect) add(SourceOrigin.DIRECT)
                }
                val canonicalId = UrlNormalizer.sourceId(key)
                base.copy(
                    id = canonicalId,
                    key = if (SourceOrigin.DIRECT in origins) canonicalId else base.key,
                    name = source.name.ifBlank { base.name },
                    url = source.url.ifBlank { base.url },
                    epg = source.epg ?: base.epg,
                    enabled = existing?.enabled ?: source.enabled,
                    sortOrder = existing?.sortOrder ?: source.sortOrder,
                    origins = origins,
                    subscriptionUrl = if (SourceOrigin.DIRECT in origins) {
                        source.subscriptionUrl
                            .ifBlank { directByUrl[key]?.subscriptionUrl.orEmpty() }
                            .ifBlank { base.subscriptionUrl }
                    } else {
                        ""
                    },
                )
            }

        return mergedServer + mergedLocal
    }

    private fun canonicalKey(source: LiveSourceConfig): String =
        UrlNormalizer.canonicalSourceUrl(source.url).getOrElse { source.url.trim() }
}
