package com.seds.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.seds.app.InterlockActivity

class SedsAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "SEDS"
        private var lastBlockAt = 0L

        // 🏦 은행 패키지
        private val BANK_PACKAGES = setOf(
            "com.wooribank.smart",
            "com.wooribank.smart.npib",  // ← 추가!
            "com.kbstar.kbbank",
            "com.shinhan.sbanking",
            "com.nh.smart",
            "com.ibk.neobanking"
        )

        // 🚨 위험 키워드
        private val DANGER_KEYWORDS = setOf(
            "송금", "이체", "전송", "보내기", "출금",
            "transfer", "send", "withdraw"
        )

        // ⚠️ 확인 키워드
        private val CONFIRM_KEYWORDS = setOf(
            "확인", "다음", "계속", "동의", "승인",
            "confirm", "next", "agree", "approve", "ok"
        )
    }

    private var isInDangerousScreen = false

    override fun onServiceConnected() {
        super.onServiceConnected()

        val info = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPES_ALL_MASK
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            notificationTimeout = 0
            flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                    AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        }
        serviceInfo = info

        Log.i(TAG, "🚀 SEDS v0.4 - Enhanced Debug ✅")
        Toast.makeText(this, "SEDS v0.4 활성화 ✅", Toast.LENGTH_LONG).show()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkg = event.packageName?.toString() ?: return
        val type = event.eventType

        // 우리은행인지 체크
        val isWoori = pkg.contains("wooribank", ignoreCase = true)

        if (isWoori) {
            Log.w(TAG, "🏦 우리은행 이벤트! pkg=$pkg type=$type")
        }

        // 은행앱이 아니면 무시
        if (!BANK_PACKAGES.any { pkg.contains(it) }) {
            return
        }

        Log.i(TAG, "✅ 은행앱 감지! pkg=$pkg")

        // 화면 변경 시 스캔
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            Log.i(TAG, "🔍 화면 스캔 시작...")
            scanScreen()
        }
    }

    private fun scanScreen() {
        val root = rootInActiveWindow

        if (root == null) {
            Log.e(TAG, "❌ rootInActiveWindow is null!")
            return
        }

        Log.i(TAG, "📱 Root node: ${root.className}")

        val dangerousButtons = mutableListOf<String>()
        val confirmButtons = mutableListOf<String>()

        scanNode(root, dangerousButtons, confirmButtons, 0)
        root.recycle()

        Log.i(TAG, "🔍 스캔 결과: 위험=${dangerousButtons.size}, 확인=${confirmButtons.size}")

        if (dangerousButtons.isNotEmpty()) {
            isInDangerousScreen = true
            Log.w(TAG, "🚨 위험 화면! 버튼: ${dangerousButtons.take(3).joinToString()}")
        }

        if (isInDangerousScreen && confirmButtons.isNotEmpty()) {
            Log.e(TAG, "🚨🚨🚨 차단 발동!")
            blockNow(confirmButtons.first())
            isInDangerousScreen = false
        }
    }

    private fun scanNode(
        node: AccessibilityNodeInfo,
        dangerButtons: MutableList<String>,
        confirmButtons: MutableList<String>,
        depth: Int
    ) {
        // 깊이 제한 (성능)
        if (depth > 20) return

        val text = extractText(node).lowercase()

        if (text.isNotEmpty() && depth < 5) {
            Log.d(TAG, "  ${"  ".repeat(depth)}↳ $text (clickable=${node.isClickable})")
        }

        if (node.isClickable && text.isNotEmpty()) {
            if (DANGER_KEYWORDS.any { text.contains(it) }) {
                dangerButtons.add(text)
                Log.w(TAG, "⚠️ 위험 버튼 발견: $text")
            }

            if (CONFIRM_KEYWORDS.any { text.contains(it) }) {
                confirmButtons.add(text)
                Log.i(TAG, "ℹ️ 확인 버튼 발견: $text")
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            scanNode(child, dangerButtons, confirmButtons, depth + 1)
            child.recycle()
        }
    }

    private fun extractText(node: AccessibilityNodeInfo): String {
        val parts = mutableListOf<String>()
        node.text?.let { parts.add(it.toString()) }
        node.contentDescription?.let { parts.add(it.toString()) }
        return parts.joinToString(" ")
    }

    private fun blockNow(buttonText: String) {
        val now = System.currentTimeMillis()
        if (now - lastBlockAt < 2000) return
        lastBlockAt = now

        Log.e(TAG, "🔴🔴🔴 차단 실행! 버튼: $buttonText")

        val intent = Intent(this, InterlockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("BUTTON_TEXT", buttonText)
        }
        startActivity(intent)

        performGlobalAction(GLOBAL_ACTION_BACK)

        Toast.makeText(this, "🚨 위험 버튼 차단!", Toast.LENGTH_LONG).show()
    }

    override fun onInterrupt() {
        Log.w(TAG, "⚠️ Service interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.w(TAG, "🧨 SEDS destroyed")
    }
}