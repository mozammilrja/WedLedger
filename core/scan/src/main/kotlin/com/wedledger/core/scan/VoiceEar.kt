package com.wedledger.core.scan

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.wedledger.core.model.Lang
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** What the phone can do for one language without a network. */
enum class Speech {
    /** Ready to use. */
    READY,
    /** The phone's own service could fetch a language pack. */
    CAN_LOAD,
    LOADING,
    /** Not on this phone. */
    NO,
    /** The phone doesn't say; trying shows it. */
    UNKNOWN,
}

sealed interface Heard {
    data class So(val text: String, val done: Boolean) : Heard

    data class Loud(val level: Float) : Heard

    data class Failed(val why: Why) : Heard {
        enum class Why {
            NOTHING,
            NO_LANGUAGE,
            BUSY,
            NO_PERMISSION,
            OTHER,
        }
    }
}

/**
 * Speech to text, only with Android's recognizer that works on the phone itself. There is no way from here to the
 * online recognizer: where the phone has no recognizer of its own, speaking simply isn't offered and typing is. What
 * was said is kept only as the text the user sees.
 */
@Singleton
open class VoiceEar @Inject constructor(@ApplicationContext private val context: Context) {
    open val isThere: Boolean
        get() = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    private var ear: SpeechRecognizer? = null

    private fun tag(l: Lang) = if (l == Lang.HI) "hi-IN" else "en-IN"

    private fun ask(l: Lang) =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag(l))
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)

    /**
     * Asks the phone which languages its recognizer knows. Before Android 13 nobody can say that beforehand. Must be
     * called on the main thread.
     */
    open suspend fun state(l: Lang): Speech {
        if (!isThere) return Speech.NO
        if (Build.VERSION.SDK_INT < 33) return Speech.UNKNOWN
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        return try {
            withTimeoutOrNull(4_000) {
                suspendCancellableCoroutine<Speech> { c ->
                    r.checkRecognitionSupport(
                        ask(l),
                        context.mainExecutor,
                        object : RecognitionSupportCallback {
                            override fun onSupportResult(s: RecognitionSupport) {
                                fun has(x: List<String>) = x.any {
                                    it.equals(tag(l), true) || it.startsWith(tag(l).take(2), true)
                                }
                                if (c.isActive)
                                    c.resume(
                                        if (has(s.installedOnDeviceLanguages)) Speech.READY
                                        else if (has(s.pendingOnDeviceLanguages)) Speech.LOADING
                                        else if (has(s.supportedOnDeviceLanguages)) Speech.CAN_LOAD else Speech.NO
                                    )
                            }

                            override fun onError(error: Int) {
                                if (c.isActive) c.resume(Speech.UNKNOWN)
                            }
                        },
                    )
                }
            } ?: Speech.UNKNOWN
        } catch (e: RuntimeException) {
            Speech.UNKNOWN
        } finally {
            r.destroy()
        }
    }

    /**
     * Asks Android's speech service to fetch its language pack. The service does that itself, with its own dialog; this
     * app has no internet access.
     */
    open fun load(l: Lang) {
        if (Build.VERSION.SDK_INT >= 33 && isThere)
            runCatching {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context).run {
                    triggerModelDownload(ask(l))
                    destroy()
                }
            }
    }

    open fun listen(l: Lang, heard: (Heard) -> Unit) {
        stop()
        if (!isThere) return heard(Heard.Failed(Heard.Failed.Why.NO_LANGUAGE))
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        ear = r
        fun text(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        r.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) {}

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(db: Float) = heard(Heard.Loud(((db + 2) / 12).coerceIn(0f, 1f)))

                override fun onBufferReceived(b: ByteArray?) {}

                override fun onEndOfSpeech() {}

                override fun onEvent(t: Int, p: Bundle?) {}

                override fun onPartialResults(p: Bundle?) {
                    text(p).let { if (it.isNotBlank()) heard(Heard.So(it, false)) }
                }

                override fun onResults(p: Bundle?) {
                    val x = text(p)
                    heard(if (x.isBlank()) Heard.Failed(Heard.Failed.Why.NOTHING) else Heard.So(x, true))
                    stop()
                }

                override fun onError(e: Int) {
                    heard(
                        Heard.Failed(
                            when (e) {
                                SpeechRecognizer.ERROR_NO_MATCH,
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Heard.Failed.Why.NOTHING
                                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> Heard.Failed.Why.NO_LANGUAGE
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> Heard.Failed.Why.BUSY
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Heard.Failed.Why.NO_PERMISSION
                                else -> Heard.Failed.Why.OTHER
                            }
                        )
                    )
                    stop()
                }
            }
        )
        r.startListening(ask(l))
    }

    open fun stop() {
        ear?.run {
            runCatching {
                cancel()
                destroy()
            }
        }
        ear = null
    }
}
