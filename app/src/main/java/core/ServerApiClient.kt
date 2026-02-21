package com.seds.app.core

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * SEDS AI 서버 통신 클라이언트
 *
 * 통합 분석 서버(v2)와 통신하여
 * 음성 분석, 텍스트 분석, 서버 상태 확인 기능을 제공합니다.
 */
object ServerApiClient {
    private const val TAG = "SEDS_API"

    // ── 서버 URL (VAST.ai cloudflared 터널) ──────────────────
    var BASE_URL: String = "https://tub-passenger-voice-identical.trycloudflare.com"

    // ── 엔드포인트 ──────────────────────────────────────────
    private const val EP_ANALYZE_VOICE = "/api/v2/analyze_voice"
    private const val EP_ANALYZE_TEXT  = "/api/v2/analyze_text"
    private const val EP_HEALTH        = "/api/v2/health"
    private const val EP_POLICY_PACKAGES = "/api/v2/policy_packages"

    // ── 타임아웃 ──────────────────────────────────────────
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    // ═══════════════════════════════════════════════════════
    //  응답 데이터 클래스
    // ═══════════════════════════════════════════════════════

    /** 서버 응답 래퍼 */
    data class ApiResult(
        val success: Boolean,
        val data: JSONObject? = null,
        val errorMessage: String? = null
    )

    data class PackagePolicy(
        val bankPackages: Set<String> = emptySet(),
        val browserPackages: Set<String> = emptySet(),
        val installerPackages: Set<String> = emptySet(),
        val inAppBrowserPackages: Set<String> = emptySet(),
        val remoteControlPackages: Set<String> = emptySet(),
        val cameraPackages: Set<String> = emptySet(),
        val settingsPackages: Set<String> = emptySet(),
        val mirroringPackages: Set<String> = emptySet(),
        val voipPackages: Set<String> = emptySet(),
    )

    // ═══════════════════════════════════════════════════════
    //  Public API
    // ═══════════════════════════════════════════════════════

    /**
     * 음성 파일을 서버에 전송하여 보이스피싱 분석 수행
     *
     * @param audioFile 분석할 음성 파일 (wav, mp3 등)
     * @return ApiResult 서버 분석 결과
     */
    suspend fun analyzeVoice(audioFile: File): ApiResult = withContext(Dispatchers.IO) {
        try {
            if (!audioFile.exists()) {
                return@withContext ApiResult(
                    success = false,
                    errorMessage = "음성 파일을 찾을 수 없습니다: ${audioFile.name}"
                )
            }

            val wavInfo = WavDiagnostics.inspect(audioFile)
            Log.i(
                TAG,
                "업로드 전 파일검증: name=${audioFile.name}, valid=${wavInfo.valid}, reason=${wavInfo.reason}, " +
                    "size=${wavInfo.fileBytes}B, duration=${"%.2f".format(wavInfo.durationSec)}s, " +
                    "sr=${wavInfo.sampleRate}, ch=${wavInfo.channels}, bits=${wavInfo.bitsPerSample}, " +
                    "rms=${"%.6f".format(wavInfo.rms)}, peak=${"%.6f".format(wavInfo.peak)}"
            )
            if (!wavInfo.valid) {
                return@withContext ApiResult(
                    success = false,
                    errorMessage = "전송 전 WAV 검증 실패: ${wavInfo.reason}"
                )
            }

            val boundary = "----SEDSBoundary${UUID.randomUUID()}"
            val url = URL("${BASE_URL}${EP_ANALYZE_VOICE}")
            val conn = url.openConnection() as HttpURLConnection

            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")

            val mediaType = when {
                audioFile.name.endsWith(".wav")  -> "audio/wav"
                audioFile.name.endsWith(".mp3")  -> "audio/mpeg"
                audioFile.name.endsWith(".m4a")  -> "audio/mp4"
                audioFile.name.endsWith(".flac") -> "audio/flac"
                else -> "application/octet-stream"
            }

            DataOutputStream(conn.outputStream).use { dos ->
                dos.writeBytes("--$boundary\r\n")
                dos.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"${audioFile.name}\"\r\n")
                dos.writeBytes("Content-Type: $mediaType\r\n\r\n")

                FileInputStream(audioFile).use { fis ->
                    val buffer = ByteArray(4096)
                    var bytesRead: Int
                    while (fis.read(buffer).also { bytesRead = it } != -1) {
                        dos.write(buffer, 0, bytesRead)
                    }
                }

                dos.writeBytes("\r\n--$boundary--\r\n")
                dos.flush()
            }

            parseResponse(conn)

        } catch (e: IOException) {
            ApiResult(
                success = false,
                errorMessage = "네트워크 오류: ${e.message}"
            )
        } catch (e: Exception) {
            ApiResult(
                success = false,
                errorMessage = "음성 분석 실패: ${e.message}"
            )
        }
    }

    /**
     * 텍스트를 서버에 전송하여 보이스피싱 분석 수행
     *
     * @param text 분석할 텍스트 (통화 내용)
     * @return ApiResult 서버 분석 결과
     */
    suspend fun analyzeText(text: String): ApiResult = withContext(Dispatchers.IO) {
        try {
            if (text.isBlank()) {
                return@withContext ApiResult(
                    success = false,
                    errorMessage = "분석할 텍스트가 비어 있습니다."
                )
            }

            // JSON 요청 본문 구성
            val json = JSONObject().apply {
                put("text", text)
            }

            val url = URL("${BASE_URL}${EP_ANALYZE_TEXT}")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")

            OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
                writer.write(json.toString())
                writer.flush()
            }

            parseResponse(conn)

        } catch (e: IOException) {
            ApiResult(
                success = false,
                errorMessage = "네트워크 오류: ${e.message}"
            )
        } catch (e: Exception) {
            ApiResult(
                success = false,
                errorMessage = "텍스트 분석 실패: ${e.message}"
            )
        }
    }

    /**
     * 서버 상태 확인 (Health Check)
     *
     * @return ApiResult 서버 상태 정보
     */
    suspend fun healthCheck(): ApiResult = withContext(Dispatchers.IO) {
        try {
            val url = URL("${BASE_URL}${EP_HEALTH}")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.requestMethod = "GET"
            parseResponse(conn)

        } catch (e: IOException) {
            ApiResult(
                success = false,
                errorMessage = "서버에 연결할 수 없습니다: ${e.message}"
            )
        } catch (e: Exception) {
            ApiResult(
                success = false,
                errorMessage = "상태 확인 실패: ${e.message}"
            )
        }
    }

    /**
     * 서버 정책 패키지 목록 가져오기 (실패 시 null)
     *
     * 서버가 엔드포인트를 제공하지 않으면 조용히 null 반환하여
     * 앱 기본 내장 룰(오프라인 룰)로 동작한다.
     */
    suspend fun fetchDynamicPackagePolicy(): PackagePolicy? = withContext(Dispatchers.IO) {
        try {
            val url = URL("${BASE_URL}${EP_POLICY_PACKAGES}")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.requestMethod = "GET"

            val result = parseResponse(conn)
            if (!result.success || result.data == null) return@withContext null

            fun parseSet(json: JSONObject, key: String): Set<String> {
                if (!json.has(key)) return emptySet()
                val arr = json.optJSONArray(key) ?: return emptySet()
                val out = mutableSetOf<String>()
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "").trim()
                    if (s.isNotEmpty()) out.add(s)
                }
                return out
            }

            val root = result.data
            // 서버가 { ... } 또는 { "policy": { ... } } 두 형태를 모두 허용
            val policy = if (root.has("policy")) root.optJSONObject("policy") ?: root else root

            val parsed = PackagePolicy(
                bankPackages = parseSet(policy, "bank_packages"),
                browserPackages = parseSet(policy, "browser_packages"),
                installerPackages = parseSet(policy, "installer_packages"),
                inAppBrowserPackages = parseSet(policy, "in_app_browser_packages"),
                remoteControlPackages = parseSet(policy, "remote_control_packages"),
                cameraPackages = parseSet(policy, "camera_packages"),
                settingsPackages = parseSet(policy, "settings_packages"),
                mirroringPackages = parseSet(policy, "mirroring_packages"),
                voipPackages = parseSet(policy, "voip_packages"),
            )

            Log.i(
                TAG,
                "동적 정책 로드: bank=${parsed.bankPackages.size}, remote=${parsed.remoteControlPackages.size}, voip=${parsed.voipPackages.size}"
            )
            parsed
        } catch (e: Exception) {
            Log.w(TAG, "동적 정책 로드 실패(기본 룰 사용): ${e.message}")
            null
        }
    }

    // ═══════════════════════════════════════════════════════
    //  내부 유틸
    // ═══════════════════════════════════════════════════════

    /** HttpURLConnection 응답 → ApiResult 변환 */
    private fun parseResponse(conn: HttpURLConnection): ApiResult {
        return try {
            val responseCode = conn.responseCode
            val stream = if (responseCode in 200..299) conn.inputStream else conn.errorStream
            val bodyString = stream?.let {
                BufferedReader(InputStreamReader(it, "UTF-8")).use { reader -> reader.readText() }
            } ?: ""
            conn.disconnect()

            if (responseCode !in 200..299) {
                val errorMsg = try {
                    val errorJson = JSONObject(bodyString)
                    errorJson.optString("error", "서버 오류 ($responseCode)")
                } catch (e: Exception) {
                    "서버 오류 ($responseCode): $bodyString"
                }
                return ApiResult(success = false, errorMessage = errorMsg)
            }

            val jsonData = JSONObject(bodyString)
            ApiResult(success = true, data = jsonData)
        } catch (e: Exception) {
            conn.disconnect()
            ApiResult(success = false, errorMessage = "응답 파싱 실패: ${e.message}")
        }
    }
}
