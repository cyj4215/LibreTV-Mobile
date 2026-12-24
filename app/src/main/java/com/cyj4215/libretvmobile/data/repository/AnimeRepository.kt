package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.AnimeBrowsePage
import com.cyj4215.libretvmobile.data.api.AnimeCalendarDay
import com.cyj4215.libretvmobile.data.api.AnimeDetail
import com.cyj4215.libretvmobile.data.api.ApiResult

/** 番剧资料（Bangumi 公开只读接口；客户端直连带应用 UA，不发送 Cookie/账号）。 */
interface AnimeRepository {
    suspend fun calendar(force: Boolean = false): ApiResult<List<AnimeCalendarDay>>

    suspend fun subject(id: String, force: Boolean = false): ApiResult<AnimeDetail>

    /** 按类型浏览；[tag] 为 null 表示全部，[offset] 为已加载条数。 */
    suspend fun browse(
        tag: String?,
        offset: Int,
        limit: Int = PAGE_SIZE,
        force: Boolean = false,
    ): ApiResult<AnimeBrowsePage>

    companion object {
        const val PAGE_SIZE = 20
        const val MAX_PAGE_SIZE = 50
    }
}
