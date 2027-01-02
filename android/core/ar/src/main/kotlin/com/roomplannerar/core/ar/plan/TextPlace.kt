package com.roomplannerar.core.ar.plan

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A turned rectangle of a text, in pixels; [angle] in degrees. */
internal class TextPlace(
    val center: Offset,
    val angle: Float,
    val width: Float,
    val height: Float,
) {
    private val along = (angle * PI / HALF_TURN).let { Offset(cos(it).toFloat(), sin(it).toFloat()) } * (width / 2)
    private val across = Offset(-along.y, along.x) * (height / width)

    /** They do not overlap when a line along a side of one of them goes between them. */
    fun overlaps(other: TextPlace): Boolean =
        listOf(along, across, other.along, other.across).none { axis ->
            abs((other.center - center).dot(axis)) >= reach(axis) + other.reach(axis)
        }

    private fun reach(axis: Offset) = abs(along.dot(axis)) + abs(across.dot(axis))
}

private fun Offset.dot(other: Offset) = x * other.x + y * other.y

private const val HALF_TURN = 180
