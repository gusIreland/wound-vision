package com.meta.wearable.dat.externalsampleapps.cameraaccess.wound

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val CardBg = Color.White
private val HairLine = Color(0x1F000000)
private val Muted = Color(0xFF6B6B68)
private val MutedSoft = Color(0xFF9A9A96)
private val Ink = Color(0xFF1A1A18)

// Mocked patient header for demo realism — real deployment would pull from EHR context.
private const val MOCK_PATIENT = "Homer Simpson"
private const val MOCK_ROOM = "Rm 214"
private const val MOCK_MRN = "MRN 10482"

@Composable
fun ChartNoteCard(
    note: ChartNote,
    isThinking: Boolean = false,
    modifier: Modifier = Modifier,
) {
  // Subtle breathing opacity on the live chart card while the agent is running.
  // Soft enough to not distract on a demo screen, clear enough that the viewer
  // knows the current values may be in-flight.
  val transition = rememberInfiniteTransition(label = "chartThink")
  val chartAlpha by transition.animateFloat(
      initialValue = if (isThinking) 0.62f else 1f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
          animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
      ),
      label = "chartAlpha",
  )
  val scroll = rememberScrollState()
  Column(
      modifier = modifier.fillMaxSize().verticalScroll(scroll),
      verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    PatientHeader()

    Card {
      Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)
              .graphicsLayer(alpha = if (isThinking) chartAlpha else 1f),
          verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        StageBadge(stage = note.stage, confidence = note.stageConfidence, isThinking = isThinking)
        FactsRow(note = note)
        Summary(note = note, isThinking = isThinking)
      }
    }

    if (note.narrativeNotes.isNotEmpty()) {
      Card {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text("CAPTURED", fontSize = 10.sp, color = Muted, fontWeight = FontWeight.SemiBold)
          for (n in note.narrativeNotes.take(5)) {
            Row(verticalAlignment = Alignment.Top) {
              Text("• ", color = Muted, fontSize = 14.sp)
              Text(n, fontSize = 14.sp, color = Ink)
            }
          }
        }
      }
    }

    if (note.escalated) {
      Row(
          modifier = Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(Color(0xFFFEE2E2))
              .padding(12.dp),
      ) {
        Text(
            "Consult requested — ${note.escalationReason ?: "reason pending"}",
            color = Color(0xFF991B1B),
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
        )
      }
    }

    Spacer(Modifier.height(4.dp))
  }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
  Box(
      modifier = Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(CardBg)
          .border(0.5.dp, HairLine, RoundedCornerShape(12.dp)),
  ) { content() }
}

@Composable
private fun PatientHeader() {
  Row(
      modifier = Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(CardBg)
          .border(0.5.dp, HairLine, RoundedCornerShape(12.dp))
          .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column {
      Text(MOCK_PATIENT, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink)
      Text("$MOCK_ROOM · $MOCK_MRN", fontSize = 11.sp, color = Muted)
    }
    Box(
        modifier = Modifier.clip(RoundedCornerShape(999.dp))
            .background(Color(0xFFEAF3DE))
            .padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
      Text("Wound assessment", color = Color(0xFF3B6D11), fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
  }
}

@Composable
private fun StageBadge(stage: WoundStage, confidence: Double?, isThinking: Boolean = false) {
  val (bg, fg, label) = when (stage) {
    WoundStage.S1 -> Triple(Color(0xFFFEF3C7), Color(0xFF92400E), "Stage 1")
    WoundStage.S2 -> Triple(Color(0xFFFED7AA), Color(0xFF9A3412), "Stage 2")
    WoundStage.S3 -> Triple(Color(0xFFFCA5A5), Color(0xFF7F1D1D), "Stage 3")
    WoundStage.S4 -> Triple(Color(0xFFDC2626), Color.White, "Stage 4")
    WoundStage.UNSTAGEABLE -> Triple(Color(0xFFE5E7EB), Color(0xFF1F2937), "Unstageable")
    WoundStage.DTI -> Triple(Color(0xFFDDD6FE), Color(0xFF5B21B6), "Deep Tissue Injury")
    WoundStage.UNKNOWN -> Triple(Color(0xFFF3F4F6), Color(0xFF6B7280), "Listening…")
  }
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
      Text(label, color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
    if (isThinking) {
      Spacer(Modifier.width(8.dp))
      ThinkingDots()
    } else {
      confidence?.let {
        Spacer(Modifier.width(8.dp))
        Text(
            "${(it * 100).toInt()}% confidence",
            fontSize = 12.sp,
            color = Muted,
        )
      }
    }
  }
}

@Composable
private fun ThinkingDots() {
  val transition = rememberInfiniteTransition(label = "thinkDots")
  val d1 by transition.animateFloat(
      initialValue = 0.3f, targetValue = 1f,
      animationSpec = infiniteRepeatable(
          animation = tween(600, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
      ),
      label = "d1",
  )
  val d2 by transition.animateFloat(
      initialValue = 0.3f, targetValue = 1f,
      animationSpec = infiniteRepeatable(
          animation = tween(600, delayMillis = 200, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
      ),
      label = "d2",
  )
  val d3 by transition.animateFloat(
      initialValue = 0.3f, targetValue = 1f,
      animationSpec = infiniteRepeatable(
          animation = tween(600, delayMillis = 400, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
      ),
      label = "d3",
  )
  Row(
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    for (alpha in listOf(d1, d2, d3)) {
      Box(
          modifier = Modifier.size(5.dp)
              .graphicsLayer(alpha = alpha)
              .clip(RoundedCornerShape(999.dp))
              .background(Color(0xFF1D4ED8)),
      )
    }
  }
}

@Composable
private fun FactsRow(note: ChartNote) {
  val parts = buildList {
    note.location?.let { add("Sacral" to it.replaceFirstChar(Char::uppercase)) }
        ?: add("Location" to "—")
    add("Size" to (dimensionsText(note.dimensions) ?: "—"))
    add("Exudate" to exudateText(note.exudate) ?: "—")
  }
  Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Fact("Location", note.location?.replaceFirstChar(Char::uppercase), Modifier.weight(1f))
    Fact("Size", dimensionsText(note.dimensions), Modifier.weight(1f))
    Fact("Exudate", exudateText(note.exudate), Modifier.weight(1f))
  }
}

@Composable
private fun Fact(label: String, value: String?, modifier: Modifier = Modifier) {
  Column(modifier = modifier) {
    Text(label.uppercase(), fontSize = 9.sp, color = MutedSoft, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    Text(
        value ?: "—",
        fontSize = 13.sp,
        color = if (value == null) MutedSoft else Ink,
        fontWeight = FontWeight.Medium,
    )
  }
}

@Composable
private fun Summary(note: ChartNote, isThinking: Boolean = false) {
  val text = when {
    isThinking && note.summary == null -> "Analyzing assessment…"
    note.summary != null -> note.summary
    else -> "Listening… keep describing what you see and the note will update."
  }
  Column {
    Text("NOTE", fontSize = 9.sp, color = MutedSoft, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    Text(
        text,
        fontSize = 14.sp,
        color = if (note.summary == null) MutedSoft else Ink,
        lineHeight = 20.sp,
    )
  }
}

private fun dimensionsText(d: Dimensions): String? {
  val parts = listOfNotNull(
      d.lengthCm?.let { fmt(it) },
      d.widthCm?.let { fmt(it) },
      d.depthCm?.let { fmt(it) },
  )
  if (parts.size < 2) return null
  return parts.joinToString(" × ") + " cm"
}

private fun exudateText(e: Exudate): String? {
  val amount = e.amount?.replaceFirstChar(Char::uppercase)
  val type = e.type
  return when {
    amount != null && type != null -> "$amount $type"
    amount != null -> amount
    type != null -> type.replaceFirstChar(Char::uppercase)
    else -> null
  }
}

private fun fmt(d: Double): String =
    if (d % 1.0 == 0.0) d.toInt().toString() else "%.1f".format(d)
