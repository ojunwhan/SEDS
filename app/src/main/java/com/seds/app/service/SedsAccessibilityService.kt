package com.seds.app.service

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class SedsAccessibilityService : AccessibilityService() {

    // ✅ 1) 무조건 무시할 패키지들 (노이즈 주범)
    private val IGNORE_PACKAGES = setOf(
        "com.android.systemui",
        "com.android.settings",
        "com.google.android.apps.nexuslauncher",
        "com.android.launcher3",
        "com.google.android.inputmethod.latin", // Gboard
        "com.samsung.android.honeyboard"        // Samsung Keyboard (실기기 대비)
    )

    // ✅ 2) “관심 앱”만 통과 (여기에 은행앱 패키지를 넣는다)
    //    형님 폰/에뮬에서 실제 패키지명은 다를 수 있으니,
    //    일단 샘플 넣어두고, 로그로 확인되면 교체/추가하면 됨.
    private val TARGET_PACKAGES = mutableSetOf(
        // 예시 (환경마다 다름)
        "com.kbstar.kbbank",
        "com.shinhan.sbanking",
        "com.nh.smart",
        "com.wooribank.smart",
        "com.ibk.neobanking"
    )

    // ✅ 3) 이벤트 노이즈 컷: 필요한 타입만 통과
    private val ALLOWED_EVENT_TYPES = setOf(
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
        AccessibilityEvent.TYPE_VIEW_CLICKED,
        AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
        // TYPE_VIEW_SCROLLED(2048)는 지금 단계에서는 노이즈 폭발이라 제외
    )

    // ✅ 4) 로그 스팸 방지(스로틀)
    private var lastLogAtMs: Long = 0L
    private val LOG_THROTTLE_MS = 120L

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "SEDS Accessibility Service connected ✅")
        Toast.makeText(this, "SEDS 연결됨 ✅", Toast.LENGTH_SHORT).show()

        // 디버깅용: 현재 타겟 목록 찍어주기
        Log.i(TAG, "TARGET_PACKAGES=${TARGET_PACKAGES.joinToString(",")}")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        // 1) 이벤트 타입 필터
        val type = event.eventType
        if (!ALLOWED_EVENT_TYPES.contains(type)) return

        // 2) 패키지 추출
        val pkg = event.packageName?.toString() ?: return

        // 3) 노이즈 패키지 컷
        if (IGNORE_PACKAGES.contains(pkg)) return

        // 4) 타겟 앱만 통과 (핵심)
        if (!TARGET_PACKAGES.contains(pkg)) return

        // 5) 로그 스팸 방지
        val now = System.currentTimeMillis()
        if (now - lastLogAtMs < LOG_THROTTLE_MS) return
        lastLogAtMs = now

        // 6) 추가 정보
        val cls = event.className?.toString() ?: "null"
        val text = event.text?.joinToString(" ")?.take(80) ?: ""
        val desc = event.contentDescription?.toString()?.take(80) ?: ""

        Log.d(
            TAG,
            "TARGET eventType=$type pkg=$pkg class=$cls text='$text' desc='$desc'"
        )
    }

    override fun onInterrupt() {
        Log.w(TAG, "SEDS Accessibility Service interrupted ⚠️")
    }

    companion object {
        private const val TAG = "SEDS"
    }
}
