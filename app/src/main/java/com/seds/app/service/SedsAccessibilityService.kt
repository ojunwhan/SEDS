package com.seds.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class SedsAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "SEDS"
        private var lastToastAt = 0L
        private fun canToast(now: Long) = (now - lastToastAt) > 1200
    }

    override fun onServiceConnected() {
        super.onServiceConnected()

        // 🔧 삼성 One UI / XML 무시 케이스 대비: serviceInfo 강제 주입
        val info = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPES_ALL_MASK
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            notificationTimeout = 0

            flags =
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                        AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                        AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        }
        serviceInfo = info

        // ✅ 서비스 연결 확인
        Log.i(TAG, "🚀 SEDS Accessibility Service connected ✅")
        Log.i(TAG, "🚀 Applied ServiceInfo = $serviceInfo")

        Toast.makeText(
            this,
            "SEDS 접근성 서비스 연결됨 ✅",
            Toast.LENGTH_LONG
        ).show()

        // 🔍 OS가 실제로 접근성 서비스를 '켜졌다고' 인식하는지 확인
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )

        val accessibilityEnabled = Settings.Secure.getInt(
            contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0
        )

        Log.i(TAG, "🔍 ACCESSIBILITY_ENABLED = $accessibilityEnabled")
        Log.i(TAG, "🔍 ENABLED_ACCESSIBILITY_SERVICES = $enabledServices")

        if (enabledServices == null || !enabledServices.contains(packageName)) {
            Log.e(TAG, "❌ SEDS service NOT found in ENABLED_ACCESSIBILITY_SERVICES")
        } else {
            Log.i(TAG, "✅ SEDS service confirmed in ENABLED_ACCESSIBILITY_SERVICES")
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkg = event.packageName?.toString() ?: "null"
        val cls = event.className?.toString() ?: "null"
        val type = event.eventType

        // 🔴 이벤트 수신 여부 핵심 로그
        Log.i(TAG, "📡 event type=$type pkg=$pkg cls=$cls")

        // 토스트는 과도 방지
        val now = System.currentTimeMillis()
        if (canToast(now)) {
            lastToastAt = now
            Toast.makeText(
                this,
                "SEDS 감지: $pkg",
                Toast.LENGTH_SHORT
            ).show()
        }

        // 🏦 우리은행 전용 강조 로그
        if (
            pkg.contains("woori", ignoreCase = true) ||
            pkg.contains("bank", ignoreCase = true)
        ) {
            Log.i(TAG, "🏦 WOORI EVENT HIT ✅ pkg=$pkg cls=$cls type=$type")
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "⚠️ onInterrupt() called")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.w(TAG, "🧨 SEDS Accessibility Service destroyed")
    }
}