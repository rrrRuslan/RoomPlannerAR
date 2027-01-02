package com.roomplannerar.feature.arsession.editor

import android.content.Context
import com.roomplannerar.core.data.flags.FileFlag
import com.roomplannerar.core.data.flags.LocalFlag
import com.roomplannerar.core.data.launch.IoDispatcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File

/** The tips of the editor (`onboarding`): one set without a model in hand, one with it. */
enum class EditorTipSet { BASICS, EDITING }

/** The tip number [step], from 0, of [set]. */
data class EditorTip(
    val set: EditorTipSet,
    val step: Int,
) {
    val isLast get() = step == TIPS_IN_A_SET - 1
}

internal const val TIPS_IN_A_SET = 3

/** Which sets were finished with "Start" on this installation. */
class EditorTipsStore(
    private val basics: LocalFlag,
    private val editing: LocalFlag,
    private val io: CoroutineDispatcher,
) {
    suspend fun done(): Set<EditorTipSet> =
        withContext(io) { EditorTipSet.entries.filter { flag(it).isSet() }.toSet() }

    /** A mark that cannot be written is not reported: the set comes again next time. */
    suspend fun complete(set: EditorTipSet) = withContext(io) { flag(set).set(true) }

    private fun flag(set: EditorTipSet) = if (set == EditorTipSet.BASICS) basics else editing
}

@Module
@InstallIn(SingletonComponent::class)
internal object EditorTipsModule {
    @Provides
    fun editorTipsStore(
        @ApplicationContext context: Context,
        @IoDispatcher io: CoroutineDispatcher,
    ): EditorTipsStore {
        fun mark(name: String) = FileFlag(File(context.noBackupFilesDir, "ar-editor/$name"))
        return EditorTipsStore(mark("basic-tips-done"), mark("editing-tips-done"), io)
    }
}
