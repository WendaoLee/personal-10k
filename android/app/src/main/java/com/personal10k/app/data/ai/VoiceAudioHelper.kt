package com.personal10k.app.data.ai

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight 16kHz 16-bit mono PCM WAV recorder matching DeepSeek /v1/tools/asr exact spec.
 * Zero external dependencies; max 60s cap keeps payload well under 2 MiB (API limit 8 MiB / 120s).
 */
class WavVoiceRecorder {
    private val sampleRate = 16_000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    private val recording = AtomicBoolean(false)
    private var recorder: AudioRecord? = null
    private var worker: Thread? = null
    private var pcmBuffer = ByteArrayOutputStream()
    private var startMs = 0L

    val isRecording: Boolean get() = recording.get()

    @SuppressLint("MissingPermission")
    fun start() {
        if (recording.get()) return
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        val bufSize = (minBuf.coerceAtLeast(4096)) * 2
        val ar = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            channelConfig,
            audioFormat,
            bufSize
        )
        if (ar.state != AudioRecord.STATE_INITIALIZED) {
            ar.release()
            throw IllegalStateException("麦克风初始化失败，请确认录音权限已授予")
        }

        pcmBuffer = ByteArrayOutputStream()
        recorder = ar
        startMs = System.currentTimeMillis()
        recording.set(true)
        ar.startRecording()

        val maxBytes = sampleRate * 2 * 60 // 60 seconds @ 16kHz 16-bit mono (~1.92 MB)
        worker = Thread {
            val chunk = ByteArray(4096)
            while (recording.get()) {
                val read = ar.read(chunk, 0, chunk.size)
                if (read > 0) {
                    synchronized(pcmBuffer) {
                        if (pcmBuffer.size() + read <= maxBytes) {
                            pcmBuffer.write(chunk, 0, read)
                        } else {
                            recording.set(false)
                        }
                    }
                }
            }
        }.apply {
            name = "p10k-wav-recorder"
            start()
        }
    }

    /** Stops recording and returns valid WAV file bytes + duration ms, or null if too short. */
    fun stopAndBuildWav(): Pair<ByteArray, Long>? {
        if (!recording.compareAndSet(true, false)) return null
        val durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
        runCatching { recorder?.stop() }
        runCatching { worker?.join(600) }
        runCatching { recorder?.release() }
        recorder = null
        worker = null

        val pcm = synchronized(pcmBuffer) { pcmBuffer.toByteArray() }
        if (pcm.size < 3200 || durationMs < 350L) return null
        return wrapPcmAsWav(pcm, sampleRate, channels = 1, bitsPerSample = 16) to durationMs
    }

    fun cancel() {
        recording.set(false)
        runCatching { recorder?.stop() }
        runCatching { worker?.join(300) }
        runCatching { recorder?.release() }
        recorder = null
        worker = null
    }

    private fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = pcm.size
        val chunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(chunkSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM fmt chunk size
            putShort(1.toShort()) // AudioFormat = 1 (PCM)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val out = ByteArray(44 + dataSize)
        System.arraycopy(header, 0, out, 0, 44)
        System.arraycopy(pcm, 0, out, 44, dataSize)
        return out
    }
}

/**
 * Simple MediaPlayer wrapper for playing DeepSeek /v1/tools/tts WAV responses.
 */
class WavAudioPlayer {
    private var player: MediaPlayer? = null
    private var tempFile: File? = null

    fun playWav(context: Context, wavBytes: ByteArray, onComplete: () -> Unit, onError: (String) -> Unit) {
        stop()
        try {
            val file = File(context.cacheDir, "deepseek_tts_${System.currentTimeMillis()}.wav")
            FileOutputStream(file).use { it.write(wavBytes) }
            tempFile = file

            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stop()
                    onComplete()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onError("语音播放失败")
                    true
                }
                prepare()
                start()
            }
            player = mp
        } catch (e: Exception) {
            stop()
            onError(e.message ?: "语音播放失败")
        }
    }

    fun stop() {
        runCatching {
            player?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        player = null
        runCatching { tempFile?.delete() }
        tempFile = null
    }
}
