package com.seds.app

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.CountDownTimer
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class InterlockActivity : Activity() {

    private var countdown: CountDownTimer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val buttonText = intent.getStringExtra("BUTTON_TEXT") ?: "알 수 없음"

        // 🔴 전체 화면 빨간 배경
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FF3B30"))
            setPadding(50, 100, 50, 100)
        }

        // 경고 제목
        val title = TextView(this).apply {
            text = "🚨 송금 차단"
            textSize = 32f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 50)
        }

        // 경고 메시지
        val message = TextView(this).apply {
            text = "위험한 버튼이 감지되었습니다.\n\n" +
                    "버튼: $buttonText\n\n" +
                    "이 작업이 정말 안전한지\n" +
                    "다시 한번 확인하세요.\n\n" +
                    "10초 후 자동으로 닫힙니다."
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 50)
        }

        // 카운트다운 텍스트
        val countdownText = TextView(this).apply {
            text = "10"
            textSize = 48f
            setTextColor(Color.WHITE)
            setPadding(0, 30, 0, 30)
        }

        // 확인 버튼
        val confirmButton = Button(this).apply {
            text = "확인 (10초 대기)"
            textSize = 20f
            isEnabled = false
            setOnClickListener {
                finish()
            }
        }

        layout.addView(title)
        layout.addView(message)
        layout.addView(countdownText)
        layout.addView(confirmButton)

        setContentView(layout)

        // 10초 카운트다운
        countdown = object : CountDownTimer(10000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val seconds = (millisUntilFinished / 1000).toInt()
                countdownText.text = seconds.toString()
                confirmButton.text = "확인 (${seconds}초 대기)"
            }

            override fun onFinish() {
                countdownText.text = "✅"
                confirmButton.text = "확인"
                confirmButton.isEnabled = true
            }
        }.start()
    }

    override fun onDestroy() {
        countdown?.cancel()
        super.onDestroy()
    }
}