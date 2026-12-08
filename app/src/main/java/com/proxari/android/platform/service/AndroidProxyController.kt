package com.proxari.android.platform.service

import android.content.Context
import com.proxari.android.domain.ProxyController
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidProxyController @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ProxyController {
    override fun start() = ProxyForegroundService.start(context)
    override fun stop() = ProxyForegroundService.stop(context)
    override fun rotateIp() = ProxyForegroundService.rotateIp(context)
}
