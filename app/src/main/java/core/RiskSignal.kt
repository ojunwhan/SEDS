package com.seds.app.core

data class RiskSignal(
    val pkg: String,
    val eventType: Int,
    val isPassword: Boolean,
    val viewId: String?,
    val inputType: Int?,
    val textHint: String?,
    val timestamp: Long
)
