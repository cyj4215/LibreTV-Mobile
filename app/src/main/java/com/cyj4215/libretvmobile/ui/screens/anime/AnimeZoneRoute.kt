package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.data.repository.AnimeRepository

/**
 * 番剧专区入口：默认“分类”浏览，可切到“当季放送”。
 * 两个模式各自持有 ViewModel，切换时保留已加载的数据。
 */
@Composable
fun AnimeZoneRoute(
    animeRepository: AnimeRepository,
    onOpenAnime: (AnimeSummary) -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(AnimeZoneMode.CATALOG) }
    when (mode) {
        AnimeZoneMode.CATALOG -> {
            val factory = viewModelFactory {
                initializer { AnimeCatalogViewModel(animeRepository) }
            }
            val viewModel: AnimeCatalogViewModel = viewModel(key = "anime-catalog", factory = factory)
            val state by viewModel.state.collectAsStateWithLifecycle()
            AnimeCatalogScreen(
                state = state,
                onOpenMode = { mode = it },
                onRefresh = viewModel::refresh,
                onSelectGenre = viewModel::selectGenre,
                onLoadMore = viewModel::loadMore,
                onOpenAnime = onOpenAnime,
            )
        }
        AnimeZoneMode.SEASON -> {
            val factory = viewModelFactory {
                initializer { AnimeZoneViewModel(animeRepository) }
            }
            val viewModel: AnimeZoneViewModel = viewModel(key = "anime-season", factory = factory)
            val state by viewModel.state.collectAsStateWithLifecycle()
            AnimeSeasonScreen(
                state = state,
                onOpenMode = { mode = it },
                onRefresh = viewModel::refresh,
                onSelect = viewModel::select,
                onOpenAnime = onOpenAnime,
            )
        }
    }
}
