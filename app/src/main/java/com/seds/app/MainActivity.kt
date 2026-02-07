package com.seds.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 레이아웃 생성
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 50, 50, 50)
        }

        // 상태 텍스트
        val statusText = TextView(this).apply {
            text = if (isAccessibilityServiceEnabled()) {
                "✅ SEDS 접근성 서비스 활성화됨"
            } else {
                "❌ SEDS 접근성 서비스 비활성화"
            }
            textSize = 18f
            setPadding(0, 0, 0, 50)
        }

        // 버튼
        val button = Button(this).apply {
            text = "접근성 설정으로 이동"
            setOnClickListener {
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                startActivity(intent)
                Toast.makeText(this@MainActivity, "SEDS 서비스를 켜주세요", Toast.LENGTH_LONG).show()
            }
        }

        layout.addView(statusText)
        layout.addView(button)
        setContentView(layout)
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        return enabledServices.contains(packageName)
    }
}