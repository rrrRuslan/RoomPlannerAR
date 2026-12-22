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

/** Starts the link; false when nothing can handle it or the system refuses it. */
internal fun openStoreLink(
    context: Context,
    url: String,
): Boolean =
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (
        @Suppress("SwallowedException") failure: ActivityNotFoundException,
    ) {
        false
    } catch (
        @Suppress("SwallowedException") failure: SecurityException,
    ) {
        // For example a link whose handler is not exported to this app.
        false
    }

@Module
@InstallIn(SingletonComponent::class)
internal object StoreOpenerModule {
    @Provides
    fun provideStoreOpener(
        @ApplicationContext context: Context,
    ): StoreOpener = StoreOpener { url -> openStoreLink(context, url) }
}
