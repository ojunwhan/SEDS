package com.seds.app.core

import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

object WavDiagnostics {
    data class Info(
        val valid: Boolean,
        val reason: String,
        val fileBytes: Long,
        val sampleRate: Int = 0,
        val channels: Int = 0,
        val bitsPerSample: Int = 0,
        val dataBytes: Int = 0,
        val durationSec: Double = 0.0,
        val rms: Double = 0.0,
        val peak: Double = 0.0
    )

    fun inspect(file: File): Info {
        if (!file.exists()) {
            return Info(false, "file_not_found", 0)
        }
        val raw = file.readBytes()
        if (raw.size < 44) {
            return Info(false, "too_small_for_wav_header", raw.size.toLong())
        }
        val riff = String(raw.copyOfRange(0, 4))
        val wave = String(raw.copyOfRange(8, 12))
        if (riff != "RIFF" || wave != "WAVE") {
            return Info(false, "invalid_riff_wave_header", raw.size.toLong())
        }

        val channels = leShort(raw, 22)
        val sampleRate = leInt(raw, 24)
        val bitsPerSample = leShort(raw, 34)
        val dataBytes = leInt(raw, 40).coerceAtLeast(0)

        if (channels <= 0 || sampleRate <= 0 || bitsPerSample <= 0) {
            return Info(false, "invalid_fmt_values", raw.size.toLong())
        }
        if (bitsPerSample != 16) {
            return Info(false, "unsupported_bits_per_sample_$bitsPerSample", raw.size.toLong(), sampleRate, channels, bitsPerSample, dataBytes)
        }

        val dataStart = 44
        val dataEnd = minOf(raw.size, dataStart + dataBytes)
        if (dataEnd <= dataStart) {
            return Info(
                valid = true,
                reason = "empty_audio_data",
                fileBytes = raw.size.toLong(),
                sampleRate = sampleRate,
                channels = channels,
                bitsPerSample = bitsPerSample,
                dataBytes = 0,
                durationSec = 0.0,
                rms = 0.0,
                peak = 0.0
            )
        }

        var sumSquares = 0.0
        var peakAbs = 0
        var sampleCount = 0
        var i = dataStart
        while (i + 1 < dataEnd) {
            val sample = ((raw[i + 1].toInt() shl 8) or (raw[i].toInt() and 0xFF)).toShort().toInt()
            val absSample = abs(sample)
            if (absSample > peakAbs) peakAbs = absSample
            sumSquares += sample.toDouble() * sample.toDouble()
            sampleCount++
            i += 2
        }

        val rms = if (sampleCount > 0) sqrt(sumSquares / sampleCount) / 32768.0 else 0.0
        val peak = peakAbs / 32768.0
        val bytesPerSec = sampleRate * channels * (bitsPerSample / 8)
        val durationSec = if (bytesPerSec > 0) dataBytes.toDouble() / bytesPerSec.toDouble() else 0.0

        return Info(
            valid = true,
            reason = "ok",
            fileBytes = raw.size.toLong(),
            sampleRate = sampleRate,
            channels = channels,
            bitsPerSample = bitsPerSample,
            dataBytes = dataBytes,
            durationSec = durationSec,
            rms = rms,
            peak = peak
        )
    }

    private fun leInt(bytes: ByteArray, offset: Int): Int {
        if (offset + 3 >= bytes.size) return 0
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun leShort(bytes: ByteArray, offset: Int): Int {
        if (offset + 1 >= bytes.size) return 0
        return (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }
}
