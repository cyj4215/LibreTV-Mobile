package com.cyj4215.libretvmobile.ui.screens.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.AppStatus
import com.cyj4215.libretvmobile.data.repository.ConnectResult
import com.cyj4215.libretvmobile.data.repository.ConnectionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SetupUiState {
    data object Idle : SetupUiState
    data object Probing : SetupUiState
    data class NeedsPassword(val baseUrl: String) : SetupUiState
    data object LoggingIn : SetupUiState
    data class Connected(val status: AppStatus) : SetupUiState
    data class Error(
        val message: String,
        val canRetry: Boolean = true,
    ) : SetupUiState
}

class SetupViewModel(
    private val repository: ConnectionRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<SetupUiState>(SetupUiState.Idle)
    val state: StateFlow<SetupUiState> = _state.asStateFlow()

    private val _serverInput = MutableStateFlow("")
    val serverInput: StateFlow<String> = _serverInput.asStateFlow()

    private val _passwordInput = MutableStateFlow("")
    val passwordInput: StateFlow<String> = _passwordInput.asStateFlow()

    private val _passwordRequired = MutableStateFlow(false)
    val passwordRequired: StateFlow<Boolean> = _passwordRequired.asStateFlow()

    private var pendingBaseUrl: String = ""
    private var loading = false

    fun loadSavedSession() {
        if (loading || _state.value is SetupUiState.Connected) return
        loading = true
        _state.value = SetupUiState.Probing
        viewModelScope.launch {
            handleResult(repository.loadSavedSession(), fromLogin = false)
            loading = false
        }
    }

    fun onServerChanged(value: String) {
        _serverInput.value = value
        if (!_passwordRequired.value) pendingBaseUrl = value.trim()
    }

    fun onPasswordChanged(value: String) {
        _passwordInput.value = value
    }

    fun changeServer() {
        if (loading) return
        pendingBaseUrl = _serverInput.value.trim()
        _passwordRequired.value = false
        _passwordInput.value = ""
        _state.value = SetupUiState.Idle
    }

    fun connect() {
        if (loading) return
        val server = _serverInput.value.trim()
        if (server.isEmpty()) {
            _state.value = SetupUiState.Error("请输入 LibreTV 服务器地址")
            return
        }
        loading = true
        _passwordRequired.value = false
        _state.value = SetupUiState.Probing
        viewModelScope.launch {
            handleResult(repository.connect(server, password = null), fromLogin = false)
            loading = false
        }
    }

    fun login() {
        if (loading) return
        if (_passwordInput.value.isBlank()) {
            _state.value = SetupUiState.Error("请输入访问密码")
            return
        }
        loading = true
        _state.value = SetupUiState.LoggingIn
        val baseUrl = pendingBaseUrl.ifBlank { _serverInput.value.trim() }
        viewModelScope.launch {
            handleResult(repository.connect(baseUrl, _passwordInput.value), fromLogin = true)
            _passwordInput.value = ""
            loading = false
        }
    }

    private fun handleResult(result: ConnectResult, fromLogin: Boolean) {
        when (result) {
            is ConnectResult.Connected -> {
                _passwordRequired.value = false
                _passwordInput.value = ""
                _state.value = SetupUiState.Connected(result.status)
            }
            is ConnectResult.NotConfigured -> {
                _passwordRequired.value = false
                _state.value = SetupUiState.Idle
            }
            is ConnectResult.PasswordRequired -> {
                pendingBaseUrl = result.baseUrl
                _serverInput.value = result.baseUrl
                _passwordRequired.value = true
                _state.value = SetupUiState.NeedsPassword(result.baseUrl)
            }
            is ConnectResult.Failure -> {
                result.baseUrl?.takeIf(String::isNotBlank)?.let {
                    pendingBaseUrl = it
                    _serverInput.value = it
                }
                _passwordRequired.value = fromLogin || result.requiresLogin
                _state.value = SetupUiState.Error(result.message)
            }
        }
    }
}
