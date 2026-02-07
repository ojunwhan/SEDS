package com.seds.app.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import android.util.Log

class PhoneStateReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "SEDS_Phone"
        var isOnCall = false
            private set
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)

        when (state) {
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                // 통화 중
                isOnCall = true
                RiskScoreEngine.setCallState(true)
                Log.w(TAG, "📞 통화 시작!")
            }

            TelephonyManager.EXTRA_STATE_IDLE -> {
                // 통화 종료
                isOnCall = false
                RiskScoreEngine.setCallState(false)
                Log.i(TAG, "📞 통화 종료")
            }
        }
    }
}