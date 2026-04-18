# wound-vision backend

Node + Express backend for the hackathon demo. Receives photos + transcript from the Android app, runs Claude Opus 4.7 with vision to synthesize a pressure-injury chart note, streams updates to the app via SSE.

## Run

```bash
cp .env.example .env   # ANTHROPIC_API_KEY required; OPENAI_API_KEY optional
npm install
npm run dev            # http://localhost:8787
```

`OPENAI_API_KEY` is optional — without it, `/tts` and `/session/:id/audio` return `503 {error: "tts_disabled"|"stt_disabled"}`. Android can fall back to on-device `TextToSpeech` + `SpeechRecognizer`.

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| POST | `/session` | Create a session. Returns `{ sessionId }`. |
| POST | `/session/:id/photo` | `{ base64, mediaType?, note? }` — store photo, run agent. |
| POST | `/session/:id/transcript` | `{ text }` — append narration. Agent runs if keyword match. |
| POST | `/session/:id/audio` | `{ base64 }` — Whisper transcribe, then append. |
| POST | `/session/:id/escalate` | `{ reason }` — flag note as escalated. |
| POST | `/session/:id/synthesize` | Force an agent run (no new input). |
| GET | `/session/:id/stream` | SSE; each event is the current `ChartNote` JSON. |
| POST | `/tts` | `{ text }` → `audio/mpeg` body. |
| GET | `/health` | `{ ok: true }`. |

## Chart note shape

See `src/schema.ts`. Model output is validated against `ChartNoteSchema` before being emitted on the SSE stream.
