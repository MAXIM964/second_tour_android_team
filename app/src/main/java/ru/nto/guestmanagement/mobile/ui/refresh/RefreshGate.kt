
package ru.nto.guestmanagement.mobile.ui.refresh

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Защита от повторных обновлений: пока запущенное через [launch] обновление выполняется, новый запуск игнорируется
 * (возвращает `null`), второй запрос не создаётся. [cancel] прерывает текущее обновление (например, при смене фильтра).
 * Реализовать. Сигнатуры фиксированы: ими пользуются ViewModel списка и деталей.
 */
class RefreshGate {

    private var refreshJob: Job? = null

    @Synchronized
    fun launch(scope: CoroutineScope, block: suspend () -> Unit): Job? {
        if (refreshJob?.isActive == true) {
            return null
        }

        val newJob = scope.launch(start = CoroutineStart.LAZY) {
            block()
        }

        refreshJob = newJob

        newJob.invokeOnCompletion {
            synchronized(this@RefreshGate) {
                if (refreshJob === newJob) {
                    refreshJob = null
                }
            }
        }

        newJob.start()

        return newJob
    }

    @Synchronized
    fun cancel() {
        val job = refreshJob
        refreshJob = null
        job?.cancel()
    }
}
