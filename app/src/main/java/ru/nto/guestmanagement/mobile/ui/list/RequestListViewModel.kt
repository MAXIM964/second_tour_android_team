package ru.nto.guestmanagement.mobile.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.SessionStorage
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate

class RequestListViewModel(
    private val requestsApi: RequestsApi,
    private val sessionStorage: SessionStorage,
) : ViewModel() {

    private val _state = MutableStateFlow(RequestListState())
    val state: StateFlow<RequestListState> = _state.asStateFlow()

    private val refreshGate = RefreshGate()

    fun onFilterSelected(status: RequestStatus?, onSessionExpired: () -> Unit) {
        if (_state.value.selectedFilter == status) return
        refreshGate.cancel()
        _state.update {
            it.copy(
                selectedFilter = status,
                items = null,
                hasInitialError = false,
                isOfflineBanner = false
            )
        }
        loadRequests(onSessionExpired)
    }

    fun loadRequests(onSessionExpired: () -> Unit) {
        refreshGate.launch(viewModelScope) {
            val code = sessionStorage.current()
            if (code.isNullOrBlank()) {
                onSessionExpired()
                return@launch
            }

            _state.update {
                it.copy(
                    isLoading = true,
                    hasInitialError = false
                )
            }

            when (val result = requestsApi.list(code = code, status = _state.value.selectedFilter)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            items = result.value,
                            isLoading = false,
                            hasInitialError = false,
                            isOfflineBanner = false
                        )
                    }
                }
                ApiResult.Unauthorized -> {
                    sessionStorage.clear()
                    _state.update { it.copy(isLoading = false) }
                    onSessionExpired()
                }
                else -> {
                    _state.update { current ->
                        val hasCachedList = current.items != null
                        current.copy(
                            isLoading = false,
                            hasInitialError = !hasCachedList,
                            isOfflineBanner = hasCachedList
                        )
                    }
                }
            }
        }
    }

    fun onLogoutClick(onLogout: () -> Unit) {
        refreshGate.cancel()
        viewModelScope.launch {
            sessionStorage.clear()
            onLogout()
        }
    }
}
