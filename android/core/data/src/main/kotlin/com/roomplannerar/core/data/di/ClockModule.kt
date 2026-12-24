package com.roomplannerar.core.data.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock

@Module
@InstallIn(SingletonComponent::class)
object ClockModule {
    /** Not a singleton: a clock keeps the time zone it was created with, so ask a `Provider` for a new one. */
    @Provides
    fun provideClock(): Clock = Clock.systemDefaultZone()
}
