import OpenAI from "openai";

export class OpenAINotConfiguredError extends Error {
  constructor() {
    super("OPENAI_API_KEY is not set — TTS/STT disabled");
  }
}

function client(): OpenAI {
  const key = process.env.OPENAI_API_KEY;
  if (!key) throw new OpenAINotConfiguredError();
  return new OpenAI({ apiKey: key });
}

export async function synthesizeSpeech(text: string): Promise<Buffer> {
  const response = await client().audio.speech.create({
    model: "tts-1",
    voice: "nova",
    input: text,
    response_format: "mp3",
  });
  const arrayBuffer = await response.arrayBuffer();
  return Buffer.from(arrayBuffer);
}
