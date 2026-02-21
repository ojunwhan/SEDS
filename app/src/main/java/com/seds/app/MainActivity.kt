package com.seds.app

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.seds.app.core.PhoneStateReceiver
import com.seds.app.core.RiskScoreEngine
import com.seds.app.service.SedsAccessibilityService

class MainActivity : Activity() {

    companion object {
        private const val PHONE_PERMISSION_CODE = 100
    }

    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 50, 50, 50)
        }

        statusText = TextView(this).apply {
            textSize = 16f
            setPadding(0, 0, 0, 30)
        }
        layout.addView(statusText)

        // 전화 권한 요청 버튼
        layout.addView(Button(this).apply {
            text = "📞 전화 권한 허용"
            setOnClickListener { requestPhonePermission() }
        })

        // 접근성 설정 버튼
        layout.addView(Button(this).apply {
            text = "♿ 접근성 서비스 설정"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                Toast.makeText(this@MainActivity, "SEDS 서비스를 켜주세요", Toast.LENGTH_LONG).show()
            }
        })
// 🧪 테스트 시뮬레이터 버튼
        layout.addView(Button(this).apply {
            text = "🧪 테스트 시뮬레이터"
            setOnClickListener {
                startActivity(Intent(this@MainActivity, TestSimulatorActivity::class.java))
            }
        })

        // 통화 시뮬레이터 토글 (실전화 없이 인터락 테스트)
        layout.addView(Button(this).apply {
            text = "🧪 통화 시뮬 ON/OFF"
            setOnClickListener {
                val next = !PhoneStateReceiver.isOnCall
                PhoneStateReceiver.isOnCall = next
                RiskScoreEngine.setCallState(next)
                Toast.makeText(
                    this@MainActivity,
                    if (next) "통화 시뮬 ON (은행앱 열면 즉시 차단)" else "통화 시뮬 OFF",
                    Toast.LENGTH_SHORT
                ).show()
                updateStatus()
            }
        })

        // 오탐 시 빠른 해제 버튼
        layout.addView(Button(this).apply {
            text = "🔓 인터락/위험도 빠른 해제"
            setOnClickListener {
                PhoneStateReceiver.isOnCall = false
                RiskScoreEngine.reset()
                SedsAccessibilityService.resetInterlockFlag()
                Toast.makeText(this@MainActivity, "인터락/위험도 해제 완료", Toast.LENGTH_SHORT).show()
                updateStatus()
            }
        })
        // 다른 앱 위에 표시 권한 버튼
        layout.addView(Button(this).apply {
            text = "🔲 다른 앱 위에 표시 허용"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                }
            }
        })

        setContentView(layout)

        // 앱 시작 시 전화 권한 자동 요청
        requestPhonePermission()

        updateStatus()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun requestPhonePermission() {
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(android.Manifest.permission.READ_PHONE_STATE),
                PHONE_PERMISSION_CODE
            )
        } else {
            Toast.makeText(this, "✅ 전화 권한 이미 허용됨", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PHONE_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "✅ 전화 권한 허용됨", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "❌ 전화 권한 필요합니다", Toast.LENGTH_LONG).show()
            }
            updateStatus()
        }
    }

    private fun updateStatus() {
        val phoneOk = ContextCompat.checkSelfPermission(this, android.Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val accessOk = isAccessibilityServiceEnabled()
        val overlayOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(this) else true

        statusText.text = """
            📞 전화 권한: ${if (phoneOk) "✅ 허용" else "❌ 필요"}
            ♿ 접근성 서비스: ${if (accessOk) "✅ 활성화" else "❌ 필요"}
            🔲 오버레이 권한: ${if (overlayOk) "✅ 허용" else "❌ 필요"}
            🧪 통화 시뮬: ${if (PhoneStateReceiver.isOnCall) "✅ ON" else "OFF"}
            
            ${if (phoneOk && accessOk && overlayOk) "🟢 SEDS 준비 완료!" else "🔴 위 권한을 모두 허용해주세요"}
        """.trimIndent()
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains(packageName)
    }
}