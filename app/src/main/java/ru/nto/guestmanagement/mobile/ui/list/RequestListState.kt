package ru.nto.guestmanagement.mobile.ui.list

import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestSummary

data class RequestListState(
    val items: List<RequestSummary>? = null,
    val selectedFilter: RequestStatus? = null,
    val isLoading: Boolean = false,
    val hasInitialError: Boolean = false,
    val isOfflineBanner: Boolean = false,
)