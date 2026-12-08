import { isStoredImage } from "@/lib/images.ts";
import { MUSCLES } from "@/types.ts";
import type {
  BackupFile,
  Exercise,
  LoadType,
  Muscle,
  Program,
  ProgramDay,
  Session,
  SessionExercise,
  SetLog,
  Settings,
  ShiftLoad,
} from "@/types.ts";

const MUSCLE_SET = new Set<string>(MUSCLES);

export function serializeBackup(data: Omit<BackupFile, "version" | "app" | "exportedAt">): BackupFile {
  return {
    version: 1,
    app: "shiftiron",
    exportedAt: new Date().toISOString(),
    ...data,
  };
}

export function parseBackup(raw: unknown): BackupFile {
  if (typeof raw === "string") {
    if (raw.length > 12_000_000) throw new Error("That file is too large to import.");
    return parseBackup(JSON.parse(raw) as unknown);
  }
  if (!raw || typeof raw !== "object") throw new Error("That file is not a ShiftIron backup.");
  const record = raw as Record<string, unknown>;
  if (record.app !== "shiftiron" || record.version !== 1) {
    throw new Error("This backup is not a ShiftIron v1 file.");
  }
  const exercises = asArray(record.exercises, "exercises").map(parseExercise);
  const programs = asArray(record.programs, "programs").map(parseProgram);
  const sessions = asArray(record.sessions, "sessions").map(parseSession);
  const settings = parseSettings(record.settings);
  const exerciseIds = new Set(exercises.map((exercise) => exercise.id));
  for (const program of programs) {
    for (const day of program.days) {
      day.exerciseIds = day.exerciseIds.filter((id) => exerciseIds.has(id));
    }
  }
  if (
    settings.activeProgramId &&
    !programs.some((program) => program.id === settings.activeProgramId)
  ) {
    settings.activeProgramId = programs.find((program) => !program.archived)?.id ?? null;
  }
  if (
    settings.activeSessionId &&
    !sessions.some((session) => session.id === settings.activeSessionId)
  ) {
    settings.activeSessionId = null;
  }
  return {
    version: 1,
    app: "shiftiron",
    exportedAt: typeof record.exportedAt === "string" ? record.exportedAt : new Date().toISOString(),
    exercises,
    programs,
    sessions,
    settings,
  };
}

function asArray(value: unknown, label: string): unknown[] {
  if (!Array.isArray(value)) throw new Error(`Backup is missing ${label}.`);
  return value;
}

function text(value: unknown, fallback = ""): string {
  return typeof value === "string" ? value.slice(0, 4000) : fallback;
}

function id(value: unknown, label: string): string {
  if (typeof value !== "string" || value.trim().length === 0 || value.length > 80) {
    throw new Error(`A ${label} is missing an id.`);
  }
  return value;
}

function bool(value: unknown, fallback = false): boolean {
  return typeof value === "boolean" ? value : fallback;
}

function num(value: unknown): number | null {
  if (typeof value !== "number" || !Number.isFinite(value)) return null;
  return Math.round(value * 100) / 100;
}

function int(value: unknown, fallback: number, min: number, max: number): number {
  if (typeof value !== "number" || !Number.isFinite(value)) return fallback;
  return Math.min(max, Math.max(min, Math.round(value)));
}

function muscles(value: unknown): Muscle[] {
  if (!Array.isArray(value)) return [];
  return value.filter((item): item is Muscle => typeof item === "string" && MUSCLE_SET.has(item));
}

function loadType(value: unknown): LoadType {
  return value === "bodyweight" ? "bodyweight" : "weight";
}

function shift(value: unknown): ShiftLoad {
  return value === "patrol" ? "patrol" : "tour";
}

function image(value: unknown): string | null {
  if (value == null || value === "") return null;
  if (typeof value !== "string" || !isStoredImage(value)) return null;
  return value;
}

function parseExercise(value: unknown): Exercise {
  const record = object(value, "exercise");
  return {
    id: id(record.id, "exercise"),
    name: text(record.name, "Exercise").slice(0, 80) || "Exercise",
    equipment: text(record.equipment).slice(0, 80),
    muscles: muscles(record.muscles),
    cues: strings(record.cues, 12),
    diagramId: text(record.diagramId, "generic").slice(0, 80) || "generic",
    notes: text(record.notes).slice(0, 2000),
    customImage: image(record.customImage),
    defaultSets: int(record.defaultSets, 3, 1, 8),
    repRange: text(record.repRange, "8–10").slice(0, 20) || "8–10",
    restSeconds: int(record.restSeconds, 90, 15, 600),
    load: loadType(record.load),
    seeded: bool(record.seeded),
  };
}

function parseDay(value: unknown): ProgramDay {
  const record = object(value, "day");
  return {
    id: id(record.id, "day"),
    name: text(record.name, "Day").slice(0, 80) || "Day",
    focus: text(record.focus).slice(0, 160),
    lowerBodyHeavy: bool(record.lowerBodyHeavy),
    exerciseIds: strings(record.exerciseIds, 30),
  };
}

function parseProgram(value: unknown): Program {
  const record = object(value, "program");
  const days = asArray(record.days ?? [], "days").map(parseDay);
  return {
    id: id(record.id, "program"),
    name: text(record.name, "Program").slice(0, 80) || "Program",
    description: text(record.description).slice(0, 2000),
    archived: bool(record.archived),
    createdAt: text(record.createdAt, new Date().toISOString()),
    nextDayIndex: int(record.nextDayIndex, 0, 0, 999),
    days,
  };
}

function parseSet(value: unknown): SetLog {
  const record = object(value, "set");
  return {
    id: id(record.id, "set"),
    weight: num(record.weight),
    reps: num(record.reps),
    rir: record.rir == null ? null : int(record.rir, 2, 0, 10),
    note: text(record.note).slice(0, 280),
    completed: bool(record.completed),
  };
}

function parseSessionExercise(value: unknown): SessionExercise {
  const record = object(value, "logged exercise");
  return {
    exerciseId: id(record.exerciseId, "logged exercise"),
    name: text(record.name, "Exercise").slice(0, 80) || "Exercise",
    note: text(record.note).slice(0, 2000),
    sets: asArray(record.sets ?? [], "sets").map(parseSet),
  };
}

function parseSession(value: unknown): Session {
  const record = object(value, "session");
  return {
    id: id(record.id, "session"),
    programId: text(record.programId),
    programName: text(record.programName, "Program"),
    dayId: text(record.dayId),
    dayName: text(record.dayName, "Day"),
    date: text(record.date, "1970-01-01"),
    shiftLoad: shift(record.shiftLoad),
    startedAt: text(record.startedAt, new Date().toISOString()),
    finishedAt: record.finishedAt == null ? null : text(record.finishedAt),
    completed: bool(record.completed),
    exercises: asArray(record.exercises ?? [], "session exercises").map(parseSessionExercise),
  };
}

function parseSettings(value: unknown): Settings {
  const record = value && typeof value === "object" ? (value as Record<string, unknown>) : {};
  const time = text(record.reminderTime, "22:15");
  return {
    activeProgramId: typeof record.activeProgramId === "string" ? record.activeProgramId : null,
    shiftLoad: shift(record.shiftLoad),
    reminderEnabled: bool(record.reminderEnabled),
    reminderTime: /^(\d{2}):(\d{2})$/.test(time) ? time : "22:15",
    restSeconds: int(record.restSeconds, 90, 15, 600),
    patrolDismissedOn: text(record.patrolDismissedOn),
    activeSessionId: typeof record.activeSessionId === "string" ? record.activeSessionId : null,
    lastReminderOn: text(record.lastReminderOn),
  };
}

function object(value: unknown, label: string): Record<string, unknown> {
  if (!value || typeof value !== "object" || Array.isArray(value)) {
    throw new Error(`A ${label} in the backup is unreadable.`);
  }
  return value as Record<string, unknown>;
}

function strings(value: unknown, max: number): string[] {
  if (!Array.isArray(value)) return [];
  return value
    .filter((item): item is string => typeof item === "string" && item.trim().length > 0)
    .slice(0, max)
    .map((item) => item.slice(0, 280));
}
