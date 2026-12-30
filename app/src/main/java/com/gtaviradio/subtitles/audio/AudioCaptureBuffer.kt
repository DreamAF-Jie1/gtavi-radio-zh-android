package com.gtaviradio.subtitles.audio

import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 轻量音频环形缓冲（最近 10 秒 16kHz 单声道）+ 16 柱柔和律动视觉能量 + 削顶检测。
 * 全程预分配数组零 GC，不影响实时识别线程。
 */
class AudioCaptureBuffer(seconds: Int = 10) {
    companion object {
        const val TARGET_SR = 16000
        const val NUM_BARS = 16
    }

    private val capacity = TARGET_SR * seconds
    private val ring = ShortArray(capacity)
    private var writePos = 0
    private var filled = 0
    private var phaseAccum = 0.0
    private var srcRate = 48000
    private var srcChannels = 1

    private val barEnergy = FloatArray(NUM_BARS)
    @Volatile private var lastClipElapsedMs: Long = 0L
    @Volatile private var peakLinear: Float = 0f

    private val lock = Any()

    fun configureStream(sampleRate: Int, channels: Int) {
        synchronized(lock) {
            srcRate = sampleRate.coerceAtLeast(8000)
            srcChannels = channels.coerceAtLeast(1)
            phaseAccum = 0.0
        }
    }

    fun pushPcm16(samples: ShortArray, frames: Int) {
        if (frames <= 0) return
        val ch = srcChannels
        val total = min(samples.size, frames * ch)
        if (total <= 0) return
        val step = srcRate.toDouble() / TARGET_SR.toDouble()

        var maxAbs = 0f
        var sumSq = 0.0
        var count = 0

        synchronized(lock) {
            var p = phaseAccum
            val fLimit = (total / ch).toDouble()
            while (p < fLimit) {
                val frameIdx = p.toInt()
                val base = frameIdx * ch
                var mono = 0
                for (c in 0 until ch) {
                    mono += samples[base + c].toInt()
                }
                val s = (mono / ch).coerceIn(-32768, 32767)
                ring[writePos] = s.toShort()
                writePos++
                if (writePos >= capacity) writePos = 0
                if (filled < capacity) filled++

                val norm = abs(s) / 32768f
                if (norm > maxAbs) maxAbs = norm
                sumSq += (norm * norm).toDouble()
                count++
                p += step
            }
            phaseAccum = p - fLimit
            updateVisualBarsLocked(maxAbs, sumSq, count)
        }
    }

    fun pushFloat(samples: FloatArray, frames: Int) {
        if (frames <= 0) return
        val ch = srcChannels
        val total = min(samples.size, frames * ch)
        if (total <= 0) return
        val step = srcRate.toDouble() / TARGET_SR.toDouble()

        var maxAbs = 0f
        var sumSq = 0.0
        var count = 0

        synchronized(lock) {
            var p = phaseAccum
            val fLimit = (total / ch).toDouble()
            while (p < fLimit) {
                val frameIdx = p.toInt()
                val base = frameIdx * ch
                var mono = 0f
                for (c in 0 until ch) {
                    mono += samples[base + c]
                }
                mono /= ch
                val clamped = mono.coerceIn(-1f, 1f)
                val s = (clamped * 32767f).toInt().coerceIn(-32768, 32767)
                ring[writePos] = s.toShort()
                writePos++
                if (writePos >= capacity) writePos = 0
                if (filled < capacity) filled++

                val norm = abs(clamped)
                if (norm > maxAbs) maxAbs = norm
                sumSq += (norm * norm).toDouble()
                count++
                p += step
            }
            phaseAccum = p - fLimit
            updateVisualBarsLocked(maxAbs, sumSq, count)
        }
    }

    private fun updateVisualBarsLocked(maxAbs: Float, sumSq: Double, count: Int) {
        if (maxAbs >= 0.96f) {
            lastClipElapsedMs = SystemClock.elapsedRealtime()
        }
        peakLinear = maxAbs
        if (count <= 0) return
        val rms = sqrt(sumSq / count).toFloat()
        val db = if (rms > 1e-6f) (20.0 * ln(rms.toDouble()) / ln(10.0)).toFloat() else -90f
        val norm = ((db + 64f) / 56f).coerceIn(0.04f, 1f)
        // 平滑推移 16 柱律动（左→右自然波动）
        for (i in NUM_BARS - 1 downTo 1) {
            barEnergy[i] = barEnergy[i] * 0.55f + barEnergy[i - 1] * 0.45f
        }
        barEnergy[0] = barEnergy[0] * 0.35f + norm * 0.65f
    }

    fun snapshotBars(): List<Float> = synchronized(lock) {
        // 对称化排布：中间能量强、两端柔和，作为待机霓虹律动条更优雅
        val out = ArrayList<Float>(NUM_BARS)
        val half = NUM_BARS / 2
        for (i in 0 until NUM_BARS) {
            val dist = abs(i - half + 0.5f) / half
            val idx = (dist * (NUM_BARS - 1)).toInt().coerceIn(0, NUM_BARS - 1)
            val weight = (1.0f - dist * 0.42f).coerceIn(0.35f, 1f)
            out.add((barEnergy[idx] * weight).coerceIn(0.05f, 1f))
        }
        out
    }

    fun isRecentlyClipping(): Boolean {
        val last = lastClipElapsedMs
        return last > 0L && (SystemClock.elapsedRealtime() - last) < 1200L
    }

    fun dumpRecentClip(capturesDir: File, diagnosticsReport: String): Result<File> = runCatching {
        val pcmSnapshot: ShortArray
        synchronized(lock) {
            if (filled <= 0) error("尚未采集到音频数据，请先开启监听")
            pcmSnapshot = ShortArray(filled)
            val start = if (filled < capacity) 0 else writePos
            val firstPart = min(filled, capacity - start)
            System.arraycopy(ring, start, pcmSnapshot, 0, firstPart)
            if (filled > firstPart) {
                System.arraycopy(ring, 0, pcmSnapshot, firstPart, filled - firstPart)
            }
        }
        capturesDir.mkdirs()
        // 清理过旧文件，仅保留最近 12 组抓包防止占满存储
        val oldFiles = capturesDir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
        if (oldFiles.size > 24) {
            oldFiles.drop(24).forEach { runCatching { it.delete() } }
        }

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val wavFile = File(capturesDir, "clip_$stamp.wav")
        val logFile = File(capturesDir, "clip_$stamp.txt")

        writeWav16Mono(wavFile, TARGET_SR, pcmSnapshot)
        logFile.writeText(diagnosticsReport, Charsets.UTF_8)
        wavFile
    }

    private fun writeWav16Mono(file: File, sampleRate: Int, pcm: ShortArray) {
        val dataBytes = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataBytes)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM fmt chunk size
        header.putShort(1.toShort()) // PCM format
        header.putShort(1.toShort()) // mono
        header.putInt(sampleRate)
        header.putInt(sampleRate * 2) // byteRate
        header.putShort(2.toShort()) // blockAlign
        header.putShort(16.toShort()) // bitsPerSample
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataBytes)

        val pcmBuf = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        pcmBuf.asShortBuffer().put(pcm)

        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(pcmBuf.array())
        }
    }
}
