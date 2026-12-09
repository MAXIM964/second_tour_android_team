package ru.nto.guestmanagement.mobile.ui.details

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestDetails
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate
import ru.nto.guestmanagement.mobile.ui.refresh.ResumeEffect
import ru.nto.guestmanagement.mobile.ui.statusColor
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import androidx.compose.ui.res.colorResource

/**
 * Детали заявки [requestId]. Реализовать: все поля, комментарий охраны, отмену с подтверждением,
 * обработку `409`, обновление и повтор при ошибке, возврат.
 */
@Composable
fun RequestDetailsScreen(
    container: AppContainer,
    requestId: Long,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    var details by remember { mutableStateOf<RequestDetails?>(null) }
    var loading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf(false) }
    var offline by remember { mutableStateOf(false) }

    var showCancelDialog by remember { mutableStateOf(false) }
    var cancelling by remember { mutableStateOf(false) }
    var cancelError by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val api = remember(container) {
        RequestsApi(container.httpClient)
    }
    val refreshGate = remember(requestId) {
        RefreshGate()
    }

    fun loadDetails() {
        refreshGate.launch(scope) {
            loading = true

            val code = container.session.current()

            if (code == null) {
                container.session.clear()
                onSessionExpired()
                loading = false
                return@launch
            }

            when (val result = api.get(code, requestId)) {
                is ApiResult.Success -> {
                    details = result.value
                    loadError = false
                    offline = false
                }

                ApiResult.Unauthorized -> {
                    container.session.clear()
                    onSessionExpired()
                }

                else -> {
                    if (details == null) {
                        loadError = true
                    } else {
                        offline = true
                    }
                }
            }

            loading = false
        }
    }

    fun cancelRequest() {
        if (cancelling) return

        scope.launch {
            cancelling = true

            val code = container.session.current()

            if (code == null) {
                container.session.clear()
                onSessionExpired()
                cancelling = false
                return@launch
            }

            when (val result = api.cancel(code, requestId)) {
                is ApiResult.Success -> {
                    details = result.value
                    cancelError = null
                    offline = false
                    showCancelDialog = false
                }

                ApiResult.Unauthorized -> {
                    container.session.clear()
                    onSessionExpired()
                }

                is ApiResult.Conflict -> {
                    cancelError = "Заявка уже рассмотрена"
                    showCancelDialog = false
                    loadDetails()
                }

                else -> {
                    cancelError = "Не удалось отменить заявку"
                    showCancelDialog = false
                }
            }

            cancelling = false
        }
    }

    BackHandler {
        onBack()
    }

    ResumeEffect {
        loadDetails()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                onClick = onBack,
                modifier = Modifier.testTag(TestIds.DETAILS_BACK)
            ) {
                Text("Назад")
            }

            TextButton(
                onClick = { loadDetails() },
                modifier = Modifier.testTag(TestIds.DETAILS_REFRESH)
            ) {
                Text("Обновить")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (loading && details == null) {
            CircularProgressIndicator()
        }

        if (loadError && details == null) {
            Text(
                text = "Не удалось загрузить заявку",
                modifier = Modifier.testTag(TestIds.DETAILS_ERROR)
            )

            Button(
                onClick = { loadDetails() },
                modifier = Modifier.testTag(TestIds.DETAILS_RETRY)
            ) {
                Text("Повторить")
            }
        }

        val request = details

        if (request != null) {
            DetailsField(
                "Номер заявки",
                request.id.toString(),
                TestIds.DETAILS_ID
            )

            DetailsField(
                "ФИО",
                request.fullName,
                TestIds.DETAILS_NAME
            )

            DetailsField(
                "Телефон",
                request.phone,
                TestIds.DETAILS_PHONE
            )

            if (!request.organization.isNullOrBlank()) {
                DetailsField(
                    "Организация",
                    request.organization,
                    TestIds.DETAILS_ORGANIZATION
                )
            }

            DetailsField(
                "Цель посещения",
                request.purpose,
                TestIds.DETAILS_PURPOSE
            )

            DetailsField(
                "Дата начала",
                formatDetailsDate(request.validFrom),
                TestIds.DETAILS_VALID_FROM
            )

            DetailsField(
                "Дата окончания",
                formatDetailsDate(request.validTo),
                TestIds.DETAILS_VALID_TO
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Text(
                    text = "Статус: ",
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = stringResource(request.status.label),
                    modifier = Modifier
                        .weight(2f)
                        .statusColor(colorResource(request.status.color))
                        .testTag(TestIds.DETAILS_STATUS)
                )
            }

            DetailsField(
                "Создана",
                formatDetailsDate(request.createdAt),
                TestIds.DETAILS_CREATED_AT
            )

            DetailsField(
                "Обновлена",
                formatDetailsDate(request.updatedAt),
                TestIds.DETAILS_UPDATED_AT
            )

            if (request.status == RequestStatus.REJECTED &&
                !request.comment.isNullOrBlank()
            ) {
                DetailsField(
                    "Комментарий охраны",
                    request.comment,
                    TestIds.DETAILS_COMMENT
                )
            }

            if (offline) {
                Text(
                    text = "Нет связи",
                    modifier = Modifier.testTag(TestIds.DETAILS_OFFLINE)
                )
            }

            if (cancelError != null) {
                Text(
                    text = cancelError!!,
                    modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_ERROR)
                )
            }

            if (request.status == RequestStatus.PENDING) {
                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        cancelError = null
                        showCancelDialog = true
                    },
                    enabled = !cancelling,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(TestIds.DETAILS_CANCEL)
                ) {
                    Text("Отменить заявку")
                }
            }
        }
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!cancelling) {
                    showCancelDialog = false
                }
            },
            title = {
                Text("Отмена заявки")
            },
            text = {
                Text("Вы действительно хотите отменить заявку?")
            },
            confirmButton = {
                Button(
                    onClick = { cancelRequest() },
                    enabled = !cancelling,
                    modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_CONFIRM)
                ) {
                    Text("Отменить заявку")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                    },
                    enabled = !cancelling,
                    modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_DISMISS)
                ) {
                    Text("Назад")
                }
            }
        )
    }
}

@Composable
private fun DetailsField(
    label: String,
    value: String,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Text(
            text = "$label: ",
            modifier = Modifier.weight(1f)
        )

        Text(
            text = value,
            modifier = Modifier
                .weight(2f)
                .testTag(testTag)
        )
    }
}

private fun formatDetailsDate(value: String): String {
    return LocalDateTime.parse(value).format(
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
    )
}