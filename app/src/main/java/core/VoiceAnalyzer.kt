package com.seds.app.core

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

/**
 * VoiceAnalyzer - 온디바이스 음성 분석기
 *
 * 특허 매핑: 감지부(110) → AI 음성 분석 확장
 *
 * 동작 원리:
 * 1. 통화 시작 → 마이크로 내 목소리 캡처
 * 2. Google SpeechRecognizer로 실시간 STT (온디바이스, 인터넷 불필요)
 * 3. 변환된 텍스트에서 보이스피싱 피해자 반응 패턴 감지
 * 4. 위험 키워드/문맥 발견 시 RiskScoreEngine에 점수 추가
 *
 * 핵심: 상대방 목소리가 아닌 "내 목소리"만으로 피싱 판별
 * - 과도한 순응: "네 네 알겠습니다"
 * - 긴급성 반응: "지금 바로요?"
 * - 송금 의사: "얼마를 보내면 되나요"
 * - 기관 사칭 반응: "검찰이요?"
 */
object VoiceAnalyzer {

    private const val TAG = "SEDS_Voice"

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var context: Context? = null

    // ──────────────────────────────────────────────
    // 시뮬레이션 모드
    // ──────────────────────────────────────────────

    private var isSimulationMode = false

    /** 시뮬레이션 리스너 - UI에서 실시간 상태를 받을 수 있음 */
    var onSimulationUpdate: ((text: String, score: Int, highCount: Int, medCount: Int, streak: Int) -> Unit)? = null

    // ──────────────────────────────────────────────
    // 보이스피싱 피해자 반응 키워드 (내 목소리 기준)
    // ──────────────────────────────────────────────

    /** 고위험: 이 단어가 나오면 즉시 위험도 대폭 상승 */
    private val HIGH_RISK_KEYWORDS = setOf(
        "안전계좌", "안전 계좌",
        "보내겠습니다", "송금하겠습니다", "이체하겠습니다",
        "지금 바로", "지금 보내", "바로 보내",
        "얼마를 보내", "얼마 보내", "얼마요",
        "계좌번호 알려", "계좌번호가 뭐",
        "비밀번호", "인증번호", "OTP",
        "팀뷰어", "원격", "설치하겠습니다",
        "절대 끊지 마", "끊지 마세요", "전화 끊으면 안"
    )

    /** 중위험: 단독으로는 약하지만 누적되면 위험 */
    private val MEDIUM_RISK_KEYWORDS = setOf(
        "검찰", "경찰", "금감원", "금융감독원", "수사관",
        "영장", "체포", "구속", "압수수색",
        "범죄", "연루", "공범", "사기",
        "알겠습니다", "네 알겠습니다", "예 알겠습니다",
        "그렇게 하겠습니다", "시키는 대로",
        "아무한테도 말하면 안", "비밀로",
        "누구한테도 얘기하지 마"
    )

    /** 저위험: 문맥상 의심, 다른 키워드와 조합 시 상승 */
    private val LOW_RISK_KEYWORDS = setOf(
        "네", "예", "알겠습니다", "그렇습니다",
        "무슨 일이", "왜요", "어떻게 해야",
        "대출", "이자", "환급", "세금",
        "통장", "계좌", "카드"
    )

    // ──────────────────────────────────────────────
    // 문맥 패턴 (연속된 반응 감지)
    // ──────────────────────────────────────────────

    /** 최근 인식된 텍스트 히스토리 (최대 20개) */
    private val recentTexts = mutableListOf<String>()

    /** 누적 위험 점수 (통화 중 계속 쌓임) */
    private var voiceRiskScore = 0

    /** 고위험 키워드 감지 횟수 */
    private var highRiskCount = 0

    /** 중위험 키워드 감지 횟수 */
    private var mediumRiskCount = 0

    /** 연속 순응 횟수 ("네", "알겠습니다" 반복) */
    private var complianceStreak = 0

    // ──────────────────────────────────────────────
    // 공개 API
    // ──────────────────────────────────────────────

    /**
     * 음성 분석 시작 (통화 시작 시 호출)
     */
    fun start(ctx: Context) {
        if (isListening) {
            Log.d(TAG, "⏳ 이미 분석 중")
            return
        }

        context = ctx.applicationContext
        resetCounters()

        if (isSimulationMode) {
            isListening = true
            Log.i(TAG, "🎙️ 음성 분석 시작 [시뮬레이션 모드]")
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            Log.e(TAG, "❌ 음성인식 사용 불가 (이 기기에서 지원 안 됨)")
            return
        }

        createRecognizerAndListen()

        Log.i(TAG, "🎙️ 음성 분석 시작")
    }

    /**
     * 음성 분석 중지 (통화 종료 시 호출)
     */
    fun stop() {
        isListening = false
        isSimulationMode = false

        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.e(TAG, "⚠️ 분석 중지 오류: ${e.message}")
        }
        speechRecognizer = null

        Log.i(TAG, "🎙️ 음성 분석 종료 - 최종 음성위험점수: $voiceRiskScore")
        Log.i(TAG, "📊 고위험:${highRiskCount}회 중위험:${mediumRiskCount}회 순응연속:${complianceStreak}회")

        resetCounters()
    }

    /**
     * 현재 음성 분석 위험 점수 반환
     */
    fun getVoiceRiskScore(): Int = voiceRiskScore

    /**
     * 분석 중인지 여부
     */
    fun isActive(): Boolean = isListening

    // ──────────────────────────────────────────────
    // 🧪 시뮬레이션 API (테스트용)
    // ──────────────────────────────────────────────

    /**
     * 시뮬레이션 모드 활성화
     * 실제 마이크 대신 injectText()로 텍스트를 주입
     */
    fun enableSimulation() {
        isSimulationMode = true
        Log.i(TAG, "🧪 시뮬레이션 모드 활성화")
    }

    /**
     * 시뮬레이션 모드 비활성화 (실제 마이크로 복귀)
     */
    fun disableSimulation() {
        isSimulationMode = false
        Log.i(TAG, "🧪 시뮬레이션 모드 비활성화")
    }

    /**
     * 🧪 외부에서 텍스트 주입 (시뮬레이션/테스트용)
     *
     * 사용법:
     *   VoiceAnalyzer.enableSimulation()
     *   VoiceAnalyzer.start(context)
     *   VoiceAnalyzer.injectText("검찰입니다")  // → 중위험 감지
     *   VoiceAnalyzer.injectText("안전계좌로 보내세요")  // → 고위험 감지
     */
    fun injectText(text: String) {
        Log.i(TAG, "🧪 주입: \"$text\"")
        analyzeText(text, isFinal = true)

        // 시뮬레이션 리스너에 상태 전달
        onSimulationUpdate?.invoke(
            text,
            voiceRiskScore,
            highRiskCount,
            mediumRiskCount,
            complianceStreak
        )
    }

    /**
     * 🧪 보이스피싱 시나리오 자동 재생
     *
     * 실제 보이스피싱 통화 패턴을 시뮬레이션.
     * delayMs 간격으로 텍스트가 순차 주입됨.
     *
     * @param scenario 시나리오 이름 ("검찰사칭", "대출사기", "순응패턴")
     * @param delayMs 각 텍스트 간 딜레이 (기본 2000ms)
     */
    fun playScenario(scenario: String = "검찰사칭", delayMs: Long = 2000) {
        val texts = when (scenario) {
            "검찰사칭" -> listOf(
                "여보세요",                          // 일반
                "네 누구세요",                        // 일반
                "검찰이요?",                          // 중위험: 검찰
                "네 알겠습니다",                       // 순응1
                "네 알겠습니다",                       // 순응2
                "네 알겠습니다",                       // 순응3 → 과도한 순응 감지
                "안전계좌로 보내면 되나요",              // 고위험: 안전계좌 + 보내
                "얼마를 보내면 되나요",                  // 고위험: 얼마를 보내
                "지금 바로 보내겠습니다",                // 고위험: 지금 바로 + 보내겠습니다
                "아무한테도 말하면 안 되는 거죠"          // 중위험: 아무한테도 말하면 안
            )
            "대출사기" -> listOf(
                "여보세요",
                "대출 상담이요?",                      // 저위험: 대출
                "네 알겠습니다",
                "선입금이 필요하다고요?",
                "얼마를 보내면 되나요",                  // 고위험
                "계좌번호 알려주세요",                   // 고위험: 계좌번호 알려
                "지금 바로 보내겠습니다",                // 고위험
                "비밀번호도 알려드릴까요"                 // 고위험: 비밀번호
            )
            "순응패턴" -> listOf(
                "네",                                // 순응1
                "예",                                // 순응2
                "알겠습니다",                          // 순응3 → 과도한 순응
                "네 알겠습니다",                       // 순응4
                "예 알겠습니다",                       // 순응5
                "그렇게 하겠습니다",                    // 순응6 + 중위험
                "시키는 대로 하겠습니다",               // 중위험: 시키는 대로
                "네 네 알겠습니다"                     // 순응 계속
            )
            "원격제어" -> listOf(
                "여보세요",
                "네 알겠습니다",
                "팀뷰어를 설치하라고요?",               // 고위험: 팀뷰어
                "원격으로 봐주시는 거죠?",              // 고위험: 원격
                "설치하겠습니다",                       // 고위험: 설치하겠습니다
                "비밀번호 알려드릴게요",                 // 고위험: 비밀번호
                "네 알겠습니다"
            )
            else -> listOf("시나리오 없음")
        }

        Log.i(TAG, "🧪 ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.i(TAG, "🧪 시나리오 시작: $scenario (${texts.size}단계, ${delayMs}ms 간격)")
        Log.i(TAG, "🧪 ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

        val handler = android.os.Handler(android.os.Looper.getMainLooper())

        texts.forEachIndexed { index, text ->
            handler.postDelayed({
                if (isListening) {
                    Log.i(TAG, "🧪 [${index + 1}/${texts.size}] 주입: \"$text\"")
                    injectText(text)
                }
            }, delayMs * index)
        }
    }

    /**
     * 🧪 사용 가능한 시나리오 목록
     */
    fun getAvailableScenarios(): List<String> {
        return listOf("검찰사칭", "대출사기", "순응패턴", "원격제어")
    }

    // ──────────────────────────────────────────────
    // 내부 구현
    // ──────────────────────────────────────────────

    private fun resetCounters() {
        voiceRiskScore = 0
        highRiskCount = 0
        mediumRiskCount = 0
        complianceStreak = 0
        recentTexts.clear()
    }

    private fun createRecognizerAndListen() {
        val ctx = context ?: return

        try {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(ctx)
            speechRecognizer?.setRecognitionListener(createListener())

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                // 오프라인 모드 우선 (인터넷 없어도 동작)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }

            speechRecognizer?.startListening(intent)
            isListening = true

        } catch (e: Exception) {
            Log.e(TAG, "❌ 음성인식 생성 실패: ${e.message}")
            isListening = false
        }
    }

    /**
     * 음성인식 리스너
     * - 부분 결과(실시간)와 최종 결과 모두 분석
     * - 음성인식 끝나면 자동으로 다시 시작 (연속 분석)
     */
    private fun createListener(): RecognitionListener {
        return object : RecognitionListener {

            override fun onReadyForSpeech(params: Bundle?) {
                Log.d(TAG, "🎙️ 음성 대기 중...")
            }

            override fun onBeginningOfSpeech() {
                Log.d(TAG, "🗣️ 말하기 시작")
            }

            override fun onRmsChanged(rmsdB: Float) {
                // 볼륨 변화 - 필요 시 긴장도 분석에 활용 가능
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                Log.d(TAG, "🗣️ 말하기 끝")
            }

            override fun onError(error: Int) {
                val errorMsg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "매칭 없음"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "음성 타임아웃"
                    SpeechRecognizer.ERROR_AUDIO -> "오디오 오류"
                    SpeechRecognizer.ERROR_CLIENT -> "클라이언트 오류"
                    SpeechRecognizer.ERROR_NETWORK -> "네트워크 오류"
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "네트워크 타임아웃"
                    SpeechRecognizer.ERROR_SERVER -> "서버 오류"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "인식기 바쁨"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "권한 부족"
                    else -> "알 수 없는 오류($error)"
                }
                Log.w(TAG, "⚠️ 음성인식 오류: $errorMsg")

                // 오류 후 자동 재시작 (분석 계속)
                if (isListening) {
                    restartListening()
                }
            }

            override fun onResults(results: Bundle?) {
                val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = texts?.firstOrNull() ?: ""

                if (text.isNotEmpty()) {
                    Log.i(TAG, "🗣️ 인식 결과: \"$text\"")
                    analyzeText(text, isFinal = true)
                }

                // 최종 결과 후 자동 재시작 (연속 분석)
                if (isListening) {
                    restartListening()
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val texts = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = texts?.firstOrNull() ?: ""

                if (text.isNotEmpty()) {
                    Log.d(TAG, "🗣️ 부분 인식: \"$text\"")
                    analyzeText(text, isFinal = false)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }

    /**
     * 음성인식 재시작 (약간의 딜레이 후)
     */
    private fun restartListening() {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null

            // 500ms 후 재시작
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (isListening && !isSimulationMode) {
                    createRecognizerAndListen()
                }
            }, 500)
        } catch (e: Exception) {
            Log.e(TAG, "⚠️ 재시작 오류: ${e.message}")
        }
    }

    // ──────────────────────────────────────────────
    // 텍스트 분석 엔진
    // ──────────────────────────────────────────────

    /**
     * 인식된 텍스트를 분석하여 위험도 산출
     */
    private fun analyzeText(text: String, isFinal: Boolean) {
        val lowerText = text.lowercase().trim()

        // 히스토리에 추가 (최종 결과만)
        if (isFinal) {
            recentTexts.add(lowerText)
            if (recentTexts.size > 20) {
                recentTexts.removeAt(0)
            }
        }

        // ──── 고위험 키워드 체크 ────
        var foundHigh = false
        for (keyword in HIGH_RISK_KEYWORDS) {
            if (lowerText.contains(keyword)) {
                voiceRiskScore += 30
                highRiskCount++
                foundHigh = true
                Log.e(TAG, "🔴 고위험 감지: \"$keyword\" in \"$text\" → 점수: $voiceRiskScore")
            }
        }

        // ──── 중위험 키워드 체크 ────
        var foundMedium = false
        if (!foundHigh) {
            for (keyword in MEDIUM_RISK_KEYWORDS) {
                if (lowerText.contains(keyword)) {
                    voiceRiskScore += 15
                    mediumRiskCount++
                    foundMedium = true
                    Log.w(TAG, "🟡 중위험 감지: \"$keyword\" in \"$text\" → 점수: $voiceRiskScore")
                }
            }
        }

        // ──── 순응 패턴 체크 ────
        if (isComplianceResponse(lowerText)) {
            complianceStreak++
            if (complianceStreak >= 3) {
                // 연속 3번 이상 "네", "알겠습니다" → 세뇌 의심
                voiceRiskScore += 20
                Log.e(TAG, "🔴 과도한 순응 감지 (${complianceStreak}회 연속) → 점수: $voiceRiskScore")
            }
        } else if (lowerText.length > 5) {
            // 긴 문장이 나오면 순응 카운터 리셋
            complianceStreak = 0
        }

        // ──── 문맥 패턴 체크 (최근 대화 흐름) ────
        if (isFinal) {
            checkContextPatterns()
        }

        // ──── RiskScoreEngine에 반영 ────
        updateRiskScore()
    }

    /**
     * 순응 반응인지 판별
     */
    private fun isComplianceResponse(text: String): Boolean {
        val compliancePatterns = setOf(
            "네", "예", "네네", "네 네",
            "알겠습니다", "네 알겠습니다", "예 알겠습니다",
            "그렇게 하겠습니다", "그러겠습니다",
            "알겠어요", "네 알겠어요"
        )
        return compliancePatterns.any { text.trim() == it || text.trim().startsWith(it) }
    }

    /**
     * 문맥 패턴 분석 - 최근 대화 흐름에서 복합 위험 감지
     */
    private fun checkContextPatterns() {
        if (recentTexts.size < 2) return

        val recent = recentTexts.takeLast(5).joinToString(" ")

        // 패턴 1: 기관 언급 + 송금 의사
        if (recent.containsAny("검찰", "경찰", "금감원", "수사관") &&
            recent.containsAny("보내", "송금", "이체", "입금")) {
            voiceRiskScore += 25
            Log.e(TAG, "🔴 문맥 위험: 기관사칭 + 송금의사 → 점수: $voiceRiskScore")
        }

        // 패턴 2: 비밀 유지 + 긴급성
        if (recent.containsAny("아무한테", "비밀", "말하면 안") &&
            recent.containsAny("지금", "바로", "빨리", "긴급")) {
            voiceRiskScore += 25
            Log.e(TAG, "🔴 문맥 위험: 비밀유지 + 긴급성 → 점수: $voiceRiskScore")
        }

        // 패턴 3: 원격 제어 유도
        if (recent.containsAny("팀뷰어", "원격", "애니데스크", "설치")) {
            voiceRiskScore += 30
            Log.e(TAG, "🔴 문맥 위험: 원격제어 유도 → 점수: $voiceRiskScore")
        }
    }

    /**
     * 음성 위험점수를 RiskScoreEngine에 반영
     *
     * 음성 점수 구간:
     * 0~29: 영향 없음
     * 30~59: RiskScoreEngine에 +10
     * 60~89: RiskScoreEngine에 +25
     * 90+: RiskScoreEngine에 +40 (거의 확실한 피싱)
     */
    private fun updateRiskScore() {
        val additionalScore = when {
            voiceRiskScore >= 90 -> 40
            voiceRiskScore >= 60 -> 25
            voiceRiskScore >= 30 -> 10
            else -> 0
        }

        RiskScoreEngine.setVoiceRiskScore(additionalScore)

        if (additionalScore > 0) {
            Log.w(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            Log.w(TAG, "🎙️ 음성 위험점수: $voiceRiskScore → 엔진 반영: +$additionalScore")
            Log.w(TAG, "📊 고위험:${highRiskCount} 중위험:${mediumRiskCount} 순응:${complianceStreak}연속")
            Log.w(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        }
    }

    // ──────────────────────────────────────────────
    // 유틸리티
    // ──────────────────────────────────────────────

    /** String에 여러 키워드 중 하나라도 포함되어 있는지 */
    private fun String.containsAny(vararg keywords: String): Boolean {
        return keywords.any { this.contains(it) }
    }
}