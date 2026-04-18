import "dotenv/config";
import express from "express";
import cors from "cors";
import { z } from "zod";
import {
  createSession,
  getSession,
  subscribe,
  type Session,
} from "./state.ts";
import { runAgent } from "./agent.ts";
import { synthesizeSpeech, OpenAINotConfiguredError } from "./tts.ts";
import { transcribeAudio } from "./stt.ts";

const app = express();
app.use(cors());
app.use(express.json({ limit: "25mb" }));

app.use((req, _res, next) => {
  const ts = new Date().toISOString().slice(11, 19);
  const tag = req.method.padEnd(4);
  const body =
    req.method !== "GET" && req.body && typeof req.body === "object"
      ? summarize(req.body)
      : "";
  console.log(`[${ts}] ${tag} ${req.path} ${body}`);
  next();
});

function summarize(body: Record<string, unknown>): string {
  const out: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(body)) {
    if (typeof v === "string" && v.length > 80) out[k] = `<${v.length} chars>`;
    else out[k] = v;
  }
  return JSON.stringify(out);
}

app.get("/health", (_req, res) => {
  res.json({ ok: true, time: Date.now() });
});

app.post("/session", (req, res) => {
  const body = z
    .object({ patientRef: z.string().nullable().optional() })
    .parse(req.body ?? {});
  const session = createSession(body.patientRef ?? null);
  res.json({ sessionId: session.id });
});

const PhotoBody = z.object({
  base64: z.string().min(1),
  mediaType: z.enum(["image/jpeg", "image/png"]).default("image/jpeg"),
  note: z.string().optional(),
});

app.post("/session/:id/photo", async (req, res) => {
  const session = getSession(req.params.id);
  if (!session) return res.status(404).json({ error: "no_such_session" });
  const body = PhotoBody.parse(req.body);
  session.photos.push({
    id: `p${session.photos.length + 1}`,
    base64: body.base64,
    mediaType: body.mediaType,
    capturedAt: Date.now(),
  });
  if (body.note) session.transcript.push(`[photo captured] ${body.note}`);
  res.json({ ok: true, photoCount: session.photos.length });
  runAgent(session).catch((err) => console.error("agent error:", err));
});

const TranscriptBody = z.object({ text: z.string().min(1) });

app.post("/session/:id/transcript", async (req, res) => {
  const session = getSession(req.params.id);
  if (!session) return res.status(404).json({ error: "no_such_session" });
  const body = TranscriptBody.parse(req.body);
  session.transcript.push(body.text);
  res.json({ ok: true, lines: session.transcript.length });
  if (shouldTriggerAgent(body.text)) {
    runAgent(session).catch((err) => console.error("agent error:", err));
  }
});

app.post("/session/:id/audio", async (req, res) => {
  const session = getSession(req.params.id);
  if (!session) return res.status(404).json({ error: "no_such_session" });
  const body = z.object({ base64: z.string().min(1) }).parse(req.body);
  const buf = Buffer.from(body.base64, "base64");
  try {
    const text = await transcribeAudio(buf);
    session.transcript.push(text);
    res.json({ ok: true, text });
    if (shouldTriggerAgent(text)) {
      runAgent(session).catch((err) => console.error("agent error:", err));
    }
  } catch (err) {
    if (err instanceof OpenAINotConfiguredError) {
      return res.status(503).json({ error: "stt_disabled", detail: err.message });
    }
    console.error("stt error:", err);
    res.status(500).json({ error: "stt_failed" });
  }
});

const EscalateBody = z.object({ reason: z.string().min(1) });

app.post("/session/:id/escalate", async (req, res) => {
  const session = getSession(req.params.id);
  if (!session) return res.status(404).json({ error: "no_such_session" });
  const body = EscalateBody.parse(req.body);
  session.chartNote = {
    ...session.chartNote,
    escalated: true,
    escalationReason: body.reason,
  };
  res.json({ ok: true });
  runAgent(session).catch((err) => console.error("agent error:", err));
});

app.post("/session/:id/synthesize", async (req, res) => {
  const session = getSession(req.params.id);
  if (!session) return res.status(404).json({ error: "no_such_session" });
  res.json({ ok: true });
  runAgent(session).catch((err) => console.error("agent error:", err));
});

app.get("/session/:id/next", (req, res) => {
  const session = getSession(req.params.id);
  if (!session) return res.status(404).json({ error: "no_such_session" });
  const note = session.chartNote;
  const missing: string[] = [];
  if (!note.location) missing.push("anatomic location");
  const d = note.dimensions;
  if (d.lengthCm == null || d.widthCm == null) missing.push("length and width in centimeters");
  const b = note.woundBed;
  if (b.granulationPct == null && b.sloughPct == null && b.escharPct == null)
    missing.push("wound bed tissue percentages");
  if (!note.edges) missing.push("wound edges");
  if (!note.periwound) missing.push("periwound skin");
  if (!note.exudate.amount) missing.push("exudate amount");
  if (note.painScore == null) missing.push("pain score");
  if (note.stage === "unknown") missing.push("your best-guess stage");

  const sentence =
    missing.length === 0
      ? "You have everything required. Say 'done' to finalize, or 'escalate' if you want a second opinion."
      : buildReminderSentence(missing);
  res.json({ missing, sentence });
});

function buildReminderSentence(missing: string[]): string {
  const next = missing[0];
  if (missing.length === 1) return `Just missing ${next}.`;
  const rest = missing.slice(1, 3);
  const tail =
    rest.length === 1
      ? `and ${rest[0]}`
      : `then ${rest.join(", then ")}`;
  const more = missing.length > 3 ? `, plus ${missing.length - 3} more` : "";
  return `Next up: ${next}. After that, ${tail}${more}.`;
}

app.get("/session/:id/stream", (req, res) => {
  const session = getSession(req.params.id);
  if (!session) return res.status(404).end();

  res.setHeader("Content-Type", "text/event-stream");
  res.setHeader("Cache-Control", "no-cache");
  res.setHeader("Connection", "keep-alive");
  res.flushHeaders();

  const send = (note: typeof session.chartNote) => {
    res.write(`data: ${JSON.stringify(note)}\n\n`);
  };
  send(session.chartNote);

  const unsub = subscribe(session, send);
  const keepAlive = setInterval(() => res.write(": ping\n\n"), 15000);

  req.on("close", () => {
    clearInterval(keepAlive);
    unsub();
  });
});

app.post("/tts", async (req, res) => {
  const body = z.object({ text: z.string().min(1) }).parse(req.body);
  try {
    const mp3 = await synthesizeSpeech(body.text);
    res.setHeader("Content-Type", "audio/mpeg");
    res.send(mp3);
  } catch (err) {
    if (err instanceof OpenAINotConfiguredError) {
      return res.status(503).json({ error: "tts_disabled", detail: err.message });
    }
    console.error("tts error:", err);
    res.status(500).json({ error: "tts_failed" });
  }
});

function shouldTriggerAgent(text: string): boolean {
  const t = text.toLowerCase();
  const keywords = [
    "captured",
    "capture",
    "measuring",
    "stage",
    "done",
    "next",
    "escalate",
    "wound bed",
    "exudate",
    "periwound",
    "pain",
    "location",
    "synthesize",
  ];
  return keywords.some((k) => t.includes(k));
}

const port = Number(process.env.PORT ?? 8787);
app.listen(port, () => {
  console.log(`wound-vision backend listening on :${port}`);
});
