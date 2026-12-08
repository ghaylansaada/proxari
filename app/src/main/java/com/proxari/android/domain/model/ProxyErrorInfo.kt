package com.proxari.android.domain.model

/**
 * Structured error surfaced to the UI so operators can see what failed and dismiss stale alerts when
 * the underlying [ProxyErrorCategory] clears.
 *
 * @property category Stable bucket used for filtering and recovery heuristics.
 * @property message End-user or operator readable explanation.
 * @property timestamp Epoch millis when the error was recorded.
 */
data class ProxyErrorInfo(
    val category: ProxyErrorCategory,
    val message: String,
    val timestamp: Long = System.currentTimeMillis())