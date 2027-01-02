package com.roomplannerar.core.ar.view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.ar.placement.ItemGestures
import com.roomplannerar.core.ar.placement.ViewPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ItemGesturesTest {
    @get:Rule
    val compose = createComposeRule()

    /** An item is in the left half of the view. */
    private val gestures =
        object : ItemGestures {
            val calls = mutableListOf<String>()
            var turn = 0.0
            var last = ViewPoint(0.0, 0.0)

            override fun onLongPress(at: ViewPoint) = start("select", at.x < 0)

            override fun onMoveStart(
                down: ViewPoint,
                at: ViewPoint,
            ) = start("move", down.x < 0)

            override fun onMove(at: ViewPoint) {
                last = at
            }

            override fun onMoveEnd() {
                calls += "moved"
            }

            override fun onTurnStart(points: List<ViewPoint>) = start("turn", points.any { it.x < 0 })

            override fun onTurn(clockwiseDegrees: Double) {
                turn += clockwiseDegrees
            }

            override fun onTurnEnd() {
                calls += "turned"
            }

            private fun start(
                name: String,
                isOnItem: Boolean,
            ): Boolean {
                calls += if (isOnItem) name else "miss"
                return isOnItem
            }
        }
    private var clicks = 0

    @Test
    fun arPlacement_selectAPlacedModel_longPressSelects() {
        touch { longClick(percentOffset(0.25f, 0.5f)) }
        assertEquals(listOf("select"), gestures.calls)

        touch { longClick(percentOffset(0.75f, 0.5f)) }
        assertEquals(listOf("select", "miss"), gestures.calls)
    }

    @Test
    fun arPlacement_moveAPlacedModel_oneFingerMoves() {
        touch {
            down(percentOffset(0.25f, 0.5f))
            moveTo(percentOffset(0.5f, 0.5f))
            moveTo(percentOffset(0.75f, 0.25f))
            up()
        }

        assertEquals(listOf("move", "moved"), gestures.calls)
        // Up is positive.
        assertEquals(0.5, gestures.last.x, 0.01)
        assertEquals(0.5, gestures.last.y, 0.01)
    }

    @Test
    fun arPlacement_rotateAPlacedModel_twoFingersTurnAndDoNotMove() {
        touch {
            down(0, percentOffset(0.2f, 0.5f))
            down(1, percentOffset(0.4f, 0.5f))
            // A quarter of a turn clockwise around the first finger, in steps.
            (1..90).forEach { degrees ->
                val angle = Math.toRadians(degrees.toDouble())
                val radius = width * 0.2f
                moveTo(
                    1,
                    percentOffset(0.2f, 0.5f) +
                        Offset((radius * Math.cos(angle)).toFloat(), (radius * Math.sin(angle)).toFloat()),
                )
            }
            up(1)
            moveTo(0, percentOffset(0.9f, 0.9f))
            up(0)
        }

        assertEquals(listOf("turn", "turned"), gestures.calls)
        // Without the first degrees, which could be a pinch: many here, where the fingers are close to each other.
        assertTrue("${gestures.turn}", gestures.turn in 45.0..89.0)
    }

    @Test
    fun arPlacement_rotateAPlacedModel_pinchDoesNotScale() {
        touch {
            down(0, percentOffset(0.2f, 0.5f))
            down(1, percentOffset(0.3f, 0.5f))
            listOf(0.4f, 0.6f, 0.8f).forEach { moveTo(1, percentOffset(it, 0.5f) + Offset(0f, it * 5)) }
            up(1)
            up(0)
        }

        assertEquals(0.0, gestures.turn, 0.0)
    }

    @Test
    fun arPlacement_rotateAPlacedModel_secondFingerEndsTheMove() {
        touch {
            down(0, percentOffset(0.2f, 0.5f))
            moveTo(0, percentOffset(0.4f, 0.5f))
            down(1, percentOffset(0.45f, 0.6f))
            up(1)
            up(0)
        }

        assertEquals(listOf("move", "moved", "turn", "turned"), gestures.calls)
    }

    @Test
    fun arPlacement_moveAPlacedModel_touchesOutsideTheModelsBelongToTheScreen() {
        touch { click(percentOffset(0.25f, 0.5f)) }
        assertTrue(gestures.calls.isEmpty())
        assertEquals(1, clicks)

        touch {
            down(percentOffset(0.75f, 0.5f))
            moveTo(percentOffset(0.25f, 0.5f))
            up()
        }
        assertEquals(listOf("miss"), gestures.calls)
    }

    private var isShown = false

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        if (!isShown) {
            compose.setContent {
                Box(Modifier.size(300.dp).testTag("screen").clickable { clicks++ }) {
                    Box(Modifier.size(300.dp).itemGestures(gestures))
                }
            }
        }
        isShown = true
        compose.onNodeWithTag("screen").performTouchInput(block)
        compose.waitForIdle()
    }
}
