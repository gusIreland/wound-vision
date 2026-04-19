package com.meta.wearable.dat.externalsampleapps.cameraaccess.wound

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SpecialistView(note: ChartNote, modifier: Modifier = Modifier) {
  val specialistResponse = note.specialistResponse
  val signedOff = note.signedOff

  Column(
      modifier = modifier.fillMaxSize().padding(horizontal = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1F2937))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
      Column {
        Text(
            "Wound Care Consult",
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
        )
        Text(
            "Consult requested by RN — ${note.escalationReason ?: "no reason provided"}",
            color = Color(0xFFCBD5E1),
            fontSize = 11.sp,
        )
      }
    }

    ChartNoteCard(note = note, modifier = Modifier.weight(1f))

    Column(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("Specialist response", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
      when {
        signedOff -> SignedOffBox(note)
        specialistResponse != null -> {
          Box(
              modifier = Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .background(Color(0xFFDCFCE7))
                  .padding(12.dp),
          ) {
            Text(specialistResponse, color = Color(0xFF14532D), fontSize = 13.sp)
          }
        }
        else -> Text(
            "Awaiting wound care review…",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
      }
    }
  }
}

@Composable
private fun SignedOffBox(note: ChartNote) {
  val stage = when (note.stage) {
    WoundStage.UNKNOWN -> "Stage pending"
    else -> "Stage ${note.stage.code.uppercase()}"
  }
  Column(
      modifier = Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(Color(0xFFECFDF5))
          .border(0.5.dp, Color(0xFFA7F3D0), RoundedCornerShape(10.dp))
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
        "✓ Assessment acknowledged and signed",
        color = Color(0xFF065F46),
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
    )
    Text(
        "Wound Care Consult — $stage · Note added to patient chart",
        color = Color(0xFF047857),
        fontSize = 12.sp,
    )
  }
}
