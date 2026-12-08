package com.proxari.android.core

import com.proxari.android.domain.model.AppConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Application-wide snapshot and change notifier for persisted settings ([AppConfig]).
 */
class ConfigManager(
    scope: CoroutineScope,
    configFlow: Flow<AppConfig>,
) {
    private val listeners = CopyOnWriteArrayList<(AppConfig) -> Unit>()

    private val state = configFlow.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = AppConfig.DEFAULT,
    )

    @Volatile
    private var current: AppConfig = state.value

    init {
        scope.launch {
            state.collect { newConfig ->
                current = newConfig
                listeners.forEach { it(newConfig) }
            }
        }
    }

    fun register(listener: (AppConfig) -> Unit) {
        listeners.add(listener)
        listener(current)
    }

    fun get(): AppConfig = current
}
