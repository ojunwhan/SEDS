package com.seds.app
import androidx.activity.ComponentActivity
import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.seds.app.core.PhoneStateReceiver
import com.seds.app.core.RiskScoreEngine
import com.seds.app.core.VoiceAnalyzer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

class TestSimulatorActivity : ComponentActivity() {

    companion object {
        private const val TAG = "SEDS_Simulator"
    }

    enum class Scenario {
        NORMAL_TRANSFER,           // 일반 이체
        VOICE_PHISHING_CALL,       // 보이스피싱
        CALL_WITHOUT_TRANSFER,     // 통화만
        TRANSFER_WITHOUT_CALL,     // 이체만
        RANDOM_TEST_10,            // 랜덤 10회
        STRESS_TEST_100            // 스트레스 100회
    }

    private lateinit var statusText: TextView
    private lateinit var scoreText: TextView
    private lateinit var voiceScoreText: TextView
    private lateinit var logText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scrollView = ScrollView(this)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 50, 50, 50)

            // 타이틀
            addView(TextView(this@TestSimulatorActivity).apply {
                text = "🧪 SEDS 테스트 시뮬레이터"
                textSize = 24f
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 0, 0, 30)
            })

            // 상태 표시
            statusText = TextView(this@TestSimulatorActivity).apply {
                text = "상태: 대기 중"
                textSize = 18f
                setPadding(0, 0, 0, 10)
            }
            addView(statusText)

            // 위험도 점수 표시
            scoreText = TextView(this@TestSimulatorActivity).apply {
                text = "위험도: 0점"
                textSize = 18f
                setTextColor(Color.GREEN)
                setPadding(0, 0, 0, 10)
            }
            addView(scoreText)

            // 음성 AI 점수 표시
            voiceScoreText = TextView(this@TestSimulatorActivity).apply {
                text = "🎙️ 음성AI: 0점 (고:0 중:0 순응:0)"
                textSize = 14f
                setTextColor(Color.GRAY)
                setPadding(0, 0, 0, 20)
            }
            addView(voiceScoreText)

            // ──── 섹션: 기본 테스트 ────
            addSectionTitle("📋 기본 시나리오")

            addButton("🔴 보이스피싱 시뮬레이션") {
                runScenario(Scenario.VOICE_PHISHING_CALL)
            }

            addButton("✅ 일반 이체 시뮬레이션") {
                runScenario(Scenario.NORMAL_TRANSFER)
            }

            addButton("📞 통화만 (이체 없음)") {
                runScenario(Scenario.CALL_WITHOUT_TRANSFER)
            }

            addButton("💰 이체만 (통화 없음)") {
                runScenario(Scenario.TRANSFER_WITHOUT_CALL)
            }

            // ──── 섹션: AI 음성 시뮬레이션 ────
            addSectionTitle("🎙️ AI 음성 시뮬레이션")

            addButton("🔴 검찰사칭 시나리오", Color.rgb(200, 50, 50)) {
                runVoiceScenario("검찰사칭")
            }

            addButton("🟠 대출사기 시나리오", Color.rgb(200, 120, 50)) {
                runVoiceScenario("대출사기")
            }

            addButton("🟡 순응패턴 시나리오", Color.rgb(180, 180, 50)) {
                runVoiceScenario("순응패턴")
            }

            addButton("🟣 원격제어 시나리오", Color.rgb(150, 50, 200)) {
                runVoiceScenario("원격제어")
            }

            addButton("🎙️ 실시간 마이크 테스트 (10초)", Color.rgb(50, 150, 50)) {
                runLiveMicTest()
            }

            // ──── 섹션: 스트레스 테스트 ────
            addSectionTitle("⚡ 스트레스 테스트")

            addButton("🎲 랜덤 테스트 (10회)") {
                runScenario(Scenario.RANDOM_TEST_10)
            }

            addButton("🧪 스트레스 테스트 (100회)") {
                runScenario(Scenario.STRESS_TEST_100)
            }

            addButton("🔄 초기화") {
                reset()
            }

            // 로그 영역
            addView(TextView(this@TestSimulatorActivity).apply {
                text = "━━━━━━━━━ 로그 ━━━━━━━━━"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 30, 0, 10)
            })

            logText = TextView(this@TestSimulatorActivity).apply {
                text = "대기 중...\n"
                textSize = 11f
                setPadding(0, 0, 0, 0)
                setTextColor(Color.DKGRAY)
            }
            addView(logText)
        }

        scrollView.addView(layout)
        setContentView(scrollView)
    }

    private fun LinearLayout.addSectionTitle(title: String) {
        addView(TextView(context).apply {
            text = title
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 30, 0, 10)
            setTextColor(Color.DKGRAY)
        })
    }

    private fun LinearLayout.addButton(text: String, bgColor: Int? = null, onClick: () -> Unit) {
        addView(Button(context).apply {
            this.text = text
            textSize = 14f
            setPadding(20, 15, 20, 15)
            if (bgColor != null) {
                setBackgroundColor(bgColor)
                setTextColor(Color.WHITE)
            }
            setOnClickListener { onClick() }
        })
    }

    // ──────────────────────────────────────────────
    // AI 음성 시뮬레이션
    // ──────────────────────────────────────────────

    private fun runVoiceScenario(scenarioName: String) {
        lifecycleScope.launch {
            reset()
            delay(300)

            updateStatus("🎙️ AI 음성 시나리오: $scenarioName")
            addLog("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            addLog("🎙️ AI 음성 시나리오: $scenarioName")
            addLog("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

            // 1. 통화 상태 시뮬레이션 (실제 통화 없이)
            addLog("📞 통화 시작 시뮬레이션...")
            PhoneStateReceiver.isOnCall = true
            RiskScoreEngine.setCallState(true)
            updateAllScores()
            delay(500)

            // 2. VoiceAnalyzer 시뮬레이션 모드로 시작
            VoiceAnalyzer.enableSimulation()

            // 시뮬레이션 콜백 연결 - UI 실시간 업데이트
            VoiceAnalyzer.onSimulationUpdate = { text, vScore, high, med, streak ->
                runOnUiThread {
                    voiceScoreText.text = "🎙️ 음성AI: ${vScore}점 (고:$high 중:$med 순응:$streak)"
                    voiceScoreText.setTextColor(when {
                        vScore >= 90 -> Color.RED
                        vScore >= 60 -> Color.rgb(255, 165, 0)
                        vScore >= 30 -> Color.YELLOW
                        else -> Color.GRAY
                    })
                    addLog("  🗣️ \"$text\" → 음성:${vScore}점")
                    updateAllScores()
                }
            }

            VoiceAnalyzer.start(this@TestSimulatorActivity)
            delay(500)

            addLog("🎙️ 시나리오 재생 시작 (2초 간격)...")
            addLog("")

            // 3. 시나리오 자동 재생
            VoiceAnalyzer.playScenario(scenarioName, 2000)

            // 시나리오 길이에 따라 대기
            val scenarioTexts = when (scenarioName) {
                "검찰사칭" -> 10
                "대출사기" -> 8
                "순응패턴" -> 8
                "원격제어" -> 7
                else -> 10
            }
            val totalWait = (scenarioTexts * 2000L) + 2000L
            delay(totalWait)

            // 4. 결과 확인
            val finalVoiceScore = VoiceAnalyzer.getVoiceRiskScore()
            val finalTotalScore = RiskScoreEngine.getCurrentScore()
            val finalState = RiskScoreEngine.getCurrentState()

            addLog("")
            addLog("━━━━━━━━ 결과 ━━━━━━━━")
            addLog("🎙️ 음성 점수: ${finalVoiceScore}")
            addLog("📊 총 위험도: ${finalTotalScore}점")
            addLog("🎯 최종 상태: $finalState")

            if (finalState == RiskScoreEngine.RiskState.S3_CRITICAL) {
                addLog("✅ 인터락 발동 조건 충족!")
                updateStatus("✅ 인터락 발동! ($scenarioName)")
            } else {
                addLog("⚠️ 인터락 미발동 (점수 부족)")
                updateStatus("⚠️ 미발동 - 점수: $finalTotalScore")
            }

            // 5. 정리 (통화 상태는 유지하여 은행앱 진입 테스트 가능)
            VoiceAnalyzer.onSimulationUpdate = null
            // VoiceAnalyzer.stop()  // 일부러 안 멈춤 - 은행앱 진입 시 인터락 테스트 가능
            // PhoneStateReceiver.isOnCall = false  // 통화 상태도 유지

            addLog("")
            addLog("💡 은행앱 열어서 인터락 테스트 가능!")
            addLog("💡 초기화 버튼으로 상태 리셋")
        }
    }

    /**
     * 실시간 마이크 테스트 (10초)
     * 실제 마이크로 음성 캡처 → 키워드 감지 테스트
     */
    private fun runLiveMicTest() {
        lifecycleScope.launch {
            reset()
            delay(300)

            updateStatus("🎙️ 실시간 마이크 테스트 (10초)")
            addLog("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            addLog("🎙️ 실시간 마이크 테스트")
            addLog("📢 10초간 마이크로 음성을 분석합니다")
            addLog("💡 \"검찰\", \"안전계좌\", \"보내겠습니다\" 등을 말해보세요")
            addLog("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

            // 통화 상태 시뮬레이션
            PhoneStateReceiver.isOnCall = true
            RiskScoreEngine.setCallState(true)

            // 실제 마이크 모드로 시작 (시뮬레이션 아님)
            VoiceAnalyzer.disableSimulation()
            VoiceAnalyzer.start(this@TestSimulatorActivity)

            // 10초 동안 1초마다 상태 업데이트
            for (i in 10 downTo 1) {
                delay(1000)
                val vScore = VoiceAnalyzer.getVoiceRiskScore()
                val totalScore = RiskScoreEngine.getCurrentScore()
                val state = RiskScoreEngine.getCurrentState()

                runOnUiThread {
                    voiceScoreText.text = "🎙️ 음성AI: ${vScore}점 | 남은시간: ${i}초"
                    updateAllScores()
                }
                addLog("  ⏱️ ${i}초 남음 - 음성:${vScore} 총:${totalScore} ($state)")
            }

            // 결과
            val finalVoiceScore = VoiceAnalyzer.getVoiceRiskScore()
            val finalTotalScore = RiskScoreEngine.getCurrentScore()

            addLog("")
            addLog("━━━━━━━━ 결과 ━━━━━━━━")
            addLog("🎙️ 음성 점수: $finalVoiceScore")
            addLog("📊 총 위험도: $finalTotalScore")

            VoiceAnalyzer.stop()
            PhoneStateReceiver.isOnCall = false
            RiskScoreEngine.setCallState(false)
            updateAllScores()

            updateStatus("🎙️ 마이크 테스트 완료")
        }
    }

    // ──────────────────────────────────────────────
    // 기존 시나리오 (유지)
    // ──────────────────────────────────────────────

    private fun runScenario(scenario: Scenario) {
        lifecycleScope.launch {
            when (scenario) {
                Scenario.VOICE_PHISHING_CALL -> runPhishingScenario()
                Scenario.NORMAL_TRANSFER -> runNormalTransferScenario()
                Scenario.CALL_WITHOUT_TRANSFER -> runCallOnlyScenario()
                Scenario.TRANSFER_WITHOUT_CALL -> runTransferOnlyScenario()
                Scenario.RANDOM_TEST_10 -> runRandomScenarios(10)
                Scenario.STRESS_TEST_100 -> runStressTest(100)
            }
        }
    }

    private suspend fun runPhishingScenario() {
        updateStatus("🔴 보이스피싱 시나리오 시작")
        addLog("━━━━━━━━━━━━━━━━━━━━━━━")
        addLog("🔴 시나리오: 보이스피싱")

        addLog("1️⃣ 전화 받기...")
        simulateCall(true)
        updateAllScores()
        delay(2000)

        addLog("2️⃣ 통화 중 은행 앱 실행...")
        simulateBankApp(true)
        updateAllScores()
        delay(2000)

        addLog("3️⃣ 이체 화면 진입...")
        simulateTransferScreen(true)
        updateAllScores()
        delay(2000)

        val state = RiskScoreEngine.getCurrentState()
        val score = RiskScoreEngine.getCurrentScore()

        addLog("━━━━━━━━━━━━━━━━━━━━━━━")
        addLog("📊 최종 점수: ${score}점")
        addLog("🎯 최종 상태: $state")

        if (state == RiskScoreEngine.RiskState.S3_CRITICAL) {
            addLog("✅ 테스트 성공: 인터락 발동 예상")
            updateStatus("✅ 테스트 성공")
        } else {
            addLog("❌ 테스트 실패: 인터락 발동 안 됨")
            updateStatus("❌ 테스트 실패")
        }

        delay(2000)
        cleanup()
    }

    private suspend fun runNormalTransferScenario() {
        updateStatus("✅ 일반 이체 시나리오")
        addLog("━━━━━━━━━━━━━━━━━━━━━━━")
        addLog("✅ 시나리오: 일반 이체")

        addLog("1️⃣ 은행 앱 실행...")
        simulateBankApp(true)
        updateAllScores()
        delay(2000)

        addLog("2️⃣ 이체 화면 진입...")
        simulateTransferScreen(true)
        updateAllScores()
        delay(2000)

        val state = RiskScoreEngine.getCurrentState()
        val score = RiskScoreEngine.getCurrentScore()

        addLog("━━━━━━━━━━━━━━━━━━━━━━━")
        addLog("📊 최종 점수: ${score}점")
        addLog("🎯 최종 상태: $state")

        if (state != RiskScoreEngine.RiskState.S3_CRITICAL) {
            addLog("✅ 테스트 성공: 차단 안 됨")
            updateStatus("✅ 테스트 성공")
        } else {
            addLog("❌ 테스트 실패: 오탐 발생")
            updateStatus("❌ 오탐")
        }

        delay(2000)
        cleanup()
    }

    private suspend fun runCallOnlyScenario() {
        updateStatus("📞 통화만 시나리오")
        addLog("━━━━━━━━━━━━━━━━━━━━━━━")
        addLog("📞 시나리오: 통화만")

        addLog("1️⃣ 전화 받기...")
        simulateCall(true)
        updateAllScores()
        delay(2000)

        addLog("2️⃣ 은행 앱 실행...")
        simulateBankApp(true)
        updateAllScores()
        delay(2000)

        addLog("3️⃣ 잔액 조회만...")
        delay(2000)

        val score = RiskScoreEngine.getCurrentScore()
        addLog("📊 최종 점수: ${score}점")
        addLog("✅ 이체 없으므로 차단 안 됨")

        delay(2000)
        cleanup()
    }

    private suspend fun runTransferOnlyScenario() {
        updateStatus("💰 이체만 시나리오")
        addLog("━━━━━━━━━━━━━━━━━━━━━━━")
        addLog("💰 시나리오: 이체만")

        addLog("1️⃣ 은행 앱 실행...")
        simulateBankApp(true)
        updateAllScores()
        delay(2000)

        addLog("2️⃣ 이체 화면 진입...")
        simulateTransferScreen(true)
        updateAllScores()
        delay(2000)

        val score = RiskScoreEngine.getCurrentScore()
        addLog("📊 최종 점수: ${score}점")
        addLog("✅ 통화 없으므로 차단 안 됨")

        delay(2000)
        cleanup()
    }

    private suspend fun runRandomScenarios(count: Int) {
        updateStatus("🎲 랜덤 테스트 시작")
        addLog("━━━━━━━━━━━━━━━━━━━━━━━")
        addLog("🎲 랜덤 ${count}회 실행")

        var success = 0
        var fail = 0

        repeat(count) { i ->
            addLog("\n[${i + 1}/$count]")

            val isPhishing = Random.nextBoolean()

            if (isPhishing) {
                simulateCall(true)
                simulateBankApp(true)
                simulateTransferScreen(true)
                delay(500)

                if (RiskScoreEngine.getCurrentState() == RiskScoreEngine.RiskState.S3_CRITICAL) {
                    success++
                    addLog("  ✅ 보이스피싱 감지")
                } else {
                    fail++
                    addLog("  ❌ 미탐")
                }
            } else {
                simulateBankApp(true)
                if (Random.nextBoolean()) simulateTransferScreen(true)
                delay(500)

                if (RiskScoreEngine.getCurrentState() != RiskScoreEngine.RiskState.S3_CRITICAL) {
                    success++
                    addLog("  ✅ 정상 허용")
                } else {
                    fail++
                    addLog("  ❌ 오탐")
                }
            }

            cleanup()
            delay(200)
        }

        addLog("━━━━━━━━━━━━━━━━━━━━━━━")
        addLog("📊 결과: $success/$count")
        addLog("정확도: ${success * 100 / count}%")

        updateStatus("🎲 완료: $success/$count")
    }

    private suspend fun runStressTest(count: Int) {
        updateStatus("🧪 스트레스 테스트")
        addLog("🧪 스트레스 ${count}회")

        val start = System.currentTimeMillis()
        runRandomScenarios(count)
        val elapsed = System.currentTimeMillis() - start

        addLog("⏱️ 소요: ${elapsed / 1000}초")
        addLog("⚡ 평균: ${elapsed / count}ms")
    }

    // ──────────────────────────────────────────────
    // 유틸리티
    // ──────────────────────────────────────────────

    private fun simulateCall(active: Boolean) {
        PhoneStateReceiver.isOnCall = active
        RiskScoreEngine.setCallState(active)
        Log.i(TAG, "📞 통화: $active")
    }

    private fun simulateBankApp(active: Boolean) {
        RiskScoreEngine.setBankAppState(active)
        Log.i(TAG, "🏦 은행앱: $active")
    }

    private fun simulateTransferScreen(active: Boolean) {
        RiskScoreEngine.setTransferScreenState(active)
        Log.i(TAG, "💰 이체: $active")
    }

    private fun updateStatus(status: String) {
        runOnUiThread {
            statusText.text = "상태: $status"
        }
    }

    private fun updateAllScores() {
        val score = RiskScoreEngine.getCurrentScore()
        val state = RiskScoreEngine.getCurrentState()
        val breakdown = RiskScoreEngine.getScoreBreakdown()

        runOnUiThread {
            scoreText.text = "위험도: ${score}점 ($state)"
            scoreText.setTextColor(when (state) {
                RiskScoreEngine.RiskState.S0_NORMAL -> Color.GREEN
                RiskScoreEngine.RiskState.S1_MONITORING -> Color.YELLOW
                RiskScoreEngine.RiskState.S2_SUSPICIOUS -> Color.rgb(255, 165, 0)
                RiskScoreEngine.RiskState.S3_CRITICAL -> Color.RED
            })

            if (breakdown.isNotEmpty()) {
                scoreText.text = "${scoreText.text}\n📋 $breakdown"
            }
        }
    }

    private fun addLog(message: String) {
        runOnUiThread {
            val current = logText.text.toString()
            val lines = current.split("\n")
            val newLines = if (lines.size > 30) {
                lines.takeLast(30) + message
            } else {
                lines + message
            }
            logText.text = newLines.joinToString("\n")
        }
        Log.i(TAG, message)
    }

    private fun cleanup() {
        VoiceAnalyzer.stop()
        PhoneStateReceiver.isOnCall = false
        RiskScoreEngine.reset()
        updateAllScores()
        runOnUiThread {
            voiceScoreText.text = "🎙️ 음성AI: 0점 (고:0 중:0 순응:0)"
            voiceScoreText.setTextColor(Color.GRAY)
        }
    }

    private fun reset() {
        cleanup()
        updateStatus("대기 중")
        logText.text = "대기 중...\n"
        addLog("🔄 초기화 완료")
    }
}