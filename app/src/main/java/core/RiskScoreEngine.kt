package com.seds.app.core

import android.util.Log

object RiskScoreEngine {
    private const val TAG = "SEDS_Risk"

    /**
     * 위험 상태 정의 (임계값 조정됨)
     *
     * S0: 0-60점   - 정상 (일반 은행 앱 사용)
     * S1: 61-80점  - 감시 (이체 화면 진입)
     * S2: 81-100점 - 의심 (통화 중 이체 시도)
     * S3: 101+점   - 위험 (통화 중 + 은행 + 이체 + 확인)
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
     * 위험도 재계산 - 점수 체계 개선
     *
     * 핵심 원칙:
     * 1. 통화 없이 은행 앱만 = 정상 (30점, S0)
     * 2. 통화 없이 이체 = 의심 (80점, S1~S2)
     * 3. 통화 + 은행 + 이체 = 위험 (130점, S3) → 차단!
     */
    private fun recalculate() {
        currentScore = 0

        // 기본 점수
        if (isOnCall) currentScore += 30
        if (isInBankApp) currentScore += 30
        if (isInTransferScreen) currentScore += 50

        // 🔥 위험 조합 보너스
        // 통화 + 은행앱 조합: +20점 (보이스피싱 고위험 패턴!)
        if (isOnCall && isInBankApp) {
            currentScore += 20
        }

        // 통화 + 은행앱 + 이체화면: 추가 +30점 (극도로 위험!)
        if (isOnCall && isInBankApp && isInTransferScreen) {
            currentScore += 30
        }

        val state = getCurrentState()

        Log.w(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.w(TAG, "📊 위험도 점수: $currentScore/100")
        Log.w(TAG, "🎯 현재 상태: $state")
        Log.w(TAG, "📞 통화: $isOnCall")
        Log.w(TAG, "🏦 은행앱: $isInBankApp")
        Log.w(TAG, "💰 이체화면: $isInTransferScreen")
        Log.w(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
    }

    /**
     * 현재 상태 반환 - 임계값 조정
     *
     * 변경 이유:
     * - 기존: 80점부터 S3 (너무 민감, 오탐 많음)
     * - 개선: 101점부터 S3 (통화+은행+이체 조합만 차단)
     */
    fun getCurrentState(): RiskState {
        return when (currentScore) {
            in 0..60 -> RiskState.S0_NORMAL
            in 61..80 -> RiskState.S1_MONITORING
            in 81..100 -> RiskState.S2_SUSPICIOUS
            else -> RiskState.S3_CRITICAL  // 101점 이상
        }
    }

    fun getCurrentScore(): Int = currentScore

    fun reset() {
        currentScore = 0
        isOnCall = false
        isInBankApp = false
        isInTransferScreen = false
        Log.i(TAG, "🔄 위험도 엔진 리셋")
    }

    /**
     * 상태별 설명 (디버깅용)
     */
    fun getStateDescription(state: RiskState): String {
        return when (state) {
            RiskState.S0_NORMAL -> "정상 - 일반적인 사용"
            RiskState.S1_MONITORING -> "감시 - 이체 화면 진입"
            RiskState.S2_SUSPICIOUS -> "의심 - 통화 중 이체 시도 (경고만)"
            RiskState.S3_CRITICAL -> "위험 - 보이스피싱 고위험 패턴 (차단!)"
        }
    }

    /**
     * 점수 상세 내역 (디버깅용)
     */
    fun getScoreBreakdown(): String {
        val breakdown = mutableListOf<String>()

        if (isOnCall) breakdown.add("통화(+30)")
        if (isInBankApp) breakdown.add("은행앱(+30)")
        if (isInTransferScreen) breakdown.add("이체화면(+50)")
        if (isOnCall && isInBankApp) breakdown.add("통화+은행 조합(+20)")
        if (isOnCall && isInBankApp && isInTransferScreen) breakdown.add("위험 조합(+30)")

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