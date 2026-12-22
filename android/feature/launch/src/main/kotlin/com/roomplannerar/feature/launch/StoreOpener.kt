package com.roomplannerar.feature.launch

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

/** Opens a store link; false when nothing can handle it. */
internal fun interface StoreOpener {
    fun open(url: String): Boolean
}

@Module
@InstallIn(SingletonComponent::class)
internal object StoreOpenerModule {
    @Provides
    fun provideStoreOpener(
        @ApplicationContext context: Context,
    ): StoreOpener =
        StoreOpener { url ->
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (
                @Suppress("SwallowedException") failure: ActivityNotFoundException,
            ) {
                false
            }
        }
}
