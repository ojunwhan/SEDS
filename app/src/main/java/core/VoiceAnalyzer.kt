package com.seds.app.core

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * VoiceAnalyzer v2.0 — AI 서버 연동 + 로컬 폴백 음성 분석기
 *
 * 특허 매핑: 감지부(110) → AI 음성 분석 확장
 *
 * 동작 원리:
 * 1. 통화 시작 → startAnalysis() → 서버 health 체크
 * 2. STT 텍스트 → addText() → /analyze_stream 으로 턴 누적 분석 (디바운스 0.5초)
 * 3. 서버 연결 실패 시 → 로컬 키워드 기반 폴백 분석
 * 4. 통화 종료 → stopAnalysis() → 세션 종료
 */
object VoiceAnalyzer {

    private const val TAG = "SEDS_Voice"

    // ══════════════════════════════════════════════
    //  서버 설정
    // ══════════════════════════════════════════════

    private val SERVER_URL: String get() = ServerApiClient.BASE_URL
    private const val CONNECT_TIMEOUT_MS = 3000
    private const val READ_TIMEOUT_MS = 5000
    private const val DEBOUNCE_MS = 500L

    // ══════════════════════════════════════════════
    //  콜백 & 결과 데이터
    // ══════════════════════════════════════════════

    /** 분석 결과 콜백 인터페이스 */
    interface AnalysisCallback {
        fun onResult(result: AnalysisResult)
        fun onError(error: String)
    }

    /** 분석 결과 데이터 클래스 */
    data class AnalysisResult(
        val riskLevel: String,              // SAFE / WATCH / WARNING / DANGER
        val riskScore: Float,               // 0.0 ~ 1.0
        val mlProbability: Float?,          // ML 피싱 확률 (서버 응답 시)
        val guardCall: Boolean,             // 가드콜 발동 여부
        val dangerPhrases: List<String>,    // 감지된 위험 문구
        val processingTimeMs: Float,        // 처리 시간 (ms)
        val isFromServer: Boolean = true    // 서버 응답 vs 로컬 폴백
    )

    // ══════════════════════════════════════════════
    //  내부 상태
    // ══════════════════════════════════════════════

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var context: Context? = null
    private var isSimulationMode = false
    private var isServerAvailable = false
    private var sessionId: String? = null
    private var currentCallback: AnalysisCallback? = null

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var debounceJob: Job? = null

    /** 시뮬레이션 리스너 — UI에서 실시간 상태를 받을 수 있음 */
    var onSimulationUpdate: ((text: String, score: Int, highCount: Int, medCount: Int, streak: Int) -> Unit)? = null

    // ──────────────────────────────────────────────
    // 로컬 폴백용 키워드 (서버 미연결 시)
    // ──────────────────────────────────────────────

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

    private val MEDIUM_RISK_KEYWORDS = setOf(
        "검찰", "경찰", "금감원", "금융감독원", "수사관",
        "영장", "체포", "구속", "압수수색",
        "범죄", "연루", "공범", "사기",
        "알겠습니다", "네 알겠습니다", "예 알겠습니다",
        "그렇게 하겠습니다", "시키는 대로",
        "아무한테도 말하면 안", "비밀로",
        "누구한테도 얘기하지 마"
    )

    private val LOW_RISK_KEYWORDS = setOf(
        "네", "예", "알겠습니다", "그렇습니다",
        "무슨 일이", "왜요", "어떻게 해야",
        "대출", "이자", "환급", "세금",
        "통장", "계좌", "카드"
    )

    /** 로컬 폴백 카운터 */
    private val recentTexts = mutableListOf<String>()
    private var voiceRiskScore = 0
    private var highRiskCount = 0
    private var mediumRiskCount = 0
    private var complianceStreak = 0

    /** 중복 분석 방지: 누적 텍스트 + 마지막 분석 위치 */
    private val cumulativeText = StringBuilder()
    private var lastAnalyzedLength = 0

    /** 부분 인식 중복 방지: 이전 부분 인식 텍스트 저장 */
    private var lastPartialText = ""

    /** 엔진 전달 최고점 유지 (분석 중 점수가 내려가지 않도록) */
    private var peakAdditionalScore = 0

    /** 본인확인 경계 트리거: 감지 시 이후 키워드 점수 1.5배 */
    private val IDENTITY_CHECK_PATTERNS = setOf(
        "씨 맞으시죠", "본인 맞으신가요", "본인이 맞으신가요",
        "본인 맞으시죠", "생년월일", "주민번호",
        "본인 확인", "본인확인", "성함이 어떻게",
        "이름이 어떻게", "맞으시죠"
    )
    private var isAlertMode = false

    // ══════════════════════════════════════════════
    //  공개 API
    // ══════════════════════════════════════════════

    /**
     * 분석 시작 — 통화 시작 시 호출
     * 서버 /health 체크 후 세션 생성
     */
    fun startAnalysis(ctx: Context, callback: AnalysisCallback) {
        if (isListening) {
            Log.d(TAG, "⏳ 이미 분석 중")
            return
        }

        context = ctx.applicationContext
        currentCallback = callback
        resetCounters()

        // 세션 ID 생성
        sessionId = "s_${System.currentTimeMillis()}"
        isListening = true

        // 서버 health 체크 (비동기)
        scope.launch {
            isServerAvailable = checkServerHealth()
            if (isServerAvailable) {
                Log.i(TAG, "🌐 AI 서버 연결 성공: $SERVER_URL")
            } else {
                Log.w(TAG, "⚠️ AI 서버 연결 실패 → 로컬 폴백 모드")
            }
        }

        Log.i(TAG, "🎙️ 음성 분석 시작 (세션: $sessionId)")
    }

    /**
     * 하위 호환용 start() — 기존 코드 유지
     */
    fun start(ctx: Context) {
        if (isListening) {
            Log.d(TAG, "⏳ 이미 분석 중")
            return
        }

        context = ctx.applicationContext
        resetCounters()
        sessionId = "s_${System.currentTimeMillis()}"

        // 서버 health 비동기 체크
        scope.launch {
            isServerAvailable = checkServerHealth()
            if (isServerAvailable) {
                Log.i(TAG, "🌐 AI 서버 연결 성공")
            } else {
                Log.w(TAG, "⚠️ AI 서버 미연결 → 로컬 모드")
            }
        }

        if (isSimulationMode) {
            isListening = true
            Log.i(TAG, "🎙️ 음성 분석 시작 [시뮬레이션 모드]")
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            Log.e(TAG, "❌ 음성인식 사용 불가")
            return
        }

        createRecognizerAndListen()
        Log.i(TAG, "🎙️ 음성 분석 시작")
    }

    /**
     * 텍스트 추가 — STT 결과가 나올 때마다 호출 (디바운스 0.5초)
     */
    fun addText(text: String) {
        if (!isListening || text.isBlank()) return

        // 누적 텍스트에 추가
        cumulativeText.append(text).append(" ")
        val currentLen = cumulativeText.length

        // 새로 추가된 부분만 로컬 분석
        if (currentLen > lastAnalyzedLength) {
            val newPortion = cumulativeText.substring(lastAnalyzedLength).trim()
            lastAnalyzedLength = currentLen
            if (newPortion.isNotEmpty()) {
                analyzeTextLocal(newPortion, isFinal = true)
            }
        }

        // 서버 분석은 디바운스 적용
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(DEBOUNCE_MS)
            if (isServerAvailable && sessionId != null) {
                analyzeTextServer(text)
            }
        }
    }

    /**
     * 분석 중지 — 통화 종료 시 호출
     */
    fun stopAnalysis() {
        if (!isListening) return

        // 서버 세션 종료
        val sid = sessionId
        if (isServerAvailable && sid != null) {
            scope.launch {
                try {
                    postJson("$SERVER_URL/analyze_stream", JSONObject().apply {
                        put("session_id", sid)
                        put("text", "")
                        put("action", "end")
                    })
                    Log.i(TAG, "🌐 서버 세션 종료: $sid")
                } catch (e: Exception) {
                    Log.w(TAG, "⚠️ 서버 세션 종료 실패: ${e.message}")
                }
            }
        }

        isListening = false
        isSimulationMode = false
        sessionId = null
        debounceJob?.cancel()

        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.e(TAG, "⚠️ 분석 중지 오류: ${e.message}")
        }
        speechRecognizer = null

        Log.i(TAG, "🎙️ 음성 분석 종료 — 최종 음성위험점수: $voiceRiskScore")
        Log.i(TAG, "📊 고위험:${highRiskCount}회 중위험:${mediumRiskCount}회 순응연속:${complianceStreak}회")

        currentCallback = null
        resetCounters()
    }

    /**
     * 하위 호환용 stop()
     */
    fun stop() {
        stopAnalysis()
    }

    /**
     * 단건 텍스트 분석 — 테스트용 (/analyze 호출)
     */
    fun analyzeText(text: String, callback: AnalysisCallback) {
        scope.launch {
            val startTime = System.currentTimeMillis()

            // 서버 시도
            try {
                val response = postJson("$SERVER_URL/analyze", JSONObject().apply {
                    put("text", text)
                })

                if (response != null) {
                    val result = parseAnalyzeResponse(response, startTime)
                    withContext(Dispatchers.Main) {
                        callback.onResult(result)
                    }
                    return@launch
                }
            } catch (e: Exception) {
                Log.w(TAG, "🌐 서버 분석 실패: ${e.message}")
            }

            // 로컬 폴백
            val result = analyzeTextLocalFull(text, startTime)
            withContext(Dispatchers.Main) {
                callback.onResult(result)
            }
        }
    }

    /**
     * 현재 음성 분석 위험 점수 반환
     */
    fun getVoiceRiskScore(): Int = voiceRiskScore

    /**
     * 분석 중인지 여부
     */
    fun isActive(): Boolean = isListening

    /**
     * 서버 연결 상태
     */
    fun isServerConnected(): Boolean = isServerAvailable

    // ══════════════════════════════════════════════
    //  서버 통신
    // ══════════════════════════════════════════════

    private fun checkServerHealth(): Boolean {
        return try {
            val url = URL("$SERVER_URL/health")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.requestMethod = "GET"

            val code = conn.responseCode
            conn.disconnect()
            code == 200
        } catch (e: Exception) {
            Log.w(TAG, "🌐 Health 체크 실패: ${e.message}")
            false
        }
    }

    private fun analyzeTextServer(text: String) {
        val sid = sessionId ?: return
        val startTime = System.currentTimeMillis()

        try {
            val response = postJson("$SERVER_URL/analyze_stream", JSONObject().apply {
                put("session_id", sid)
                put("text", text)
                put("speaker", "unknown")
            })

            if (response != null) {
                val result = parseStreamResponse(response, startTime)

                // 서버 ML 확률 → voiceRiskScore에 직접 가산
                val mlProb = result.mlProbability ?: 0f
                val mlBonus = when {
                    mlProb >= 0.9f -> 500   // 즉시 WARNING급
                    mlProb >= 0.7f -> 300
                    mlProb >= 0.5f -> 100
                    else -> 0
                }
                if (mlBonus > 0) {
                    voiceRiskScore += mlBonus
                    Log.e(TAG, "🤖 서버 ML 반영: 확률=${mlProb} → voiceRiskScore +$mlBonus = $voiceRiskScore")
                }

                // voiceRiskScore 기반으로 RiskScoreEngine에 반영 (최고점 유지)
                updateRiskScoreLocal()

                // 가드콜 발동 시 콜백
                CoroutineScope(Dispatchers.Main).launch {
                    currentCallback?.onResult(result)
                }

                Log.i(TAG, "🌐 서버 분석: ${result.riskLevel} (${result.riskScore}) | ML: ${result.mlProbability}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "🌐 서버 스트림 분석 실패: ${e.message}")
            isServerAvailable = false
        }
    }

    private fun postJson(urlStr: String, json: JSONObject): JSONObject? {
        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        conn.doOutput = true

        // 요청 전송
        val writer = OutputStreamWriter(conn.outputStream, "UTF-8")
        writer.write(json.toString())
        writer.flush()
        writer.close()

        val code = conn.responseCode
        if (code != 200) {
            conn.disconnect()
            return null
        }

        // 응답 읽기
        val reader = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8"))
        val sb = StringBuilder()
        var line: String?
        while (reader.readLine().also { line = it } != null) {
            sb.append(line)
        }
        reader.close()
        conn.disconnect()

        return JSONObject(sb.toString())
    }

    // ══════════════════════════════════════════════
    //  서버 응답 파싱
    // ══════════════════════════════════════════════

    private fun parseAnalyzeResponse(json: JSONObject, startTime: Long): AnalysisResult {
        val resultObj = json.optJSONObject("result") ?: JSONObject()
        val mlObj = json.optJSONObject("ml") ?: JSONObject()
        val metaObj = json.optJSONObject("meta") ?: JSONObject()
        val kwObj = json.optJSONObject("detected_keywords") ?: JSONObject()

        val dangerPhrases = mutableListOf<String>()
        val keys = kwObj.keys()
        while (keys.hasNext()) {
            val cat = keys.next()
            val catObj = kwObj.optJSONObject(cat)
            val kwArr = catObj?.optJSONArray("keywords")
            if (kwArr != null) {
                for (i in 0 until kwArr.length()) {
                    dangerPhrases.add(kwArr.optString(i, ""))
                }
            }
        }

        return AnalysisResult(
            riskLevel = resultObj.optString("risk_level", "SAFE"),
            riskScore = resultObj.optDouble("risk_score", 0.0).toFloat(),
            mlProbability = if (mlObj.has("probability")) mlObj.optDouble("probability", 0.0).toFloat() else null,
            guardCall = resultObj.optBoolean("guard_call", false),
            dangerPhrases = dangerPhrases,
            processingTimeMs = metaObj.optDouble("elapsed_ms", (System.currentTimeMillis() - startTime).toDouble()).toFloat(),
            isFromServer = true
        )
    }

    private fun parseStreamResponse(json: JSONObject, startTime: Long): AnalysisResult {
        val resultObj = json.optJSONObject("result") ?: JSONObject()
        val mlObj = json.optJSONObject("ml") ?: JSONObject()
        val metaObj = json.optJSONObject("meta") ?: JSONObject()
        val kwObj = json.optJSONObject("detected_keywords") ?: JSONObject()

        val dangerPhrases = mutableListOf<String>()
        val keys = kwObj.keys()
        while (keys.hasNext()) {
            val cat = keys.next()
            val catObj = kwObj.optJSONObject(cat)
            val kwArr = catObj?.optJSONArray("keywords")
            if (kwArr != null) {
                for (i in 0 until kwArr.length()) {
                    dangerPhrases.add(kwArr.optString(i, ""))
                }
            }
        }

        return AnalysisResult(
            riskLevel = resultObj.optString("risk_level", "SAFE"),
            riskScore = resultObj.optDouble("risk_score", 0.0).toFloat(),
            mlProbability = if (mlObj.has("probability")) mlObj.optDouble("probability", 0.0).toFloat() else null,
            guardCall = resultObj.optBoolean("guard_call", false),
            dangerPhrases = dangerPhrases,
            processingTimeMs = metaObj.optDouble("elapsed_ms", (System.currentTimeMillis() - startTime).toDouble()).toFloat(),
            isFromServer = true
        )
    }

    // ══════════════════════════════════════════════
    //  로컬 폴백 분석
    // ══════════════════════════════════════════════

    private fun analyzeTextLocalFull(text: String, startTime: Long): AnalysisResult {
        val lower = text.lowercase().trim()
        val foundPhrases = mutableListOf<String>()
        var score = 0

        for (kw in HIGH_RISK_KEYWORDS) {
            if (lower.contains(kw)) {
                score += 30
                foundPhrases.add(kw)
            }
        }
        for (kw in MEDIUM_RISK_KEYWORDS) {
            if (lower.contains(kw)) {
                score += 15
                foundPhrases.add(kw)
            }
        }

        val riskScore = (score.coerceAtMost(100) / 100f)
        val level = when {
            riskScore >= 0.50f -> "DANGER"
            riskScore >= 0.25f -> "WARNING"
            riskScore >= 0.15f -> "WATCH"
            else -> "SAFE"
        }
        val guardCall = level == "DANGER"
        val elapsed = (System.currentTimeMillis() - startTime).toFloat()

        return AnalysisResult(
            riskLevel = level,
            riskScore = riskScore,
            mlProbability = null,
            guardCall = guardCall,
            dangerPhrases = foundPhrases.distinct(),
            processingTimeMs = elapsed,
            isFromServer = false
        )
    }

    // ══════════════════════════════════════════════
    //  시뮬레이션 API (기존 호환)
    // ══════════════════════════════════════════════

    fun enableSimulation() {
        isSimulationMode = true
        Log.i(TAG, "🧪 시뮬레이션 모드 활성화")
    }

    fun disableSimulation() {
        isSimulationMode = false
        Log.i(TAG, "🧪 시뮬레이션 모드 비활성화")
    }

    fun injectText(text: String) {
        Log.i(TAG, "🧪 주입: \"$text\"")

        // addText 내부에서 중복 없이 로컬+서버 분석 수행
        addText(text)

        onSimulationUpdate?.invoke(
            text, voiceRiskScore, highRiskCount, mediumRiskCount, complianceStreak
        )
    }

    fun playScenario(scenario: String = "검찰사칭", delayMs: Long = 2000) {
        val texts = when (scenario) {
            "검찰사칭" -> listOf(
                "여보세요", "네 누구세요", "검찰이요?",
                "네 알겠습니다", "네 알겠습니다", "네 알겠습니다",
                "안전계좌로 보내면 되나요", "얼마를 보내면 되나요",
                "지금 바로 보내겠습니다", "아무한테도 말하면 안 되는 거죠"
            )
            "대출사기" -> listOf(
                "여보세요", "대출 상담이요?", "네 알겠습니다",
                "선입금이 필요하다고요?", "얼마를 보내면 되나요",
                "계좌번호 알려주세요", "지금 바로 보내겠습니다",
                "비밀번호도 알려드릴까요"
            )
            "순응패턴" -> listOf(
                "네", "예", "알겠습니다", "네 알겠습니다",
                "예 알겠습니다", "그렇게 하겠습니다",
                "시키는 대로 하겠습니다", "네 네 알겠습니다"
            )
            "원격제어" -> listOf(
                "여보세요", "네 알겠습니다", "팀뷰어를 설치하라고요?",
                "원격으로 봐주시는 거죠?", "설치하겠습니다",
                "비밀번호 알려드릴게요", "네 알겠습니다"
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

    fun getAvailableScenarios(): List<String> {
        return listOf("검찰사칭", "대출사기", "순응패턴", "원격제어")
    }

    // ══════════════════════════════════════════════
    //  로컬 텍스트 분석 엔진 (폴백 & 기존 호환)
    // ══════════════════════════════════════════════

    private fun analyzeTextLocal(text: String, isFinal: Boolean) {
        val lowerText = text.lowercase().trim()

        if (isFinal) {
            recentTexts.add(lowerText)
            if (recentTexts.size > 20) recentTexts.removeAt(0)
        }

        // ── 본인확인 경계 트리거 체크 ──
        for (pattern in IDENTITY_CHECK_PATTERNS) {
            if (lowerText.contains(pattern)) {
                if (!isAlertMode) {
                    isAlertMode = true
                    Log.e(TAG, "⚠️ 경계모드 진입: \"$pattern\" 감지 → 이후 키워드 점수 1.5배")
                }
                break
            }
        }

        // 경계모드일 때 키워드 점수 1.5배 배율
        val multiplier = if (isAlertMode) 1.5f else 1.0f

        // 고위험 키워드 체크
        var foundHigh = false
        for (keyword in HIGH_RISK_KEYWORDS) {
            if (lowerText.contains(keyword)) {
                val score = (30 * multiplier).toInt()
                voiceRiskScore += score
                highRiskCount++
                foundHigh = true
                Log.e(TAG, "🔴 고위험 감지: \"$keyword\" in \"$text\" → +$score (x${multiplier}) 점수: $voiceRiskScore")
            }
        }

        // 중위험 키워드 체크
        if (!foundHigh) {
            for (keyword in MEDIUM_RISK_KEYWORDS) {
                if (lowerText.contains(keyword)) {
                    val score = (15 * multiplier).toInt()
                    voiceRiskScore += score
                    mediumRiskCount++
                    Log.w(TAG, "🟡 중위험 감지: \"$keyword\" in \"$text\" → +$score (x${multiplier}) 점수: $voiceRiskScore")
                }
            }
        }

        // 순응 패턴 체크
        if (isComplianceResponse(lowerText)) {
            complianceStreak++
            if (complianceStreak >= 3) {
                val score = (20 * multiplier).toInt()
                voiceRiskScore += score
                Log.e(TAG, "🔴 과도한 순응 감지 (${complianceStreak}회 연속) → +$score 점수: $voiceRiskScore")
            }
        } else if (lowerText.length > 5) {
            complianceStreak = 0
        }

        if (isFinal) checkContextPatterns()

        updateRiskScoreLocal()
    }

    private fun isComplianceResponse(text: String): Boolean {
        val patterns = setOf(
            "네", "예", "네네", "네 네",
            "알겠습니다", "네 알겠습니다", "예 알겠습니다",
            "그렇게 하겠습니다", "그러겠습니다",
            "알겠어요", "네 알겠어요"
        )
        return patterns.any { text.trim() == it || text.trim().startsWith(it) }
    }

    private fun checkContextPatterns() {
        if (recentTexts.size < 2) return
        val recent = recentTexts.takeLast(5).joinToString(" ")

        if (recent.containsAny("검찰", "경찰", "금감원", "수사관") &&
            recent.containsAny("보내", "송금", "이체", "입금")) {
            voiceRiskScore += 25
            Log.e(TAG, "🔴 문맥 위험: 기관사칭 + 송금의사 → 점수: $voiceRiskScore")
        }

        if (recent.containsAny("아무한테", "비밀", "말하면 안") &&
            recent.containsAny("지금", "바로", "빨리", "긴급")) {
            voiceRiskScore += 25
            Log.e(TAG, "🔴 문맥 위험: 비밀유지 + 긴급성 → 점수: $voiceRiskScore")
        }

        if (recent.containsAny("팀뷰어", "원격", "애니데스크", "설치")) {
            voiceRiskScore += 30
            Log.e(TAG, "🔴 문맥 위험: 원격제어 유도 → 점수: $voiceRiskScore")
        }
    }

    private fun updateRiskScoreLocal() {
        val calculatedScore = when {
            voiceRiskScore >= 700 -> 70   // 극고위험 누적
            voiceRiskScore >= 500 -> 50   // 고위험 누적
            voiceRiskScore >= 300 -> 30   // 중위험 누적
            voiceRiskScore >= 150 -> 20   // 경계 누적
            voiceRiskScore >= 60  -> 10   // 초기 감지
            else -> 0
        }

        // 최고점 유지: 분석 중에는 점수가 내려가지 않음
        if (calculatedScore > peakAdditionalScore) {
            peakAdditionalScore = calculatedScore
        }

        Log.w(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.w(TAG, "🎙️ 음성 위험점수: $voiceRiskScore → 매핑: +$calculatedScore (최고: +$peakAdditionalScore)")
        Log.w(TAG, "📊 고위험:${highRiskCount} 중위험:${mediumRiskCount} 순응:${complianceStreak}연속 경계:${isAlertMode}")
        Log.w(TAG, "📡 setVoiceRiskScore($peakAdditionalScore) 호출")
        Log.w(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

        RiskScoreEngine.setVoiceRiskScore(peakAdditionalScore)
    }

    // ══════════════════════════════════════════════
    //  내부 유틸리티
    // ══════════════════════════════════════════════

    private fun resetCounters() {
        voiceRiskScore = 0
        highRiskCount = 0
        mediumRiskCount = 0
        complianceStreak = 0
        recentTexts.clear()
        cumulativeText.clear()
        lastAnalyzedLength = 0
        lastPartialText = ""
        peakAdditionalScore = 0
        isAlertMode = false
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
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }

            speechRecognizer?.startListening(intent)
            isListening = true
        } catch (e: Exception) {
            Log.e(TAG, "❌ 음성인식 생성 실패: ${e.message}")
            isListening = false
        }
    }

    private fun createListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                Log.d(TAG, "🎙️ 음성 대기 중...")
            }
            override fun onBeginningOfSpeech() {
                Log.d(TAG, "🗣️ 말하기 시작")
            }
            override fun onRmsChanged(rmsdB: Float) {}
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
                if (isListening) restartListening()
            }
            override fun onResults(results: Bundle?) {
                val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = texts?.firstOrNull() ?: ""
                if (text.isNotEmpty()) {
                    Log.i(TAG, "🗣️ 인식 결과: \"$text\"")
                    addText(text)
                }
                lastPartialText = ""  // 최종 확정 → 부분인식 리셋
                if (isListening) restartListening()
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val texts = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = texts?.firstOrNull() ?: ""
                if (text.isNotEmpty()) {
                    // 이전 부분인식 텍스트를 빼서 새로 추가된 부분만 분석
                    val newPortion = if (text.startsWith(lastPartialText)) {
                        text.substring(lastPartialText.length).trim()
                    } else {
                        text  // 완전히 새로운 인식이면 전체 사용
                    }
                    lastPartialText = text

                    if (newPortion.isNotEmpty()) {
                        Log.d(TAG, "🗣️ 부분 인식(신규): \"$newPortion\" (전체: \"$text\")")
                        analyzeTextLocal(newPortion, isFinal = false)
                    }
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }

    private fun restartListening() {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (isListening && !isSimulationMode) {
                    createRecognizerAndListen()
                }
            }, 500)
        } catch (e: Exception) {
            Log.e(TAG, "⚠️ 재시작 오류: ${e.message}")
        }
    }

    private fun String.containsAny(vararg keywords: String): Boolean {
        return keywords.any { this.contains(it) }
    }
}
