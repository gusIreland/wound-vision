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
import kotlinx.coroutines.channels.ReceiveChannel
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
    val reminder: String? = null,
    val isBusy: Boolean = false,
    val error: String? = null,
)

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
        voice.initTts { voice.speak("Wound assessment started. Begin whenever you're ready.") }
        voice.startListening()
        transcriptJob = viewModelScope.launch {
          for (text in voice.transcriptChannel) {
            _uiState.update { it.copy(lastTranscript = text) }
            handleTranscript(id, text)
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
      try {
        val jpeg = ByteArrayOutputStream().use { out ->
          bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
          out.toByteArray()
        }
        val b64 = Base64.encodeToString(jpeg, Base64.NO_WRAP)
        api.postPhoto(id, b64, note)
        _uiState.update { it.copy(photoCount = it.photoCount + 1) }
        voice.speak("Captured.")
      } catch (e: Exception) {
        Log.e(tag, "photo post failed", e)
        _uiState.update { it.copy(error = e.message) }
      }
    }
  }

  fun escalate(reason: String) {
    val id = _uiState.value.sessionId ?: return
    viewModelScope.launch {
      try {
        api.escalate(id, reason)
        voice.speak("Escalated to wound care.")
      } catch (e: Exception) {
        Log.e(tag, "escalate failed", e)
      }
    }
  }

  fun injectTranscript(text: String) {
    val id = _uiState.value.sessionId ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(lastTranscript = text) }
      handleTranscript(id, text)
    }
  }

  fun requestReminder() {
    val id = _uiState.value.sessionId ?: return
    viewModelScope.launch {
      try {
        val sentence = api.getNext(id)
        _uiState.update { it.copy(reminder = sentence) }
        voice.speak(sentence)
      } catch (e: Exception) {
        Log.w(tag, "reminder failed: ${e.message}")
      }
    }
  }

  fun dismissReminder() {
    _uiState.update { it.copy(reminder = null) }
  }

  private fun subscribeToChartNote(sessionId: String) {
    streamJob?.cancel()
    val (channel, job) = api.streamChartNote(viewModelScope, sessionId)
    streamJob = job
    viewModelScope.launch { collectNotes(channel) }
  }

  private suspend fun collectNotes(channel: ReceiveChannel<ChartNote>) {
    for (note in channel) {
      _uiState.update { it.copy(chartNote = note) }
    }
  }

  private suspend fun handleTranscript(sessionId: String, text: String) {
    runCatching { api.postTranscript(sessionId, text) }
        .onFailure { Log.w(tag, "transcript post failed: ${it.message}") }
    val lower = text.lowercase()
    val remindPatterns = listOf("what's next", "whats next", "remind me", "what else", "what should i", "what now")
    when {
      remindPatterns.any { lower.contains(it) } -> requestReminder()
      lower.contains("escalate") -> {
        val reason =
            Regex("""escalate(?:\s+(?:to|for|because|—|-))?\s*(.*)""")
                .find(lower)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()
                ?.ifBlank { null }
                ?: "nurse requested escalation"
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
