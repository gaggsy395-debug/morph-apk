package com.example.core.utilities

import android.view.HapticFeedbackConstants
import android.view.View

object HapticHelper {
    enum class HapticEvent {
        SNAP,
        PRIMARY_ACTION,
        SECONDARY_ACTION,
        TOGGLE
    }

    fun perform(
        view: View,
        enabled: Boolean,
        intensity: Float,
        event: HapticEvent
    ) {
        if (!enabled || intensity <= 0.05f) return
        val constant = when (event) {
            HapticEvent.SNAP -> if (intensity > 0.6f) {
                HapticFeedbackConstants.CLOCK_TICK
            } else {
                HapticFeedbackConstants.TEXT_HANDLE_MOVE
            }
            HapticEvent.PRIMARY_ACTION -> if (intensity > 0.55f) {
                HapticFeedbackConstants.KEYBOARD_TAP
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
            HapticEvent.SECONDARY_ACTION, HapticEvent.TOGGLE -> HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(constant)
    }
}
