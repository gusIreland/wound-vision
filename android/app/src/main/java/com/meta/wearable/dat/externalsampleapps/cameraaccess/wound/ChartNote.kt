package com.meta.wearable.dat.externalsampleapps.cameraaccess.wound

import org.json.JSONArray
import org.json.JSONObject

enum class WoundStage(val code: String) {
  S1("1"),
  S2("2"),
  S3("3"),
  S4("4"),
  UNSTAGEABLE("unstageable"),
  DTI("dti"),
  UNKNOWN("unknown");

  companion object {
    fun fromCode(code: String?): WoundStage =
        entries.firstOrNull { it.code == code } ?: UNKNOWN
  }
}

data class Dimensions(
    val lengthCm: Double? = null,
    val widthCm: Double? = null,
    val depthCm: Double? = null,
)

data class WoundBed(
    val granulationPct: Int? = null,
    val sloughPct: Int? = null,
    val escharPct: Int? = null,
)

data class Exudate(
    val amount: String? = null,
    val type: String? = null,
)

data class ChartNote(
    val location: String? = null,
    val stage: WoundStage = WoundStage.UNKNOWN,
    val stageConfidence: Double? = null,
    val dimensions: Dimensions = Dimensions(),
    val woundBed: WoundBed = WoundBed(),
    val edges: String? = null,
    val periwound: String? = null,
    val exudate: Exudate = Exudate(),
    val odor: Boolean? = null,
    val painScore: Int? = null,
    val narrativeNotes: List<String> = emptyList(),
    val escalated: Boolean = false,
    val escalationReason: String? = null,
    val summary: String? = null,
    val specialistResponse: String? = null,
    val signedOff: Boolean = false,
    // Stage-appropriate cleaning/dressing recommendations from the agent.
    // 3-5 short imperative bullets, ordered clean → treat → dress.
    val cleaningPlan: List<String> = emptyList(),
) {
  companion object {
    fun fromJson(obj: JSONObject): ChartNote {
      val dims = obj.optJSONObject("dimensions") ?: JSONObject()
      val bed = obj.optJSONObject("woundBed") ?: JSONObject()
      val ex = obj.optJSONObject("exudate") ?: JSONObject()
      val notes = obj.optJSONArray("narrativeNotes") ?: JSONArray()
      val plan = obj.optJSONArray("cleaningPlan") ?: JSONArray()
      return ChartNote(
          location = obj.optStringOrNull("location"),
          stage = WoundStage.fromCode(obj.optStringOrNull("stage")),
          stageConfidence = obj.optDoubleOrNull("stageConfidence"),
          dimensions = Dimensions(
              lengthCm = dims.optDoubleOrNull("lengthCm"),
              widthCm = dims.optDoubleOrNull("widthCm"),
              depthCm = dims.optDoubleOrNull("depthCm"),
          ),
          woundBed = WoundBed(
              granulationPct = bed.optIntOrNull("granulationPct"),
              sloughPct = bed.optIntOrNull("sloughPct"),
              escharPct = bed.optIntOrNull("escharPct"),
          ),
          edges = obj.optStringOrNull("edges"),
          periwound = obj.optStringOrNull("periwound"),
          exudate = Exudate(
              amount = ex.optStringOrNull("amount"),
              type = ex.optStringOrNull("type"),
          ),
          odor = obj.optBooleanOrNull("odor"),
          painScore = obj.optIntOrNull("painScore"),
          narrativeNotes = (0 until notes.length()).map { notes.getString(it) },
          escalated = obj.optBoolean("escalated", false),
          escalationReason = obj.optStringOrNull("escalationReason"),
          summary = obj.optStringOrNull("summary"),
          specialistResponse = obj.optStringOrNull("specialistResponse"),
          signedOff = obj.optBoolean("signedOff", false),
          cleaningPlan = (0 until plan.length()).map { plan.getString(it) },
      )
    }
  }
}

private fun JSONObject.optStringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).ifEmpty { null }

private fun JSONObject.optDoubleOrNull(key: String): Double? =
    if (isNull(key) || !has(key)) null else optDouble(key).takeUnless { it.isNaN() }

private fun JSONObject.optIntOrNull(key: String): Int? =
    if (isNull(key) || !has(key)) null else optInt(key)

private fun JSONObject.optBooleanOrNull(key: String): Boolean? =
    if (isNull(key) || !has(key)) null else optBoolean(key)
