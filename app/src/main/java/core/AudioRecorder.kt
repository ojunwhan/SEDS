package com.seds.app.core

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * SEDS 음성 녹음 모듈
 *
 * AudioRecord(PCM 16bit / 16kHz / mono) 기반으로
 * 10초 단위의 실제 WAV 파일을 생성합니다.
 * 각 청크가 완성되면 OnChunkReadyListener 콜백을 호출합니다.
 *
 * 사용법:
 * ```
 * val recorder = AudioRecorder(context)
 * recorder.onChunkReadyListener = object : AudioRecorder.OnChunkReadyListener {
 *     override fun onChunkReady(chunkFile: File, chunkIndex: Int) {
 *         // 청크 파일을 서버로 전송
 *     }
 * }
 * recorder.startRecording()
 * // ...
 * recorder.stopRecording()
 * ```
 */
class AudioRecorder(private val context: Context) {

    companion object {
        private const val TAG = "AudioRecorder"

        /** 청크 길이 (밀리초) */
        private const val CHUNK_DURATION_MS = 10_000L
        private const val SAMPLE_RATE = 16_000
        private const val CHANNEL_COUNT = 1
        private const val BITS_PER_SAMPLE = 16
        private const val BYTES_PER_SAMPLE = BITS_PER_SAMPLE / 8
        private const val WAV_HEADER_SIZE = 44

        /** 유지할 최대 청크 수 */
        private const val MAX_CHUNKS_KEPT = 3

        /** 녹음 파일 저장 디렉토리명 */
        private const val AUDIO_DIR_NAME = "seds_audio"

        /** 청크 파일 접두사 */
        private const val CHUNK_PREFIX = "chunk_"

        /** 청크 파일 확장자 */
        private const val CHUNK_EXT = ".wav"
    }

    // ═══════════════════════════════════════════════════════
    //  콜백 인터페이스
    // ═══════════════════════════════════════════════════════

    /** 10초 청크가 준비되면 호출되는 콜백 */
    interface OnChunkReadyListener {
        /**
         * 새 청크 파일이 준비되었을 때 호출
         *
         * @param chunkFile 완성된 청크 파일
         * @param chunkIndex 청크 인덱스 (0부터 시작)
         */
        fun onChunkReady(chunkFile: File, chunkIndex: Int)
    }

    /** 녹음 오류 발생 시 호출되는 콜백 */
    interface OnRecordingErrorListener {
        fun onError(errorMessage: String)
    }

    // ═══════════════════════════════════════════════════════
    //  프로퍼티
    // ═══════════════════════════════════════════════════════

    /** 청크 준비 콜백 리스너 */
    var onChunkReadyListener: OnChunkReadyListener? = null

    /** 에러 콜백 리스너 */
    var onRecordingErrorListener: OnRecordingErrorListener? = null

    /** 현재 녹음 중 여부 */
    var isRecording: Boolean = false
        private set

    private var audioRecord: AudioRecord? = null
    private var selectedAudioSource: Int = MediaRecorder.AudioSource.MIC
    private var recordThread: Thread? = null
    private var chunkIndex: Int = 0
    private var audioDir: File? = null

    // ═══════════════════════════════════════════════════════
    //  Public API
    // ═══════════════════════════════════════════════════════

    /**
     * 녹음 시작
     *
     * 마이크로부터 음성을 녹음하며, 10초마다 청크 파일을 생성합니다.
     * 이전 녹음 파일들은 자동으로 정리됩니다.
     */
    fun startRecording() {
        if (isRecording) {
            Log.w(TAG, "이미 녹음 중입니다.")
            return
        }

        try {
            // 저장 디렉토리 준비
            audioDir = File(context.cacheDir, AUDIO_DIR_NAME).apply {
                if (!exists()) mkdirs()
            }

            // 이전 파일 모두 정리
            cleanupAllChunks()

            audioRecord = createAudioRecordWithFallback()
            if (audioRecord == null) {
                onRecordingErrorListener?.onError("AudioRecord 초기화 실패 (VOICE_RECOGNITION/MIC 모두 실패)")
                return
            }

            chunkIndex = 0
            isRecording = true
            recordThread = Thread(::recordLoop, "SEDS-AudioRecord").apply { start() }

            Log.i(
                TAG,
                "녹음 시작 (${CHUNK_DURATION_MS / 1000}초 청크, source=${audioSourceName(selectedAudioSource)}, " +
                    "pcm=${SAMPLE_RATE}Hz/${BITS_PER_SAMPLE}bit/${CHANNEL_COUNT}ch)"
            )

        } catch (e: Exception) {
            Log.e(TAG, "녹음 시작 실패: ${e.message}", e)
            isRecording = false
            onRecordingErrorListener?.onError("녹음 시작 실패: ${e.message}")
        }
    }

    /**
     * 녹음 중지
     *
     * 현재 녹음 중인 청크를 완료하고 녹음을 종료합니다.
     * 마지막 청크도 콜백으로 전달됩니다.
     */
    fun stopRecording() {
        if (!isRecording) {
            Log.w(TAG, "녹음 중이 아닙니다.")
            return
        }

        isRecording = false
        try {
            recordThread?.join(1500)
        } catch (e: InterruptedException) {
            Log.w(TAG, "녹음 스레드 join 중단: ${e.message}")
        }
        recordThread = null
        releaseAudioRecord()

        Log.i(TAG, "녹음 중지 (총 ${chunkIndex + 1}개 청크)")
    }

    /**
     * 녹음된 모든 청크 파일 삭제
     */
    fun cleanup() {
        cleanupAllChunks()
        Log.i(TAG, "모든 청크 파일 삭제 완료")
    }

    // ═══════════════════════════════════════════════════════
    //  내부 구현
    // ═══════════════════════════════════════════════════════

    private fun recordLoop() {
        val recorder = audioRecord ?: return
        try {
            recorder.startRecording()
        } catch (e: Exception) {
            isRecording = false
            onRecordingErrorListener?.onError("AudioRecord 시작 실패: ${e.message}")
            Log.e(TAG, "AudioRecord start 실패: ${e.message}", e)
            return
        }

        while (isRecording) {
            val currentIndex = chunkIndex
            val chunkFile = getChunkFile(currentIndex)
            val stats = writePcmChunkAsWav(recorder, chunkFile)
            if (stats != null && chunkFile.exists() && chunkFile.length() > WAV_HEADER_SIZE) {
                Log.i(
                    TAG,
                    "청크 $currentIndex 완성: ${chunkFile.name} (${chunkFile.length()} bytes, " +
                        "duration=${"%.2f".format(stats.durationSec)}s, rms=${"%.6f".format(stats.rms)}, " +
                        "peak=${"%.6f".format(stats.peak)})"
                )
                onChunkReadyListener?.onChunkReady(chunkFile, currentIndex)
            } else {
                Log.w(TAG, "청크 $currentIndex 무효(데이터 없음) - 전송 생략")
                chunkFile.delete()
            }
            cleanupOldChunks()
            chunkIndex++
        }
    }

    private fun writePcmChunkAsWav(recorder: AudioRecord, outputFile: File): ChunkStats? {
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) return null

        val targetBytes = (SAMPLE_RATE * CHANNEL_COUNT * BYTES_PER_SAMPLE) * (CHUNK_DURATION_MS / 1000.0)
        val buffer = ByteArray(minBuffer.coerceAtLeast(2048))

        var totalBytes = 0
        var peakAbs = 0
        var sumSquares = 0.0
        var sampleCount = 0L

        FileOutputStream(outputFile).use { fos ->
            // 헤더 자리 확보
            fos.write(ByteArray(WAV_HEADER_SIZE))

            while (isRecording && totalBytes < targetBytes) {
                val remaining = (targetBytes - totalBytes).toInt().coerceAtLeast(0)
                val toRead = minOf(buffer.size, remaining)
                val read = recorder.read(buffer, 0, toRead)
                if (read <= 0) continue

                fos.write(buffer, 0, read)
                totalBytes += read

                val validBytes = read - (read % 2)
                var i = 0
                while (i < validBytes) {
                    val lo = buffer[i].toInt() and 0xFF
                    val hi = buffer[i + 1].toInt()
                    val sample = ((hi shl 8) or lo).toShort().toInt()
                    val absSample = abs(sample)
                    if (absSample > peakAbs) peakAbs = absSample
                    sumSquares += sample.toDouble() * sample.toDouble()
                    sampleCount++
                    i += 2
                }
            }
        }

        if (totalBytes <= 0 || sampleCount == 0L) return null
        writeWavHeader(outputFile, totalBytes)

        val rms = sqrt(sumSquares / sampleCount) / 32768.0
        val peak = peakAbs / 32768.0
        val duration = sampleCount.toDouble() / SAMPLE_RATE.toDouble()

        return ChunkStats(durationSec = duration, rms = rms, peak = peak, dataBytes = totalBytes)
    }

    private fun writeWavHeader(file: File, dataBytes: Int) {
        val byteRate = SAMPLE_RATE * CHANNEL_COUNT * BYTES_PER_SAMPLE
        val blockAlign = CHANNEL_COUNT * BYTES_PER_SAMPLE

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.writeBytes("RIFF")
            raf.writeIntLE(36 + dataBytes)
            raf.writeBytes("WAVE")
            raf.writeBytes("fmt ")
            raf.writeIntLE(16) // PCM fmt chunk size
            raf.writeShortLE(1) // PCM format
            raf.writeShortLE(CHANNEL_COUNT.toShort().toInt())
            raf.writeIntLE(SAMPLE_RATE)
            raf.writeIntLE(byteRate)
            raf.writeShortLE(blockAlign)
            raf.writeShortLE(BITS_PER_SAMPLE)
            raf.writeBytes("data")
            raf.writeIntLE(dataBytes)
        }
    }

    private fun createAudioRecordWithFallback(): AudioRecord? {
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) {
            Log.e(TAG, "AudioRecord minBuffer 계산 실패: $minBuffer")
            return null
        }

        val candidates = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )

        for (source in candidates) {
            try {
                val recorder = AudioRecord(
                    source,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuffer * 2
                )
                if (recorder.state == AudioRecord.STATE_INITIALIZED) {
                    selectedAudioSource = source
                    Log.i(TAG, "AudioRecord source 선택: ${audioSourceName(source)}")
                    return recorder
                }
                recorder.release()
            } catch (e: Exception) {
                Log.w(TAG, "AudioRecord source 실패(${audioSourceName(source)}): ${e.message}")
            }
        }
        return null
    }

    private fun releaseAudioRecord() {
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
    }

    private fun audioSourceName(source: Int): String {
        return when (source) {
            MediaRecorder.AudioSource.VOICE_RECOGNITION -> "VOICE_RECOGNITION"
            MediaRecorder.AudioSource.MIC -> "MIC"
            else -> source.toString()
        }
    }

    private data class ChunkStats(
        val durationSec: Double,
        val rms: Double,
        val peak: Double,
        val dataBytes: Int
    )

    /** 청크 파일 경로 반환 */
    private fun getChunkFile(index: Int): File {
        return File(audioDir, "${CHUNK_PREFIX}${index}${CHUNK_EXT}")
    }

    /**
     * 오래된 청크 삭제 (최근 MAX_CHUNKS_KEPT개만 유지)
     *
     * 예: MAX_CHUNKS_KEPT=3, chunkIndex=5 이면
     *     chunk_0, chunk_1, chunk_2 삭제 → chunk_3, chunk_4, chunk_5 유지
     */
    private fun cleanupOldChunks() {
        val deleteBeforeIndex = chunkIndex - MAX_CHUNKS_KEPT + 1
        if (deleteBeforeIndex <= 0) return

        for (i in 0 until deleteBeforeIndex) {
            val oldFile = getChunkFile(i)
            if (oldFile.exists()) {
                val deleted = oldFile.delete()
                if (deleted) {
                    Log.d(TAG, "오래된 청크 삭제: ${oldFile.name}")
                }
            }
        }
    }

    /** 모든 청크 파일 삭제 */
    private fun cleanupAllChunks() {
        audioDir?.listFiles()?.forEach { file ->
            if (file.name.startsWith(CHUNK_PREFIX)) {
                file.delete()
            }
        }
    }

    private fun RandomAccessFile.writeIntLE(value: Int) {
        write(byteArrayOf(
            (value and 0xFF).toByte(),
            ((value shr 8) and 0xFF).toByte(),
            ((value shr 16) and 0xFF).toByte(),
            ((value shr 24) and 0xFF).toByte()
        ))
    }

    private fun RandomAccessFile.writeShortLE(value: Int) {
        write(byteArrayOf(
            (value and 0xFF).toByte(),
            ((value shr 8) and 0xFF).toByte()
        ))
    }
}
