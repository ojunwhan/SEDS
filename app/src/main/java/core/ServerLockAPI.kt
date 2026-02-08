package com.seds.app.core

import android.util.Log

/**
 * 은행 서버 통보 API
 *
 * Phase 3에서 실제 서버 연동 시 구현체를 교체
 * 현재는 로그만 출력하는 Mock 구현
 *
 * 특허: 이중 잠금 플랫폼 (Double Lock Platform)
 * SEDS 앱 → SEDS 서버 → 은행 Core Banking System
 */
interface ServerLockAPI {
    suspend fun activateLock(userId: String, reason: String, riskScore: Int, timestamp: Long): LockResult
    suspend fun deactivateLock(userId: String, reason: String): LockResult
    suspend fun getLockStatus(userId: String): LockStatus
}

data class LockResult(
    val success: Boolean,
    val message: String
)

data class LockStatus(
    val isLocked: Boolean,
    val lockedAt: Long,
    val reason: String
)

/**
 * Mock 구현 (서버 연동 전까지 사용)
 * Phase 3에서 RealServerLockAPI로 교체
 */
class MockServerLockAPI : ServerLockAPI {

    companion object {
        private const val TAG = "SEDS_ServerAPI"
    }

    override suspend fun activateLock(
        userId: String,
        reason: String,
        riskScore: Int,
        timestamp: Long
    ): LockResult {
        // TODO: Phase 3 - 실제 서버 API 호출
        // POST /api/v1/lock/activate
        // {
        //   "userId": userId,
        //   "reason": reason,
        //   "riskScore": riskScore,
        //   "timestamp": timestamp
        // }

        Log.w(TAG, "🏦 [MOCK] 은행 통보 요청: 사유=$reason, 위험도=$riskScore")
        Log.w(TAG, "🏦 [MOCK] 실제 서버 연동 시 송금 차단 요청됨")

        return LockResult(
            success = true,
            message = "Mock: 은행 통보 완료 (서버 미연동)"
        )
    }

    override suspend fun deactivateLock(userId: String, reason: String): LockResult {
        // TODO: Phase 3 - 실제 서버 API 호출
        // POST /api/v1/lock/deactivate

        Log.i(TAG, "🏦 [MOCK] 은행 잠금 해제 요청: $reason")

        return LockResult(
            success = true,
            message = "Mock: 잠금 해제 완료 (서버 미연동)"
        )
    }

    override suspend fun getLockStatus(userId: String): LockStatus {
        // TODO: Phase 3 - 실제 서버 API 호출
        // GET /api/v1/lock/status/{userId}

        return LockStatus(
            isLocked = false,
            lockedAt = 0,
            reason = ""
        )
    }
}