import { swapItem } from "@/lib/move.ts";
import type {
  Program,
  ProgramDay,
  Session,
  SessionExercise,
  SetLog,
  ShiftLoad,
} from "@/types.ts";

export function dayAt(program: Program | null): ProgramDay | null {
  if (!program || program.days.length === 0) return null;
  const index =
    ((program.nextDayIndex % program.days.length) + program.days.length) %
    program.days.length;
  return program.days[index] ?? null;
}

export function deferHeavy(days: ProgramDay[], index: number): ProgramDay[] {
  if (days.length < 2) return days;
  const current = ((index % days.length) + days.length) % days.length;
  let target = (current + 1) % days.length;
  for (let step = 1; step < days.length; step += 1) {
    const candidate = (current + step) % days.length;
    if (!days[candidate]?.lowerBodyHeavy) {
      target = candidate;
      break;
    }
  }
  return swapItem(days, current, target);
}

export type PreviousSet = {
  weight: number | null;
  reps: number | null;
  rir: number | null;
  date: string;
};

export function previousTopSet(
  sessions: Session[],
  exerciseId: string,
  excludeSessionId?: string,
  onOrBefore?: string,
): PreviousSet | null {
  const excluded = excludeSessionId
    ? sessions.find((session) => session.id === excludeSessionId)
    : undefined;
  const cutoff = onOrBefore ?? excluded?.date;
  const ordered = sessions
    .filter((session) => session.completed && session.id !== excludeSessionId)
    .filter((session) => {
      if (!cutoff) return true;
      if (session.date < cutoff) return true;
      if (session.date > cutoff) return false;
      if (!excluded) return true;
      return session.startedAt < excluded.startedAt;
    })
    .slice()
    .sort((a, b) => b.date.localeCompare(a.date) || b.startedAt.localeCompare(a.startedAt));
  for (const session of ordered) {
    const block = session.exercises.find(
      (exercise) => exercise.exerciseId === exerciseId,
    );
    if (!block) continue;
    const done = block.sets.filter(
      (set) => set.completed && set.reps != null && set.reps > 0,
    );
    if (done.length === 0) continue;
    const top = done.reduce((best, set) => {
      const weight = set.weight ?? 0;
      const bestWeight = best.weight ?? 0;
      if (weight > bestWeight) return set;
      if (weight === bestWeight && (set.reps ?? 0) > (best.reps ?? 0)) return set;
      return best;
    });
    return {
      weight: top.weight,
      reps: top.reps,
      rir: top.rir,
      date: session.date,
    };
  }
  return null;
}

export function formatSetLoad(
  weight: number | null,
  reps: number | null,
  load: "weight" | "bodyweight" = "weight",
): string {
  const repText = reps == null ? "—" : String(reps);
  if (weight == null || (load === "bodyweight" && weight === 0)) {
    return `BW × ${repText}`;
  }
  return `${trimNumber(weight)} lb × ${repText}`;
}

export function trimNumber(value: number): string {
  return Number.isInteger(value) ? String(value) : String(Math.round(value * 100) / 100);
}

export function sessionVolume(session: Session): number {
  return session.exercises.reduce((total, exercise) => {
    return (
      total +
      exercise.sets.reduce((sum, set) => {
        if (!set.completed || set.weight == null || set.reps == null) return sum;
        return sum + set.weight * set.reps;
      }, 0)
    );
  }, 0);
}

export function completedSetCount(exercise: SessionExercise): number {
  return exercise.sets.filter((set) => set.completed).length;
}

export function blankSet(): SetLog {
  return {
    id: crypto.randomUUID(),
    weight: null,
    reps: null,
    rir: null,
    note: "",
    completed: false,
  };
}

export function reminderCopy(
  program: Program | null,
  shift: ShiftLoad,
): { title: string; body: string } {
  const day = dayAt(program);
  if (!day) {
    return {
      title: "ShiftIron",
      body: "No workout is queued. Open Plans and choose a program.",
    };
  }
  const steps =
    shift === "patrol"
      ? "Vehicle patrol day, about 10,000 steps."
      : "Interior tour day, about 5,000 steps.";
  const caution =
    day.lowerBodyHeavy && shift === "patrol"
      ? " Heavy lower day after patrol — defer it if your legs are cooked."
      : "";
  return {
    title: `Tonight: ${day.name}`,
    body: `${day.focus}. ${steps}${caution} Leave 1–2 reps in reserve. Main Line Gym, Paoli.`,
  };
}

export function shiftLabel(load: ShiftLoad): string {
  return load === "patrol" ? "Patrol · ~10,000 steps" : "Tour · ~5,000 steps";
}

export function sessionDurationMinutes(startedAt: string, finishedAt: string | null): number | null {
  if (!finishedAt) return null;
  const start = Date.parse(startedAt);
  const end = Date.parse(finishedAt);
  if (!Number.isFinite(start) || !Number.isFinite(end) || end < start) return null;
  const minutes = Math.round((end - start) / 60_000);
  if (minutes < 1 || minutes > 360) return null;
  return minutes;
}

export function sessionsLast7Days(sessions: Session[], todayIso: string): number {
  const [y, m, d] = todayIso.split("-").map(Number);
  if (!y || !m || !d) return 0;
  const cutoff = new Date(y, m - 1, d - 6);
  const cutoffIso = `${cutoff.getFullYear()}-${String(cutoff.getMonth() + 1).padStart(2, "0")}-${String(cutoff.getDate()).padStart(2, "0")}`;
  return sessions.filter((s) => s.completed && s.date >= cutoffIso && s.date <= todayIso).length;
}
