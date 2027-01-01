package com.roomplannerar.nativeapp

import android.Manifest
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import com.roomplannerar.core.ar.capability.ArServicesInstallResult
import com.roomplannerar.core.ar.capability.ArServicesInstaller
import com.roomplannerar.core.ar.capability.ArServicesState
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DepthSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import com.roomplannerar.core.ar.placement.ReticleState
import com.roomplannerar.core.ar.session.ArSessionFactory
import com.roomplannerar.core.ar.session.FakeArSession
import com.roomplannerar.core.ar.setup.SceneSetupState
import com.roomplannerar.core.data.catalog.CatalogModel
import com.roomplannerar.core.data.catalog.ModelFileSpec
import com.roomplannerar.core.data.catalog.Placement
import com.roomplannerar.core.data.catalog.ReadyModel
import com.roomplannerar.core.data.catalog.Surface
import com.roomplannerar.core.data.flags.LocalFlag
import com.roomplannerar.core.data.launch.BusyRegistry
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.feature.arentry.ArEntryViewModel
import com.roomplannerar.feature.arentry.CameraPermission
import com.roomplannerar.feature.arsession.ArSessionViewModel
import com.roomplannerar.feature.arsession.editor.EditorTipsStore
import com.roomplannerar.nativeapp.navigation.RoomPlannerNavHost
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ArNavigationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val sessions = mutableListOf<FakeArSession>()
    private val busy = BusyRegistry()

    private class Flag : LocalFlag {
        private var value = false

        override fun isSet() = value

        override fun set(value: Boolean) {
            this.value = value
        }
    }

    private fun entry() =
        ArEntryViewModel(
            DeviceCapabilityChecker {
                DeviceCapabilityProfile(ArSupport.SUPPORTED, ArServicesState.READY, DepthSupport.SUPPORTED)
            },
            ArServicesInstaller { ArServicesInstallResult.READY },
            CameraPermission(Flag(), Flag()),
            Flag(),
        )

    private fun session() =
        ArSessionViewModel(
            ArSessionFactory { FakeArSession().also { sessions += it } },
            busy,
            SavedStateHandle(),
            EditorTipsStore(Flag(), Flag(), Dispatchers.Unconfined),
        ) {}

    @Before
    fun show() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.CAMERA)
        composeRule.setContent {
            RoomPlannerTheme {
                RoomPlannerNavHost(
                    arEntry = { viewModel { entry() } },
                    arSession = { viewModel { session() } },
                    catalog = { target, close ->
                        TextButton(onClick = {
                            target.insert(chair())
                            close()
                        }) { Text(CHOOSE_CHAIR) }
                    },
                    guide = { Text(GUIDE) },
                    gallery = { _, create, _, _, openGuide ->
                        Column {
                            TextButton(onClick = openGuide) { Text(OPEN_GUIDE) }
                            TextButton(onClick = { create(GalleryItemKind.Design) }) { Text(NEW_DESIGN) }
                            TextButton(onClick = { create(GalleryItemKind.Scan) }) { Text(NEW_SCAN) }
                        }
                    },
                )
            }
        }
    }

    /** The AR screen has a spinner that never stops, so the clock is moved by hand. */
    private fun press(text: String) {
        composeRule.onNodeWithText(text).performClick()
        settle()
    }

    private fun back() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    /** The entry steps go between the main looper and the composition, then the transition runs. */
    private fun settle() {
        composeRule.mainClock.autoAdvance = false
        repeat(ROUNDS) {
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(ROUND_MILLIS)
        }
        composeRule.waitForIdle()
    }

    @Test
    fun userGuide_guideEntryOnTheMainScreen_openTheGuideAndAndroidBackFromTheMenu() {
        press(OPEN_GUIDE)
        composeRule.onNodeWithText(GUIDE).assertExists()
        composeRule.onNodeWithText(OPEN_GUIDE).assertDoesNotExist()

        back()

        composeRule.onNodeWithText(OPEN_GUIDE).assertExists()
    }

    @Test
    fun arSessionSetup_newDesignOpensTheArSession_afterTheEntryChecks() {
        press(NEW_DESIGN)

        composeRule.onNodeWithText("Starting").assertExists()
        composeRule.onNodeWithText(NEW_DESIGN).assertDoesNotExist()
        assertEquals(1, sessions.size)
    }

    @Test
    fun arSessionSetup_exitBeforeTheSessionIsReady_exitClosesAndTheNextEntryIsNew() {
        press(NEW_DESIGN)
        press("Cancel")

        composeRule.onNodeWithText("Starting").assertDoesNotExist()
        assertEquals(true, sessions.single().isClosed)
        assertFalse(busy.isBusy.value)

        press(NEW_DESIGN)
        assertEquals(2, sessions.size)
        assertFalse(sessions.last().isClosed)

        back()
        composeRule.onNodeWithText(NEW_DESIGN).assertExists()
        assertEquals(true, sessions.last().isClosed)
    }

    private fun chair() =
        ReadyModel(
            CatalogModel(
                id = "chair",
                name = "Oslo chair",
                version = 1,
                categoryId = "chairs",
                tagIds = emptySet(),
                previewUrl = null,
                placement = Placement(Surface.Floor, canHoldItems = false, canBePlacedOnItem = false),
                file = ModelFileSpec("https://example.com/chair.glb", 1, "0"),
            ),
            version = 1,
            file = File("chair.glb"),
        )

    private fun openEditor(): FakeArSession {
        press(NEW_DESIGN)
        val session = sessions.single()
        composeRule.runOnUiThread { session.emit(SceneSetupState.ReadyForPlacement) }
        settle()
        return session
    }

    private fun tap(description: String) {
        composeRule.onNodeWithContentDescription(description).performClick()
        settle()
    }

    @Test
    fun modelCatalog_catalogEntryAndExit_addAModelFromTheEditorAndPlaceIt() {
        val session = openEditor()
        tap("Add item")

        press(CHOOSE_CHAIR)
        composeRule.runOnUiThread {
            session.placement.finishLoading()
            session.placement.aim(ReticleState.READY)
        }
        settle()
        tap("Place item")

        assertEquals(
            listOf("chair"),
            session.placement.state.value.items
                .map { it.model.id },
        )
        assertEquals(1, sessions.size)
        assertFalse(session.isClosed)

        press("Cancel")
        press("Discard")
        composeRule.onNodeWithText(NEW_DESIGN).assertExists()
        assertEquals(true, session.isClosed)
        assertFalse(busy.isBusy.value)
    }

    @Test
    fun modelCatalog_catalogEntryAndExit_leaveTheCatalogWithoutSelection() {
        val session = openEditor()
        tap("Add item")

        back()

        composeRule.onNodeWithText(CHOOSE_CHAIR).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Add item").assertExists()
        assertEquals(emptyList<String>(), session.placement.commands)
    }

    @Test
    fun arSessionSetup_newDesignOpensTheArSession_newScanStaysOnTheStub() {
        press(NEW_SCAN)

        composeRule.onNodeWithText("Starting").assertDoesNotExist()
        assertEquals(0, sessions.size)
    }

    private companion object {
        const val OPEN_GUIDE = "Guide button"
        const val GUIDE = "Guide screen"
        const val NEW_DESIGN = "new design"
        const val NEW_SCAN = "new scan"
        const val CHOOSE_CHAIR = "Choose the chair"
        const val ROUNDS = 10
        const val ROUND_MILLIS = 200L
    }
}
