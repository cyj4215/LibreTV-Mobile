package com.cyj4215.libretvmobile.ui.screens.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.repository.ConnectionRepository
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperButton
import com.cyj4215.libretvmobile.ui.components.PaperCard
import com.cyj4215.libretvmobile.ui.components.PaperScaffold

@Composable
fun SetupRoute(
    repository: ConnectionRepository,
    sessionExpired: Boolean = false,
    onConnected: () -> Unit,
) {
    val factory = viewModelFactory {
        initializer { SetupViewModel(repository) }
    }
    val viewModel: SetupViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val serverUrl by viewModel.serverInput.collectAsStateWithLifecycle()
    val password by viewModel.passwordInput.collectAsStateWithLifecycle()
    val passwordRequired by viewModel.passwordRequired.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.loadSavedSession()
    }
    LaunchedEffect(state) {
        if (state is SetupUiState.Connected) onConnected()
    }

    SetupScreen(
        state = state,
        serverUrl = serverUrl,
        password = password,
        passwordRequired = passwordRequired,
        sessionExpired = sessionExpired,
        onServerChanged = viewModel::onServerChanged,
        onPasswordChanged = viewModel::onPasswordChanged,
        onChangeServer = viewModel::changeServer,
        onConnect = viewModel::connect,
        onLogin = viewModel::login,
        onRetry = if (passwordRequired) viewModel::login else viewModel::connect,
    )
}

@Composable
fun SetupScreen(
    state: SetupUiState,
    serverUrl: String,
    password: String,
    passwordRequired: Boolean,
    sessionExpired: Boolean = false,
    onServerChanged: (String) -> Unit = {},
    onPasswordChanged: (String) -> Unit = {},
    onChangeServer: () -> Unit = {},
    onConnect: () -> Unit = {},
    onLogin: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val busy = state is SetupUiState.Probing || state is SetupUiState.LoggingIn
    PaperScaffold(
        title = "连接 LibreTV",
        subtitle = "连接你自己的 VPS 服务，在原生播放器中观看资源。",
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (sessionExpired) {
                Text(
                    text = "登录已过期，请重新输入访问密码。登录后若正在播放会自动回到原播放位置。",
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            PaperCard(contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = onServerChanged,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy && !passwordRequired,
                        singleLine = true,
                        label = { Text("服务器地址") },
                        placeholder = { Text("https://tv.example.com") },
                        leadingIcon = {
                            Icon(imageVector = Icons.Outlined.Language, contentDescription = null)
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Next,
                        ),
                    )

                    Text(
                        text = "公网访问请使用 HTTPS。HTTP 仅适合可信局域网；密码和会话可能被同一网络中的其他人窃听。",
                        modifier = Modifier.fillMaxWidth(),
                        color = if (serverUrl.startsWith("http://", ignoreCase = true)) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )

                    if (passwordRequired) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = onPasswordChanged,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy,
                            singleLine = true,
                            label = { Text("访问密码") },
                            leadingIcon = {
                                Icon(imageVector = Icons.Outlined.Lock, contentDescription = null)
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { onLogin() }),
                        )
                        Text(
                            text = "密码只用于本次登录，不会保存在设备上。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(
                            onClick = onChangeServer,
                            enabled = !busy,
                        ) {
                            Text("更换服务器")
                        }
                    }
                }
            }

            if (state is SetupUiState.Error) {
                PaperErrorState(
                    message = state.message,
                    actionLabel = if (passwordRequired) "重新登录" else "重试",
                    onAction = if (state.canRetry) onRetry else null,
                )
            }

            if (busy) {
                PaperLoadingState(
                    message = if (state is SetupUiState.LoggingIn) "正在登录…" else "正在连接服务器…",
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                PaperButton(
                    onClick = if (passwordRequired) onLogin else onConnect,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (passwordRequired) "登录" else "连接服务器")
                }
            }
        }
    }
}
