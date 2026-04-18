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
    agentBusy: false,
    pendingRerun: false,
  };
  sessions.set(session.id, session);
  return session;
}

export function getSession(id: string): Session | undefined {
  return sessions.get(id);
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
