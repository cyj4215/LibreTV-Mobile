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
    ): List<LiveSourceConfig> {
        val currentByUrl = current.associateBy(::canonicalKey)
        val manualByUrl = manual.associateBy(::canonicalKey)
        val mergedServer = (serverDefaults + subscriptionSources)
            .distinctBy(::canonicalKey)
            .map { server ->
                val key = canonicalKey(server)
                val existing = currentByUrl[key]
                val origins = buildSet {
                    addAll(server.origins)
                    existing?.origins?.let(::addAll)
                    if (manualByUrl.containsKey(key)) add(SourceOrigin.MANUAL)
                }
                server.copy(
                    id = UrlNormalizer.sourceId(key),
                    enabled = existing?.enabled ?: server.enabled,
                    sortOrder = existing?.sortOrder ?: server.sortOrder,
                    epg = server.epg ?: existing?.epg,
                    origins = origins,
                )
            }

        val serverKeys = mergedServer.map(::canonicalKey).toSet()
        val mergedManual = manual
            .distinctBy(::canonicalKey)
            .filterNot { canonicalKey(it) in serverKeys }
            .map { source ->
                val key = canonicalKey(source)
                val existing = currentByUrl[key]
                (existing ?: source).copy(
                    id = UrlNormalizer.sourceId(key),
                    origins = (existing?.origins ?: source.origins) + SourceOrigin.MANUAL,
                )
            }

        return mergedServer + mergedManual
    }

    private fun canonicalKey(source: LiveSourceConfig): String =
        UrlNormalizer.canonicalSourceUrl(source.url).getOrElse { source.url.trim() }
}
