package com.roomplannerar.feature.roomscan

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.roomplannerar.core.ar.model.FloorPoint
import com.roomplannerar.core.ar.model.Opening
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModel
import com.roomplannerar.core.ar.model.ScanMode
import com.roomplannerar.core.ar.model.Wall
import com.roomplannerar.core.ar.scan.CornerReticle
import com.roomplannerar.core.ar.scan.HeightProblem
import com.roomplannerar.core.ar.scan.LengthUnits
import com.roomplannerar.core.ar.scan.OpeningProblem
import com.roomplannerar.core.ar.scan.RoomScanState
import com.roomplannerar.core.ar.scan.ScanHint
import com.roomplannerar.core.ar.scan.ScanOpening
import com.roomplannerar.core.ar.scan.ScanStep
import com.roomplannerar.core.ar.scan.WallHeight
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.format.DeviceFormats
import java.time.ZoneId

/** Screens with a small room, for the previews and the tests. */
@Suppress("MagicNumber") // Sizes of the room.
internal object SampleScans {
    val metric = DeviceLengths(LengthUnits.METRIC, DeviceFormats("UA", is24Hour = true, ZoneId.of("UTC")))
    val imperial = DeviceLengths(LengthUnits.IMPERIAL, DeviceFormats("US", is24Hour = false, ZoneId.of("UTC")))

    private const val DOOR_ID = "00000000-0000-4000-8000-0000000000d1"
    private val lengths = listOf(4.2, 3.45, 2.0, 1.2, 2.2, 2.25)

    val door = ScanOpening(DOOR_ID, 0, OpeningType.DOOR, offsetMeters = 1.0, widthMeters = 0.9, heightMeters = 2.1)

    fun corners(
        count: Int,
        reticle: CornerReticle = CornerReticle.READY,
    ) = RoomScanState.Scanning(
        step = ScanStep.Corners(reticle),
        cornerCount = count,
        wallLengthsMeters = lengths.take((count - 1).coerceAtLeast(0)),
    )

    val outline =
        RoomScanState.Scanning(
            step = ScanStep.Outline,
            cornerCount = lengths.size,
            wallLengthsMeters = lengths,
            openings = listOf(door),
        )

    fun scanning(
        scan: RoomScanState.Scanning,
        device: DeviceLengths = metric,
    ) = RoomScanUiState.Scanning(
        scan = scan,
        height = LengthInput.of(scan.wallHeight.meters ?: 0.0, device.units, device.formats),
    )

    fun sheet(
        device: DeviceLengths = metric,
        problem: OpeningProblem? = null,
    ): RoomScanUiState.Scanning {
        fun input(meters: Double) = LengthInput.of(meters, device.units, device.formats)
        return scanning(outline.copy(step = ScanStep.EditingOpening(door, isNew = false)), device).copy(
            opening =
                OpeningInput(
                    OpeningType.WINDOW,
                    isNew = false,
                    width = input(1.2),
                    height = input(1.4),
                    sill = input(0.9),
                    problem = problem,
                ),
        )
    }

    /** An L-shaped room with a door, a window and a passage. */
    val room: RoomModel =
        listOf(0.0 to 0.0, 4.2 to 0.0, 4.2 to 3.45, 2.2 to 3.45, 2.2 to 2.25, 0.0 to 2.25)
            .map { (x, z) -> FloorPoint(x, z) }
            .let { corners ->
                val walls =
                    corners.mapIndexed { index, corner ->
                        Wall("00000000-0000-4000-8000-00000000000$index", corner, corners[(index + 1) % 6], 2.5)
                    }
                RoomModel(
                    scanMode = ScanMode.GUIDED,
                    walls = walls,
                    openings =
                        listOf(
                            Opening(DOOR_ID, walls[0].id, OpeningType.DOOR, 1.0, 0.9, 2.1),
                            opening("d2", walls[1], OpeningType.WINDOW, 1.7, 1.4),
                            opening("d3", walls[4], OpeningType.OPENING, 1.1, 0.8),
                        ),
                )
            }

    private fun opening(
        id: String,
        wall: Wall,
        type: OpeningType,
        offset: Double,
        width: Double,
    ) = Opening("00000000-0000-4000-8000-0000000000$id", wall.id, type, offset, width, 1.4)
}

private class States : PreviewParameterProvider<RoomScanUiState> {
    override val values =
        SampleScans.run {
            sequenceOf(
                RoomScanUiState.Starting,
                RoomScanUiState.StartFailed,
                RoomScanUiState.Tips,
                scanning(corners(0, CornerReticle.NO_FLOOR)),
                scanning(corners(2)),
                scanning(corners(2).copy(hint = ScanHint.LOW_LIGHT)),
                scanning(corners(2)).copy(notice = ScanNotice(ScanNotice.Kind.THREE_CORNERS_NEEDED)),
                scanning(corners(4, CornerReticle.CLOSES_OUTLINE)),
                scanning(outline),
                scanning(outline.copy(wallHeight = WallHeight(null, HeightProblem.OUT_OF_RANGE))),
                scanning(outline).copy(isChoosingOpening = true),
                scanning(outline.copy(step = ScanStep.MarkingOpening(OpeningType.DOOR, isOnWall = true))),
                sheet(),
                scanning(corners(2)).copy(isDiscardAsked = true),
                RoomScanUiState.Interrupted,
                RoomScanUiState.Processing,
                RoomScanUiState.ProcessingFailed,
                RoomScanUiState.Preview(room),
                RoomScanUiState.Preview(room, isDiscardAsked = true),
                RoomScanUiState.Preview(room, naming = Naming()),
                RoomScanUiState.Preview(room, naming = Naming("ab", error = NameError.WRONG_LENGTH)),
                RoomScanUiState.Preview(room, naming = Naming("Kitchen", isSaving = true)),
                RoomScanUiState.Preview(room, naming = Naming("Kitchen", error = NameError.NOT_ENOUGH_STORAGE)),
            )
        }
}

@Preview
@Composable
private fun ScreenPreview(
    @PreviewParameter(States::class) state: RoomScanUiState,
) {
    val context = LocalContext.current
    RoomPlannerTheme { RoomScanScreen(state, LengthFormat(context, SampleScans.metric), onAction = {}) }
}
