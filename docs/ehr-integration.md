# EHR Layer — High-Level Design Overview

**Platform**: Meta Ray-Ban glasses + iOS/Android companion app → FHIR R4 → Hospital EHR (Epic, Cerner, etc.)

> The EHR layer is not where wound care documentation begins — it is where it ends. The glasses and companion app do the capture; the EHR receives a structured, pre-populated record that the nurse reviews and signs. The goal is zero re-entry.

---

## What the EHR Layer Does

The EHR layer sits between the point-of-care session (glasses + app) and the hospital's clinical record. It has three jobs:

1. **Receive structured session data** from the glasses and companion app and write it to the correct FHIR resources
2. **Enforce clinical and compliance rules** via Best Practice Advisories (BPAs) — preventing wrong-stage coding, blocked treatments, and missing documentation
3. **Route sign-off** to the right clinician at the right time based on which escalation track the encounter followed

---

## Three Charting Tracks

Every wound encounter follows one of three tracks. The track determines who signs what and which ICD-10 coding authority applies.

### Track 1 — Lone Nurse (AI-guided, no escalation)

| What | Who | When |
|---|---|---|
| AI-generated wound note (draft) | Auto — glasses session + Derm LLM | Session close |
| Field confirmation (stage, dressing, dimensions) | Floor nurse — companion app post-care screen | After leaving room |
| FS-01 Wound Assessment, FS-02 Dressing Change, FS-03 Turning Log | Floor nurse signs | Post-care |
| ICD-10 auto-coded from nurse-confirmed stage | System → billing pipeline | On note submission |

**Sign chain: Floor nurse only.** One NPI on the encounter. No WOCN or MD in loop.

---

### Track 2 — WOCN Escalation (specialist consult)

| What | Who | When |
|---|---|---|
| Same AI-generated draft as Track 1 | Auto | Session close |
| FS-01/02/03 confirmation | Floor nurse — companion app | Post-care |
| FS-06 Specialist Consult Flowsheet | WOCN — specialist portal | During or after live consult |
| Specialist-confirmed stage (authoritative) | WOCN | Replaces AI and nurse stage for ICD-10 |
| ICD-10 auto-coded from WOCN specialist-confirmed stage | System → billing pipeline | On WOCN note submission |

**Sign chain: Floor nurse + WOCN.** Two-NPI encounter. WOCN stage is the ICD-10 source regardless of AI or nurse input.

---

### Track 3 — Physician Escalation (order required or surgical consult)

| What | Who | When |
|---|---|---|
| All Track 2 documentation | Floor nurse + WOCN | As above |
| Debridement order (collagenase/sharp) | Attending or NP — EHR order entry | On physician call/page |
| Plastics consult ServiceRequest | Charge nurse or WOCN pages; system logs | Escalation event |
| MD co-sign on orders | MD/NP | Per facility credentialing |
| ICD-10 discharge attestation | Attending MD | At encounter close |

**Sign chain: Floor nurse + WOCN + MD/NP.** Three-signatory encounter. MD authority is scoped to orders and discharge attestation only — not wound assessment data.

---

## Data Capture Channels → EHR Fields

The EHR pre-population comes from three distinct capture streams. Each has different reliability and covers different field types.

### Channel 1 — Glasses Video Feed → Derm LLM

The AI derives structured medical observations from the wound image/video automatically — no nurse narration required.

| Captured | Reliability |
|---|---|
| NPUAP stage + confidence score | 80–90% sensitivity; lower on darkly pigmented skin |
| Wound type (pressure vs. venous vs. diabetic) | Moderate–high |
| Tissue type breakdown (% necrotic / slough / granulation / epithelial) | Moderate |
| Periwound erythema and maceration | Good on light skin |
| Wound edge character (rolled, undermined, hyperkeratotic) | Moderate |
| Dimensions estimate (L × W) | ±15–20% — AI provides cross-check; nurse verbal measurement is authoritative |

**Cannot capture**: wound depth, tunneling, odor, pain score, exudate on old dressing, dressing product name, periwound warmth. These come from Channel 2.

---

### Channel 2 — Ambient Dictation (Companion App Mic)

The companion app microphone runs passively throughout the session — always listening, no wake word needed. NLP structures spoken observations into discrete fields.

| What Nurse Says | What Gets Structured |
|---|---|
| "Moderate serosanguineous drainage, no odor" | Exudate type, exudate amount, odor severity |
| "Length 3.2, width 2.8, depth 0.4" | L/W/D dimensions (authoritative over AI estimate) |
| "Tunneling at 3 o'clock, 2 centimeters" | Tunneling: present, direction, depth |
| "Periwound warm to touch, some induration" | Warmth: yes; induration: yes |
| "Mepilex Ag 4×4" (nurse reads label) | Primary dressing product name |
| "Override — I assess Stage 3 because of depth" | Override flag + override reason pre-filled |

---

### Channel 3 — Explicit Voice Commands (Glasses Wake Word)

Nurse says "Hey [app], ___" — triggers an immediate system action, not just passive capture.

| Voice Command | System Action | EHR Write |
|---|---|---|
| "Begin wound assessment" | Activates Derm LLM capture mode | Session start timestamp |
| "Confirmed" | Accepts AI stage | Nurse-confirmed stage = AI stage |
| "Override — Stage 3" | Opens override reason prompt | Override flag = Y; nurse stage = Stage 3 |
| "Turning complete, repositioned to left lateral" | Logs turning event | FHIR Observation (repositioning); resets 2h interval clock |
| "Connect specialist" | Routes to WOCN queue | Consult request ServiceRequest written |
| "Flag physician consult — plastics" | Logs escalation event | FHIR ServiceRequest: plastics consult |
| "Dressing complete" | Closes active capture phase | Session data sealed |
| "End session" | Terminates session | All session data compiled → draft note generated |

---

## What Gets Written to the EHR

### Key Flowsheets

| Flowsheet | Purpose | Primary Author | Signed By |
|---|---|---|---|
| FS-01 Wound Assessment | Full TIME framework assessment per encounter | Auto-populated (AI + ambient) → nurse confirms | Floor nurse |
| FS-02 Dressing Change | Treatment applied, dressing type, next change date | Auto-populated (ambient) → nurse confirms | Floor nurse |
| FS-03 Repositioning Log | Turning events with timestamps | Voice-captured; auto-written to FHIR | Floor nurse (voice attribution) |
| FS-04 Braden Scale | Pressure injury risk stratification | Nurse-entered Q24–48h (read from EHR pre-care) | Floor nurse |
| FS-05 PUSH Tool | Weekly wound healing trajectory score | Auto-derived (server-calculated from FS-01 fields) | Floor nurse (weekly sign) |
| FS-06 Specialist Consult | WOCN live consult documentation | WOCN — specialist portal | WOCN NPI |

### Wound Note (Narrative)

Auto-generated from session data. Pre-populates with:
- Wound type, NPUAP stage, confidence score, TIME findings
- Dimensions, tunneling, undermining
- Treatment applied (cleansing, debridement, dressings, offloading)
- Escalation events and specialist staging (if applicable)
- 3 linked session photos with AI annotation overlays
- ICD-10 code (auto-coded from confirmed stage + anatomical location)

Nurse reviews in companion app post-care. Approves section-by-section or "approve all." Cannot post without nurse sign-off.

### FHIR Resources Written

| Data | Resource | Key Code |
|---|---|---|
| Wound assessment (full panel) | Observation | LOINC 39135-9 |
| NPUAP stage | Observation.component | LOINC 72293-5 |
| Wound dimensions (L, W, D, area) | Observation.component | LOINC 89258-9 / 89260-5 / 89261-3 / 89254-8 |
| Repositioning event | Observation | SNOMED 229070002 |
| Wound diagnosis | Condition | ICD-10 L89.xxx |
| Session photos | Media | — |
| WOCN consult request | ServiceRequest | SNOMED 306206005 |
| Debridement order | ServiceRequest | SNOMED 36777000 |
| Plastics consult | ServiceRequest | — |
| PUSH score (derived) | Observation | Custom FHIR profile |
| AI session metadata | Observation (extension) | Custom extension URI |

---

## ICD-10 Coding Logic

**Rule**: Nurse-confirmed stage codes the ICD-10. If a WOCN consult occurred, specialist-confirmed stage always overrides — enforced in the coding pipeline, not the UI.

| Track | ICD-10 Source |
|---|---|
| Lone nurse | Nurse-confirmed stage |
| WOCN consult | WOCN specialist-confirmed stage (overrides nurse and AI) |
| Physician escalation | Still WOCN stage; MD attests at discharge |

Body site digit in L89.xxx maps from the anatomical location field (sacrum → L89.5xx, heel → L89.6xx, etc.) via backend lookup table.

**Hospital-acquired flag**: if POA = No and wound first documented >24h post-admission, HAPI modifier is added and BPA-01 (Never Event) fires.

---

## Clinical Guardrails (BPAs)

BPAs enforce rules at the API layer — hard stops block the FHIR write, not just the UI button.

| BPA | Trigger | Type | Effect |
|---|---|---|---|
| BPA-01 HAPI Never Event | Stage 3/4 + hospital-acquired | Hard stop | Blocks note; auto-notifies charge nurse + risk management |
| BPA-02 Specialist Required | Stage 3/4/Unstageable/DTPI + no WOCN consult order | Interruptive | Prompts consult order or link to [TBD] session |
| BPA-03 Repositioning Overdue | Braden ≤12 + no turn logged in 2h | Escalating banner | Non-interruptive at 2h → interruptive at 3h → charge nurse at 4h |
| BPA-04 Non-Healing Trajectory | <20% area reduction in 14 days | Interruptive | Prompts WOCN consult and treatment plan reassessment |
| BPA-05 Reassessment Overdue | Stage 1–2: no assessment in 48h / Stage 3+: no assessment in 12h | Banner | Surfaces to assigned nurse and charge nurse |
| BPA-06 Debridement Without Order | Enzymatic or sharp debridement documented + no active physician order | Hard stop | Blocks note save; opens EHR order entry panel |
| BPA-09 AI Confidence Below Threshold | AI confidence <80% | Multi-surface banner | Fires on glasses audio + companion app + EHR simultaneously |
| BPA-10 POA Missing | Wound note saves without POA field | Hard stop | Blocks any wound note save until POA = Y/N/Unknown |
| BPA-11A Debridement Order Warning | Enzymatic indicated + no order (pre-procedure) | Interruptive | Fires at decision point, not just at note save (earlier than BPA-06) |
| BPA-11B Plastics Consult Needed | Stage 4 + exposed bone/tendon, or WOCN recommends surgery, or non-healing Stage 3+ | Interruptive | Surfaces escalation card to nurse + charge nurse |

---

## Sign-Off Chain by Track

```
LONE NURSE TRACK
  Floor nurse (companion app) → Submit → FHIR write → EHR
  ICD-10: nurse-confirmed stage

WOCN ESCALATION TRACK
  Floor nurse (companion app) → Submit FS-01/02/03
  WOCN (specialist portal) → Submit FS-06 + specialist note
  ICD-10: WOCN specialist-confirmed stage (pipeline rule)

PHYSICIAN ESCALATION TRACK
  Floor nurse → Submit FS-01/02/03
  WOCN → Submit FS-06 + specialist note + draft orders
  MD/NP → Place/co-sign orders in EHR
  MD → Attest ICD-10 at encounter discharge
  ICD-10: WOCN stage (WOCN always holds coding authority)
```

---

## Key Constraints for Implementation

| Rule | Where Enforced |
|---|---|
| POA must be captured before any wound note saves | FHIR pre-write validation (BPA-10 hard stop) |
| Enzymatic/sharp debridement blocked without active physician order | Backend FHIR ServiceRequest poll — not just UI gate |
| AI confidence score stored as a first-class field on every Observation | Required component on every AI-generated FHIR write |
| Specialist-confirmed stage flows to billing regardless of UI order | ICD-10 coding pipeline rule — not UI display logic |
| Turning log source (voice vs. manual) must be distinguished | Required field on FS-03 FHIR Observation — needed for CMS quality reporting |
| Override events are audit records | Nurse ID + timestamp + AI stage + nurse stage + reason stored together on every override |
| PUSH Tool always server-calculated | Derived from stored L×W + exudate + tissue fields; nurse never computes manually |
