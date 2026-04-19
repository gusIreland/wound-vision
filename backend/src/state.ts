import { randomUUID } from "node:crypto";
import type { ChartNote } from "./schema.ts";
import { EMPTY_CHART_NOTE } from "./schema.ts";

export type SessionPhoto = {
  id: string;
  mediaType: "image/jpeg" | "image/png";
  base64: string;
  capturedAt: number;
};

export type Session = {
  id: string;
  startedAt: number;
  updatedAt: number;
  patientRef: string | null;
  transcript: string[];
  photos: SessionPhoto[];
  chartNote: ChartNote;
  listeners: Set<(note: ChartNote) => void>;
  transcriptListeners: Set<(line: string) => void>;
  resetListeners: Set<() => void>;
  agentBusy: boolean;
  pendingRerun: boolean;
};

const sessions = new Map<string, Session>();

export function createSession(patientRef: string | null): Session {
  const now = Date.now();
  const session: Session = {
    id: randomUUID(),
    startedAt: now,
    updatedAt: now,
    patientRef,
    transcript: [],
    photos: [],
    chartNote: structuredClone(EMPTY_CHART_NOTE),
    listeners: new Set(),
    transcriptListeners: new Set(),
    resetListeners: new Set(),
    agentBusy: false,
    pendingRerun: false,
  };
  sessions.set(session.id, session);
  return session;
}

export function getSession(id: string): Session | undefined {
  return sessions.get(id);
}

export function latestSession(): Session | undefined {
  let latest: Session | undefined;
  for (const s of sessions.values()) {
    if (!latest || s.startedAt > latest.startedAt) latest = s;
  }
  return latest;
}

export function updateChartNote(session: Session, note: ChartNote): void {
  session.chartNote = note;
  session.updatedAt = Date.now();
  for (const listener of session.listeners) listener(note);
}

export function subscribe(
  session: Session,
  listener: (note: ChartNote) => void,
): () => void {
  session.listeners.add(listener);
  return () => session.listeners.delete(listener);
}

export function publishTranscript(session: Session, line: string): void {
  for (const listener of session.transcriptListeners) listener(line);
}

export function subscribeTranscript(
  session: Session,
  listener: (line: string) => void,
): () => void {
  session.transcriptListeners.add(listener);
  return () => session.transcriptListeners.delete(listener);
}

// Wipe chart note, transcript, and photos back to empty and notify everyone.
// Session id stays stable so open SSE viewers don't need to reconnect.
export function resetSession(session: Session): void {
  session.chartNote = structuredClone(EMPTY_CHART_NOTE);
  session.transcript.length = 0;
  session.photos.length = 0;
  session.updatedAt = Date.now();
  for (const listener of session.listeners) listener(session.chartNote);
  for (const listener of session.resetListeners) listener();
}

export function subscribeReset(session: Session, listener: () => void): () => void {
  session.resetListeners.add(listener);
  return () => session.resetListeners.delete(listener);
}
