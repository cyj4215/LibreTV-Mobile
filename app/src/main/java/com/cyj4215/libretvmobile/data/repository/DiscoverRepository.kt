package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.data.api.RecommendPreference

interface DiscoverRepository {
    suspend fun currentPreference(): RecommendPreference
    suspend fun setPreference(preference: RecommendPreference)
    suspend fun load(
        preference: RecommendPreference,
        pageStart: Int = 0,
    ): ApiResult<List<RecommendItem>>
}
