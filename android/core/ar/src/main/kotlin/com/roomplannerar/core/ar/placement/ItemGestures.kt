package com.roomplannerar.core.ar.placement

/** Touches of the AR view. The start of a gesture returns false when it does not touch an item that may react. */
internal interface ItemGestures {
    fun onLongPress(at: ViewPoint): Boolean

    /** [down] is where the finger has touched the screen, [at] is where it is now. */
    fun onMoveStart(
        down: ViewPoint,
        at: ViewPoint,
    ): Boolean

    fun onMove(at: ViewPoint)

    fun onMoveEnd()

    /** [points] of the fingers. */
    fun onTurnStart(points: List<ViewPoint>): Boolean

    /** Since the last call, as the user sees the fingers turn. */
    fun onTurn(clockwiseDegrees: Double)

    fun onTurnEnd()
}
