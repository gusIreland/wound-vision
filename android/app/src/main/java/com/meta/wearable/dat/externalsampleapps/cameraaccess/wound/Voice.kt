package com.meta.wearable.dat.externalsampleapps.cameraaccess.wound

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.Locale
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel

class VoiceController(private val context: Context) {
  private val tag = "VoiceController"

  private var tts: TextToSpeech? = null
  private var ttsReady = false
  private var recognizer: SpeechRecognizer? = null
  private val transcripts = Channel<String>(Channel.UNLIMITED)
  val transcriptChannel: ReceiveChannel<String> = transcripts
  private val mainHandler = Handler(Looper.getMainLooper())

  fun initTts(onReady: () -> Unit = {}) {
    tts = TextToSpeech(context) { status ->
      ttsReady = status == TextToSpeech.SUCCESS
      if (ttsReady) {
        tts?.language = Locale.US
        onReady()
      } else {
        Log.w(tag, "TTS init failed: $status")
      }
    }
  }

  fun speak(text: String) {
    if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_ADD, null, text.hashCode().toString())
  }

  fun startListening() {
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
      Log.w(tag, "no speech recognition available")
      return
    }
    stopListening()
    val sr = SpeechRecognizer.createSpeechRecognizer(context)
    recognizer = sr
    val intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
          putExtra(
              RecognizerIntent.EXTRA_LANGUAGE_MODEL,
              RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
          )
          putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toString())
          putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
          putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
    sr.setRecognitionListener(object : RecognitionListener {
      override fun onReadyForSpeech(params: Bundle?) {}
      override fun onBeginningOfSpeech() {}
      override fun onRmsChanged(rmsdB: Float) {}
      override fun onBufferReceived(buffer: ByteArray?) {}
      override fun onEndOfSpeech() {}
      override fun onError(error: Int) {
        Log.d(tag, "recognition error $error — restarting")
        val delay = if (error == SpeechRecognizer.ERROR_NO_MATCH) 2500L else 500L
        restart(sr, intent, delay)
      }
      override fun onResults(results: Bundle?) {
        val best = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
        if (!best.isNullOrEmpty()) transcripts.trySend(best)
        restart(sr, intent, 300L)
      }
      override fun onPartialResults(partialResults: Bundle?) {}
      override fun onEvent(eventType: Int, params: Bundle?) {}
    })
    sr.startListening(intent)
  }

  private fun restart(sr: SpeechRecognizer, intent: Intent, delayMs: Long) {
    sr.cancel()
    mainHandler.postDelayed({
      if (recognizer === sr) sr.startListening(intent)
    }, delayMs)
  }

  fun stopListening() {
    recognizer?.destroy()
    recognizer = null
  }

  fun shutdown() {
    stopListening()
    tts?.stop()
    tts?.shutdown()
    tts = null
    transcripts.close()
  }
}
