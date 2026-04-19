package com.meta.wearable.dat.externalsampleapps.cameraaccess.wound

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.Composable
import android.graphics.Bitmap
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.meta.wearable.dat.camera.types.StreamSessionState
import com.meta.wearable.dat.externalsampleapps.cameraaccess.stream.StreamViewModel
import com.meta.wearable.dat.externalsampleapps.cameraaccess.wearables.WearablesViewModel

@Composable
fun WoundAssessmentScreen(
    wearablesViewModel: WearablesViewModel,
    streamViewModel: StreamViewModel,
    modifier: Modifier = Modifier,
    woundViewModel: WoundViewModel =
        viewModel(
            factory = WoundViewModel.Factory(
                application = (LocalActivity.current as ComponentActivity).application,
            ),
        ),
) {
  val streamState by streamViewModel.uiState.collectAsStateWithLifecycle()
  val woundState by woundViewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(Unit) { woundViewModel.start() }

  // Always release the DAT session when this screen leaves composition OR the
  // activity is destroyed. Prevents orphaned Stella leases that stick the glasses
  // in a broken state (solid white LED, START_ERROR_DEVICE_UNAVAILABLE) until
  // factory reset. stopStream() is idempotent so calling both paths is safe.
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_DESTROY) streamViewModel.stopStream()
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      streamViewModel.stopStream()
    }
  }

  var lastForwardedPhoto by remember { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(streamState.capturedPhoto) {
    val photo = streamState.capturedPhoto
    if (photo != null && photo !== lastForwardedPhoto) {
      lastForwardedPhoto = photo
      woundViewModel.capturePhoto(photo)
      streamViewModel.hideShareDialog()
    }
  }

  // Dedupe by utterance id so the same spoken "capture" can't fire twice as
  // partial → final frames stream in for the same phrase. No other guards:
  // if the word appears, we ALWAYS try — the stream layer can reject/queue
  // however it wants. Earlier we gated on streamSessionState + isCapturing and
  // silently swallowed legit commands when the session was mid-reconnect.
  var lastCaptureUtteranceId by remember { mutableStateOf(-1) }
  LaunchedEffect(woundState.lastTranscriptUtteranceId, woundState.lastTranscript) {
    val text = woundState.lastTranscript?.lowercase() ?: return@LaunchedEffect
    val utteranceId = woundState.lastTranscriptUtteranceId
    if (utteranceId == lastCaptureUtteranceId) return@LaunchedEffect
    val triggered = listOf("capture", "snap", "take photo", "take a photo").any { text.contains(it) }
    if (triggered) {
      lastCaptureUtteranceId = utteranceId
      streamViewModel.capturePhoto()
    }
  }

  if (woundState.chartNote.escalated) {
    SpecialistView(
        note = woundState.chartNote,
        modifier = modifier.fillMaxSize().statusBarsPadding(),
    )
    return
  }

  Column(
      modifier = modifier.fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(horizontal = 12.dp, vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    HeaderRow(
        sessionId = woundState.sessionId,
        photoCount = woundState.photoCount,
        listening = woundState.lastTranscript,
        streamState = streamState.streamSessionState,
        isThinking = woundState.isThinking,
    )

    // Last captured photo preview — replaces the live video feed since the BT
    // Classic video pipe on Ray-Ban Meta is unreliable in this build. Voice and
    // photo capture still work; the displayed image is the most recent capture.
    Box(
        modifier = Modifier.fillMaxWidth()
            .aspectRatio(21f / 9f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
      val photoPreview = streamState.capturedPhoto ?: lastForwardedPhoto
      if (photoPreview != null) {
        Image(
            bitmap = photoPreview.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
      } else {
        Text(
            "Say \"capture\" or tap Capture to take a photo",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 13.sp,
        )
      }
      if (streamState.isCapturing) {
        Box(
            modifier = Modifier.size(14.dp).align(Alignment.TopEnd).padding(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xFFDC2626)),
        )
      }
    }

    woundState.reminder?.let { r ->
      androidx.compose.foundation.layout.Box(
          modifier = Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .background(Color(0xFFDBEAFE))
              .padding(horizontal = 12.dp, vertical = 10.dp),
      ) {
        androidx.compose.foundation.layout.Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text("💡", fontSize = 14.sp)
          Text(r, color = Color(0xFF1E40AF), fontSize = 13.sp, modifier = Modifier.weight(1f))
          Text("✕", color = Color(0xFF1E40AF), fontSize = 14.sp,
              modifier = Modifier.padding(start = 4.dp)
                  .clickable { woundViewModel.dismissReminder() })
        }
      }
    }

    ChartNoteCard(
        note = woundState.chartNote,
        isThinking = woundState.isThinking,
        modifier = Modifier.weight(1f),
    )

    val sessionDead = streamState.streamSessionState == StreamSessionState.CLOSED

    if (sessionDead) {
      Button(
          onClick = {
            streamViewModel.stopStream()
            streamViewModel.startStream()
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
          modifier = Modifier.fillMaxWidth().height(44.dp),
      ) { Text("↻  Reconnect glasses") }
    }

    Row(
        modifier = Modifier.fillMaxWidth().height(52.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Button(
          onClick = {
            streamViewModel.stopStream()
            wearablesViewModel.navigateToDeviceSelection()
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE5E7EB), contentColor = Color.Black),
          modifier = Modifier.weight(1f),
      ) { Text("End") }

      Button(
          onClick = {
            woundViewModel.escalate("nurse requested consult")
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
          modifier = Modifier.weight(1f),
      ) { Text("Consult") }

      Button(
          onClick = { streamViewModel.capturePhoto() },
          enabled = streamState.streamSessionState != StreamSessionState.CLOSED
              && !streamState.isCapturing,
          modifier = Modifier.weight(1.4f),
      ) { Text("Capture") }
    }

    Spacer(Modifier.height(4.dp))
  }
}

@Composable
private fun HeaderRow(
    sessionId: String?,
    photoCount: Int,
    listening: String?,
    streamState: StreamSessionState,
    isThinking: Boolean,
) {
  Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text("Wound Assessment", fontWeight = FontWeight.Bold, fontSize = 18.sp)
      Text(
          sessionId?.let { "Session ${it.take(8)} · $photoCount photos" } ?: "Starting…",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 12.sp,
      )
    }
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (isThinking) {
        AnalyzingPill()
      } else {
        StreamStatusPill(streamState = streamState)
      }
      listening?.let {
        Box(
            modifier = Modifier.clip(RoundedCornerShape(999.dp))
                .background(Color(0xFF065F46))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
          Text(
              "heard: \"${it.take(28)}${if (it.length > 28) "…" else ""}\"",
              color = Color.White,
              fontSize = 10.sp,
          )
        }
      }
    }
  }
}

@Composable
private fun AnalyzingPill() {
  val transition = rememberInfiniteTransition(label = "analyzing")
  val alpha by transition.animateFloat(
      initialValue = 0.45f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
          animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
      ),
      label = "pulse",
  )
  Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.clip(RoundedCornerShape(999.dp))
          .background(Color(0xFFEFF6FF))
          .padding(horizontal = 10.dp, vertical = 4.dp),
  ) {
    Box(
        modifier = Modifier.size(6.dp)
            .graphicsLayer(alpha = alpha)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xFF1D4ED8)),
    )
    Text(
        "Analyzing…",
        color = Color(0xFF1D4ED8),
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
private fun StreamStatusPill(streamState: StreamSessionState) {
  val (label, bg, fg) = when (streamState) {
    StreamSessionState.STARTING -> Triple("Connecting…", Color(0xFFFEF3C7), Color(0xFF92400E))
    StreamSessionState.STARTED -> Triple("● Ready", Color(0xFFDCFCE7), Color(0xFF14532D))
    StreamSessionState.STREAMING -> Triple("● Ready", Color(0xFFDCFCE7), Color(0xFF14532D))
    StreamSessionState.STOPPING -> Triple("Stopping…", Color(0xFFE5E7EB), Color(0xFF374151))
    StreamSessionState.STOPPED -> Triple("Stopped", Color(0xFFE5E7EB), Color(0xFF374151))
    StreamSessionState.CLOSED -> Triple("Disconnected", Color(0xFFFEE2E2), Color(0xFF991B1B))
    else -> Triple("Idle", Color(0xFFE5E7EB), Color(0xFF374151))
  }
  Box(
      modifier = Modifier.clip(RoundedCornerShape(999.dp))
          .background(bg)
          .padding(horizontal = 8.dp, vertical = 3.dp),
  ) {
    Text(label, color = fg, fontSize = 10.sp, fontWeight = FontWeight.Medium)
  }
}
