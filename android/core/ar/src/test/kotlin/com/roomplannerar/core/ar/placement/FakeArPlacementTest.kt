package com.roomplannerar.core.ar.placement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The screens are tested with the fake, so its modes have to change like the real ones. */
class FakeArPlacementTest {
    private val chair = ArModel("chair", File("chair.glb"), PlacementSurface.FLOOR)
    private val placement = FakeArPlacement()
    private val mode get() = placement.state.value.mode

    @Test
    fun arPlacement_confirmPlacement_fakeFollowsTheRealModes() {
        placement.add(chair)
        assertEquals(ArPlacementMode.Loading(chair), mode)
        placement.finishLoading()
        assertFalse(placement.confirm())
        placement.aim(ReticleState.READY)
        assertTrue(placement.confirm())
        assertEquals(ArPlacementMode.Idle, mode)

        placement.select(itemId = 1)
        assertEquals(ArPlacementMode.Selected(1), mode)
        placement.done()
        placement.select(itemId = 1)
        placement.delete()
        assertEquals(ArPlacementState(), placement.state.value)

        placement.add(chair)
        placement.failLoading()
        placement.add(chair)
        placement.cancel()
        assertEquals(ArPlacementState(), placement.state.value)
        assertEquals(
            listOf("add", "confirm", "confirm", "done", "delete", "add", "add", "cancel"),
            placement.commands,
        )
    }
}
