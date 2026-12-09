
package ru.nto.guestmanagement.mobile.ui.refresh

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.LifecycleResumeEffect

/**
 * Вызывает [onResume] при каждом возвращении на экран: первое открытие, возврат из деталей/формы и из фона.
 * Реализовать (например, через `LifecycleResumeEffect`). Сигнатура фиксирована: ею пользуются экраны списка и деталей.
 */
@Composable
fun ResumeEffect(onResume: () -> Unit) {
    val latestOnResume by rememberUpdatedState(onResume)

    LifecycleResumeEffect(Unit) {
        latestOnResume()

        onPauseOrDispose {}
    }
}
