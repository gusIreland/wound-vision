import OpenAI from "openai";
import { toFile } from "openai/uploads";
import { OpenAINotConfiguredError } from "./tts.ts";

function client(): OpenAI {
  const key = process.env.OPENAI_API_KEY;
  if (!key) throw new OpenAINotConfiguredError();
  return new OpenAI({ apiKey: key });
}

export async function transcribeAudio(
  audio: Buffer,
  filename = "audio.m4a",
): Promise<string> {
  const file = await toFile(audio, filename);
  const response = await client().audio.transcriptions.create({
    model: "whisper-1",
    file,
  });
  return response.text;
}
