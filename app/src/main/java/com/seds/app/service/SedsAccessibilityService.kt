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
import com.seds.app.core.AudioRecorder
import com.seds.app.core.PhoneStateReceiver
import com.seds.app.core.RiskScoreEngine
import com.seds.app.core.ServerApiClient
import com.seds.app.core.VoiceAnalyzer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

class SedsAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "SEDS"
        private const val TAG_LINK = "SEDS_Link"
        private var lastBlockAt = 0L
        private var lastLinkBlockAt = 0L
        private var isInterlockActive = false

        fun resetInterlockFlag() {
            isInterlockActive = false
            Log.i(TAG, "🔓 인터락 플래그 해제")
        }

        // ──── 은행 앱 ────
        private val BANK_PACKAGES = setOf(
            "com.wooribank.smart",
            "com.wooribank.smart.npib",
            "com.kbstar.kbbank",
            "com.shinhan.sbanking",
            "com.nh.smart",
            "com.ibk.neobanking"
        )

        // ──── 브라우저 ────
        private val BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.sec.android.app.sbrowser",
            "com.naver.whale"
        )

        // ──── 패키지 인스톨러 (APK 설치) ────
        private val INSTALLER_PACKAGES = setOf(
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.samsung.android.packageinstaller"
        )

        // ──── 인앱 브라우저 (현재 비어있음: 카톡은 크롬으로 리다이렉트되므로 제외) ────
        private val IN_APP_BROWSER_PACKAGES = setOf<String>()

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

    // ──── 서버 연동 (v2 API + AudioRecorder) ────
    private val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var audioRecorder: AudioRecorder? = null

    // ──────────────────────────────────────────────
    // AI 분석 콜백 (VoiceAnalyzer → RiskScoreEngine 연결)
    // ──────────────────────────────────────────────

    private val analysisCallback = object : VoiceAnalyzer.AnalysisCallback {
        override fun onResult(result: VoiceAnalyzer.AnalysisResult) {
            Log.i(TAG, "🤖 AI 분석 결과: ${result.riskLevel} (${result.riskScore}) " +
                    "ML:${result.mlProbability ?: "N/A"} 가드콜:${result.guardCall} " +
                    "서버:${result.isFromServer}")

            val additionalScore = when {
                result.riskScore >= 0.50f -> 40
                result.riskScore >= 0.25f -> 25
                result.riskScore >= 0.15f -> 10
                else -> 0
            }
            RiskScoreEngine.setVoiceRiskScore(additionalScore)

            if (result.guardCall && PhoneStateReceiver.isOnCall) {
                val dangerStr = result.dangerPhrases.take(5).joinToString(", ")
                Log.e(TAG, "🚨 AI 가드콜 발동! 위험문구: $dangerStr")
                blockNow(
                    reason = "AI 피싱 감지: $dangerStr",
                    score = (result.riskScore * 100).toInt().coerceAtLeast(
                        RiskScoreEngine.getCurrentScore()
                    )
                )
            }
        }

        override fun onError(error: String) {
            Log.w(TAG, "🤖 AI 분석 오류: $error")
        }
    }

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
        initAudioRecorder()

        // 서버 v2 API health check (비동기)
        serverScope.launch {
            val health = ServerApiClient.healthCheck()
            if (health.success) {
                Log.i(TAG, "🌐 BERT v2 서버 연결 성공: ${ServerApiClient.BASE_URL}")
            } else {
                Log.w(TAG, "⚠️ BERT v2 서버 연결 실패: ${health.errorMessage} → 로컬 분석만 동작")
            }
        }

        Log.i(TAG, "🚀 SEDS v2.1 - AI Server + Decision Interlock + Link Guard Active ✅")
        Toast.makeText(this, "SEDS 의사결정 인터락 활성화 (AI 서버 + 링크 차단)", Toast.LENGTH_LONG).show()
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
                VoiceAnalyzer.startAnalysis(this, analysisCallback)
                audioRecorder?.startRecording()
                Log.w(TAG, "📞 통화 시작! + 🤖 AI 분석 시작 (서버 연동) + 🎙️ 음성 녹음 시작")
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                PhoneStateReceiver.isOnCall = false
                RiskScoreEngine.setCallState(false)
                VoiceAnalyzer.stopAnalysis()
                stopAudioRecorder()
                Log.i(TAG, "📞 통화 종료 + 🤖 AI 분석 종료 + 🎙️ 음성 녹음 중지")
            }
            TelephonyManager.CALL_STATE_RINGING -> {
                Log.i(TAG, "📞 벨 울림")
            }
        }
    }

    // ══════════════════════════════════════════════
    //  위험도 레벨 산출 (RiskScoreEngine 상태 → SAFE/WATCH/WARNING/DANGER)
    // ══════════════════════════════════════════════

    private fun getCurrentRiskLevel(): String {
        return when (RiskScoreEngine.getCurrentState()) {
            RiskScoreEngine.RiskState.S0_NORMAL -> "SAFE"
            RiskScoreEngine.RiskState.S1_MONITORING -> "WATCH"
            RiskScoreEngine.RiskState.S2_SUSPICIOUS -> "WARNING"
            RiskScoreEngine.RiskState.S3_CRITICAL -> "DANGER"
        }
    }

    // ══════════════════════════════════════════════
    //  onAccessibilityEvent — 은행앱 + 브라우저/설치 감지
    // ══════════════════════════════════════════════

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkg = event.packageName?.toString() ?: return

        // ──── WINDOW_STATE_CHANGED 디버그 로그 ────
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            Log.w(TAG, "🪟 WINDOW_STATE_CHANGED: pkg=$pkg isOnCall=${PhoneStateReceiver.isOnCall} " +
                    "score=${RiskScoreEngine.getCurrentScore()} state=${RiskScoreEngine.getCurrentState()}")
        }

        // ──── 1. 은행 앱 감지 (기존 로직 유지) ────
        val isBankApp = BANK_PACKAGES.any { pkg.contains(it) }

        if (isBankApp) {
            currentBankPackage = pkg
            RiskScoreEngine.setBankAppState(true)

            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
                scanForRisk()
            }
            return   // 은행 앱이면 아래 링크 차단 로직 건너뜀
        } else {
            // ⚠️ 시뮬레이션에서 직접 setBankAppState(true)를 호출한 경우,
            //    여기서 리셋하면 위험도가 떨어지므로
            //    실제 은행앱(currentBankPackage)에서 나간 경우에만 리셋
            if (currentBankPackage != null) {
                Log.w(TAG, "🏦 은행앱 이탈: $currentBankPackage → $pkg (bankApp/transfer 상태 리셋)")
                RiskScoreEngine.setBankAppState(false)
                RiskScoreEngine.setTransferScreenState(false)
                currentBankPackage = null
            }
        }

        // ──── 2. 브라우저/설치 차단 감지 (통화 중일 때만) ────
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            checkLinkAndInstallBlock(pkg)
        }
    }

    // ══════════════════════════════════════════════
    //  🔗 통화 중 브라우저/앱 설치 차단 로직
    // ══════════════════════════════════════════════

    private fun checkLinkAndInstallBlock(pkg: String) {
        val isOnCall = PhoneStateReceiver.isOnCall
        val currentScore = RiskScoreEngine.getCurrentScore()
        val currentState = RiskScoreEngine.getCurrentState()
        val riskLevel = getCurrentRiskLevel()

        val isBrowser = BROWSER_PACKAGES.any { pkg.contains(it) }
        val isInstaller = INSTALLER_PACKAGES.any { pkg.contains(it) }
        val isInAppBrowser = IN_APP_BROWSER_PACKAGES.any { pkg.contains(it) }
        val isTarget = isBrowser || isInstaller || isInAppBrowser

        // 관심 패키지일 때만 상세 로그 (노이즈 감소)
        if (isTarget) {
            Log.w(TAG_LINK, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            Log.w(TAG_LINK, "🔍 blockLinkOrInstallBlock 호출됨")
            Log.w(TAG_LINK, "  package=$pkg")
            Log.w(TAG_LINK, "  isOnCall=$isOnCall")
            Log.w(TAG_LINK, "  score=$currentScore (state=$currentState)")
            Log.w(TAG_LINK, "  riskLevel=$riskLevel")
            Log.w(TAG_LINK, "  isBrowser=$isBrowser isInstaller=$isInstaller")
            Log.w(TAG_LINK, "  isInterlockActive=$isInterlockActive")
            Log.w(TAG_LINK, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        }

        // 통화 중이 아니면 → 아무것도 안 함
        if (!isOnCall) {
            if (isTarget) Log.w(TAG_LINK, "⏭️ 스킵: 통화 중 아님 (isOnCall=false)")
            return
        }

        // SAFE → 허용
        if (riskLevel == "SAFE") {
            if (isTarget) Log.w(TAG_LINK, "⏭️ 스킵: SAFE 레벨 (score=$currentScore)")
            return
        }

        if (!isTarget) return

        // 차단 유형 결정
        val blockType: String
        val targetName: String

        when {
            isInstaller -> {
                blockType = "INSTALL_BLOCK"
                targetName = "앱 설치"
            }
            isBrowser || isInAppBrowser -> {
                blockType = "BROWSER_BLOCK"
                targetName = if (isInAppBrowser) "인앱 브라우저 링크" else "브라우저 링크"
            }
            else -> return
        }

        Log.w(TAG_LINK, "🔗 통화 중 $targetName 감지: $pkg (위험도: $riskLevel)")

        when (riskLevel) {
            "WATCH" -> {
                // 경고 팝업 (사용자가 "괜찮아" 누르면 통과)
                blockLinkOrInstall(
                    blockType = blockType,
                    reason = "통화 중 $targetName 접근 경고",
                    score = RiskScoreEngine.getCurrentScore(),
                    riskLevel = "WATCH",
                    targetPackage = pkg
                )
            }
            "WARNING" -> {
                // 즉시 차단
                blockLinkOrInstall(
                    blockType = blockType,
                    reason = "통화 중 $targetName 차단",
                    score = RiskScoreEngine.getCurrentScore(),
                    riskLevel = "WARNING",
                    targetPackage = pkg
                )
            }
            "DANGER" -> {
                // 즉시 차단 + 가드콜
                blockLinkOrInstall(
                    blockType = blockType,
                    reason = "통화 중 $targetName 긴급 차단 (가드콜)",
                    score = RiskScoreEngine.getCurrentScore(),
                    riskLevel = "DANGER",
                    targetPackage = pkg
                )
            }
        }
    }

    /**
     * 브라우저/설치 차단 인터락 실행
     */
    private fun blockLinkOrInstall(
        blockType: String,
        reason: String,
        score: Int,
        riskLevel: String,
        targetPackage: String
    ) {
        Log.w(TAG_LINK, "🚀 blockLinkOrInstall 호출됨: type=$blockType pkg=$targetPackage " +
                "isOnCall=${PhoneStateReceiver.isOnCall} risk=$score($riskLevel) " +
                "interlockActive=$isInterlockActive")

        if (isInterlockActive) {
            Log.w(TAG_LINK, "⏳ 인터락 이미 활성 중 — 건너뜀 (isInterlockActive=true)")
            return
        }

        val now = System.currentTimeMillis()
        val elapsed = now - lastLinkBlockAt
        if (elapsed < 3000) {
            Log.w(TAG_LINK, "⏳ 디바운스: ${elapsed}ms (3000ms 미만)")
            return
        }

        lastLinkBlockAt = now
        isInterlockActive = true

        Log.e(TAG_LINK, "🔴 링크/설치 인터락 발동!")
        Log.e(TAG_LINK, "  유형: $blockType")
        Log.e(TAG_LINK, "  이유: $reason")
        Log.e(TAG_LINK, " 위험도: $riskLevel ${score}점")
        Log.e(TAG_LINK, "  대상: $targetPackage")

        val intent = Intent(this, InterlockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("BUTTON_TEXT", reason)
            putExtra("RISK_SCORE", score)
            putExtra("IS_ON_CALL", PhoneStateReceiver.isOnCall)
            putExtra("BLOCK_TYPE", blockType)
            putExtra("RISK_LEVEL", riskLevel)
        }
        startActivity(intent)
    }

    // ══════════════════════════════════════════════
    //  은행 앱 이체 스캔 (기존 로직)
    // ══════════════════════════════════════════════

    private fun scanForRisk() {
        val root = rootInActiveWindow ?: return

        val transferKeywords = mutableListOf<String>()
        val confirmButtons = mutableListOf<String>()
        val inputFields = mutableListOf<String>()
        val editTextCount = intArrayOf(0)
        val accountNumbers = mutableListOf<String>()

        scanNode(root, transferKeywords, confirmButtons, inputFields, editTextCount, accountNumbers, 0)
        root.recycle()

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

        ACCOUNT_PATTERN.find(rawText)?.let {
            accountNumbers.add(it.value)
            Log.d(TAG, "🏦 계좌번호 발견: ${it.value}")
        }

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

    // ══════════════════════════════════════════════
    //  은행 이체 차단 (기존, BANK_BLOCK 유형)
    // ══════════════════════════════════════════════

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
            putExtra("BLOCK_TYPE", "BANK_BLOCK")
            putExtra("RISK_LEVEL", getCurrentRiskLevel())
        }
        startActivity(intent)
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        Log.i(TAG, "💬 토스트: $message")
    }

    // ══════════════════════════════════════════════
    //  🎙️ AudioRecorder + ServerApiClient 서버 연동
    // ══════════════════════════════════════════════

    /** AudioRecorder 초기화 (10초 청크 → 서버 BERT 분석) */
    private fun initAudioRecorder() {
        audioRecorder = AudioRecorder(this).apply {
            onChunkReadyListener = object : AudioRecorder.OnChunkReadyListener {
                override fun onChunkReady(chunkFile: File, chunkIndex: Int) {
                    onAudioChunkReady(chunkFile, chunkIndex)
                }
            }
            onRecordingErrorListener = object : AudioRecorder.OnRecordingErrorListener {
                override fun onError(errorMessage: String) {
                    Log.e(TAG, "🎙️ 녹음 오류: $errorMessage")
                }
            }
        }
        Log.i(TAG, "🎙️ AudioRecorder 초기화 완료")
    }

    /** AudioRecorder 중지 및 정리 */
    private fun stopAudioRecorder() {
        audioRecorder?.let { recorder ->
            if (recorder.isRecording) {
                recorder.stopRecording()
            }
            recorder.cleanup()
        }
    }

    /**
     * 10초 청크 완성 → 서버 v2 API로 BERT 분석 요청
     * 결과의 phishing_probability → RiskScoreEngine.updateFromServer()
     */
    private fun onAudioChunkReady(chunkFile: File, chunkIndex: Int) {
        Log.d(TAG, "🎙️ 청크 $chunkIndex 서버 전송: ${chunkFile.name}")

        serverScope.launch {
            try {
                val result = ServerApiClient.analyzeVoice(chunkFile)

                if (result.success && result.data != null) {
                    val phishingProb = extractPhishingProbability(result.data)

                    if (phishingProb != null) {
                        RiskScoreEngine.updateFromServer(phishingProb)

                        val score = RiskScoreEngine.getCurrentScore()
                        val state = RiskScoreEngine.getCurrentState()

                        Log.i(TAG, "🤖 청크 $chunkIndex BERT 분석: " +
                            "phishing=${"%.4f".format(phishingProb)} → " +
                            "점수=$score ($state)")

                        // S3 위험 감지 시 즉시 차단
                        if (state == RiskScoreEngine.RiskState.S3_CRITICAL &&
                            PhoneStateReceiver.isOnCall) {
                            Log.e(TAG, "🚨 BERT 피싱 감지! 위험도 S3 → 인터락 발동")
                            kotlinx.coroutines.withContext(Dispatchers.Main) {
                                blockNow(
                                    reason = "AI 서버 피싱 감지 (확률: ${"%.1f".format(phishingProb * 100)}%)",
                                    score = score
                                )
                            }
                        }
                    } else {
                        Log.w(TAG, "🤖 청크 $chunkIndex: phishing_probability 없음")
                    }
                } else {
                    Log.w(TAG, "🤖 청크 $chunkIndex 서버 응답 실패: ${result.errorMessage}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "🤖 청크 $chunkIndex 처리 오류: ${e.message}", e)
            }
        }
    }

    /**
     * 서버 v2 API 응답 JSON에서 phishing_probability 추출
     *
     * 응답 구조:
     * {
     *   "classification": { "phishing_probability": 0.9991, ... },
     *   "risk": { "risk_level": "S3_CRITICAL", ... }
     * }
     */
    private fun extractPhishingProbability(data: org.json.JSONObject): Float? {
        return try {
            // v2 응답: classification.phishing_probability
            if (data.has("classification")) {
                val cls = data.getJSONObject("classification")
                if (cls.has("phishing_probability")) {
                    return cls.getDouble("phishing_probability").toFloat()
                }
            }
            // 대체: result.phishing_probability
            if (data.has("result")) {
                val res = data.getJSONObject("result")
                if (res.has("phishing_probability")) {
                    return res.getDouble("phishing_probability").toFloat()
                }
            }
            // 대체: 최상위
            if (data.has("phishing_probability")) {
                return data.getDouble("phishing_probability").toFloat()
            }
            null
        } catch (e: Exception) {
            Log.e(TAG, "phishing_probability 파싱 오류: ${e.message}")
            null
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "⚠️ Service interrupted")
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && telephonyCallback != null) {
            val tm = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
            tm.unregisterTelephonyCallback(telephonyCallback as TelephonyCallback)
        }
        VoiceAnalyzer.stopAnalysis()
        stopAudioRecorder()
        audioRecorder = null
        serverScope.cancel()
        RiskScoreEngine.reset()
        super.onDestroy()
        Log.w(TAG, "🧨 SEDS destroyed")
    }
}
