package com.seds.app.core

import android.view.accessibility.AccessibilityEvent

object RiskSignalMapper {

    fun fromEvent(event: AccessibilityEvent): RiskSignal {
        val src = event.source
        return RiskSignal(
            pkg = event.packageName?.toString() ?: "unknown",
            eventType = event.eventType,
            isPassword = event.isPassword,
            viewId = src?.viewIdResourceName,
            inputType = src?.inputType,
            textHint = event.text?.joinToString(" "),
            timestamp = System.currentTimeMillis()
        )
    }
}
