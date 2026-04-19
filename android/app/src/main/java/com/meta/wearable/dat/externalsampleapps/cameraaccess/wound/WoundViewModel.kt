package com.meta.wearable.dat.externalsampleapps.cameraaccess.wound

import android.app.Application
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WoundUiState(
    val sessionId: String? = null,
    val chartNote: ChartNote = ChartNote(),
    val photoCount: Int = 0,
    val lastTranscript: String? = null,
    // Increments with every new spoken utterance (partial + final share an id).
    // Keyword triggers in the UI use this to dedupe so one "capture" phrase
    // fires at most once, whether it matched on a partial or the final result.
    val lastTranscriptUtteranceId: Int = 0,
    val reminder: String? = null,
    val isBusy: Boolean = false,
    val error: String? = null,
    // Number of in-flight agent calls. Increments when we post a transcript/photo
    // that will trigger Claude, decrements when a fresh chart note arrives over
    // SSE (or a safety timeout fires). UI uses this to surface an "analyzing"
    // indicator so the dashboard doesn't look frozen during the 3-5s agent wait.
    val thinkingCount: Int = 0,
) {
  val isThinking: Boolean get() = thinkingCount > 0
}

private const val THINKING_TIMEOUT_MS = 15000L

class WoundViewModel(application: Application) : AndroidViewModel(application) {
  private val tag = "WoundViewModel"
  private val api = WoundApi()
  private val voice = VoiceController(application.applicationContext)

  private val _uiState = MutableStateFlow(WoundUiState())
  val uiState: StateFlow<WoundUiState> = _uiState.asStateFlow()

  private var streamJob: Job? = null
  private var transcriptJob: Job? = null

  fun start() {
    if (_uiState.value.sessionId != null) return
    _uiState.update { it.copy(isBusy = true, error = null) }
    viewModelScope.launch {
      try {
        val id = api.createSession()
        _uiState.update { it.copy(sessionId = id, isBusy = false) }
        subscribeToChartNote(id)
        // Welcome plays on both surfaces in parallel — laptop via `say` for the
        // demo audience, glasses via Android TTS routed through SCO. We wait on
        // whichever finishes last before starting STT so the tail of the welcome
        // doesn't bleed into the recognizer and produce a bogus first transcript.
        voice.initTts {
          viewModelScope.launch {
            dualSpeak("Wound assessment started. Begin whenever you're ready.")
            delay(500)
            voice.startListening()
          }
        }
        transcriptJob = viewModelScope.launch {
          for (frame in voice.transcriptChannel) {
            // Always publish — the UI uses partial frames for low-latency
            // keyword triggers (e.g., "capture" fires before the utterance
            // finishes). Backend post + transcript-driven agent trigger only
            // happen on final results so we don't spam the server.
            _uiState.update {
              it.copy(
                  lastTranscript = frame.text,
                  lastTranscriptUtteranceId = frame.utteranceId,
              )
            }
            if (frame.isFinal) handleTranscript(id, frame.text)
          }
        }
      } catch (e: Exception) {
        Log.e(tag, "start failed", e)
        _uiState.update { it.copy(isBusy = false, error = e.message) }
      }
    }
  }

  fun capturePhoto(bitmap: Bitmap, note: String? = null) {
    val id = _uiState.value.sessionId ?: return
    viewModelScope.launch {
      beginThinking()
      try {
        val jpeg = ByteArrayOutputStream().use { out ->
          bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
          out.toByteArray()
        }
        val b64 = Base64.encodeToString(jpeg, Base64.NO_WRAP)
        api.postPhoto(id, b64, note)
        _uiState.update { it.copy(photoCount = it.photoCount + 1) }
        launch { dualSpeak("Captured.") }
      } catch (e: Exception) {
        Log.e(tag, "photo post failed", e)
        _uiState.update { it.copy(error = e.message) }
        endThinking()
      }
    }
  }

  fun escalate(reason: String) {
    val id = _uiState.value.sessionId ?: return
    viewModelScope.launch {
      try {
        api.escalate(id, reason)
        launch { dualSpeak("Consulting wound care.") }
      } catch (e: Exception) {
        Log.e(tag, "escalate failed", e)
      }
    }
  }

  fun injectTranscript(text: String) {
    val id = _uiState.value.sessionId ?: return
    viewModelScope.launch {
      // Synthetic transcripts (e.g., debug) still need a fresh utterance id so
      // any keyword LaunchedEffects downstream see it as a new event.
      _uiState.update {
        it.copy(
            lastTranscript = text,
            lastTranscriptUtteranceId = it.lastTranscriptUtteranceId + 1,
        )
      }
      handleTranscript(id, text)
    }
  }

  fun requestReminder() {
    val id = _uiState.value.sessionId ?: return
    viewModelScope.launch {
      try {
        val sentence = api.getNext(id)
        _uiState.update { it.copy(reminder = sentence) }
        launch { dualSpeak(sentence) }
      } catch (e: Exception) {
        Log.w(tag, "reminder failed: ${e.message}")
      }
    }
  }

  fun dismissReminder() {
    _uiState.update { it.copy(reminder = null) }
  }

  // Says the same text on both demo surfaces simultaneously: Android TTS routed
  // through SCO (→ glasses speakers) and the laptop `say` shell-out via /speak.
  // Suspends until both finish so callers can gate STT start on it.
  private suspend fun dualSpeak(text: String) = coroutineScope {
    awaitAll(
        async { voice.speakAndAwait(text) },
        async { api.postSpeak(text) },
    )
    Unit
  }

  private fun subscribeToChartNote(sessionId: String) {
    streamJob?.cancel()
    val (channel, job) = api.streamChartNote(viewModelScope, sessionId)
    streamJob = job
    viewModelScope.launch { collectNotes(channel) }
  }

  // Tracks the last cleaningPlan we spoke aloud so that repeated SSE emissions
  // of the same plan (very common — the agent re-emits the full chart note on
  // every update) don't cause the recommendations to be re-read every time.
  private var lastSpokenPlan: List<String> = emptyList()

  private suspend fun collectNotes(channel: ReceiveChannel<ChartNote>) {
    for (note in channel) {
      _uiState.update {
        it.copy(
            chartNote = note,
            // Any inbound note means the agent just produced an update. Reset
            // the counter so the "analyzing" indicator clears immediately — we
            // never want multiple in-flight counters to outlive the latest note.
            thinkingCount = 0,
        )
      }
      if (note.cleaningPlan.isNotEmpty() && note.cleaningPlan != lastSpokenPlan) {
        lastSpokenPlan = note.cleaningPlan
        // Join with ". " so both Android TTS and macOS `say` insert a brief
        // pause between bullets instead of running them together.
        val spoken = note.cleaningPlan.joinToString(". ") { it.trimEnd('.') } + "."
        viewModelScope.launch { dualSpeak(spoken) }
      }
    }
  }

  // Bump the in-flight counter and schedule a safety timeout so a dropped SSE
  // or missed response can't leave the UI stuck in an "analyzing" state forever.
  private fun beginThinking() {
    _uiState.update { it.copy(thinkingCount = it.thinkingCount + 1) }
    viewModelScope.launch {
      delay(THINKING_TIMEOUT_MS)
      _uiState.update { it.copy(thinkingCount = (it.thinkingCount - 1).coerceAtLeast(0)) }
    }
  }

  private fun endThinking() {
    _uiState.update { it.copy(thinkingCount = (it.thinkingCount - 1).coerceAtLeast(0)) }
  }

  private suspend fun handleTranscript(sessionId: String, text: String) {
    beginThinking()
    runCatching { api.postTranscript(sessionId, text) }
        .onFailure {
          Log.w(tag, "transcript post failed: ${it.message}")
          endThinking()
        }
    val lower = text.lowercase()
    val remindPatterns = listOf("what's next", "whats next", "remind me", "what else", "what should i", "what now")
    when {
      remindPatterns.any { lower.contains(it) } -> requestReminder()
      lower.contains("consult") -> {
        val reason =
            Regex("""consult(?:\s+(?:to|for|about|because|on|—|-))?\s*(.*)""")
                .find(lower)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()
                ?.ifBlank { null }
                ?: "nurse requested consult"
        escalate(reason)
      }
      lower.contains("synthesize") || lower.contains("done") -> {
        runCatching { api.synthesize(sessionId) }
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    streamJob?.cancel()
    transcriptJob?.cancel()
    voice.shutdown()
  }

  class Factory(private val application: Application) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(WoundViewModel::class.java))
      @Suppress("UNCHECKED_CAST")
      return WoundViewModel(application) as T
    }
  }
}
