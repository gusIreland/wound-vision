# Wound Vision — Demo Script

One-shot run for the hackathon demo. 90 seconds on stage, 2 min with Q&A.

## Setup

- Ray-Ban Meta paired to Android phone; DAT session registered; glasses on.
- Phone mirrored to projector via `scrcpy`.
- Moulage: wound photo printed on matte paper, taped to foam "wound" on a mannequin's sacral area. Ruler available on tray.
- App open to Home → tap **Start Assessment**.

## Preflight (run in this order, every time)

> The phone talks to the backend via `localhost:8787` through `adb reverse`. That mapping is **cleared on unplug, adb server restart, or phone reboot** — if chart note / voice goes dead mid-demo this is the first thing to check.

```bash
# 1. Start backend (tsx watch picks up changes)
cd backend && npm run dev
# verify:
curl -s http://localhost:8787/health     # → {"ok":true,...}

# 2. Plug in phone, confirm adb sees it
adb devices                              # should list the phone as "device"

# 3. Open the USB tunnel (REQUIRED — do this after every re-plug)
adb reverse tcp:8787 tcp:8787
adb reverse --list                       # should show: UsbFfs tcp:8787 tcp:8787

# 4. Open viewer on laptop (for the big screen)
open http://localhost:8787

# 5. Launch the app on the phone, tap Start Assessment
# 6. Optional sanity: tail the voice/chart logs
adb -s <phone-serial> logcat -s VoiceController:V WoundViewModel:V
```

If voice doesn't fire after tapping Start, check logcat for `start failed` with `ConnectException localhost:8787` — that's the adb-reverse-is-gone signature. Re-run step 3.

## Cast

- **Nurse** (on stage) — wears glasses, narrates.
- **Mrs. Johnson** (mannequin) — long-term care resident, reduced mobility, recent skin breakdown.
- **Wound care specialist** — off-stage. Seen in escalation screen.

## Script

> **Bold** = what the nurse says out loud. `code` = expected system response on screen. `[photo]` = nurse looks at wound and the DAT session captures a photo.

---

**"Starting wound assessment for Mrs. Johnson."**
→ App highlights `patientRef` field. Backend `POST /session` returns sessionId.

**"Location is sacral, inspecting now."** `[photo]`
→ Chart note updates: `location: "sacrum"`. Photo shows in photo strip. Confidence indicator appears.

**"Measuring — about four centimeters by three."** `[photo]`
→ `dimensions.lengthCm: 4, widthCm: 3`. UI pulses the dimensions block.

**"Wound bed — maybe sixty percent granulation, forty percent slough, no eschar."**
→ `woundBed: { granulation: 60, slough: 40, eschar: 0 }`. Pie/bar rendering lights up.

**"Edges attached, no rolling. Periwound intact with mild erythema."** `[photo]`
→ `edges`, `periwound` populate. Third photo captured.

**"Moderate serous exudate. No odor."**
→ `exudate: { amount: "moderate", type: "serous" }`, `odor: false`.

**"Patient reports pain at a four out of ten with positioning."**
→ `painScore: 4`.

**"I'm seeing full-thickness loss but I can't confirm depth through slough. Stage looks like three, but I want wound care to weigh in."**
→ Agent sets `stage: "3"`, `stageConfidence: 0.55`. `summary` populates. "Escalate" chip appears.

**"Escalate to wound care, depth unclear."**
→ `POST /session/:id/escalate`. App flips to **Specialist view** showing photos, narrative summary, proposed stage, and the nurse's escalation reason. Specialist UI shows an "Acknowledge / Request more info" panel (mocked response auto-fires 3s later — "Agree with Stage 3, will round this afternoon").

**"Done."**
→ Final chart note renders. Nurse takes off glasses. End.

---

## Acceptance — what the chart note should look like at end

```json
{
  "location": "sacrum",
  "stage": "3",
  "stageConfidence": 0.55,
  "dimensions": { "lengthCm": 4, "widthCm": 3, "depthCm": null },
  "woundBed": { "granulationPct": 60, "sloughPct": 40, "escharPct": 0 },
  "edges": "attached, no rolling",
  "periwound": "intact, mild erythema",
  "exudate": { "amount": "moderate", "type": "serous" },
  "odor": false,
  "painScore": 4,
  "narrativeNotes": ["Patient reports pain with positioning", "Depth obscured by slough"],
  "escalated": true,
  "escalationReason": "depth unclear",
  "summary": "Sacral pressure injury, 4×3 cm, 60% granulation / 40% slough, moderate serous exudate, Stage 3 suspected, depth obscured — escalated to wound care."
}
```

## Failure modes + fallbacks

| Risk | Fallback |
|---|---|
| BT drops mid-demo | Backup screen recording ready to roll |
| SpeechRecognizer mangles "granulation" | Print script card, enable on-screen text entry |
| Claude slow (>8s) | Pre-warm session with a hidden photo before demo |
| Photo looks bad (compression) | Use `VideoQuality.HIGH` for stage shots; accept lower FPS |

## Time targets

| Phase | Target |
|---|---|
| Start → first chart-note update | < 3s |
| Each subsequent update | < 2s |
| Escalate → specialist view | < 1s |

## Things to rehearse

1. Exact wording above — practice so you don't stumble.
2. Where to look so DAT captures a clean photo (no hand in frame).
3. The "beat" between saying a measurement and the UI updating — don't race the model.
