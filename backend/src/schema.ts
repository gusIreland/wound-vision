import { z } from "zod";

export const StageSchema = z.enum([
  "1",
  "2",
  "3",
  "4",
  "unstageable",
  "dti",
  "unknown",
]);

export const ExudateAmountSchema = z.enum([
  "none",
  "scant",
  "small",
  "moderate",
  "large",
]);

export const ExudateTypeSchema = z.enum([
  "serous",
  "serosanguineous",
  "sanguineous",
  "purulent",
  "other",
]);

export const ChartNoteSchema = z.object({
  location: z.string().nullable(),
  stage: StageSchema,
  stageConfidence: z.number().min(0).max(1).nullable(),
  dimensions: z.object({
    lengthCm: z.number().nullable(),
    widthCm: z.number().nullable(),
    depthCm: z.number().nullable(),
  }),
  woundBed: z.object({
    granulationPct: z.number().min(0).max(100).nullable(),
    sloughPct: z.number().min(0).max(100).nullable(),
    escharPct: z.number().min(0).max(100).nullable(),
  }),
  edges: z.string().nullable(),
  periwound: z.string().nullable(),
  exudate: z.object({
    amount: ExudateAmountSchema.nullable(),
    type: ExudateTypeSchema.nullable(),
  }),
  odor: z.boolean().nullable(),
  painScore: z.number().min(0).max(10).nullable(),
  narrativeNotes: z.array(z.string()),
  escalated: z.boolean(),
  escalationReason: z.string().nullable(),
  summary: z.string().nullable(),
  specialistResponse: z.string().nullable(),
  signedOff: z.boolean(),
  // Stage-appropriate cleaning and dressing recommendations. 3-5 short
  // bullets, ordered by action sequence (clean → treat → dress).
  cleaningPlan: z.array(z.string()).default([]),
});

export type ChartNote = z.infer<typeof ChartNoteSchema>;

export const EMPTY_CHART_NOTE: ChartNote = {
  location: null,
  stage: "unknown",
  stageConfidence: null,
  dimensions: { lengthCm: null, widthCm: null, depthCm: null },
  woundBed: { granulationPct: null, sloughPct: null, escharPct: null },
  edges: null,
  periwound: null,
  exudate: { amount: null, type: null },
  odor: null,
  painScore: null,
  narrativeNotes: [],
  escalated: false,
  escalationReason: null,
  summary: null,
  specialistResponse: null,
  signedOff: false,
  cleaningPlan: [],
};
