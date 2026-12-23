package com.cyj4215.libretvmobile.ui.screens.setup

import com.cyj4215.libretvmobile.data.api.AppStatus
import com.cyj4215.libretvmobile.data.repository.ConnectResult
import com.cyj4215.libretvmobile.data.repository.ConnectionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SetupViewModelTest {
    @Test
    fun connect_passwordRequired_showsPasswordStep() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeConnectionRepository()
            repository.connectResults += ConnectResult.PasswordRequired("https://tv.example.com")
            val viewModel = SetupViewModel(repository)
            viewModel.onServerChanged("https://tv.example.com")

            viewModel.connect()
            advanceUntilIdle()

            assertTrue(viewModel.state.value is SetupUiState.NeedsPassword)
            assertTrue(viewModel.passwordRequired.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun connect_loginSuccess_emitsConnected() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeConnectionRepository()
            repository.connectResults += ConnectResult.PasswordRequired("https://tv.example.com")
            repository.connectResults += ConnectResult.Connected(status())
            val viewModel = SetupViewModel(repository)
            viewModel.onServerChanged("https://tv.example.com")

            viewModel.connect()
            advanceUntilIdle()
            viewModel.onPasswordChanged("secret")
            viewModel.login()
            advanceUntilIdle()

            assertTrue(viewModel.state.value is SetupUiState.Connected)
            assertEquals("", viewModel.passwordInput.value)
            assertEquals(2, repository.connectCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun connect_networkFailure_emitsRetryableError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeConnectionRepository()
            repository.connectResults += ConnectResult.Failure("网络请求失败")
            val viewModel = SetupViewModel(repository)
            viewModel.onServerChanged("https://tv.example.com")

            viewModel.connect()
            advanceUntilIdle()

            val state = viewModel.state.value as SetupUiState.Error
            assertEquals("网络请求失败", state.message)
            assertTrue(state.canRetry)
            assertFalse(viewModel.passwordRequired.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun emptyServer_doesNotCallRepository() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeConnectionRepository()
            val viewModel = SetupViewModel(repository)

            viewModel.connect()
            advanceUntilIdle()

            assertEquals(0, repository.connectCalls)
            assertTrue(viewModel.state.value is SetupUiState.Error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun changeServer_clearsPasswordStepAndAllowsConnectingToAnotherServer() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeConnectionRepository()
            repository.connectResults += ConnectResult.PasswordRequired("https://old.example.com")
            repository.connectResults += ConnectResult.Connected(status())
            val viewModel = SetupViewModel(repository)
            viewModel.onServerChanged("https://old.example.com")
            viewModel.connect()
            advanceUntilIdle()
            assertTrue(viewModel.state.value is SetupUiState.NeedsPassword)

            viewModel.changeServer()

            assertFalse(viewModel.passwordRequired.value)
            assertTrue(viewModel.state.value is SetupUiState.Idle)
            assertEquals("https://old.example.com", viewModel.serverInput.value)

            viewModel.onServerChanged("https://new.example.com")
            viewModel.connect()
            advanceUntilIdle()

            assertTrue(viewModel.state.value is SetupUiState.Connected)
            assertEquals(2, repository.connectCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun status(): AppStatus = AppStatus(
        passwordRequired = true,
        verified = true,
        version = "2.24.3",
        defaultSources = emptyList(),
        defaultSubscriptions = emptyList(),
    )

    private class FakeConnectionRepository : ConnectionRepository {
        val connectResults = ArrayDeque<ConnectResult>()
        var loadSavedSessionResult: ConnectResult = ConnectResult.NotConfigured
        var connectCalls = 0

        override suspend fun loadSavedSession(): ConnectResult = loadSavedSessionResult

        override suspend fun connect(baseUrl: String, password: String?): ConnectResult {
            connectCalls++
            return connectResults.removeFirst()
        }
    }
}
