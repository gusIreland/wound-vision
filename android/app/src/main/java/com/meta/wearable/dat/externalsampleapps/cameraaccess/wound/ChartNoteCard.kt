package com.meta.wearable.dat.externalsampleapps.cameraaccess.wound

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign

private val Bg = Color(0xFFF4F3EF)
private val CardBg = Color.White
private val SectionHeadBg = Color(0xFFF7F6F2)
private val HairLine = Color(0x1F000000)
private val FieldHairLine = Color(0x12000000)
private val LabelGray = Color(0xFF6B6B68)
private val HintGray = Color(0xFF9A9A96)
private val BlueAccent = Color(0xFF185FA5)
private val BlueAccentBg = Color(0xFFE6F1FB)
private val GreenBadgeBg = Color(0xFFEAF3DE)
private val GreenBadgeFg = Color(0xFF3B6D11)
private val Required = Color(0xFFC0392B)

@Composable
fun ChartNoteCard(note: ChartNote, modifier: Modifier = Modifier) {
  val scroll = rememberScrollState()
  Column(
      modifier = modifier.fillMaxSize().verticalScroll(scroll),
      verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    EmrHeader()

    SectionCard(num = 1, label = "Wound identification") {
      FieldRow("Wound type", "Pressure injury", required = true)
      FieldRow("Anatomical location", note.location, required = true)
      FieldRow(
          "Pressure injury stage",
          stageText(note.stage),
          hint = note.stageConfidence?.let { "Confidence ${(it * 100).toInt()}% · Per NPIAP 2019" }
              ?: "Per NPIAP 2019 staging system",
      )
      FieldRow("Wound onset", "Present on admission (POA)", required = true)
    }

    SectionCard(num = 2, label = "Wound measurements") {
      FieldRow(
          "Dimensions (cm)",
          dimensionsText(note.dimensions),
          hint = "Clock method: head = 12, feet = 6",
          required = true,
      )
    }

    SectionCard(num = 3, label = "Wound bed tissue") {
      FieldRow(
          "Tissue composition",
          woundBedText(note.woundBed),
          required = true,
      )
    }

    SectionCard(num = 4, label = "Exudate") {
      FieldRow("Exudate amount", note.exudate.amount?.replaceFirstChar { it.uppercase() }, required = true)
      FieldRow("Exudate type", note.exudate.type?.replaceFirstChar { it.uppercase() })
      FieldRow(
          "Wound odor",
          note.odor?.let { if (it) "Present" else "None" },
          hint = "Assess after cleaning",
      )
    }

    SectionCard(num = 5, label = "Wound edges & periwound skin") {
      FieldRow("Wound edges", note.edges, required = true)
      FieldRow("Periwound skin", note.periwound, required = true)
    }

    SectionCard(num = 7, label = "Wound-related pain") {
      FieldRow(
          "Pain at wound site",
          note.painScore?.let { "$it / 10" },
      )
    }

    if (note.narrativeNotes.isNotEmpty() || note.summary != null) {
      SectionCard(num = 9, label = "Clinical notes") {
        if (note.narrativeNotes.isNotEmpty()) {
          Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Label("Narrative observations")
            for (n in note.narrativeNotes) {
              androidx.compose.material3.Text("• $n", fontSize = 13.sp)
            }
          }
        }
        note.summary?.let {
          if (note.narrativeNotes.isNotEmpty()) Divider()
          Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Label("Summary for receiving provider")
            androidx.compose.material3.Text(it, fontSize = 13.sp)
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
        androidx.compose.material3.Text(
            "Escalated to wound care — ${note.escalationReason ?: "reason pending"}",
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
private fun EmrHeader() {
  Row(
      modifier = Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(CardBg)
          .border(0.5.dp, HairLine, RoundedCornerShape(10.dp))
          .padding(horizontal = 14.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Column {
      androidx.compose.material3.Text("Wound Care Assessment", fontSize = 15.sp, fontWeight = FontWeight.Medium)
      androidx.compose.material3.Text(
          "Flowsheet • Skin & Wound • Nursing Documentation",
          fontSize = 11.sp,
          color = LabelGray,
      )
    }
    Box(
        modifier = Modifier.clip(RoundedCornerShape(999.dp))
            .background(GreenBadgeBg)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
      androidx.compose.material3.Text(
          "In Progress",
          color = GreenBadgeFg,
          fontSize = 10.sp,
          fontWeight = FontWeight.Medium,
      )
    }
  }
}

@Composable
private fun SectionCard(
    num: Int,
    label: String,
    content: @Composable () -> Unit,
) {
  Column(
      modifier = Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(CardBg)
          .border(0.5.dp, HairLine, RoundedCornerShape(10.dp)),
  ) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(SectionHeadBg)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
          modifier = Modifier.size(20.dp).clip(CircleShape).background(BlueAccentBg),
          contentAlignment = Alignment.Center,
      ) {
        androidx.compose.material3.Text(
            "$num",
            color = BlueAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
      }
      androidx.compose.material3.Text(
          label.uppercase(),
          color = LabelGray,
          fontSize = 10.sp,
          fontWeight = FontWeight.Medium,
      )
    }
    content()
  }
}

@Composable
private fun FieldRow(
    label: String,
    value: String?,
    hint: String? = null,
    required: Boolean = false,
) {
  Column(
      modifier = Modifier.fillMaxWidth()
          .border(width = 0.5.dp, color = FieldHairLine, shape = RoundedCornerShape(0.dp))
          .padding(horizontal = 14.dp, vertical = 9.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      androidx.compose.material3.Text(label, fontSize = 12.sp, color = LabelGray)
      if (required) {
        Spacer(Modifier.width(4.dp))
        androidx.compose.material3.Text("*", color = Required, fontSize = 11.sp)
      }
    }
    androidx.compose.material3.Text(
        value ?: "—",
        fontSize = 14.sp,
        color = if (value == null) HintGray else Color(0xFF1A1A18),
    )
    hint?.let {
      androidx.compose.material3.Text(it, fontSize = 10.sp, color = HintGray)
    }
  }
}

@Composable
private fun Label(text: String) {
  androidx.compose.material3.Text(
      text,
      fontSize = 11.sp,
      color = LabelGray,
      fontWeight = FontWeight.Medium,
  )
}

@Composable
private fun Divider() {
  Box(modifier = Modifier.fillMaxWidth().height(0.5.dp).background(FieldHairLine))
}

private fun stageText(stage: WoundStage): String? = when (stage) {
  WoundStage.S1 -> "Stage 1 — non-blanchable erythema, intact skin"
  WoundStage.S2 -> "Stage 2 — partial thickness skin loss"
  WoundStage.S3 -> "Stage 3 — full thickness skin loss"
  WoundStage.S4 -> "Stage 4 — full thickness, exposed muscle/bone/tendon"
  WoundStage.UNSTAGEABLE -> "Unstageable — obscured by slough or eschar"
  WoundStage.DTI -> "Deep tissue pressure injury (DTPI)"
  WoundStage.UNKNOWN -> null
}

private fun dimensionsText(d: Dimensions): String? {
  val parts = listOfNotNull(
      d.lengthCm?.let { "${fmt(it)} L" },
      d.widthCm?.let { "${fmt(it)} W" },
      d.depthCm?.let { "${fmt(it)} D" },
  )
  if (parts.isEmpty()) return null
  return parts.joinToString("  ×  ") + " cm"
}

private fun woundBedText(b: WoundBed): String? {
  val parts = listOfNotNull(
      b.granulationPct?.let { "Granulation $it%" },
      b.sloughPct?.let { "Slough $it%" },
      b.escharPct?.let { "Eschar $it%" },
  )
  return if (parts.isEmpty()) null else parts.joinToString(" · ")
}

private fun fmt(d: Double): String =
    if (d % 1.0 == 0.0) d.toInt().toString() else "%.1f".format(d)
