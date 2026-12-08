package com.proxari.android.presentation.feature.config

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proxari.android.domain.model.AppConfig
import com.proxari.android.domain.repository.ConfigRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ConfigViewModel @Inject constructor(
    private val configRepo: ConfigRepository,
) : ViewModel() {

    private val _draft = MutableStateFlow(AppConfig())
    val draft = _draft.asStateFlow()

    init {
        viewModelScope.launch {
            _draft.value = configRepo.config.first()
        }
    }

    fun update(config: AppConfig) {
        _draft.value = config
    }

    fun save() {
        viewModelScope.launch { configRepo.save(_draft.value) }
    }

    fun reset() {
        viewModelScope.launch { _draft.value = configRepo.config.first() }
    }
}
