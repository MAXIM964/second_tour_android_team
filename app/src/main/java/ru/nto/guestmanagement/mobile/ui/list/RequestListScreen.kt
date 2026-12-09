package ru.nto.guestmanagement.mobile.ui.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestSummary
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.formatDate
import ru.nto.guestmanagement.mobile.data.formatInterval
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.StatusLabel
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate
import ru.nto.guestmanagement.mobile.ui.refresh.ResumeEffect

private data class StatusFilter(
    val label: String,
    val status: RequestStatus?,
    val tag: String,
)

private val statusFilters = listOf(
    StatusFilter("Все", null, TestIds.REQUESTS_FILTER_ALL),
    StatusFilter("На рассмотрении", RequestStatus.PENDING, TestIds.REQUESTS_FILTER_PENDING),
    StatusFilter("Одобрены", RequestStatus.APPROVED, TestIds.REQUESTS_FILTER_APPROVED),
    StatusFilter("Отклонены", RequestStatus.REJECTED, TestIds.REQUESTS_FILTER_REJECTED),
    StatusFilter("Отменены", RequestStatus.CANCELLED, TestIds.REQUESTS_FILTER_CANCELLED),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RequestListScreen(
    container: AppContainer,
    onOpenDetails: (Long) -> Unit,
    onAddRequest: () -> Unit,
    onLogout: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    val api = remember(container) { RequestsApi(container.httpClient) }
    val scope = rememberCoroutineScope()
    val refreshGate = remember { RefreshGate() }

    var selectedFilter by remember { mutableStateOf(statusFilters.first()) }
    var requests by remember { mutableStateOf<List<RequestSummary>>(emptyList()) }
    var hasLoadedOnce by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var showInitialError by remember { mutableStateOf(false) }
    var showOfflineBanner by remember { mutableStateOf(false) }
    var isLoggingOut by remember { mutableStateOf(false) }
    var sessionExpiredHandled by remember { mutableStateOf(false) }
    var loadGeneration by remember { mutableIntStateOf(0) }

    suspend fun expireSession() {
        if (sessionExpiredHandled) return
        sessionExpiredHandled = true
        container.session.clear()
        onSessionExpired()
    }

    fun startLoad(targetStatus: RequestStatus?, cancelPrevious: Boolean) {
        if (isLoggingOut || sessionExpiredHandled) return
        if (cancelPrevious) {
            refreshGate.cancel()
        }
        val generation = ++loadGeneration

        val job = refreshGate.launch(scope) {
            isRefreshing = true
            try {
                if (generation != loadGeneration) return@launch
                val code = container.session.current()
                if (generation != loadGeneration) return@launch

                if (code == null) {
                    expireSession()
                    return@launch
                }

                when (val result = api.list(code, targetStatus)) {
                    is ApiResult.Success -> {
                        if (generation == loadGeneration && selectedFilter.status == targetStatus) {
                            requests = result.value
                            hasLoadedOnce = true
                            showInitialError = false
                            showOfflineBanner = false
                        }
                    }

                    ApiResult.Unauthorized -> {
                        if (generation == loadGeneration) {
                            expireSession()
                        }
                    }

                    ApiResult.Network,
                    is ApiResult.Failure,
                    is ApiResult.Conflict,
                    is ApiResult.FieldErrors,
                    ApiResult.NotFound -> {
                        if (generation == loadGeneration && selectedFilter.status == targetStatus) {
                            if (hasLoadedOnce) {
                                showOfflineBanner = true
                                showInitialError = false
                            } else {
                                showInitialError = true
                                showOfflineBanner = false
                            }
                        }
                    }
                }
            } finally {
                if (generation == loadGeneration) {
                    isRefreshing = false
                }
            }
        }

        if (job == null && generation == loadGeneration) {
            isRefreshing = false
        }
    }

    ResumeEffect {
        startLoad(targetStatus = selectedFilter.status, cancelPrevious = false)
    }

    DisposableEffect(refreshGate) {
        onDispose {
            refreshGate.cancel()
        }
    }

    fun logout() {
        if (isLoggingOut) return
        isLoggingOut = true
        loadGeneration++
        refreshGate.cancel()
        isRefreshing = false
        scope.launch {
            container.session.clear()
            onLogout()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Заявки",
                style = MaterialTheme.typography.titleLarge,
            )

            TextButton(
                onClick = ::logout,
                enabled = !isLoggingOut,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .testTag(TestIds.REQUESTS_LOGOUT),
            ) {
                Text("Выйти")
            }
        }

        Spacer(Modifier.height(4.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            statusFilters.forEach { filter ->
                val isSelected = selectedFilter == filter
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (!isSelected) {
                            selectedFilter = filter
                            showInitialError = false
                            showOfflineBanner = false
                            isRefreshing = false
                            startLoad(targetStatus = filter.status, cancelPrevious = true)
                        }
                    },
                    label = {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 0.dp, minHeight = 32.dp)
                        .testTag(filter.tag),
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { startLoad(targetStatus = selectedFilter.status, cancelPrevious = false) },
                enabled = !isLoggingOut,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 36.dp)
                    .testTag(TestIds.REQUESTS_REFRESH),
            ) {
                Text(if (isRefreshing) "Обновление…" else "Обновить")
            }

            Button(
                onClick = onAddRequest,
                enabled = !isLoggingOut,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 36.dp)
                    .testTag(TestIds.REQUESTS_ADD),
            ) {
                Text("Новая заявка")
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            showInitialError && !hasLoadedOnce -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag(TestIds.REQUESTS_ERROR),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("Не удалось загрузить заявки")
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { startLoad(targetStatus = selectedFilter.status, cancelPrevious = true) },
                    ) {
                        Text("Повторить")
                    }
                }
            }

            !hasLoadedOnce -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("Загрузка…")
                }
            }

            else -> {
                if (showOfflineBanner) {
                    Text(
                        text = "Нет связи",
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(TestIds.REQUESTS_OFFLINE),
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(6.dp))
                }

                if (requests.isEmpty()) {
                    Text(
                        text = "Заявок нет",
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(TestIds.REQUESTS_EMPTY),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(
                            items = requests,
                            key = { _, item -> item.id },
                        ) { index, item ->
                            RequestCard(
                                item = item,
                                index = index,
                                onClick = { onOpenDetails(item.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestCard(
    item: RequestSummary,
    index: Int,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(TestIds.requestsPos(index))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.fullName,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .testTag(TestIds.REQUEST_NAME),
                )
                StatusLabel(
                    status = item.status,
                    tag = TestIds.REQUEST_STATUS,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatDate(item.validFrom),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag(TestIds.REQUEST_DATE),
                )
                Text(
                    text = formatInterval(item.validFrom, item.validTo),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag(TestIds.REQUEST_TIME),
                )
            }
        }
    }
}
