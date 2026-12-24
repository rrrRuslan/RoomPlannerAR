package com.roomplannerar.feature.arsession

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.roomplannerar.core.ar.session.TrackingLimitedReason
import com.roomplannerar.core.ar.session.TrackingState

/** The one card in the middle of the camera picture (ar-session.md, 3). */
enum class ArCard(
    @StringRes val text: Int,
    /** Null for the animated instruction. */
    @DrawableRes val image: Int?,
    val picture: Picture = Picture.Icon,
) {
    MovePhone(R.string.ar_session_hint_move_phone, R.drawable.ar_move_phone),
    SlowDown(R.string.ar_session_hint_slow_down, R.drawable.ar_speed),
    TurnOnLights(R.string.ar_session_hint_low_light, R.drawable.ar_lightbulb),
    MoreDetail(R.string.ar_session_hint_low_features, R.drawable.ar_texture),
    StartPosition(R.string.ar_session_start_position, R.drawable.ar_center_point, Picture.Illustration),
    Instruction(R.string.ar_session_instruction, null, Picture.Illustration),
    LookAtScanned(R.string.ar_session_look_back, R.drawable.ar_reply),
    OfferRestart(R.string.ar_session_offer_restart, R.drawable.ar_hand),
    Success(R.string.ar_session_success, R.drawable.ar_success, Picture.Colored),
    SceneReady(R.string.ar_session_scene_ready, null, Picture.None),
}

/** How the picture of a card is drawn: icons and illustrations take the text colour. */
enum class Picture { Icon, Illustration, Colored, None }

/** The hint that goes instead of the card of a step, or null when tracking is established. */
fun TrackingState.hint(): ArCard? =
    when (this) {
        TrackingState.Tracking -> null
        TrackingState.NotTracking -> ArCard.MovePhone
        is TrackingState.Limited -> reason.hint()
    }

private fun TrackingLimitedReason.hint() =
    when (this) {
        TrackingLimitedReason.EXCESSIVE_MOTION -> ArCard.SlowDown
        TrackingLimitedReason.INSUFFICIENT_LIGHT -> ArCard.TurnOnLights
        TrackingLimitedReason.INSUFFICIENT_FEATURES -> ArCard.MoreDetail
        TrackingLimitedReason.INITIALIZING, TrackingLimitedReason.UNKNOWN -> ArCard.MovePhone
    }
