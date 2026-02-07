package com.seds.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.content.IntentFilter
import android.telephony.TelephonyManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.seds.app.InterlockActivity
import com.seds.app.core.PhoneStateReceiver
import com.seds.app.core.RiskScoreEngine

class SedsAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "SEDS"
        private var lastBlockAt = 0L

        private val BANK_PACKAGES = setOf(
            "com.wooribank.smart",
            "com.wooribank.smart.npib",
            "com.kbstar.kbbank",
            "com.shinhan.sbanking",
            "com.nh.smart",
            "com.ibk.neobanking"
        )

        private val TRANSFER_KEYWORDS = setOf(
            "이체",      // 메인 키워드
            "계좌이체",
            "타행이체",
            "빠른이체",
            "간편이체",
            "송금",
            "출금",
            "보내기",
            "transfer",
            "send"
        )

        private val CONFIRM_KEYWORDS = setOf(
            "확인", "다음", "동의", "승인", "이체하기",
            "confirm", "next", "ok"
        )
    }

    private var phoneStateReceiver: PhoneStateReceiver? = null
    private var currentBankPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()

        val info = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPES_ALL_MASK
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            notificationTimeout = 0
            flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        serviceInfo = info

        // 📞 통화 상태 수신자 등록
        phoneStateReceiver = PhoneStateReceiver()
        val filter = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        registerReceiver(phoneStateReceiver, filter)

        Log.i(TAG, "🚀 SEDS v1.0 - Decision Interlock Active ✅")
        Toast.makeText(this, "SEDS 의사결정 인터락 활성화", Toast.LENGTH_LONG).show()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkg = event.packageName?.toString() ?: return
// 🔴 모든 이벤트 로그 (디버그용)
        Log.d(TAG, "📱 이벤트: pkg=$pkg type=${event.eventType}")
        // 은행앱 체크
        val isBankApp = BANK_PACKAGES.any { pkg.contains(it) }

        if (isBankApp) {
            currentBankPackage = pkg
            RiskScoreEngine.setBankAppState(true)

            // 화면 변경 시 스캔
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
                scanForRisk()
            }
        } else {
            // 은행앱 벗어남
            if (currentBankPackage != null) {
                RiskScoreEngine.setBankAppState(false)
                RiskScoreEngine.setTransferScreenState(false)
                currentBankPackage = null
            }
        }
    }

    /**
     * 위험 스캔
     */
    private fun scanForRisk() {
        val root = rootInActiveWindow ?: return

        val transferKeywords = mutableListOf<String>()
        val confirmButtons = mutableListOf<String>()
        val inputFields = mutableListOf<String>()

        scanNode(root, transferKeywords, confirmButtons, inputFields, 0)
        root.recycle()

        // 🔥 "이체" 키워드만 있어도 위험!
        val isTransferScreen = transferKeywords.isNotEmpty()
        RiskScoreEngine.setTransferScreenState(isTransferScreen)

        val state = RiskScoreEngine.getCurrentState()
        val score = RiskScoreEngine.getCurrentScore()

        Log.i(TAG, "🔍 이체키워드: ${transferKeywords.size}, 확인버튼: ${confirmButtons.size}, 입력: ${inputFields.size}")

        when (state) {
            RiskScoreEngine.RiskState.S0_NORMAL -> {
                // 정상
            }

            RiskScoreEngine.RiskState.S1_MONITORING -> {
                showToast("⚠️ 이체 화면 진입!")
            }

            RiskScoreEngine.RiskState.S2_SUSPICIOUS -> {
                showToast("🚨 위험! 이체 진행 중")
                // S2에서도 확인 버튼 있으면 차단
                if (confirmButtons.isNotEmpty()) {
                    blockNow("이체 확인")
                }
            }

            RiskScoreEngine.RiskState.S3_CRITICAL -> {
                if (confirmButtons.isNotEmpty()) {
                    blockNow("이체 확인")
                }
            }
        }
    }

    private fun scanNode(
        node: AccessibilityNodeInfo,
        transferKeywords: MutableList<String>,
        confirmButtons: MutableList<String>,
        inputFields: MutableList<String>,
        depth: Int
    ) {
        if (depth > 15) return

        val text = extractText(node).lowercase()
        val className = node.className?.toString() ?: ""

        // 입력 필드 감지
        if (className.contains("EditText") ||
            text.contains("계좌") ||
            text.contains("금액")) {
            inputFields.add(text.take(20))
        }

        if (node.isClickable && text.isNotEmpty()) {
            // 송금 키워드
            if (TRANSFER_KEYWORDS.any { text.contains(it) }) {
                transferKeywords.add(text)
            }

            // 확인 버튼
            if (CONFIRM_KEYWORDS.any { text.contains(it) }) {
                confirmButtons.add(text)
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            scanNode(child, transferKeywords, confirmButtons, inputFields, depth + 1)
            child.recycle()
        }
    }

    private fun extractText(node: AccessibilityNodeInfo): String {
        val parts = mutableListOf<String>()
        node.text?.let { parts.add(it.toString()) }
        node.contentDescription?.let { parts.add(it.toString()) }
        return parts.joinToString(" ")
    }

    private fun blockNow(reason: String) {
        val now = System.currentTimeMillis()
        if (now - lastBlockAt < 3000) return
        lastBlockAt = now

        Log.e(TAG, "🔴🔴🔴 인터락 발동! 이유: $reason")

        // 인터락 화면
        val intent = Intent(this, InterlockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("BUTTON_TEXT", reason)
            putExtra("RISK_SCORE", RiskScoreEngine.getCurrentScore())
        }
        startActivity(intent)

        // 뒤로가기
        performGlobalAction(GLOBAL_ACTION_BACK)

        // TODO: 은행 서버 통지 (다음 단계)
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onInterrupt() {
        Log.w(TAG, "⚠️ Service interrupted")
    }

    override fun onDestroy() {
        phoneStateReceiver?.let {
            unregisterReceiver(it)
        }
        RiskScoreEngine.reset()
        super.onDestroy()
        Log.w(TAG, "🧨 SEDS destroyed")
    }
}