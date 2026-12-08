package com.proxari.android.di

import android.content.Context
import androidx.room.Room
import com.proxari.android.core.ConfigManager
import com.proxari.android.data.local.db.AppDatabase
import com.proxari.android.data.remote.api.PublicIpApi
import com.proxari.android.data.remote.api.UpstreamHealthApi
import com.proxari.android.domain.repository.ConfigRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Url
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Hilt module for **concrete** singletons that are not bound via `Binds`: Room, coroutine-backed
 * [ConfigManager], and a shared [Retrofit] used for [PublicIpApi] and [UpstreamHealthApi].
 *
 * Installed in [SingletonComponent] so dependents share one process-wide graph.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    /**
     * SQLite database for logs, settings, and cached IP rows.
     *
     * @param context Application [Context] for the database path; must be the app singleton.
     * @return [AppDatabase] with destructive fallback on schema mismatch (suitable for this app’s
     * migration story; tighten for production if you ship versioned migrations).
     */
    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(context, AppDatabase::class.java, "proxy_logs.db")
            .fallbackToDestructiveMigration(true)
            .build()
    }

    /**
     * Bridges [ConfigRepository.config] into a synchronous [ConfigManager.get] plus push callbacks
     * for components that must rebuild clients when settings change.
     *
     * @param configRepo Source of truth for persisted app config.
     * @return Manager scoped to a long-lived [CoroutineScope] on [Dispatchers.IO].
     */
    @Provides
    @Singleton
    fun provideConfigManager(
        configRepo: ConfigRepository,
    ): ConfigManager {
        return ConfigManager(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            configFlow = configRepo.config,
        )
    }

    /**
     * Shared [Retrofit] with Gson and a placeholder base URL; each call passes a
     * full URL via [Url].
     *
     * **Note:** Connect/read timeouts here are fixed (not read from config). For config-driven
     * timeouts, introduce a dedicated factory or a wrapping [PublicIpApi] implementation.
     */
    @Provides
    @Singleton
    fun provideRetrofit(): Retrofit {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl("https://unused.invalid/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    /**
     * Retrofit-generated service for JSON public-IP endpoints (e.g. ipify).
     *
     * @param retrofit Parent client from [provideRetrofit].
     */
    @Provides
    @Singleton
    fun providePublicIpApi(retrofit: Retrofit): PublicIpApi =
        retrofit.create(PublicIpApi::class.java)

    /**
     * Retrofit-generated service for upstream health `GET`s; bodies are read as [ResponseBody].
     *
     * @param retrofit Same instance as [providePublicIpApi] for simplicity.
     */
    @Provides
    @Singleton
    fun provideUpstreamHealthApi(retrofit: Retrofit): UpstreamHealthApi =
        retrofit.create(UpstreamHealthApi::class.java)
}
