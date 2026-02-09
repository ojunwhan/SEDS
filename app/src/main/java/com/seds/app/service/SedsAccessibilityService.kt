package com.seds.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.seds.app.InterlockActivity
import com.seds.app.core.PhoneStateReceiver
import com.seds.app.core.RiskScoreEngine
import com.seds.app.core.VoiceAnalyzer
class SedsAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "SEDS"
        private var lastBlockAt = 0L
        private var isInterlockActive = false

        fun resetInterlockFlag() {
            isInterlockActive = false
            Log.i(TAG, "🔓 인터락 플래그 해제")
        }

        private val BANK_PACKAGES = setOf(
            "com.wooribank.smart",
            "com.wooribank.smart.npib",
            "com.kbstar.kbbank",
            "com.shinhan.sbanking",
            "com.nh.smart",
            "com.ibk.neobanking"
        )

        private val TRANSFER_KEYWORDS = setOf(
            "이체", "계좌이체", "타행이체", "빠른이체", "간편이체",
            "송금", "출금", "보내기", "transfer", "send"
        )

        private val CONFIRM_KEYWORDS = setOf(
            "확인", "다음", "동의", "승인", "이체하기",
            "confirm", "next", "ok"
        )

        private val ACCOUNT_PATTERN = Regex("\\d{3,4}-\\d{2,3}-\\d{4,6}")
    }

    private var currentBankPackage: String? = null
    private var telephonyCallback: Any? = null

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

        registerPhoneStateCallback()

        Log.i(TAG, "🚀 SEDS v1.0 - Decision Interlock Active ✅")
        Toast.makeText(this, "SEDS 의사결정 인터락 활성화", Toast.LENGTH_LONG).show()
    }

    private fun registerPhoneStateCallback() {
        if (checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "📞 전화 권한 없음 - 콜백 등록 건너뜀")
            return
        }

        val tm = getSystemService(TELEPHONY_SERVICE) as TelephonyManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    handleCallState(state)
                }
            }
            tm.registerTelephonyCallback(mainExecutor, callback)
            telephonyCallback = callback
            Log.i(TAG, "📞 TelephonyCallback 등록 (API 31+)")
        } else {
            @Suppress("DEPRECATION")
            val listener = object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    handleCallState(state)
                }
            }
            @Suppress("DEPRECATION")
            tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
            telephonyCallback = listener
            Log.i(TAG, "📞 PhoneStateListener 등록 (레거시)")
        }
    }

    private fun handleCallState(state: Int) {
        when (state) {
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                PhoneStateReceiver.isOnCall = true
                RiskScoreEngine.setCallState(true)
                VoiceAnalyzer.start(this)
                Log.w(TAG, "📞 통화 시작! + 🎙️ AI 분석 시작")
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                PhoneStateReceiver.isOnCall = false
                RiskScoreEngine.setCallState(false)
                VoiceAnalyzer.stop()
                Log.i(TAG, "📞 통화 종료 + 🎙️ AI 분석 종료")
            }
            TelephonyManager.CALL_STATE_RINGING -> {
                Log.i(TAG, "📞 벨 울림")
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkg = event.packageName?.toString() ?: return

        val isBankApp = BANK_PACKAGES.any { pkg.contains(it) }

        if (isBankApp) {
            currentBankPackage = pkg
            RiskScoreEngine.setBankAppState(true)

            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
                scanForRisk()
            }
        } else {
            if (currentBankPackage != null) {
                RiskScoreEngine.setBankAppState(false)
                RiskScoreEngine.setTransferScreenState(false)
                currentBankPackage = null
            }
        }
    }

    private fun scanForRisk() {
        val root = rootInActiveWindow ?: return

        val transferKeywords = mutableListOf<String>()
        val confirmButtons = mutableListOf<String>()
        val inputFields = mutableListOf<String>()
        val editTextCount = intArrayOf(0)
        val accountNumbers = mutableListOf<String>()

        scanNode(root, transferKeywords, confirmButtons, inputFields, editTextCount, accountNumbers, 0)
        root.recycle()

        // 이체화면 판단: 계좌번호 패턴이 화면에 보이면 진짜 이체화면
        // 메인화면에는 계좌번호 패턴(000-000-000000)이 없음
        val isTransferScreen = accountNumbers.isNotEmpty() && transferKeywords.isNotEmpty()
        RiskScoreEngine.setTransferScreenState(isTransferScreen)

        val state = RiskScoreEngine.getCurrentState()
        val score = RiskScoreEngine.getCurrentScore()

        Log.i(TAG, "🔍 스캔 - 이체:${transferKeywords.size} 계좌:${accountNumbers.size} 점수:${score} 상태:${state}")

        when (state) {
            RiskScoreEngine.RiskState.S0_NORMAL -> { }

            RiskScoreEngine.RiskState.S1_MONITORING -> {
                if (isTransferScreen) {
                    showToast("⚠️ 이체 화면 진입")
                }
            }

            RiskScoreEngine.RiskState.S2_SUSPICIOUS -> {
                if (isTransferScreen) {
                    showToast("🚨 주의! 통화 중 이체는 위험할 수 있습니다")
                }
            }

            RiskScoreEngine.RiskState.S3_CRITICAL -> {
                if (isTransferScreen && PhoneStateReceiver.isOnCall) {
                    blockNow("통화 중 이체 시도 차단", score)
                } else if (isTransferScreen) {
                    showToast("⚠️ 이체 확인 전 다시 한번 생각하세요")
                }
            }
        }
    }

    private fun scanNode(
        node: AccessibilityNodeInfo,
        transferKeywords: MutableList<String>,
        confirmButtons: MutableList<String>,
        inputFields: MutableList<String>,
        editTextCount: IntArray,
        accountNumbers: MutableList<String>,
        depth: Int
    ) {
        if (depth > 15) return

        val text = extractText(node).lowercase()
        val rawText = extractText(node)
        val className = node.className?.toString() ?: ""

        // 계좌번호 패턴 감지 (000-000-000000)
        ACCOUNT_PATTERN.find(rawText)?.let {
            accountNumbers.add(it.value)
            Log.d(TAG, "🏦 계좌번호 발견: ${it.value}")
        }

        // EditText 별도 카운트
        if (className.contains("EditText")) {
            editTextCount[0]++
            inputFields.add("edittext:${text.take(20)}")
        } else if (text.contains("계좌") || text.contains("금액")) {
            inputFields.add(text.take(20))
        }

        if (node.isClickable && text.isNotEmpty()) {
            if (TRANSFER_KEYWORDS.any { text.contains(it) }) {
                transferKeywords.add(text)
                Log.d(TAG, "💰 이체 키워드 발견: $text")
            }

            if (CONFIRM_KEYWORDS.any { text.contains(it) }) {
                confirmButtons.add(text)
                Log.d(TAG, "✅ 확인 버튼 발견: $text")
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            scanNode(child, transferKeywords, confirmButtons, inputFields, editTextCount, accountNumbers, depth + 1)
            child.recycle()
        }
    }

    private fun extractText(node: AccessibilityNodeInfo): String {
        val parts = mutableListOf<String>()
        node.text?.let { parts.add(it.toString()) }
        node.contentDescription?.let { parts.add(it.toString()) }
        return parts.joinToString(" ")
    }

    private fun blockNow(reason: String, score: Int) {
        if (isInterlockActive) {
            Log.d(TAG, "⏳ 인터락 이미 활성 중 - 건너뜀")
            return
        }

        val now = System.currentTimeMillis()

        if (now - lastBlockAt < 3000) {
            Log.d(TAG, "⏳ 디바운스: 이전 인터락으로부터 ${now - lastBlockAt}ms")
            return
        }

        lastBlockAt = now
        isInterlockActive = true

        Log.e(TAG, "🔴🔴🔴 인터락 발동!")
        Log.e(TAG, "📝 이유: $reason")
        Log.e(TAG, "📊 위험도: ${score}점")
        Log.e(TAG, "📞 통화 중: ${PhoneStateReceiver.isOnCall}")
        Log.e(TAG, "🦊 은행앱: $currentBankPackage")

        val intent = Intent(this, InterlockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("BUTTON_TEXT", reason)
            putExtra("RISK_SCORE", score)
            putExtra("IS_ON_CALL", PhoneStateReceiver.isOnCall)
        }
        startActivity(intent)
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        Log.i(TAG, "💬 토스트: $message")
    }

    override fun onInterrupt() {
        Log.w(TAG, "⚠️ Service interrupted")
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && telephonyCallback != null) {
            val tm = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
            tm.unregisterTelephonyCallback(telephonyCallback as TelephonyCallback)
        }
        RiskScoreEngine.reset()
        super.onDestroy()
        Log.w(TAG, "🧨 SEDS destroyed")
    }
}