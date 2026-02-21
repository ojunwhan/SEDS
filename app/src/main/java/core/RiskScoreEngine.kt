package com.seds.app.core

import android.util.Log

object RiskScoreEngine {
    private const val TAG = "SEDS_Risk"

    /**
     * 위험 상태 정의
     *
     * S0: 0-60점   - 정상 (일반 은행 앱 사용)
     * S1: 61-80점  - 감시 (이체 화면 진입)
     * S2: 81-100점 - 의심 (통화 중 이체 시도)
     * S3: 101+점   - 위험 (통화 중 + 은행 + 이체 + AI감지)
     */
    enum class RiskState {
        S0_NORMAL,      // 0-60
        S1_MONITORING,  // 61-80
        S2_SUSPICIOUS,  // 81-100
        S3_CRITICAL     // 101+
    }

    private var currentScore = 0
    private var isOnCall = false
    private var isInBankApp = false
    private var isInTransferScreen = false
    private var voiceAdditionalScore = 0  // ← 음성 AI 점수 (로컬 키워드 기반)
    private var serverBertScore = 0       // ← 서버 BERT AI 점수 (v2 API)

    fun setCallState(onCall: Boolean) {
        isOnCall = onCall
        recalculate()
        Log.i(TAG, "📞 통화: $onCall")
    }

    fun setBankAppState(inBankApp: Boolean) {
        isInBankApp = inBankApp
        recalculate()
        Log.i(TAG, "🏦 은행앱: $inBankApp")
    }

    fun setTransferScreenState(inTransferScreen: Boolean) {
        isInTransferScreen = inTransferScreen
        recalculate()
        Log.i(TAG, "💰 이체화면: $inTransferScreen")
    }

    /**
     * 🎙️ 음성 AI 위험점수 반영 (VoiceAnalyzer에서 호출)
     *
     * @param score 0~70 사이의 추가 점수
     *   - 음성 누적 300+ → +30
     *   - 음성 누적 500+ → +50
     *   - 음성 누적 700+ → +70
     */
    fun setVoiceRiskScore(score: Int) {
        val oldScore = voiceAdditionalScore
        voiceAdditionalScore = score.coerceIn(0, 70)
        if (oldScore != voiceAdditionalScore) {
            recalculate()
            Log.i(TAG, "🎙️ 음성AI: +$voiceAdditionalScore")
        }
    }

    /**
     * 🤖 서버 BERT AI 결과 반영 (ServerApiClient에서 호출)
     *
     * v2 API의 phishing_probability를 위험 점수로 변환
     *
     * @param phishingProbability 서버 응답의 피싱 확률 (0.0 ~ 1.0)
     *   - 0.9 이상 → +70 (즉시 S3 진입 가능)
     *   - 0.7 이상 → +50
     *   - 0.5 이상 → +30
     *   - 0.3 이상 → +15
     *   - 0.3 미만 → 0
     */
    fun updateFromServer(phishingProbability: Float) {
        val clamped = phishingProbability.coerceIn(0f, 1f)
        val newScore = when {
            clamped >= 0.9f -> 70
            clamped >= 0.7f -> 50
            clamped >= 0.5f -> 30
            clamped >= 0.3f -> 15
            else -> 0
        }
        val oldScore = serverBertScore
        serverBertScore = newScore
        if (oldScore != serverBertScore) {
            recalculate()
            Log.i(TAG, "🤖 서버BERT: probability=${"%.4f".format(clamped)} → +$serverBertScore")
        }
    }

    /**
     * 위험도 재계산
     *
     * 핵심 원칙:
     * 1. 통화 없이 은행 앱만 = 정상 (20점, S0)
     * 2. 통화 + 은행 = 감시 (50점, S0~S1)
     * 3. 통화 + 은행 + 이체 = 위험 (150점, S3) → 차단!
     * 4. AI가 피싱 감지하면 점수 추가 → 더 빨리 차단
     */
    private fun recalculate() {
        currentScore = 0

        if (isOnCall) currentScore += 30
        if (isInBankApp) currentScore += 20
        if (isInTransferScreen) currentScore += 50

        // 통화 + 은행 + 이체 조합 보너스
        if (isOnCall && isInBankApp && isInTransferScreen) {
            currentScore += 50
        }

        // 🎙️ 음성 AI 점수 추가
        currentScore += voiceAdditionalScore

        // 🤖 서버 BERT AI 점수 추가
        currentScore += serverBertScore

        val state = getCurrentState()

        Log.w(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.w(TAG, "📊 위험도 점수: $currentScore")
        Log.w(TAG, "🎯 현재 상태: $state")
        Log.w(TAG, "📞 통화: $isOnCall")
        Log.w(TAG, "🏦 은행앱: $isInBankApp")
        Log.w(TAG, "💰 이체화면: $isInTransferScreen")
        Log.w(TAG, "🎙️ 음성AI: +$voiceAdditionalScore")
        Log.w(TAG, "🤖 서버BERT: +$serverBertScore")
        Log.w(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
    }

    fun getCurrentState(): RiskState {
        return when (currentScore) {
            in 0..60 -> RiskState.S0_NORMAL
            in 61..80 -> RiskState.S1_MONITORING
            in 81..100 -> RiskState.S2_SUSPICIOUS
            else -> RiskState.S3_CRITICAL
        }
    }

    fun getCurrentScore(): Int = currentScore

    fun reset() {
        currentScore = 0
        isOnCall = false
        isInBankApp = false
        isInTransferScreen = false
        voiceAdditionalScore = 0  // ← 음성 점수도 리셋
        serverBertScore = 0       // ← 서버 BERT 점수 리셋
        Log.i(TAG, "🔄 위험도 엔진 리셋")
    }

    fun getStateDescription(state: RiskState): String {
        return when (state) {
            RiskState.S0_NORMAL -> "정상 - 일반적인 사용"
            RiskState.S1_MONITORING -> "감시 - 이체 화면 진입"
            RiskState.S2_SUSPICIOUS -> "의심 - 통화 중 이체 시도 (경고만)"
            RiskState.S3_CRITICAL -> "위험 - 보이스피싱 고위험 패턴 (차단!)"
        }
    }

    fun getScoreBreakdown(): String {
        val breakdown = mutableListOf<String>()

        if (isOnCall) breakdown.add("통화(+30)")
        if (isInBankApp) breakdown.add("은행앱(+20)")
        if (isInTransferScreen) breakdown.add("이체화면(+50)")
        if (isOnCall && isInBankApp && isInTransferScreen) breakdown.add("위험조합(+50)")
        if (voiceAdditionalScore > 0) breakdown.add("음성AI(+$voiceAdditionalScore)")
        if (serverBertScore > 0) breakdown.add("서버BERT(+$serverBertScore)")

        return breakdown.joinToString(" + ")
    }

    // 기존 코드와의 호환성 유지
    fun evaluate(signals: List<RiskSignal>): RiskLevel {
        return when (getCurrentState()) {
            RiskState.S0_NORMAL -> RiskLevel.LOW
            RiskState.S1_MONITORING -> RiskLevel.MEDIUM
            RiskState.S2_SUSPICIOUS -> RiskLevel.HIGH
            RiskState.S3_CRITICAL -> RiskLevel.HIGH
        }
    }
}