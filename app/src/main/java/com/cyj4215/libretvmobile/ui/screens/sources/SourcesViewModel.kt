package com.cyj4215.libretvmobile.ui.screens.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.direct.DirectImportSummary
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import com.cyj4215.libretvmobile.data.local.SourceHealth
import com.cyj4215.libretvmobile.data.repository.LiveRepository
import com.cyj4215.libretvmobile.data.repository.SourcesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SourcesUiState {
    data object Loading : SourcesUiState
    data class Success(
        val sources: List<SourceConfig>,
        val warning: String? = null,
        val healthBySourceId: Map<String, SourceHealth> = emptyMap(),
        // Ids whose test has not finished yet: the running single-source test or the
        // remaining queue of a "test all" run.
        val testingIds: Set<String> = emptySet(),
        val testingAll: Boolean = false,
        val directSubscriptions: List<DirectSubscription> = emptyList(),
        val directBusy: Boolean = false,
        val directSummary: String? = null,
        val liveSources: List<LiveSourceConfig> = emptyList(),
    ) : SourcesUiState
    data class Error(val message: String) : SourcesUiState
}

class SourcesViewModel(
    private val repository: SourcesRepository,
    private val liveRepository: LiveRepository? = null,
) : ViewModel() {
    private val _state = MutableStateFlow<SourcesUiState>(SourcesUiState.Loading)
    val state: StateFlow<SourcesUiState> = _state.asStateFlow()

    private val activeSingleTests = mutableSetOf<String>()
    private var testAllRunning = false

    init {
        viewModelScope.launch { loadCurrent() }
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = SourcesUiState.Loading
            when (val result = repository.refreshSourcesFromServer()) {
                is ApiResult.Success -> loadCurrent()
                else -> {
                    val existing = repository.currentSources()
                    if (existing.isEmpty()) {
                        _state.value = SourcesUiState.Error(result.message())
                    } else {
                        loadCurrent(warning = result.message())
                    }
                }
            }
        }
    }

    fun toggle(id: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setSourceEnabled(id, enabled)
            loadCurrent()
        }
    }

    fun addManual(name: String, url: String, detail: String) {
        if (url.isBlank()) {
            _state.value = SourcesUiState.Error("片源 API 地址不能为空")
            return
        }
        viewModelScope.launch {
            repository.addManualSource(name, url, detail)
            loadCurrent()
        }
    }

    fun test(id: String) {
        if (testAllRunning || id in activeSingleTests) return
        activeSingleTests += id
        viewModelScope.launch {
            try {
                val current = _state.value as? SourcesUiState.Success ?: return@launch
                if (current.testingAll || id in current.testingIds) return@launch
                _state.value = current.copy(testingIds = current.testingIds + id)
                val result = repository.testSource(id)
                loadCurrent(
                    warning = if (result is ApiResult.Success) null else result.message(),
                    completedTestId = id,
                )
            } finally {
                activeSingleTests -= id
            }
        }
    }

    fun testAll() {
        val current = _state.value as? SourcesUiState.Success ?: return
        if (testAllRunning || current.testingAll) return
        if (activeSingleTests.isNotEmpty() || current.testingIds.isNotEmpty()) return
        val targets = current.sources
        if (targets.isEmpty()) return
        testAllRunning = true
        _state.value = current.copy(
            warning = null,
            testingIds = targets.mapTo(mutableSetOf()) { it.id },
            testingAll = true,
        )
        viewModelScope.launch {
            val failures = mutableListOf<Pair<String, String>>()
            try {
                for (source in targets) {
                    val result = try {
                        repository.testSource(source.id)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        ApiResult.NetworkFailure(error.message ?: "未知错误")
                    }
                    if (result !is ApiResult.Success) {
                        failures += source.name.ifBlank { source.id } to
                            result.message().ifBlank { "未知错误" }
                    }
                    loadCurrent(warning = null, completedTestId = source.id, testingAll = true)
                }
                loadCurrent(warning = failures.toFailureWarning(), testingAll = false)
            } finally {
                testAllRunning = false
                val latest = _state.value as? SourcesUiState.Success
                if (latest != null && latest.testingAll) {
                    _state.value = latest.copy(testingAll = false, testingIds = emptySet())
                }
            }
        }
    }

    fun updateManual(id: String, name: String, url: String, detail: String) {
        if (url.isBlank()) {
            showWarning("片源 API 地址不能为空")
            return
        }
        viewModelScope.launch {
            val warning = runCatching {
                repository.updateManualSource(id, name, url, detail)
            }.exceptionOrNull()?.message
            loadCurrent(warning = warning)
        }
    }

    fun deleteManual(id: String) {
        viewModelScope.launch {
            repository.deleteManualSource(id)
            loadCurrent()
        }
    }

    fun importDirectJson(text: String, onResult: (String?) -> Unit = {}) {
        if (text.isBlank()) {
            onResult("请粘贴 LibreTV 源配置 JSON")
            return
        }
        launchDirectAction(onResult) { repository.importDirectSources(text) }
    }

    fun addDirectSubscription(url: String, onResult: (String?) -> Unit = {}) {
        if (url.isBlank()) {
            onResult("请输入订阅链接")
            return
        }
        launchDirectAction(onResult) { repository.addDirectSubscription(url) }
    }

    fun refreshDirectSubscription(url: String) {
        launchDirectAction({}) { repository.refreshDirectSubscription(url) }
    }

    fun deleteDirectSubscription(url: String) {
        val current = _state.value as? SourcesUiState.Success ?: return
        if (current.directBusy) return
        viewModelScope.launch {
            _state.value = current.copy(directBusy = true)
            repository.deleteDirectSubscription(url)
            loadCurrent()
        }
    }

    fun deleteDirectSource(id: String) {
        viewModelScope.launch {
            repository.deleteDirectSource(id)
            loadCurrent()
        }
    }

    private fun launchDirectAction(
        onResult: (String?) -> Unit,
        call: suspend () -> ApiResult<DirectImportSummary>,
    ) {
        val current = _state.value as? SourcesUiState.Success
        if (current == null) {
            onResult("页面状态已变化，请重试")
            return
        }
        if (current.directBusy) {
            onResult("正在处理中，请稍候")
            return
        }
        _state.value = current.copy(directBusy = true, warning = null)
        viewModelScope.launch {
            try {
                when (val result = call()) {
                    is ApiResult.Success -> {
                        val summaryText = summaryText(result.value)
                        loadCurrent(directSummary = summaryText)
                        onResult(null)
                    }
                    else -> {
                        val message = result.message()
                        loadCurrent(warning = message)
                        onResult(message)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val message = error.message ?: "操作失败"
                loadCurrent(warning = message)
                onResult(message)
            }
        }
    }

    private fun summaryText(summary: DirectImportSummary): String {
        val prefix = summary.subscriptionName?.takeIf { it.isNotBlank() }
            ?.let { "订阅「$it」：" }
            .orEmpty()
        return prefix + summary.summaryText()
    }

    private fun showWarning(message: String) {
        val current = _state.value as? SourcesUiState.Success ?: return
        _state.value = current.copy(warning = message)
    }

    private suspend fun loadCurrent(
        warning: String? = null,
        completedTestId: String? = null,
        testingAll: Boolean? = null,
        directSummary: String? = null,
    ) {
        val current = _state.value as? SourcesUiState.Success
        val pendingTests = current
            ?.testingIds
            .orEmpty()
            .minus(setOfNotNull(completedTestId))
        _state.value = SourcesUiState.Success(
            sources = repository.currentSources(),
            warning = warning,
            healthBySourceId = repository.health(),
            testingIds = pendingTests,
            testingAll = testingAll ?: current?.testingAll ?: false,
            directSubscriptions = repository.currentDirectSubscriptions(),
            directBusy = false,
            directSummary = directSummary,
            liveSources = liveRepository?.currentSources().orEmpty(),
        )
    }

    private fun List<Pair<String, String>>.toFailureWarning(): String? {
        if (isEmpty()) return null
        val details = joinToString("、") { (name, message) -> "$name（$message）" }
        return "${size} 个片源测试失败：$details"
    }

    private fun ApiResult<*>.message(): String = when (this) {
        is ApiResult.HttpFailure -> message
        is ApiResult.NetworkFailure -> message
        is ApiResult.ParseFailure -> message
        is ApiResult.Success -> ""
    }
}
