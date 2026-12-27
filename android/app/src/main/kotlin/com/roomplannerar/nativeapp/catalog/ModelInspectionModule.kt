package com.roomplannerar.nativeapp.catalog

import com.roomplannerar.core.ar.modelfile.ModelFileCheck
import com.roomplannerar.core.ar.modelfile.ModelFileChecker
import com.roomplannerar.core.data.catalog.ModelFileInspector
import com.roomplannerar.core.data.catalog.ModelInspection
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Gives the catalog of `core:data` the 3D check of `core:ar`, so that neither module depends on the other. */
@Module
@InstallIn(SingletonComponent::class)
internal object ModelInspectionModule {
    @Provides
    fun modelFileInspector(checker: ModelFileChecker): ModelFileInspector =
        ModelFileInspector { file ->
            when (checker.check(file)) {
                ModelFileCheck.READY -> ModelInspection.Ready
                ModelFileCheck.DAMAGED -> ModelInspection.Damaged
                ModelFileCheck.NOT_CHECKED -> ModelInspection.NotChecked
            }
        }
}
