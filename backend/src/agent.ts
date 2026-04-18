import Anthropic from "@anthropic-ai/sdk";
import { ChartNoteSchema, type ChartNote } from "./schema.ts";
import { STAGING_SYSTEM_PROMPT, buildUserPromptText } from "./prompts.ts";
import {
  type Session,
  updateChartNote,
} from "./state.ts";

const MODEL = "claude-opus-4-7";
const MAX_TOKENS = 2048;

const anthropic = new Anthropic({
  apiKey: process.env.ANTHROPIC_API_KEY,
});

export async function runAgent(session: Session): Promise<void> {
  if (session.agentBusy) {
    session.pendingRerun = true;
    return;
  }
  session.agentBusy = true;
  try {
    do {
      session.pendingRerun = false;
      const note = await synthesize(session);
      if (note) updateChartNote(session, note);
    } while (session.pendingRerun);
  } finally {
    session.agentBusy = false;
  }
}

async function synthesize(session: Session): Promise<ChartNote | null> {
  const userText = buildUserPromptText({
    transcript: session.transcript,
    priorNote: session.chartNote,
    escalated: session.chartNote.escalated,
    escalationReason: session.chartNote.escalationReason,
  });

  const photoBlocks = session.photos.map(
    (p) =>
      ({
        type: "image" as const,
        source: {
          type: "base64" as const,
          media_type: p.mediaType,
          data: p.base64,
        },
      }),
  );

  const response = await anthropic.messages.create({
    model: MODEL,
    max_tokens: MAX_TOKENS,
    system: [
      {
        type: "text",
        text: STAGING_SYSTEM_PROMPT,
        cache_control: { type: "ephemeral" },
      },
    ],
    messages: [
      {
        role: "user",
        content: [...photoBlocks, { type: "text", text: userText }],
      },
    ],
  });

  const textBlock = response.content.find((b) => b.type === "text");
  if (!textBlock || textBlock.type !== "text") {
    console.error("Agent returned no text block");
    return null;
  }

  const raw = textBlock.text.trim();
  const jsonText = extractJson(raw);
  try {
    const parsed = JSON.parse(jsonText);
    const result = ChartNoteSchema.safeParse(parsed);
    if (!result.success) {
      console.error("Agent JSON failed schema:", result.error.issues);
      return null;
    }
    return result.data;
  } catch (err) {
    console.error("Agent returned non-JSON:", raw.slice(0, 500));
    return null;
  }
}

function extractJson(text: string): string {
  const fenceMatch = text.match(/```(?:json)?\s*([\s\S]*?)```/);
  if (fenceMatch) return fenceMatch[1].trim();
  const firstBrace = text.indexOf("{");
  const lastBrace = text.lastIndexOf("}");
  if (firstBrace >= 0 && lastBrace > firstBrace) {
    return text.slice(firstBrace, lastBrace + 1);
  }
  return text;
}
