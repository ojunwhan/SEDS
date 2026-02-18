package com.seds.app

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.seds.app.core.MockServerLockAPI
import com.seds.app.service.SedsAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class InterlockActivity : Activity() {

    private var countdown: CountDownTimer? = null
    private var vibrator: Vibrator? = null
    private val serverAPI = MockServerLockAPI()

    companion object {
        private const val TAG = "SEDS_Interlock"

        // 차단 유형 상수
        const val BLOCK_BANK = "BANK_BLOCK"
        const val BLOCK_BROWSER = "BROWSER_BLOCK"
        const val BLOCK_INSTALL = "INSTALL_BLOCK"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // ── Intent 데이터 ──
        val buttonText = intent.getStringExtra("BUTTON_TEXT") ?: "알 수 없음"
        val riskScore = intent.getIntExtra("RISK_SCORE", 0)
        val blockType = intent.getStringExtra("BLOCK_TYPE") ?: BLOCK_BANK
        val riskLevel = intent.getStringExtra("RISK_LEVEL") ?: "DANGER"

        Log.i(TAG, "🔒 InterlockActivity 생성 — 유형:$blockType 위험도:$riskLevel 점수:$riskScore")

        // ── 차단 유형별 UI 설정 ──
        val uiConfig = getBlockTypeUi(blockType, riskLevel, buttonText, riskScore)

        // ── 진동 ──
        vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        val vibPattern = if (riskLevel == "WATCH") {
            // WATCH: 짧은 진동
            longArrayOf(0, 200, 200, 200)
        } else {
            // WARNING / DANGER: 강한 반복 진동
            longArrayOf(
                0,
                200, 100, 200, 100, 200, 300,
                500, 100, 500, 100, 500, 300,
                200, 100, 200, 100, 200, 500
            )
        }
        val vibRepeat = if (riskLevel == "WATCH") -1 else 0  // WATCH: 1회, 나머지: 반복
        vibrator?.vibrate(VibrationEffect.createWaveform(vibPattern, vibRepeat))

        // ── 은행 서버 통보 (은행 차단만) ──
        if (blockType == BLOCK_BANK) {
            notifyBankServer(buttonText, riskScore)
        }

        // ── UI 빌드 ──
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(uiConfig.bgColor)
            setPadding(50, 100, 50, 100)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val icon = TextView(this).apply {
            text = uiConfig.icon
            textSize = 72f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 20)
        }

        val title = TextView(this).apply {
            text = uiConfig.title
            textSize = 36f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 30)
        }

        val scoreText = TextView(this).apply {
            text = "위험도: ${riskScore}점 [$riskLevel]"
            textSize = 22f
            setTextColor(Color.parseColor("#FFFF00"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 30)
        }

        val message = TextView(this).apply {
            text = uiConfig.message
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 30)
        }

        layout.addView(icon)
        layout.addView(title)
        layout.addView(scoreText)
        layout.addView(message)

        // ── WATCH 레벨: "무시하고 계속" 버튼 즉시 활성화 ──
        if (riskLevel == "WATCH") {
            val ignoreButton = Button(this).apply {
                text = "괜찮아요, 무시하고 계속"
                textSize = 18f
                isEnabled = true
                setBackgroundColor(Color.parseColor("#FF9500"))
                setTextColor(Color.WHITE)
                setPadding(0, 30, 0, 30)
                setOnClickListener {
                    Log.i(TAG, "🟡 WATCH — 사용자가 무시 선택")
                    vibrator?.cancel()
                    SedsAccessibilityService.resetInterlockFlag()
                    finish()
                }
            }
            layout.addView(ignoreButton)

            // 돌아가기 버튼도 추가
            val backButton = Button(this).apply {
                text = "🚫 돌아가기 (안전)"
                textSize = 18f
                isEnabled = true
                setBackgroundColor(Color.parseColor("#34C759"))
                setTextColor(Color.WHITE)
                setPadding(0, 30, 0, 30)
                setOnClickListener {
                    Log.i(TAG, "🟢 WATCH — 사용자가 돌아가기 선택")
                    vibrator?.cancel()
                    SedsAccessibilityService.resetInterlockFlag()
                    finish()
                }
            }
            layout.addView(backButton)

        } else {
            // ── WARNING / DANGER: 카운트다운 후 확인 ──

            if (blockType == BLOCK_BANK) {
                val bankStatusText = TextView(this).apply {
                    text = "🏦 은행 통보 중..."
                    textSize = 16f
                    setTextColor(Color.parseColor("#FFD700"))
                    gravity = Gravity.CENTER
                    setPadding(0, 0, 0, 30)
                }
                layout.addView(bankStatusText)
            }

            val countdownSec = if (riskLevel == "DANGER") 15 else 10
            val countdownText = TextView(this).apply {
                text = countdownSec.toString()
                textSize = 56f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(0, 20, 0, 40)
            }
            layout.addView(countdownText)

            val confirmButton = Button(this).apply {
                text = "확인 (${countdownSec}초 대기)"
                textSize = 20f
                isEnabled = false
                setBackgroundColor(Color.parseColor("#666666"))
                setTextColor(Color.WHITE)
                setPadding(0, 30, 0, 30)
                setOnClickListener {
                    vibrator?.cancel()
                    if (blockType == BLOCK_BANK) {
                        releaseBankLock()
                    }
                    SedsAccessibilityService.resetInterlockFlag()
                    finish()
                }
            }
            layout.addView(confirmButton)

            countdown = object : CountDownTimer(countdownSec * 1000L, 1000) {
                override fun onTick(millisUntilFinished: Long) {
                    val seconds = (millisUntilFinished / 1000).toInt()
                    countdownText.text = seconds.toString()
                    confirmButton.text = "확인 (${seconds}초 대기)"
                }

                override fun onFinish() {
                    countdownText.text = "✅"
                    confirmButton.text = "확인 (안전하다면 계속)"
                    confirmButton.isEnabled = true
                    confirmButton.setBackgroundColor(Color.parseColor("#34C759"))
                }
            }.start()
        }

        setContentView(layout)
    }

    // ══════════════════════════════════════════════
    //  차단 유형별 UI 설정
    // ══════════════════════════════════════════════

    private data class BlockUiConfig(
        val icon: String,
        val title: String,
        val message: String,
        val bgColor: Int
    )

    private fun getBlockTypeUi(
        blockType: String,
        riskLevel: String,
        reason: String,
        riskScore: Int
    ): BlockUiConfig {
        return when (blockType) {
            BLOCK_BROWSER -> {
                val bgColor = when (riskLevel) {
                    "WATCH" -> Color.parseColor("#FF9500")   // 주황
                    "WARNING" -> Color.parseColor("#FF6B00") // 진한 주황
                    else -> Color.parseColor("#FF3B30")      // 빨강 (DANGER)
                }
                BlockUiConfig(
                    icon = "🌐",
                    title = if (riskLevel == "WATCH") "⚠️ 링크 접속 경고" else "🚫 링크 접속 차단",
                    message = when (riskLevel) {
                        "WATCH" ->
                            "보이스피싱 의심 통화 중\n" +
                                    "웹 브라우저 접속이 감지되었습니다.\n\n" +
                                    "감지: $reason\n\n" +
                                    "피싱범이 악성 링크를 보내\n" +
                                    "개인정보를 탈취할 수 있습니다.\n\n" +
                                    "정말 괜찮다면 아래 버튼을 누르세요."
                        "WARNING" ->
                            "⚠️ 보이스피싱 의심 통화 중\n" +
                                    "링크 접속이 차단되었습니다!\n\n" +
                                    "감지: $reason\n\n" +
                                    "통화 중 링크 클릭은 매우 위험합니다.\n" +
                                    "전화를 끊고 다시 확인하세요."
                        else ->
                            "🚨 보이스피싱 고위험 통화 중\n" +
                                    "링크 접속이 긴급 차단되었습니다!\n\n" +
                                    "감지: $reason\n\n" +
                                    "즉시 전화를 끊으세요!\n" +
                                    "112에 신고하세요."
                    },
                    bgColor = bgColor
                )
            }

            BLOCK_INSTALL -> {
                val bgColor = when (riskLevel) {
                    "WATCH" -> Color.parseColor("#FF9500")
                    "WARNING" -> Color.parseColor("#CC0000")
                    else -> Color.parseColor("#990000")      // 더 진한 빨강
                }
                BlockUiConfig(
                    icon = "📦",
                    title = if (riskLevel == "WATCH") "⚠️ 앱 설치 경고" else "🚨 앱 설치 차단",
                    message = when (riskLevel) {
                        "WATCH" ->
                            "보이스피싱 의심 통화 중\n" +
                                    "앱 설치가 감지되었습니다.\n\n" +
                                    "감지: $reason\n\n" +
                                    "피싱범이 악성 앱 설치를 유도할 수 있습니다.\n" +
                                    "출처를 확인한 후 설치하세요."
                        "WARNING" ->
                            "🚨 보이스피싱 의심 통화 중\n" +
                                    "앱 설치가 차단되었습니다!\n\n" +
                                    "감지: $reason\n\n" +
                                    "통화 중 앱 설치는 매우 위험합니다!\n" +
                                    "원격제어 앱일 수 있습니다.\n" +
                                    "전화를 끊고 다시 확인하세요."
                        else ->
                            "🚨🚨 긴급!\n" +
                                    "보이스피싱 고위험 통화 중\n" +
                                    "앱 설치가 긴급 차단되었습니다!\n\n" +
                                    "감지: $reason\n\n" +
                                    "악성 앱(원격제어/키로거)이 의심됩니다.\n" +
                                    "즉시 전화를 끊으세요!\n" +
                                    "112에 신고하세요."
                    },
                    bgColor = bgColor
                )
            }

            else -> {
                // BANK_BLOCK (기존)
                BlockUiConfig(
                    icon = "⚠️",
                    title = "🚨 송금 차단",
                    message = "보이스피싱이 의심됩니다!\n\n" +
                            "감지된 행동: $reason\n\n" +
                            "통화 중 송금은 매우 위험합니다.\n" +
                            "전화를 끊고 다시 확인하세요.\n\n" +
                            "은행에 자동 통보되었습니다.",
                    bgColor = Color.parseColor("#FF3B30")
                )
            }
        }
    }

    // ══════════════════════════════════════════════
    //  서버 통신
    // ══════════════════════════════════════════════

    private fun notifyBankServer(reason: String, riskScore: Int) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val result = serverAPI.activateLock(
                    userId = "device_${Build.SERIAL}",
                    reason = "보이스피싱 의심: $reason",
                    riskScore = riskScore,
                    timestamp = System.currentTimeMillis()
                )
                Log.i(TAG, "🏦 은행 통보 결과: ${result.message}")
            } catch (e: Exception) {
                Log.e(TAG, "🏦 은행 통보 실패: ${e.message}")
            }
        }
    }

    private fun releaseBankLock() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val result = serverAPI.deactivateLock(
                    userId = "device_${Build.SERIAL}",
                    reason = "사용자 확인 완료"
                )
                Log.i(TAG, "🏦 은행 잠금 해제: ${result.message}")
            } catch (e: Exception) {
                Log.e(TAG, "🏦 은행 잠금 해제 실패: ${e.message}")
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // 뒤로가기 차단 (WARNING/DANGER 레벨에서)
        val riskLevel = intent.getStringExtra("RISK_LEVEL") ?: "DANGER"
        if (riskLevel == "WATCH") {
            // WATCH 레벨에서는 뒤로가기 허용
            vibrator?.cancel()
            SedsAccessibilityService.resetInterlockFlag()
            finish()
        }
        // WARNING/DANGER 에서는 차단
    }

    override fun onPause() {
        super.onPause()
        // 화면이 가려지거나 다른 앱으로 전환될 때 플래그 해제
        SedsAccessibilityService.resetInterlockFlag()
        Log.d(TAG, "🔓 onPause — 인터락 플래그 해제")
    }

    override fun onDestroy() {
        countdown?.cancel()
        vibrator?.cancel()
        // Activity가 파괴될 때 반드시 플래그 해제 (시스템 킬 등 대비)
        SedsAccessibilityService.resetInterlockFlag()
        Log.d(TAG, "🔓 onDestroy — 인터락 플래그 해제")
        super.onDestroy()
    }
}
