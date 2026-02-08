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

        val buttonText = intent.getStringExtra("BUTTON_TEXT") ?: "알 수 없음"
        val riskScore = intent.getIntExtra("RISK_SCORE", 0)

        vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        val pattern = longArrayOf(
            0,
            200, 100,
            200, 100,
            200, 300,
            500, 100,
            500, 100,
            500, 300,
            200, 100,
            200, 100,
            200, 500
        )
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))

        notifyBankServer(buttonText, riskScore)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FF3B30"))
            setPadding(50, 100, 50, 100)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val icon = TextView(this).apply {
            text = "⚠️"
            textSize = 72f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 20)
        }

        val title = TextView(this).apply {
            text = "🚨 송금 차단"
            textSize = 36f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 30)
        }

        val scoreText = TextView(this).apply {
            text = "위험도: ${riskScore}/100"
            textSize = 22f
            setTextColor(Color.parseColor("#FFFF00"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 30)
        }

        val message = TextView(this).apply {
            text = "보이스피싱이 의심됩니다!\n\n" +
                    "감지된 행동: $buttonText\n\n" +
                    "통화 중 송금은 매우 위험합니다.\n" +
                    "전화를 끊고 다시 확인하세요.\n\n" +
                    "은행에 자동 통보되었습니다."
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 30)
        }

        val bankStatusText = TextView(this).apply {
            text = "🏦 은행 통보 중..."
            textSize = 16f
            setTextColor(Color.parseColor("#FFD700"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 30)
        }

        val countdownText = TextView(this).apply {
            text = "10"
            textSize = 56f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 40)
        }

        val confirmButton = Button(this).apply {
            text = "확인 (10초 대기)"
            textSize = 20f
            isEnabled = false
            setBackgroundColor(Color.parseColor("#666666"))
            setTextColor(Color.WHITE)
            setPadding(0, 30, 0, 30)
            setOnClickListener {
                vibrator?.cancel()
                releaseBankLock()
                SedsAccessibilityService.resetInterlockFlag()
                finish()
            }
        }

        layout.addView(icon)
        layout.addView(title)
        layout.addView(scoreText)
        layout.addView(message)
        layout.addView(bankStatusText)
        layout.addView(countdownText)
        layout.addView(confirmButton)

        setContentView(layout)

        countdown = object : CountDownTimer(10000, 1000) {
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
        // 뒤로가기 차단
    }

    override fun onDestroy() {
        countdown?.cancel()
        vibrator?.cancel()
        super.onDestroy()
    }
}