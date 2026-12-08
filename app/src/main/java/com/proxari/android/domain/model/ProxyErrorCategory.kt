package com.proxari.android.domain.model

/** Coarse failure domain for [ProxyErrorInfo]; drives UI grouping and when to auto-clear banners. */
enum class ProxyErrorCategory {
    /** Cellular or validated internet path unavailable. */
    NETWORK,

    /** SSH session, reverse forward, or tunnel keepalive failed. */
    TUNNEL,

    /** Mobile data toggle or post-rotation IP verification failed. */
    IP_ROTATION,

    /** Local HTTP proxy or outbound forwarding error. */
    PROXY,

    /** Configured upstream health endpoint unhealthy or unreachable. */
    SERVER_HEALTH,

    /** Privileged command channel (shell agent) missing or errored. */
    SHELL,

    /** Invalid or incomplete user configuration. */
    CONFIG,

    /** Does not fit a specific bucket above. */
    GENERAL,
}