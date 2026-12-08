package com.proxari.android.di

import com.proxari.android.data.local.dao.AppConfigDao
import com.proxari.android.data.local.db.AppDatabase
import com.proxari.android.data.remote.api.PublicIpApi
import com.proxari.android.data.remote.api.UpstreamHealthApi
import com.proxari.android.data.repository.ConfigRepositoryImpl
import com.proxari.android.data.repository.IpRepositoryImpl
import com.proxari.android.data.repository.LogRepositoryImpl
import com.proxari.android.data.repository.ShellRepositoryImpl
import com.proxari.android.data.repository.UpstreamHealthRepositoryImpl
import com.proxari.android.domain.ProxyController
import com.proxari.android.domain.repository.ConfigRepository
import com.proxari.android.domain.repository.IpRepository
import com.proxari.android.domain.repository.LogRepository
import com.proxari.android.domain.repository.ShellRepository
import com.proxari.android.domain.repository.UpstreamHealthRepository
import com.proxari.android.platform.service.AndroidProxyController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module that maps each **domain repository interface** to its **`data` layer** implementation.
 *
 * Prefer `abstract` `@Binds` methods (compile-time, zero runtime overhead) over `@Provides` when the
 * binding is a simple subtype relationship. [PublicIpApi] and [UpstreamHealthApi] are provided in
 * [AppModule] instead.
 *
 * Installed in [SingletonComponent] to match application lifetime.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class BindModule {

    /**
     * @param impl Room- and Retrofit-backed implementation injected by Hilt.
     */
    @Binds
    @Singleton
    abstract fun bindIpRepository(impl: IpRepositoryImpl): IpRepository

    /**
     * @param impl [AppDatabase] + [AppConfigDao] implementation.
     */
    @Binds
    @Singleton
    abstract fun bindConfigRepository(impl: ConfigRepositoryImpl): ConfigRepository

    /**
     * @param impl Paging-aware log persistence with retention pruning.
     */
    @Binds
    @Singleton
    abstract fun bindLogRepository(impl: LogRepositoryImpl): LogRepository

    /**
     * @param impl Maps [com.proxari.android.data.remote.api.UpstreamHealthApi] to domain health state.
     */
    @Binds
    @Singleton
    abstract fun bindUpstreamHealthRepository(impl: UpstreamHealthRepositoryImpl): UpstreamHealthRepository

    /**
     * @param impl TCP bridge to the device shell agent for mobile-data toggles.
     */
    @Binds
    @Singleton
    abstract fun bindShellRepository(impl: ShellRepositoryImpl): ShellRepository

    @Binds
    @Singleton
    abstract fun bindProxyController(impl: AndroidProxyController): ProxyController
}
