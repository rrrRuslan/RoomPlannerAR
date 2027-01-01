package com.roomplannerar.core.ar.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.ar.model.FloorPoint
import com.roomplannerar.core.ar.model.Opening
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModel
import com.roomplannerar.core.ar.model.RoomModelJson
import com.roomplannerar.core.ar.model.RoomObject
import com.roomplannerar.core.ar.model.RoomObjectCategory
import com.roomplannerar.core.ar.model.ScanMode
import com.roomplannerar.core.ar.model.Wall
import com.roomplannerar.core.ar.scan.rounded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.PI

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h480dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoomPlanTest {
    @get:Rule
    val compose = createComposeRule()

    private fun id(number: Int) = "00000000-0000-4000-8000-%012d".format(number)

    private fun room(
        corners: List<Pair<Double, Double>>,
        vararg openings: Opening,
    ): RoomModel {
        val points = corners.map { (x, z) -> FloorPoint(x, z) }
        val walls = points.mapIndexed { i, point -> Wall(id(i), point, points[(i + 1) % points.size], 2.5) }
        return RoomModel(ScanMode.GUIDED, walls, openings.toList())
    }

    private val square = listOf(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0, 0.0 to 3.0)

    private fun opening(
        number: Int,
        type: OpeningType,
        offset: Double,
        width: Double,
    ) = Opening(id(number), id(0), type, offset, width, 1.0)

    @Test
    fun roomScan_scanResultPreview_planHasGapsForOpenings() {
        val plan =
            RoomPlanGeometry(
                room(
                    square,
                    opening(10, OpeningType.DOOR, 1.0, 1.0),
                    opening(11, OpeningType.WINDOW, 2.5, 1.0),
                    opening(12, OpeningType.OPENING, 3.75, 0.5),
                ),
            )
        val parts = plan.solidWalls.filter { it.start.z == 0.0 && it.end.z == 0.0 }.map { it.start.x to it.end.x }

        assertEquals(listOf(0.0 to 0.5, 1.5 to 2.0, 3.0 to 3.5), parts)
        assertEquals(listOf(0.5 to 1.5), plan.doors.map { it.line.start.x to it.line.end.x })
        assertEquals(listOf(2.0 to 3.0), plan.windows.map { it.start.x to it.end.x })
    }

    @Test
    fun roomScan_scanResultPreview_doorsOpenIntoTheRoomInBothDirectionsOfTheWalk() {
        val walks = listOf(square, listOf(0.0 to 0.0, 0.0 to 3.0, 4.0 to 3.0, 4.0 to 0.0))
        val inward = walks.map { RoomPlanGeometry(room(it)).walls.first().inward }

        assertEquals(
            listOf(FloorPoint(-0.0, 1.0), FloorPoint(1.0, -0.0)).map { it.rounded() },
            inward.map { it.rounded() },
        )
    }

    @Test
    fun roomScan_scanResultPreview_objectsTurnCounterclockwise() {
        val bed = RoomObject(id(20), RoomObjectCategory.BED, FloorPoint(2.0, 2.0), PI / 2, 2.0, 1.0, 0.5)
        val model = RoomModel(ScanMode.AUTOMATIC, room(square).walls, objects = listOf(bed))

        // The width goes along X, so after a quarter it goes up the screen.
        assertEquals(
            listOf(FloorPoint(1.5, 3.0), FloorPoint(1.5, 1.0), FloorPoint(2.5, 1.0), FloorPoint(2.5, 3.0)),
            RoomPlanGeometry(model).objects.single().map { it.rounded() },
        )
    }

    @Test
    fun roomScan_scanResultPreview_lengthsDoNotOverlap() {
        val text = TextPlace(Offset(0f, 0f), 0f, 40f, 10f)

        assertTrue(text.overlaps(TextPlace(Offset(30f, 5f), 0f, 40f, 10f)))
        assertTrue(text.overlaps(TextPlace(Offset(0f, 20f), 90f, 40f, 10f)))
        assertFalse(text.overlaps(TextPlace(Offset(0f, 11f), 0f, 40f, 10f)))
        assertFalse(text.overlaps(TextPlace(Offset(30f, 20f), 90f, 40f, 10f)))
        // Their boxes would touch, the texts do not.
        assertFalse(text.overlaps(TextPlace(Offset(28f, 16f), -45f, 40f, 10f)))
    }

    @Test
    fun roomScan_scanResultPreview_planOfAGuidedScan() = snapshot("guided", example("android-guided-l-shape"))

    @Test
    fun roomScan_scanResultPreview_planOfAnAutomaticScan() =
        snapshot("automatic", example("ios-automatic-with-objects"))

    private fun example(name: String) =
        File("../../../contracts/examples/room-model/$name.json").inputStream().use(RoomModelJson::read)

    private fun snapshot(
        name: String,
        model: RoomModel,
    ) {
        val style =
            RoomPlanStyle(Color.Black, Color(0xFFD7D7DD), Color.Gray, TextStyle(color = Color.Black, fontSize = 12.sp))
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color.White)) {
                RoomPlan(model, style, { "%.2f m".format(it) }, Modifier.fillMaxSize().padding(24.dp))
            }
        }
        compose.onRoot().captureRoboImage("src/test/snapshots/room_plan_$name.png")
    }
}
