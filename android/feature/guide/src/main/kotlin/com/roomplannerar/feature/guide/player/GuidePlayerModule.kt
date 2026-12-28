package com.roomplannerar.feature.guide.player

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ViewModelComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.OkHttpClient
import kotlin.time.TimeSource

@Module
@InstallIn(ViewModelComponent::class)
internal object GuidePlayerModule {
    @Provides
    fun videoPlayerFactory(
        @ApplicationContext context: Context,
        client: OkHttpClient,
    ): VideoPlayerFactory = VideoPlayerFactory { Media3VideoPlayer(context, guideDataSource(client)) }

    @Provides
    fun timeSource(): TimeSource = TimeSource.Monotonic
}
