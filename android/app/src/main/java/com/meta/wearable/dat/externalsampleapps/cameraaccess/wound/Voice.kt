package com.meta.wearable.dat.externalsampleapps.cameraaccess.wound

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.suspendCancellableCoroutine

// One recognition event — either a partial snapshot during an utterance or the
// final result. `utteranceId` increments per `startListening()` call so consumers
// can dedupe keyword triggers across the partial/final stream for a single
// spoken phrase (e.g., "capture" firing once even as partials rev to the final).
data class TranscriptFrame(val utteranceId: Int, val text: String, val isFinal: Boolean)

class VoiceController(private val context: Context) {
  private val tag = "VoiceController"

  private var tts: TextToSpeech? = null
  private var ttsReady = false
  private var recognizer: SpeechRecognizer? = null
  private val transcripts = Channel<TranscriptFrame>(Channel.UNLIMITED)
  val transcriptChannel: ReceiveChannel<TranscriptFrame> = transcripts
  private var utteranceIdCounter: Int = 0
  private val mainHandler = Handler(Looper.getMainLooper())
  private val utteranceCallbacks = java.util.concurrent.ConcurrentHashMap<String, () -> Unit>()

  private val audioManager: AudioManager by lazy {
    context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  }
  private val bluetoothAdapter: BluetoothAdapter? by lazy {
    (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
  }
  private var bluetoothHeadset: BluetoothHeadset? = null
  @Volatile private var headsetProxyReady: Boolean = false
  private var audioFocusRequest: AudioFocusRequest? = null
  // The BT SCO device we've pinned as the current communication device via
  // AudioManager.setCommunicationDevice. Non-null while audio is routed to the
  // glasses; null when using the phone mic/speaker. Source of truth for the
  // legacy `sco=true/false` log field.
  private var commDevice: AudioDeviceInfo? = null
  private val scoConnected: Boolean get() = commDevice != null
  // Number of TTS utterances currently queued or speaking. Half-duplex: while
  // this is > 0 we pause the recognizer (concurrent TTS output + SCO mic input
  // triggers Google's audio-focus arbitration and kills the STT session). We
  // restart the recognizer automatically once it drops back to 0.
  private var isSpeakingCount: Int = 0
  private var recognizerBeepMuted: Boolean = false
  // Pre-mute volumes captured so we can restore exactly what the user had.
  private var savedNotificationVolume: Int = -1
  private var savedSystemVolume: Int = -1
  private var savedRingVolume: Int = -1

  // HEADSET profile proxy binding is async — onServiceConnected fires some time after
  // getProfileProxy(). We kick it off at construction so the proxy is (likely) ready by
  // the time startListening() is called after TTS finishes the welcome sentence.
  private val headsetProfileListener = object : BluetoothProfile.ServiceListener {
    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
      if (profile == BluetoothProfile.HEADSET) {
        bluetoothHeadset = proxy as BluetoothHeadset
        headsetProxyReady = true
        Log.d(tag, "HEADSET profile proxy bound")
      }
    }
    override fun onServiceDisconnected(profile: Int) {
      if (profile == BluetoothProfile.HEADSET) {
        bluetoothHeadset = null
        headsetProxyReady = false
        Log.d(tag, "HEADSET profile proxy disconnected")
      }
    }
  }

  init {
    tryBindHeadsetProxy()
  }

  // Brings up Android TTS and pins its audio route to USAGE_VOICE_COMMUNICATION
  // so that — once SCO is active — TTS plays through the glasses speakers rather
  // than the phone's earpiece/speaker. onReady fires on the main thread once the
  // engine has initialized.
  fun initTts(onReady: () -> Unit = {}) {
    tts = TextToSpeech(context) { status ->
      ttsReady = status == TextToSpeech.SUCCESS
      if (ttsReady) {
        tts?.language = Locale.US
        tts?.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
          override fun onStart(utteranceId: String?) {}
          override fun onDone(utteranceId: String?) {
            utteranceId?.let { id -> utteranceCallbacks.remove(id)?.invoke() }
          }
          @Deprecated("Deprecated in Java")
          override fun onError(utteranceId: String?) {
            utteranceId?.let { id -> utteranceCallbacks.remove(id)?.invoke() }
          }
          override fun onError(utteranceId: String?, errorCode: Int) {
            utteranceId?.let { id -> utteranceCallbacks.remove(id)?.invoke() }
          }
        })
        mainHandler.post(onReady)
      } else {
        Log.w(tag, "TTS init failed: $status")
      }
    }
  }

  fun speak(text: String, onSpoken: (() -> Unit)? = null) {
    if (!ttsReady) {
      onSpoken?.invoke()
      return
    }
    // Route comms audio to the glasses before TTS plays — no-op if already routed.
    ensureScoStarted()
    // Half-duplex: pause the recognizer while we're speaking. Concurrent TTS +
    // STT on the same SCO channel fights for audio focus and reliably kills
    // Google's STT session (we saw ConcurrentSodaManager:#disconnect cascades
    // in logcat). We bump isSpeakingCount and restart the recognizer when it
    // drops back to 0 in the utterance onDone callback.
    isSpeakingCount += 1
    pauseRecognizerForTts()
    val id = "${text.hashCode()}-${System.nanoTime()}"
    utteranceCallbacks[id] = {
      mainHandler.post {
        isSpeakingCount = (isSpeakingCount - 1).coerceAtLeast(0)
        if (isSpeakingCount == 0) resumeRecognizerAfterTts()
        onSpoken?.invoke()
      }
    }
    tts?.speak(text, TextToSpeech.QUEUE_ADD, null, id)
  }

  private fun pauseRecognizerForTts() {
    mainHandler.removeCallbacksAndMessages(restartToken)
    recognizer?.destroy()
    recognizer = null
  }

  private fun resumeRecognizerAfterTts() {
    if (!listeningRequested) return
    // Small settle delay so the audio stack has time to hand the mic channel
    // back to STT after TTS output drains.
    mainHandler.removeCallbacksAndMessages(restartToken)
    mainHandler.postAtTime(
        { if (listeningRequested && recognizer == null) beginRecognitionCycle() },
        restartToken,
        android.os.SystemClock.uptimeMillis() + 300L,
    )
  }

  suspend fun speakAndAwait(text: String) = suspendCancellableCoroutine<Unit> { cont ->
    speak(text) { if (cont.isActive) cont.resume(Unit) }
  }

  // True while we want the recognizer running — set by startListening(), cleared
  // by stopListening(). Background restart handlers check this before rebuilding
  // so they don't resurrect listening after we've explicitly stopped.
  @Volatile private var listeningRequested: Boolean = false
  // Count of back-to-back errors with zero successful results between them. If
  // this climbs high it usually means the recognizer service has gone stale or
  // SCO has dropped; we hard-reset audio + recognizer to recover.
  private var consecutiveErrors: Int = 0
  private val hardResetAfterErrors = 4

  private fun buildRecognitionIntent(): Intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toString())
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        // Endpoint short utterances (single-word commands like "capture") faster
        // by shrinking the trailing silence Google waits on before finalizing.
        // Default behavior on many ROMs is ~1.5s "possibly complete" silence —
        // way too long for a one-word command, which is why they often got
        // swallowed before our onResults fired.
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 500L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 600L)
      }

  fun startListening() {
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
      Log.w(tag, "no speech recognition available")
      return
    }
    listeningRequested = true
    ensureScoStarted()
    muteRecognizerBeep()
    beginRecognitionCycle()
  }

  // Tears down any existing recognizer and builds a fresh one. Google's
  // SpeechRecognizer wedges on some ROMs after enough sr.cancel() + startListening()
  // cycles on SCO audio — callbacks just silently stop firing and the mic goes
  // dark. Recreating the instance on every utterance avoids that stale state.
  private fun beginRecognitionCycle() {
    if (!listeningRequested) return
    recognizer?.destroy()
    recognizer = null

    val sr = SpeechRecognizer.createSpeechRecognizer(context)
    recognizer = sr
    val myUtteranceId = ++utteranceIdCounter
    val intent = buildRecognitionIntent()
    sr.setRecognitionListener(object : RecognitionListener {
      override fun onReadyForSpeech(params: Bundle?) { Log.d(tag, "ready[$myUtteranceId]") }
      override fun onBeginningOfSpeech() { Log.d(tag, "speech begin[$myUtteranceId]") }
      override fun onRmsChanged(rmsdB: Float) {}
      override fun onBufferReceived(buffer: ByteArray?) {}
      override fun onEndOfSpeech() { Log.d(tag, "speech end[$myUtteranceId]") }
      override fun onError(error: Int) {
        val name = errorName(error)
        // NO_MATCH and SPEECH_TIMEOUT fire naturally during silence when the
        // nurse isn't speaking — they aren't "something is wrong." Only count
        // actually-broken states (CLIENT / BUSY / AUDIO / NETWORK / SERVER)
        // toward the hard-reset threshold.
        val isBenignSilence =
            error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        if (!isBenignSilence) consecutiveErrors += 1
        Log.d(
            tag,
            "recognition error $error ($name) utt=$myUtteranceId" +
                " consecutive=$consecutiveErrors sco=$scoConnected",
        )
        // CLIENT and BUSY mean the recognizer service is stuck right now —
        // don't wait to accumulate, hard-reset immediately so we recover in
        // under a second instead of multi-second dead air.
        val isStuckService =
            error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
        if (isStuckService || consecutiveErrors >= hardResetAfterErrors) {
          Log.w(tag, "hard-resetting audio + recognizer (error=$name)")
          consecutiveErrors = 0
          scheduleHardReset()
          return
        }
        val delay = if (isBenignSilence) 200L else 400L
        scheduleRecognitionRestart(delay)
      }
      override fun onResults(results: Bundle?) {
        val best = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
        Log.d(tag, "result[$myUtteranceId]: ${best ?: "(empty)"}")
        if (!best.isNullOrEmpty()) {
          consecutiveErrors = 0
          transcripts.trySend(TranscriptFrame(myUtteranceId, best, isFinal = true))
        }
        scheduleRecognitionRestart(150L)
      }
      override fun onPartialResults(partialResults: Bundle?) {
        val best = partialResults
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
        if (!best.isNullOrEmpty()) {
          consecutiveErrors = 0
          Log.v(tag, "partial[$myUtteranceId]: $best")
          transcripts.trySend(TranscriptFrame(myUtteranceId, best, isFinal = false))
        }
      }
      override fun onEvent(eventType: Int, params: Bundle?) {}
    })
    Log.d(tag, "beginRecognitionCycle utt=$myUtteranceId")
    sr.startListening(intent)
  }

  private fun errorName(code: Int): String = when (code) {
    SpeechRecognizer.ERROR_AUDIO -> "AUDIO"
    SpeechRecognizer.ERROR_CLIENT -> "CLIENT"
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "PERMISSIONS"
    SpeechRecognizer.ERROR_NETWORK -> "NETWORK"
    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "NETWORK_TIMEOUT"
    SpeechRecognizer.ERROR_NO_MATCH -> "NO_MATCH"
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "BUSY"
    SpeechRecognizer.ERROR_SERVER -> "SERVER"
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "SPEECH_TIMEOUT"
    else -> "UNKNOWN"
  }

  private val restartToken = Any()

  private fun scheduleRecognitionRestart(delayMs: Long) {
    // Drop any previously-queued restart so overlapping onError/onResults callbacks
    // don't stack up multiple recreate calls (which causes ERROR_CLIENT loops).
    mainHandler.removeCallbacksAndMessages(restartToken)
    mainHandler.postAtTime(
        { beginRecognitionCycle() },
        restartToken,
        android.os.SystemClock.uptimeMillis() + delayMs,
    )
  }

  // Full recovery path when the recognizer has been erroring for several cycles
  // in a row: tear down the recognizer and SCO, wait a beat for Android's audio
  // stack to settle, then rebuild everything from scratch. This recovers from
  // states where the recognizer service has dropped its session or SCO has
  // quietly disconnected without our receiver seeing the broadcast.
  private fun scheduleHardReset() {
    mainHandler.removeCallbacksAndMessages(restartToken)
    recognizer?.destroy()
    recognizer = null
    stopSco()
    mainHandler.postAtTime(
        {
          if (!listeningRequested) return@postAtTime
          ensureScoStarted()
          beginRecognitionCycle()
        },
        restartToken,
        android.os.SystemClock.uptimeMillis() + 500L,
    )
  }

  fun stopListening() {
    listeningRequested = false
    mainHandler.removeCallbacksAndMessages(restartToken)
    recognizer?.destroy()
    recognizer = null
  }

  fun shutdown() {
    stopListening()
    unmuteRecognizerBeep()
    stopSco()
    closeHeadsetProxy()
    tts?.stop()
    tts?.shutdown()
    tts = null
    ttsReady = false
    transcripts.close()
  }

  // Silences the Android system "listening on/off" chirp that SpeechRecognizer
  // plays when it (re)starts. Some Pixel builds ignore adjustStreamVolume(ADJUST_MUTE)
  // without DND access, so we set the stream volume directly to 0 and remember the
  // prior level to restore. TTS audio uses STREAM_MUSIC, which is left untouched.
  private fun muteRecognizerBeep() {
    if (recognizerBeepMuted) return
    runCatching {
      savedNotificationVolume = audioManager.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
      savedSystemVolume = audioManager.getStreamVolume(AudioManager.STREAM_SYSTEM)
      savedRingVolume = audioManager.getStreamVolume(AudioManager.STREAM_RING)
      audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0)
      audioManager.setStreamVolume(AudioManager.STREAM_SYSTEM, 0, 0)
      audioManager.setStreamVolume(AudioManager.STREAM_RING, 0, 0)
      recognizerBeepMuted = true
    }.onFailure { Log.w(tag, "muteRecognizerBeep failed: ${it.message}") }
  }

  private fun unmuteRecognizerBeep() {
    if (!recognizerBeepMuted) return
    runCatching {
      if (savedNotificationVolume >= 0)
          audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, savedNotificationVolume, 0)
      if (savedSystemVolume >= 0)
          audioManager.setStreamVolume(AudioManager.STREAM_SYSTEM, savedSystemVolume, 0)
      if (savedRingVolume >= 0)
          audioManager.setStreamVolume(AudioManager.STREAM_RING, savedRingVolume, 0)
      recognizerBeepMuted = false
    }.onFailure { Log.w(tag, "unmuteRecognizerBeep failed: ${it.message}") }
  }

  private fun hasBluetoothConnectPermission(): Boolean =
      context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
          PackageManager.PERMISSION_GRANTED

  private fun tryBindHeadsetProxy() {
    if (headsetProxyReady || bluetoothHeadset != null) return
    if (!hasBluetoothConnectPermission()) {
      Log.w(tag, "BLUETOOTH_CONNECT not granted; skipping headset proxy bind")
      return
    }
    runCatching {
      bluetoothAdapter?.getProfileProxy(context, headsetProfileListener, BluetoothProfile.HEADSET)
    }.onFailure { Log.w(tag, "getProfileProxy failed: ${it.message}") }
  }

  // Routes voice-communication audio (both mic input and TTS output) through
  // the glasses via AudioManager.setCommunicationDevice. This is the API 31+
  // replacement for the deprecated startBluetoothSco() — the old call "succeeds"
  // on many Samsung/modern Android ROMs without actually routing audio, which
  // is why SCO state never reached 1 (connected) in the logs and the recognizer
  // ran silently on the phone mic. setCommunicationDevice is synchronous and
  // returns true only when routing is actually in effect.
  private fun ensureScoStarted() {
    if (commDevice != null) return
    // If the proxy wasn't bound at construction (perms not yet granted), retry here.
    tryBindHeadsetProxy()

    if (headsetProxyReady) {
      val devices = runCatching {
            if (hasBluetoothConnectPermission()) bluetoothHeadset?.connectedDevices else null
          }
          .getOrNull()
      if (devices.isNullOrEmpty()) {
        Log.w(tag, "comms: no BT headset connected — staying on phone mic")
        return
      }
      Log.d(tag, "comms: ${devices.size} headset(s) connected — routing to glasses")
    } else {
      Log.d(tag, "comms: headset proxy not bound yet — attempting route optimistically")
    }

    val scoDevice = audioManager.availableCommunicationDevices
        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
    if (scoDevice == null) {
      Log.w(tag, "comms: no BT SCO device in availableCommunicationDevices — glasses mic unavailable")
      return
    }

    requestVoiceAudioFocus()
    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
    val ok = runCatching { audioManager.setCommunicationDevice(scoDevice) }.getOrDefault(false)
    if (ok) {
      commDevice = scoDevice
      Log.d(tag, "comms: routed to BT SCO ${scoDevice.productName} (id=${scoDevice.id})")
    } else {
      Log.w(tag, "comms: setCommunicationDevice rejected — staying on phone mic")
    }
  }

  private fun requestVoiceAudioFocus() {
    if (audioFocusRequest != null) return
    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .build()
    audioManager.requestAudioFocus(req)
    audioFocusRequest = req
  }

  private fun abandonVoiceAudioFocus() {
    audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
    audioFocusRequest = null
  }

  private fun stopSco() {
    if (commDevice == null && audioFocusRequest == null) return
    runCatching {
      audioManager.clearCommunicationDevice()
      audioManager.mode = AudioManager.MODE_NORMAL
    }.onFailure { Log.w(tag, "clearCommunicationDevice failed: ${it.message}") }
    commDevice = null
    abandonVoiceAudioFocus()
  }

  private fun closeHeadsetProxy() {
    runCatching {
      bluetoothHeadset?.let { bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HEADSET, it) }
    }
    bluetoothHeadset = null
    headsetProxyReady = false
  }
}
