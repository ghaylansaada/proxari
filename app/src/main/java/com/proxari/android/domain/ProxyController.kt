package com.proxari.android.domain

/**
 * UI-facing control surface for the proxy foreground service.
 * Implemented in the platform layer so presentation never starts intents directly.
 */
interface ProxyController {
    fun start()
    fun stop()
    fun rotateIp()
}
