package com.example.core.files

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import com.example.core.model.AppLanguage
import com.example.core.model.AttachmentKind
import com.example.core.model.MessageAttachment
import com.example.ui.components.formatMathPlainText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.math.sqrt

object AudioUtils {
    const val SAMPLE_RATE_HZ = 16000
    const val MAX_RECORDING_MS = 300_000L // 5 minutes max

    fun formatDuration(durationMs: Long?): String {
        val totalSec = ((durationMs ?: 0L) / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun buildWavBytes(pcmBytes: ByteArray, sampleRate: Int = SAMPLE_RATE_HZ, channels: Int = 1, bitsPerSample: Int = 16): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val totalDataLen = pcmBytes.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1.toShort()) // PCM audio format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmBytes.size)
        }.array()

        return ByteArray(header.size + pcmBytes.size).also { out ->
            System.arraycopy(header, 0, out, 0, header.size)
            System.arraycopy(pcmBytes, 0, out, header.size, pcmBytes.size)
        }
    }

    fun writeWavFile(pcmBytes: ByteArray, outFile: File, sampleRate: Int = SAMPLE_RATE_HZ): File {
        outFile.parentFile?.mkdirs()
        val wav = buildWavBytes(pcmBytes, sampleRate = sampleRate)
        outFile.writeBytes(wav)
        return outFile
    }

    fun containsPersianChars(text: String): Boolean =
        text.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' }

    fun stripMarkdownAndMathForSpeech(raw: String): String {
        var text = raw.replace("\r\n", "\n")
        // Replace code blocks with short spoken placeholder
        text = text.replace(Regex("```[\\s\\S]*?```"), " ")
        text = text.replace(Regex("`([^`]*)`"), "$1")
        // Convert display math $$...$$ and \[...\] to readable plain text
        text = Regex("\\$\\$([\\s\\S]*?)\\$\\$").replace(text) { m ->
            " " + formatMathPlainText(m.groupValues[1]) + " "
        }
        text = Regex("\\\\\\[([\\s\\S]*?)\\\\\\]").replace(text) { m ->
            " " + formatMathPlainText(m.groupValues[1]) + " "
        }
        text = Regex("\\\\\\(([\\s\\S]*?)\\\\\\)").replace(text) { m ->
            formatMathPlainText(m.groupValues[1])
        }
        text = Regex("\\$([^$\\n]+)\\$").replace(text) { m ->
            formatMathPlainText(m.groupValues[1])
        }
        // Strip markdown formatting symbols
        text = text.replace(Regex("^#{1,6}\\s+", RegexOption.MULTILINE), "")
        text = text.replace(Regex("\\*\\*\\*|\\*\\*|\\*|~~|^>\\s?", RegexOption.MULTILINE), "")
        text = text.replace(Regex("\\[([^\\]]+)\\]\\([^)]+\\)"), "$1")
        return text.replace(Regex("\\s+"), " ").trim()
    }
}

class VoiceRecorderController(private val scope: CoroutineScope) {
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _waveform = MutableStateFlow<List<Float>>(List(24) { 0.08f })
    val waveform: StateFlow<List<Float>> = _waveform.asStateFlow()

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var tempPcmFile: File? = null
    @Volatile
    private var recordingFlag = false
    private var startTimeMs = 0L

    @SuppressLint("MissingPermission")
    fun startRecording(
        context: Context,
        onMaxDurationReached: () -> Unit = {},
        onError: (String) -> Unit
    ) {
        if (_isRecording.value) return
        val minBuf = AudioRecord.getMinBufferSize(
            AudioUtils.SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                AudioUtils.SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        } catch (se: SecurityException) {
            onError(se.message ?: "Microphone permission denied")
            return
        } catch (e: Exception) {
            onError(e.message ?: "Unable to initialize microphone")
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            onError("Microphone hardware failed to initialize")
            return
        }

        val pcmFile = File(context.cacheDir, "homa_rec_${UUID.randomUUID()}.pcm")
        tempPcmFile = pcmFile
        audioRecord = recorder
        startTimeMs = System.currentTimeMillis()
        _elapsedMs.value = 0L
        _amplitude.value = 0f
        _waveform.value = List(24) { 0.08f }
        recordingFlag = true
        _isRecording.value = true

        recordJob = scope.launch(Dispatchers.IO) {
            val shortBuf = ShortArray(minBuf / 2)
            val byteBuf = ByteArray(shortBuf.size * 2)
            var lastUiUpdateMs = 0L
            try {
                recorder.startRecording()
                FileOutputStream(pcmFile).use { fos ->
                    while (recordingFlag && isActive) {
                        val readShorts = recorder.read(shortBuf, 0, shortBuf.size)
                        if (readShorts > 0) {
                            var sumSq = 0.0
                            for (i in 0 until readShorts) {
                                val s = shortBuf[i]
                                sumSq += s.toDouble() * s.toDouble()
                                byteBuf[i * 2] = (s.toInt() and 0xFF).toByte()
                                byteBuf[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
                            }
                            fos.write(byteBuf, 0, readShorts * 2)

                            val now = System.currentTimeMillis()
                            val elapsed = now - startTimeMs
                            if (now - lastUiUpdateMs >= 65L) {
                                lastUiUpdateMs = now
                                _elapsedMs.value = elapsed
                                val rms = sqrt(sumSq / readShorts)
                                val norm = (rms / 9000.0).toFloat().coerceIn(0.06f, 1f)
                                _amplitude.value = norm
                                _waveform.value = (_waveform.value.drop(1) + norm)
                            }
                            if (elapsed >= AudioUtils.MAX_RECORDING_MS) {
                                recordingFlag = false
                                withContext(Dispatchers.Main) { onMaxDurationReached() }
                                break
                            }
                        } else if (readShorts < 0) {
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onError(e.message ?: "Recording failed")
                }
            } finally {
                try {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                } catch (_: Exception) {
                }
                try {
                    recorder.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    suspend fun stopAndSave(context: Context): MessageAttachment? {
        if (!_isRecording.value && recordJob == null) return null
        recordingFlag = false
        val durationMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(_elapsedMs.value)
        recordJob?.join()
        recordJob = null
        audioRecord = null
        _isRecording.value = false
        _amplitude.value = 0f

        val pcmFile = tempPcmFile
        tempPcmFile = null
        if (pcmFile == null || !pcmFile.exists()) return null

        return withContext(Dispatchers.IO) {
            try {
                val pcmBytes = pcmFile.readBytes()
                pcmFile.delete()
                // Minimum ~250ms audio (16000 * 2 * 0.25 = 8000 bytes)
                if (pcmBytes.size < 6000) {
                    return@withContext null
                }
                val dir = File(context.filesDir, "homa_attachments").apply { mkdirs() }
                val wavFile = File(dir, "${UUID.randomUUID()}_voice.wav")
                val wavBytes = AudioUtils.buildWavBytes(pcmBytes)
                wavFile.writeBytes(wavBytes)
                // Avoid exceeding SQLite CursorWindow limits for long clips; ProtocolAdapters reads localFilePath lazily
                val b64 = if (wavBytes.size <= 350_000) {
                    Base64.encodeToString(wavBytes, Base64.NO_WRAP)
                } else {
                    null
                }
                val actualDurationMs = maxOf(durationMs, (pcmBytes.size * 1000L) / (AudioUtils.SAMPLE_RATE_HZ * 2L))
                MessageAttachment(
                    name = "Voice ${AudioUtils.formatDuration(actualDurationMs)}",
                    mimeType = "audio/wav",
                    sizeBytes = wavBytes.size.toLong(),
                    kind = AttachmentKind.AUDIO,
                    localFilePath = wavFile.absolutePath,
                    base64Data = b64,
                    durationMs = actualDurationMs
                )
            } catch (_: Exception) {
                pcmFile.delete()
                null
            }
        }
    }

    suspend fun cancelAndAwait() {
        recordingFlag = false
        _isRecording.value = false
        _amplitude.value = 0f
        _elapsedMs.value = 0L
        val job = recordJob
        recordJob = null
        val pcm = tempPcmFile
        tempPcmFile = null
        withContext(Dispatchers.IO) {
            job?.cancel()
            try {
                job?.join()
            } catch (_: Exception) {
            }
            pcm?.delete()
        }
    }

    fun cancel() {
        recordingFlag = false
        _isRecording.value = false
        _amplitude.value = 0f
        _elapsedMs.value = 0L
        val job = recordJob
        recordJob = null
        val pcm = tempPcmFile
        tempPcmFile = null
        scope.launch(Dispatchers.IO) {
            job?.cancel()
            try {
                job?.join()
            } catch (_: Exception) {
            }
            pcm?.delete()
        }
    }
}

class VoicePlayerController(private val scope: CoroutineScope) {
    private val _playingAttachmentId = MutableStateFlow<String?>(null)
    val playingAttachmentId: StateFlow<String?> = _playingAttachmentId.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    fun togglePlay(context: Context, attachment: MessageAttachment, onError: (String) -> Unit = {}) {
        val currentId = _playingAttachmentId.value
        val player = mediaPlayer
        if (currentId == attachment.id && player != null) {
            if (_isPlaying.value) {
                player.pause()
                _isPlaying.value = false
                progressJob?.cancel()
            } else {
                player.start()
                _isPlaying.value = true
                startProgressTicker()
            }
            return
        }

        releasePlayerOnly()

        val sourceFile = resolveAudioFile(context, attachment)
        if (sourceFile == null || !sourceFile.exists()) {
            onError("Audio file unavailable")
            return
        }

        try {
            val mp = MediaPlayer().apply {
                setDataSource(sourceFile.absolutePath)
                prepare()
                setOnCompletionListener {
                    _isPlaying.value = false
                    _progress.value = 0f
                    _playingAttachmentId.value = null
                    progressJob?.cancel()
                    releasePlayerOnly()
                }
                start()
            }
            mediaPlayer = mp
            _playingAttachmentId.value = attachment.id
            _isPlaying.value = true
            _progress.value = 0f
            startProgressTicker()
        } catch (e: Exception) {
            releasePlayerOnly()
            onError(e.message ?: "Playback error")
        }
    }

    private fun resolveAudioFile(context: Context, attachment: MessageAttachment): File? {
        attachment.localFilePath?.let { path ->
            val f = File(path)
            if (f.exists() && f.length() > 0L) return f
        }
        val b64 = attachment.base64Data ?: return null
        return try {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val tmp = File(context.cacheDir, "play_${attachment.id}.wav")
            tmp.writeBytes(bytes)
            tmp
        } catch (_: Exception) {
            null
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && _isPlaying.value) {
                val mp = mediaPlayer ?: break
                val dur = mp.duration.coerceAtLeast(1)
                val pos = mp.currentPosition.coerceIn(0, dur)
                _progress.value = pos.toFloat() / dur.toFloat()
                delay(65L)
            }
        }
    }

    private fun releasePlayerOnly() {
        progressJob?.cancel()
        progressJob = null
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _isPlaying.value = false
        _progress.value = 0f
        _playingAttachmentId.value = null
    }

    fun release() {
        releasePlayerOnly()
    }
}

class LiveSpeechController(private val context: Context) {
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        language: AppLanguage,
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isAvailable()) {
            onError(
                if (language == AppLanguage.PERSIAN) {
                    "سرویس گفتار به متن گوگل در این دستگاه در دسترس نیست؛ از ضبط ویس استفاده کنید."
                } else {
                    "Live Speech Recognition service is unavailable on this device; use Voice Note instead."
                }
            )
            return
        }
        destroy()
        _partialText.value = ""
        val localeTag = if (language == AppLanguage.PERSIAN) "fa-IR" else "en-US"
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        val sr = try {
            SpeechRecognizer.createSpeechRecognizer(context)
        } catch (e: Exception) {
            onError(
                if (language == AppLanguage.PERSIAN) {
                    "سرویس تشخیص گفتار در این دستگاه قابل اجرا نیست."
                } else {
                    "Unable to start Speech Recognition service."
                }
            )
            return
        }
        var finalized = false
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                _isListening.value = false
                val rescued = _partialText.value.trim()
                _partialText.value = ""
                if (!finalized && rescued.isNotBlank() &&
                    (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                ) {
                    finalized = true
                    onFinalResult(rescued)
                    return
                }
                if (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                    return
                }
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        if (language == AppLanguage.PERSIAN) {
                            "صدایی تشخیص داده نشد؛ دوباره صحبت کنید یا از ضبط ویس استفاده کنید."
                        } else {
                            "No speech detected; speak clearly or switch to Voice Note."
                        }
                    SpeechRecognizer.ERROR_AUDIO ->
                        if (language == AppLanguage.PERSIAN) {
                            "خطا در دریافت صدا از میکروفون؛ دوباره تلاش کنید."
                        } else {
                            "Microphone audio error; please try again."
                        }
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        if (language == AppLanguage.PERSIAN) {
                            "سرویس گفتار به متن زنده به اینترنت نیاز دارد؛ از «ضبط ویس» استفاده کنید."
                        } else {
                            "Live Speech needs network access; switch to Voice Note instead."
                        }
                    else ->
                        if (language == AppLanguage.PERSIAN) {
                            "تشخیص گفتار ناموفق بود (کد $error). از ضبط ویس استفاده کنید."
                        } else {
                            "Speech recognition error ($error). Try Voice Note instead."
                        }
                }
                onError(msg)
            }
            override fun onResults(results: Bundle?) {
                _isListening.value = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                val fallback = _partialText.value.trim()
                _partialText.value = ""
                val textToEmit = spoken.ifBlank { fallback }
                if (!finalized && textToEmit.isNotBlank()) {
                    finalized = true
                    onFinalResult(textToEmit)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) _partialText.value = partial
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        recognizer = sr
        _isListening.value = true
        try {
            sr.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            onError(
                if (language == AppLanguage.PERSIAN) {
                    "اجرای تشخیص گفتار ناموفق بود."
                } else {
                    "Failed to start live speech recognition."
                }
            )
        }
    }

    fun stopListening() {
        _isListening.value = false
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
        }
    }

    fun destroy() {
        _isListening.value = false
        _partialText.value = ""
        try {
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }
}

class TtsSpeakerController(private val context: Context) {
    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    private var tts: TextToSpeech? = null
    private var ready = false

    fun toggleSpeak(
        messageId: String,
        markdownContent: String,
        preferredLanguage: AppLanguage,
        onError: (String) -> Unit = {}
    ) {
        if (_speakingMessageId.value == messageId) {
            stop()
            return
        }
        val cleanText = AudioUtils.stripMarkdownAndMathForSpeech(markdownContent)
        if (cleanText.isBlank()) return

        val targetLocale = if (AudioUtils.containsPersianChars(cleanText)) {
            Locale.forLanguageTag("fa-IR")
        } else if (preferredLanguage == AppLanguage.PERSIAN && !cleanText.any { it.isLetter() && it.code < 128 }) {
            Locale.forLanguageTag("fa-IR")
        } else {
            Locale.US
        }

        val currentTts = tts
        if (currentTts != null && ready) {
            speakNow(currentTts, messageId, cleanText, targetLocale)
        } else {
            tts?.shutdown()
            var created: TextToSpeech? = null
            created = TextToSpeech(context.applicationContext) { status ->
                val engine = created ?: tts
                if (status == TextToSpeech.SUCCESS && engine != null) {
                    ready = true
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            if (_speakingMessageId.value == utteranceId) {
                                _speakingMessageId.value = null
                            }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (_speakingMessageId.value == utteranceId) {
                                _speakingMessageId.value = null
                            }
                        }
                    })
                    speakNow(engine, messageId, cleanText, targetLocale)
                } else {
                    _speakingMessageId.value = null
                    onError(
                        if (preferredLanguage == AppLanguage.PERSIAN) {
                            "موتور خواندن صوتی (TTS) در دستگاه در دسترس نیست."
                        } else {
                            "Text-to-Speech engine is unavailable on this device."
                        }
                    )
                }
            }
            tts = created
        }
    }

    private fun speakNow(engine: TextToSpeech, messageId: String, text: String, locale: Locale) {
        val langResult = engine.setLanguage(locale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }
        _speakingMessageId.value = messageId
        engine.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, messageId)
    }

    fun stop() {
        _speakingMessageId.value = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ready = false
    }
}
