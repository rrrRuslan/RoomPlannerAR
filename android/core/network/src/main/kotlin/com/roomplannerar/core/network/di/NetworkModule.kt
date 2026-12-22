package com.roomplannerar.core.network.di

import com.roomplannerar.core.network.ApiOrigin
import com.roomplannerar.core.network.BuildConfig
import com.roomplannerar.core.network.RetrofitFactory
import com.roomplannerar.core.network.launch.LaunchTransport
import com.roomplannerar.core.network.launch.OkHttpLaunchTransport
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            // No certificate pinning (ADR-010). No auth/refresh interceptors: the first release has no accounts.
            .apply {
                if (BuildConfig.DEBUG) {
                    // BASIC: method and URL only. Do not raise to HEADERS/BODY without redactHeader(...).
                    addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
                }
            }.build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient): Retrofit =
        RetrofitFactory.create(BuildConfig.API_BASE_URL, client)

    /** Launch documents: no HTTP cache (we keep the single copy), no redirects, no automatic retries (design.md). */
    @Provides
    @Singleton
    fun provideLaunchTransport(client: OkHttpClient): LaunchTransport =
        OkHttpLaunchTransport(launchClient(client), BuildConfig.API_BASE_URL)

    @Provides
    @Singleton
    fun provideApiOrigin(): ApiOrigin = ApiOrigin.of(BuildConfig.API_BASE_URL)

    private const val TIMEOUT_SECONDS = 30L
}

/** The client of the launch documents: no HTTP cache, no redirects, no automatic retries (design.md). */
internal fun launchClient(client: OkHttpClient): OkHttpClient =
    client
        .newBuilder()
        .cache(null)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()
