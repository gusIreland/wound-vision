# Wound Care Smart Glasses — Nurse Workflow Overview

**Platform**: Meta Ray-Ban glasses + iOS/Android companion app
**Primary user**: Floor nurse (generalist or new grad)

---

## The Problem

Wound care is a specialized nursing skill that generalist and new floor nurses are systematically undertrained to perform. The gap is costly — in outcomes and dollars.

**At the clinical level**, nurses frequently misidentify wound stage, skip or misapply treatment steps, and delay action while waiting for a wound care specialist. Inter-rater staging reliability among nurses sits at κ = 0.4–0.6 — two nurses assessing the same wound routinely disagree on stage, leading to wrong protocols and preventable progression. On night shifts and weekends, when specialists are unavailable and staffing is thinnest, the gap is worst.

**At the financial level**, CMS designates Stage 3 and Stage 4 hospital-acquired pressure injuries as "never events" — $0 reimbursement since 2008. Treatment costs reach $20K–$151K per wound. An estimated 60,000 patients die annually from pressure injury complications (AHRQ). Early correct staging (Stage 1–2) stops progression before it becomes a liability.

**For new nurses specifically**, the traditional supervision model is broken. Wound competency develops slowly through supervised encounters, but wound care specialists cover entire floors or buildings. New nurses on overnight shifts are the most exposed and the least equipped. The learning curve is paid for by the patient.

**This system directly addresses the gap on two levels.** First, AI-guided coaching at the bedside — delivered through Meta Ray-Ban glasses — functions as a persistent, always-available protocol coach that standardizes wound staging and treatment regardless of nurse experience, at the moment of care. Second, a live escalation channel connects any nurse, at any time, to a remote wound care specialist who sees exactly what the nurse sees through the glasses feed. The specialist is not a fallback — they are a core design feature that keeps a credentialed human in the loop for complex cases and replicates the supervised clinical encounter new nurses would otherwise wait hours to receive.

---

## How the system works — at a glance

The nurse wears Meta Ray-Ban glasses throughout the wound encounter. The glasses are the capture device and the coaching channel — voice in, voice out, first-person video. The companion app is used before entering the room (review history, gather supplies) and after leaving (audit and approve the auto-generated chart). During active wound care, the nurse's hands are occupied and the glasses do the work.

All visual inputs — photos, video, AI classifications, specialist consult feeds — are captured into a session record and surfaced as a structured draft chart. The nurse reviews and approves before it posts to the EHR.

---

## Workflow 1 — Lone Nurse: AI-Guided Assessment & Treatment

> The primary path. One nurse, working independently, coached by AI from wound exposure through dressing application.

**Before entering the room**
- Nurse opens companion app → reviews wound history, prior images, last staging, last dressing change
- App surfaces recommended supply list based on prior stage
- Nurse dons glasses, confirms patient session, dons PPE

**In the room — assessment**
1. Nurse verifies patient identity, informs patient glasses are capturing
2. Nurse repositions patient; says: *"Hey [app], begin wound assessment"*
3. Glasses capture structured photo + short video → sent to AI (Derm LLM)
4. AI returns wound classification within seconds via glasses audio:
   e.g., *"Stage 2 pressure injury — partial thickness, moderate exudate, periwound maceration noted"*
5. Nurse confirms verbally (*"Confirmed"*) or overrides (*"Override — I assess Stage 3"*) → override logged with nurse identity for audit

**In the room — treatment**
6. AI delivers step-by-step treatment protocol via glasses audio, specific to confirmed stage and TIME assessment
7. Nurse executes care hands-free: cleansing, debridement decision, dressing selection and application — all prompted sequentially
8. Nurse says *"Hey [app], dressing complete"* → session closes capture phase

**After leaving the room**
9. Nurse opens companion app → reviews AI-generated draft wound note (wound type, stage, dimensions, treatment applied, supplies used, images attached)
10. Nurse approves via touch or voice → note posts to EHR with correct ICD-10 code
11. App surfaces next dressing change date and reassessment cadence

---

## Workflow 2 — AI-Triggered Escalation to Nurse Specialist

> Activates automatically when AI confidence falls below threshold, or when wound complexity warrants specialist eyes regardless of confidence. Nurse can also self-initiate at any time.

**Auto-trigger conditions**
- AI confidence score < 80%
- Wound classified as Stage 3, Stage 4, Unstageable, or Deep Tissue Pressure Injury (DTPI)
- Non-healing wound flagged at 2–4 week trajectory check

**Nurse self-initiation**
- Nurse says: *"Hey [app], connect specialist"* — at any point during the encounter, for any reason

**What happens**
1. Glasses audio notifies nurse: *"This wound meets escalation criteria. Connecting you to a wound care specialist."*
2. Request routed to next available wound care nurse specialist (WOCN)
3. → Continues into **Workflow 3**

---

## Workflow 3 — Live Specialist Consult

> The human-in-the-loop layer. The wound care nurse specialist (WOCN) joins the session remotely and sees exactly what the floor nurse sees.

**Specialist joins**
1. WOCN receives request on their companion app or desktop portal; accepts the consult
2. WOCN receives live first-person video feed from the floor nurse's glasses — the same view the nurse has of the wound
3. Two-way audio established: WOCN speaks; nurse hears through glasses speaker, hands-free

**During consult**
4. WOCN coaches the nurse through assessment and treatment in real time — effectively replicating a supervised bedside encounter
5. WOCN confirms or corrects the AI's staging; their assessment is logged alongside the AI classification
6. If WOCN staging differs from AI, **the specialist's classification is authoritative** — written to the EHR; AI output retained in session log for model feedback

**Consult record**
- Specialist ID, session duration, staging outcome, and coaching notes logged automatically
- Consult note attached to wound record in EHR

**After consult**
7. Floor nurse continues treatment with specialist guidance; session proceeds to documentation as in Workflow 1
8. WOCN can follow up asynchronously if needed or pivot to **Workflow 4** below

---

## Workflow 4 — Specialist-Initiated Physician Escalation

> Activates when wound management exceeds WOCN scope — debridement orders or surgical evaluation are needed. Initiated by the WOCN during or after a Workflow 3 consult.

### Path A — Debridement Order (Attending Physician)

**Trigger**: Thick slough or eschar is present (Stage 3–4 / Unstageable), enzymatic debridement is indicated, but no active collagenase (Santyl) order exists in the EHR.

1. Glasses audio surfaces alert: *"Enzymatic debridement is indicated but no active order was found. Contact the physician to place a collagenase order before proceeding."*
2. WOCN or floor nurse calls/pages the attending or covering physician
3. Physician places collagenase order in EHR
4. System detects new active order via FHIR; glasses audio confirms: *"Collagenase order confirmed. You may proceed with enzymatic debridement."*
5. Floor nurse proceeds with treatment; physician order, escalation event, and nurse action all logged in wound note

> Enzymatic debridement does not proceed until order confirmation is detected. This is enforced at the system level, not the UI.

### Path B — Plastics Consult (Plastic Surgery)

**Trigger**: Stage 4 wound with exposed bone, tendon, or fascia; wound non-healing at 2–4 weeks despite appropriate treatment; suspected need for surgical debridement or reconstruction.

1. WOCN triggers plastics recommendation during consult — or AI flags Stage 4 with exposed structure automatically
2. Glasses audio: *"Plastic surgery consult is recommended. Notify your WOCN or charge nurse to page plastics."*
3. Nurse says *"Hey [app], flag physician consult — plastics"* → escalation event logged; companion app surfaces escalation card for charge nurse
4. Charge nurse or WOCN pages plastic surgery via hospital paging system (outside the app)
5. Plastics team responds; conducts bedside or virtual evaluation; places orders in EHR
6. System links plastics consult order to wound session record

---

## Workflow 5 — Live Charting & Nurse Audit

> Running in the background across all workflows. Every visual input is captured into a session record. The nurse audits and approves before anything posts.

**What is captured automatically during the session**
- Wound photos and short video at assessment and session close
- AI wound classification: NPUAP stage, TIME assessment, confidence score
- Nurse confirmations and any staging overrides (with nurse identity and timestamp)
- Step-by-step treatment prompts delivered and actions taken
- Specialist consult feed, staging outcome, and consult notes (if Workflow 3 occurred)
- Physician escalation events and order confirmations (if Workflow 4 occurred)
- Dressing type, supplies used, next change date

**AI-generated draft chart**
- All session data compiled into a structured wound note automatically
- Note pre-populated with: wound type, NPUAP stage, TIME findings, treatment applied, supplies used, images, ICD-10 code, and any escalation events
- Surfaces in companion app for nurse review after exiting the room

**Nurse audit step**
- Nurse reviews draft note in companion app — line by line if needed
- Confirms accuracy of AI staging, treatment documented, and escalation log
- Any staging override the nurse entered during the encounter is flagged for review (with original AI classification shown alongside)
- Nurse approves → note posts to EHR as a finalized FHIR Observation/Condition
- Nurse rejects or edits → note held in draft; nurse corrects before posting

**What posts to the EHR**
- Structured wound note with correct ICD-10 code
- Images attached to wound record
- Escalation events (consult requests, specialist staging, physician calls, order confirmations)
- Next reassessment date and dressing change schedule

---

## Escalation Decision Map

```
Nurse activates glasses for wound assessment
        │
        ▼
   AI classifies wound
        │
        ├── Confidence ≥ 80% AND Stage 1 or 2
        │       └──► Nurse proceeds with AI-guided treatment (Workflow 1)
        │
        ├── Confidence < 80% OR Stage 3/4/Unstageable/DTPI
        │       └──► Auto-prompt: escalate to WOCN (Workflow 2 → 3)
        │
        └── Nurse says "connect specialist" at any time
                └──► WOCN consult initiated (Workflow 3)
                            │
                            ├── Wound manageable at WOCN level
                            │       └──► Treatment continues; chart auto-generated
                            │
                            ├── Debridement needed, no order in EHR
                            │       └──► Page attending physician (Workflow 4A)
                            │
                            └── Stage 4 / exposed structure / non-healing
                                    └──► Page plastic surgery (Workflow 4B)

All paths → Session record compiled → Nurse audits draft chart → Posts to EHR
```

---

## Key Design Constraints (Informing All Workflows)

| Constraint | Why it matters |
|---|---|
| Hands-free from wound exposure through dressing | Nurse is gloved and sterile; no device interaction mid-procedure |
| Companion app for pre/post-care only | Touch interactions only outside the patient room |
| Nurse confirmation required before EHR post | AI draft is never auto-posted; nurse is accountable for the chart |
| Specialist staging always overrides AI | Credentialed human assessment is authoritative; AI is a tool, not the decision-maker |
| No enzymatic debridement without active physician order | Enforced at the system layer; glasses will not prompt the treatment step until order is confirmed |
| Camera indicator light active during capture | Meta Ray-Ban hardware requirement; patient consent logged at session start |
