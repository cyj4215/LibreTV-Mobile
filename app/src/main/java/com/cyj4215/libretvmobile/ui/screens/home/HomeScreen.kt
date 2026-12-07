package com.cyj4215.libretvmobile.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.HistoryStore
import com.cyj4215.libretvmobile.ui.components.PosterCard

@Composable
fun HomeRoute(
    historyStore: HistoryStore,
    onSearch: (String) -> Unit,
    onOpenHistory: (HistoryEntry) -> Unit,
    onSources: () -> Unit,
    onSettings: () -> Unit,
) {
    val factory = viewModelFactory {
        initializer { HomeViewModel(historyStore) }
    }
    val viewModel: HomeViewModel = viewModel(factory = factory)
    val recent by viewModel.recentHistory.collectAsStateWithLifecycle()
    HomeScreen(
        recentHistory = recent,
        onSearch = onSearch,
        onOpenHistory = onOpenHistory,
        onSources = onSources,
        onSettings = onSettings,
    )
}

@Composable
fun HomeScreen(
    recentHistory: List<HistoryEntry>,
    onSearch: (String) -> Unit = {},
    onOpenHistory: (HistoryEntry) -> Unit = {},
    onSources: () -> Unit = {},
    onSettings: () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "LibreTV Mobile", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "搜索自建服务器上的影片",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onSources) { Text("片源") }
                TextButton(onClick = onSettings) { Text("设置") }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                singleLine = true,
                label = { Text("搜索影片") },
                placeholder = { Text("输入电影、剧集或动漫名称") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
            )

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "最近观看",
                    modifier = Modifier.padding(horizontal = 20.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
                if (recentHistory.isEmpty()) {
                    Text(
                        text = "还没有观看记录",
                        modifier = Modifier.padding(horizontal = 20.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(recentHistory, key = { "${it.source.id}|${it.vodId}" }) { entry ->
                            PosterCard(
                                title = entry.title,
                                posterUrl = entry.cover,
                                subtitle = "第 ${entry.episodeIndex + 1} 集",
                                onClick = { onOpenHistory(entry) },
                            )
                        }
                    }
                }
            }
        }
    }
}
