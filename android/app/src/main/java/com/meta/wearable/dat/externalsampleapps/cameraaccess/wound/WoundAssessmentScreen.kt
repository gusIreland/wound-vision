package com.meta.wearable.dat.externalsampleapps.cameraaccess.wound

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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

  var lastForwardedPhoto by remember { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(streamState.capturedPhoto) {
    val photo = streamState.capturedPhoto
    if (photo != null && photo !== lastForwardedPhoto) {
      lastForwardedPhoto = photo
      woundViewModel.capturePhoto(photo)
      streamViewModel.hideShareDialog()
    }
  }

  LaunchedEffect(woundState.lastTranscript) {
    val text = woundState.lastTranscript?.lowercase() ?: return@LaunchedEffect
    val triggered = listOf("capture", "snap", "take photo", "take a photo").any { text.contains(it) }
    if (triggered
        && streamState.streamSessionState == StreamSessionState.STREAMING
        && !streamState.isCapturing) {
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
      modifier = modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    HeaderRow(
        sessionId = woundState.sessionId,
        photoCount = woundState.photoCount,
        listening = woundState.lastTranscript,
    )

    Box(
        modifier = Modifier.fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black),
    ) {
      streamState.videoFrame?.let { frame ->
        key(streamState.videoFrameCount) {
          Image(
              bitmap = frame.asImageBitmap(),
              contentDescription = null,
              modifier = Modifier.fillMaxSize(),
              contentScale = ContentScale.Crop,
          )
        }
      }
      if (streamState.streamSessionState == StreamSessionState.STARTING) {
        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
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

    ChartNoteCard(note = woundState.chartNote, modifier = Modifier.weight(1f))

    var devInput by remember { mutableStateOf("") }
    OutlinedTextField(
        value = devInput,
        onValueChange = { devInput = it },
        placeholder = { Text("Type transcript (dev fallback)", fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = {
          if (devInput.isNotBlank()) {
            woundViewModel.injectTranscript(devInput.trim())
            devInput = ""
          }
        }),
        modifier = Modifier.fillMaxWidth(),
    )

    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).navigationBarsPadding(),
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
            woundViewModel.escalate("nurse requested escalation")
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
          modifier = Modifier.weight(1f),
      ) { Text("Escalate") }

      Button(
          onClick = { streamViewModel.capturePhoto() },
          enabled = streamState.streamSessionState == StreamSessionState.STREAMING
              && !streamState.isCapturing,
          modifier = Modifier.weight(1.4f),
      ) { Text("Capture") }
    }

    Spacer(Modifier.height(4.dp))
  }
}

@Composable
private fun HeaderRow(sessionId: String?, photoCount: Int, listening: String?) {
  Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Column {
      Text("Wound Assessment", fontWeight = FontWeight.Bold, fontSize = 18.sp)
      Text(
          sessionId?.let { "Session ${it.take(8)} · $photoCount photos" } ?: "Starting…",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 12.sp,
      )
    }
    listening?.let {
      Box(
          modifier = Modifier.clip(RoundedCornerShape(999.dp))
              .background(Color(0xFF10B981))
              .padding(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Text(
            "heard: \"${it.take(32)}${if (it.length > 32) "…" else ""}\"",
            color = Color.White,
            fontSize = 11.sp,
        )
      }
    }
  }
}
