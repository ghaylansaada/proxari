package com.proxari.android.presentation.feature.logs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.proxari.android.domain.model.AppEvent
import com.proxari.android.domain.model.LogScope
import com.proxari.android.domain.model.RequestLog
import com.proxari.android.domain.model.SessionSummary
import com.proxari.android.domain.repository.LogRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class LogsViewModel @Inject constructor(
    private val logs: LogRepository,
) : ViewModel() {

    private val _tab = MutableStateFlow(LogTab.REQUESTS)
    val tab = _tab.asStateFlow()

    private val _scopeFilter = MutableStateFlow<LogScope?>(null)
    val scopeFilter = _scopeFilter.asStateFlow()

    val requestLogTotal = logs.observeRequestLogTotal()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val sessionLogTotal = logs.observeSessionLogTotal()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val eventLogTotal = _scopeFilter
        .flatMapLatest { scope -> logs.observeEventLogTotal(scope) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val requests = _tab.flatMapLatest { tab ->
        if (tab == LogTab.REQUESTS) logs.observeRequestLogs()
        else flowOf(PagingData.empty())
    }.cachedIn(viewModelScope)

    @OptIn(ExperimentalCoroutinesApi::class)
    val sessions = _tab.flatMapLatest { tab ->
        if (tab == LogTab.SESSIONS) logs.observeSessionLogs()
        else flowOf(PagingData.empty())
    }.cachedIn(viewModelScope)

    @OptIn(ExperimentalCoroutinesApi::class)
    val events = combine(_tab, _scopeFilter) { tab, scope -> tab to scope }
        .flatMapLatest { (tab, scope) ->
            if (tab == LogTab.EVENTS) logs.observeEventLogs(scope)
            else flowOf(PagingData.empty())
        }.cachedIn(viewModelScope)

    fun selectTab(tab: LogTab) {
        _tab.value = tab
    }

    fun setScopeFilter(scope: LogScope?) {
        _scopeFilter.value = scope
    }
}
