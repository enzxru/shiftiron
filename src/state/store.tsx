import {
  createContext,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react";
import { SEED_EXERCISES, cloneLateNight, lateNightProgram } from "@/data/seed.ts";
import {
  freshSnapshot,
  loadSnapshot,
  saveSnapshot,
  type Snapshot,
} from "@/db/db.ts";
import { parseBackup, serializeBackup } from "@/lib/backup.ts";
import { isLogDate, todayISO } from "@/lib/dates.ts";
import { uid } from "@/lib/ids.ts";
import { moveItem } from "@/lib/move.ts";
import {
  blankSet,
  dayAt,
  deferHeavy,
  previousTopSet,
  reminderCopy,
} from "@/lib/training.ts";
import type {
  BackupFile,
  Exercise,
  Program,
  ProgramDay,
  Session,
  SessionExercise,
  SetLog,
  Settings,
  ShiftLoad,
} from "@/types.ts";

type StoreValue = {
  ready: boolean;
  error: string | null;
  exercises: Exercise[];
  programs: Program[];
  sessions: Session[];
  settings: Settings;
  restUntil: number | null;
  setRestUntil: (until: number | null) => void;
  exerciseById: (id: string) => Exercise | undefined;
  activeProgram: Program | null;
  nextDay: ProgramDay | null;
  activeSession: Session | null;
  setShiftLoad: (load: ShiftLoad) => void;
  dismissPatrol: () => void;
  deferHeavyDay: () => void;
  startSession: (date?: string, dayId?: string) => string | null;
  setSessionDate: (id: string, date: string) => void;
  discardSession: (id: string) => void;
  completeSession: (id: string) => void;
  updateExerciseNote: (sessionId: string, exerciseId: string, note: string) => void;
  logSet: (sessionId: string, exerciseId: string, setId: string) => void;
  updateSet: (
    sessionId: string,
    exerciseId: string,
    setId: string,
    patch: Partial<SetLog>,
  ) => void;
  addSet: (sessionId: string, exerciseId: string) => void;
  removeSet: (sessionId: string, exerciseId: string, setId: string) => void;
  createProgram: (from: "blank" | "late-night", name?: string) => string;
  duplicateProgram: (id: string) => void;
  setArchived: (id: string, archived: boolean) => void;
  deleteProgram: (id: string) => void;
  setActiveProgram: (id: string) => void;
  updateProgramMeta: (id: string, patch: { name?: string; description?: string }) => void;
  addDay: (programId: string) => void;
  updateDay: (
    programId: string,
    dayId: string,
    patch: Partial<Pick<ProgramDay, "name" | "focus" | "lowerBodyHeavy">>,
  ) => void;
  removeDay: (programId: string, dayId: string) => void;
  moveDay: (programId: string, from: number, to: number) => void;
  addExerciseToDay: (programId: string, dayId: string, exerciseId: string) => void;
  removeExerciseFromDay: (programId: string, dayId: string, exerciseId: string) => void;
  moveExercise: (programId: string, dayId: string, from: number, to: number) => void;
  saveExercise: (exercise: Exercise) => void;
  deleteExercise: (id: string) => void;
  updateSettings: (patch: Partial<Settings>) => void;
  importBackup: (raw: unknown) => string | null;
  exportBackup: () => BackupFile;
  markReminded: (day: string) => void;
};

const StoreContext = createContext<StoreValue | null>(null);

export function StoreProvider({ children }: { children: ReactNode }) {
  const [snap, setSnap] = useState<Snapshot | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [restUntil, setRestUntil] = useState<number | null>(null);
  const snapRef = useRef<Snapshot | null>(null);

  useEffect(() => {
    let cancelled = false;
    loadSnapshot()
      .then((loaded) => {
        if (cancelled) return;
        snapRef.current = loaded;
        setSnap(loaded);
      })
      .catch(() => {
        if (cancelled) return;
        setError(
          "This browser blocked the on-phone database. ShiftIron keeps the log in IndexedDB, so a private window can get in the way.",
        );
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const commit = (recipe: (current: Snapshot) => Snapshot) => {
    const current = snapRef.current;
    if (!current) return;
    const next = recipe(current);
    const program =
      next.programs.find((item) => item.id === next.settings.activeProgramId) ??
      null;
    const copy = reminderCopy(program, next.settings.shiftLoad);
    const full: Snapshot = {
      ...next,
      reminder: {
        enabled: next.settings.reminderEnabled,
        time: next.settings.reminderTime,
        title: copy.title,
        body: copy.body,
        lastFiredOn: next.settings.lastReminderOn,
      },
    };
    snapRef.current = full;
    setSnap(full);
    void saveSnapshot(full);
  };

  const value = useMemo<StoreValue | null>(() => {
    if (!snap) return null;
    const exerciseById = (id: string) =>
      snap.exercises.find((exercise) => exercise.id === id);
    const activeProgram =
      snap.programs.find((program) => program.id === snap.settings.activeProgramId) ??
      null;

    const patchSession = (
      current: Snapshot,
      sessionId: string,
      recipe: (session: Session) => Session,
    ): Snapshot => ({
      ...current,
      sessions: current.sessions.map((session) =>
        session.id === sessionId ? recipe(session) : session,
      ),
    });

    const patchProgram = (
      current: Snapshot,
      programId: string,
      recipe: (program: Program) => Program,
    ): Snapshot => ({
      ...current,
      programs: current.programs.map((program) =>
        program.id === programId ? recipe(program) : program,
      ),
    });

    return {
      ready: true,
      error: null,
      exercises: snap.exercises,
      programs: snap.programs,
      sessions: snap.sessions,
      settings: snap.settings,
      restUntil,
      setRestUntil,
      exerciseById,
      activeProgram,
      nextDay: dayAt(activeProgram),
      activeSession:
        snap.sessions.find(
          (session) => session.id === snap.settings.activeSessionId && !session.completed,
        ) ?? null,
      setShiftLoad: (shiftLoad) =>
        commit((current) => ({
          ...current,
          settings: { ...current.settings, shiftLoad },
        })),
      dismissPatrol: () =>
        commit((current) => ({
          ...current,
          settings: { ...current.settings, patrolDismissedOn: todayISO() },
        })),
      deferHeavyDay: () =>
        commit((current) => {
          const program = current.programs.find(
            (item) => item.id === current.settings.activeProgramId,
          );
          if (!program) return current;
          return patchProgram(current, program.id, (item) => ({
            ...item,
            days: deferHeavy(item.days, item.nextDayIndex),
          }));
        }),
      startSession: (date, dayId) => {
        const current = snapRef.current;
        if (!current) return null;
        const program = current.programs.find(
          (item) => item.id === current.settings.activeProgramId,
        );
        const queued = dayAt(program ?? null);
        const day = program?.days.find((item) => item.id === dayId) ?? queued;
        const sessionDate = date && isLogDate(date) ? date : todayISO();
        if (!program || !day || day.exerciseIds.length === 0) return null;
        const existing = current.sessions.find(
          (session) =>
            session.id === current.settings.activeSessionId && !session.completed,
        );
        if (existing) return existing.id;
        const session: Session = {
          id: uid("ses"),
          programId: program.id,
          programName: program.name,
          dayId: day.id,
          dayName: day.name,
          date: sessionDate,
          shiftLoad: current.settings.shiftLoad,
          startedAt:
            sessionDate === todayISO()
              ? new Date().toISOString()
              : new Date(
                  Number(sessionDate.slice(0, 4)),
                  Number(sessionDate.slice(5, 7)) - 1,
                  Number(sessionDate.slice(8, 10)),
                  23,
                  0,
                  0,
                ).toISOString(),
          finishedAt: null,
          completed: false,
          exercises: day.exerciseIds.map((exerciseId) => {
            const exercise = current.exercises.find((item) => item.id === exerciseId);
            const previous = previousTopSet(current.sessions, exerciseId, undefined, sessionDate);
            const sets = Array.from({ length: exercise?.defaultSets ?? 3 }, () => ({
              ...blankSet(),
              id: uid("set"),
              weight: previous?.weight ?? null,
              reps: previous?.reps ?? null,
              rir: previous?.rir ?? 2,
            }));
            return {
              exerciseId,
              name: exercise?.name ?? "Exercise",
              note: "",
              sets,
            };
          }),
        };
        commit((latest) => ({
          ...latest,
          sessions: [session, ...latest.sessions],
          settings: { ...latest.settings, activeSessionId: session.id },
        }));
        return session.id;
      },
      discardSession: (id) =>
        commit((current) => ({
          ...current,
          sessions: current.sessions.filter((session) => session.id !== id),
          settings:
            current.settings.activeSessionId === id
              ? { ...current.settings, activeSessionId: null }
              : current.settings,
        })),
      completeSession: (id) =>
        commit((current) => {
          const session = current.sessions.find((item) => item.id === id);
          if (!session) return current;
          const finished: Session = {
            ...session,
            completed: true,
            finishedAt: new Date().toISOString(),
          };
          return {
            ...current,
            sessions: current.sessions.map((item) => (item.id === id ? finished : item)),
            programs: current.programs.map((program) => {
              if (program.id !== session.programId || program.days.length === 0) return program;
              const queued = dayAt(program);
              if (!queued || queued.id !== session.dayId) return program;
              return {
                ...program,
                nextDayIndex: (program.nextDayIndex + 1) % program.days.length,
              };
            }),
            settings:
              current.settings.activeSessionId === id
                ? { ...current.settings, activeSessionId: null }
                : current.settings,
          };
        }),
      setSessionDate: (id, date) => {
        if (!isLogDate(date)) return;
        commit((current) =>
          patchSession(current, id, (session) => ({
            ...session,
            date,
          })),
        );
      },
      updateExerciseNote: (sessionId, exerciseId, note) =>
        commit((current) =>
          patchSession(current, sessionId, (session) => ({
            ...session,
            exercises: session.exercises.map((exercise) =>
              exercise.exerciseId === exerciseId ? { ...exercise, note } : exercise,
            ),
          })),
        ),
      logSet: (sessionId, exerciseId, setId) =>
        commit((current) =>
          patchSession(current, sessionId, (session) => ({
            ...session,
            exercises: mapBlock(session.exercises, exerciseId, (exercise) => {
              const source = exercise.sets.find((set) => set.id === setId);
              if (!source) return exercise;
              let carried = false;
              return {
                ...exercise,
                sets: exercise.sets.map((set) => {
                  if (set.id === setId) return { ...source, completed: true };
                  if (!carried && !set.completed) {
                    carried = true;
                    return {
                      ...set,
                      weight: source.weight,
                      reps: source.reps,
                      rir: source.rir,
                    };
                  }
                  return set;
                }),
              };
            }),
          })),
        ),
      updateSet: (sessionId, exerciseId, setId, patch) =>
        commit((current) =>
          patchSession(current, sessionId, (session) => ({
            ...session,
            exercises: mapBlock(session.exercises, exerciseId, (exercise) => ({
              ...exercise,
              sets: exercise.sets.map((set) => (set.id === setId ? { ...set, ...patch } : set)),
            })),
          })),
        ),
      addSet: (sessionId, exerciseId) =>
        commit((current) =>
          patchSession(current, sessionId, (session) => ({
            ...session,
            exercises: mapBlock(session.exercises, exerciseId, (exercise) => ({
              ...exercise,
              sets: [
                ...exercise.sets,
                {
                  ...blankSet(),
                  id: uid("set"),
                  weight: exercise.sets.at(-1)?.weight ?? null,
                  reps: exercise.sets.at(-1)?.reps ?? null,
                  rir: exercise.sets.at(-1)?.rir ?? 2,
                },
              ],
            })),
          })),
        ),
      removeSet: (sessionId, exerciseId, setId) =>
        commit((current) =>
          patchSession(current, sessionId, (session) => ({
            ...session,
            exercises: mapBlock(session.exercises, exerciseId, (exercise) => ({
              ...exercise,
              sets:
                exercise.sets.length <= 1
                  ? exercise.sets
                  : exercise.sets.filter((set) => set.id !== setId),
            })),
          })),
        ),
      createProgram: (from, name) => {
        const id = uid("prog");
        commit((current) => {
          const source =
            current.programs.find((program) => program.id === "prog-late-night-4") ??
            lateNightProgram();
          const program =
            from === "late-night"
              ? { ...cloneLateNight(source), id, name: name?.trim() || source.name }
              : {
                  id,
                  name: name?.trim() || "New plan",
                  description: "",
                  archived: false,
                  createdAt: new Date().toISOString(),
                  nextDayIndex: 0,
                  days: [
                    {
                      id: uid("day"),
                      name: "Day 1",
                      focus: "",
                      lowerBodyHeavy: false,
                      exerciseIds: [],
                    },
                  ],
                };
          const missing = SEED_EXERCISES.filter(
            (exercise) => !current.exercises.some((item) => item.id === exercise.id),
          );
          return {
            ...current,
            exercises: [...current.exercises, ...missing],
            programs: [program, ...current.programs],
          };
        });
        return id;
      },
      duplicateProgram: (id) =>
        commit((current) => {
          const source = current.programs.find((program) => program.id === id);
          if (!source) return current;
          return { ...current, programs: [cloneLateNight(source), ...current.programs] };
        }),
      setArchived: (id, archived) =>
        commit((current) => ({
          ...current,
          programs: current.programs.map((program) =>
            program.id === id ? { ...program, archived } : program,
          ),
          settings:
            archived && current.settings.activeProgramId === id
              ? {
                  ...current.settings,
                  activeProgramId:
                    current.programs.find((program) => program.id !== id && !program.archived)
                      ?.id ?? null,
                }
              : current.settings,
        })),
      deleteProgram: (id) =>
        commit((current) => ({
          ...current,
          programs: current.programs.filter((program) => program.id !== id),
          settings:
            current.settings.activeProgramId === id
              ? {
                  ...current.settings,
                  activeProgramId:
                    current.programs.find((program) => program.id !== id && !program.archived)
                      ?.id ?? null,
                }
              : current.settings,
        })),
      setActiveProgram: (id) =>
        commit((current) => ({
          ...current,
          settings: { ...current.settings, activeProgramId: id },
        })),
      updateProgramMeta: (id, patch) =>
        commit((current) =>
          patchProgram(current, id, (program) => ({
            ...program,
            name: patch.name !== undefined ? patch.name.slice(0, 80) : program.name,
            description: patch.description ?? program.description,
          })),
        ),
      addDay: (programId) =>
        commit((current) =>
          patchProgram(current, programId, (program) => ({
            ...program,
            days: [
              ...program.days,
              {
                id: uid("day"),
                name: `Day ${program.days.length + 1}`,
                focus: "",
                lowerBodyHeavy: false,
                exerciseIds: [],
              },
            ],
          })),
        ),
      updateDay: (programId, dayId, patch) =>
        commit((current) =>
          patchProgram(current, programId, (program) => ({
            ...program,
            days: program.days.map((day) => (day.id === dayId ? { ...day, ...patch } : day)),
          })),
        ),
      removeDay: (programId, dayId) =>
        commit((current) =>
          patchProgram(current, programId, (program) => {
            const days = program.days.filter((day) => day.id !== dayId);
            return {
              ...program,
              days,
              nextDayIndex: days.length === 0 ? 0 : Math.min(program.nextDayIndex, days.length - 1),
            };
          }),
        ),
      moveDay: (programId, from, to) =>
        commit((current) =>
          patchProgram(current, programId, (program) => ({
            ...program,
            days: moveItem(program.days, from, to),
          })),
        ),
      addExerciseToDay: (programId, dayId, exerciseId) =>
        commit((current) =>
          patchProgram(current, programId, (program) => ({
            ...program,
            days: program.days.map((day) =>
              day.id === dayId && !day.exerciseIds.includes(exerciseId)
                ? { ...day, exerciseIds: [...day.exerciseIds, exerciseId] }
                : day,
            ),
          })),
        ),
      removeExerciseFromDay: (programId, dayId, exerciseId) =>
        commit((current) =>
          patchProgram(current, programId, (program) => ({
            ...program,
            days: program.days.map((day) =>
              day.id === dayId
                ? {
                    ...day,
                    exerciseIds: day.exerciseIds.filter((item) => item !== exerciseId),
                  }
                : day,
            ),
          })),
        ),
      moveExercise: (programId, dayId, from, to) =>
        commit((current) =>
          patchProgram(current, programId, (program) => ({
            ...program,
            days: program.days.map((day) =>
              day.id === dayId
                ? { ...day, exerciseIds: moveItem(day.exerciseIds, from, to) }
                : day,
            ),
          })),
        ),
      saveExercise: (exercise) =>
        commit((current) => {
          const exists = current.exercises.some((item) => item.id === exercise.id);
          return {
            ...current,
            exercises: exists
              ? current.exercises.map((item) => (item.id === exercise.id ? exercise : item))
              : [...current.exercises, exercise],
          };
        }),
      deleteExercise: (id) =>
        commit((current) => ({
          ...current,
          exercises: current.exercises.filter((exercise) => exercise.id !== id),
          programs: current.programs.map((program) => ({
            ...program,
            days: program.days.map((day) => ({
              ...day,
              exerciseIds: day.exerciseIds.filter((exerciseId) => exerciseId !== id),
            })),
          })),
        })),
      updateSettings: (patch) =>
        commit((current) => ({
          ...current,
          settings: { ...current.settings, ...patch },
        })),
      importBackup: (raw) => {
        try {
          const backup = parseBackup(raw);
          const full: Snapshot = {
            exercises: backup.exercises,
            programs: backup.programs,
            sessions: backup.sessions,
            settings: backup.settings,
            reminder: {
              enabled: backup.settings.reminderEnabled,
              time: backup.settings.reminderTime,
              ...reminderCopy(
                backup.programs.find((program) => program.id === backup.settings.activeProgramId) ??
                  null,
                backup.settings.shiftLoad,
              ),
              lastFiredOn: backup.settings.lastReminderOn,
            },
          };
          snapRef.current = full;
          setSnap(full);
          void saveSnapshot(full);
          return null;
        } catch (reason) {
          return reason instanceof Error ? reason.message : "Could not import that file.";
        }
      },
      exportBackup: () => {
        const current = snapRef.current ?? freshSnapshot();
        return serializeBackup({
          exercises: current.exercises,
          programs: current.programs,
          sessions: current.sessions,
          settings: current.settings,
        });
      },
      markReminded: (day) =>
        commit((current) => ({
          ...current,
          settings: { ...current.settings, lastReminderOn: day },
        })),
    };
  }, [snap, restUntil]);

  if (error) {
    return (
      <div className="mx-auto flex min-h-dvh max-w-[480px] flex-col justify-center px-6">
        <p className="text-xs tracking-[0.22em] text-cyan uppercase">ShiftIron</p>
        <h1 className="mt-2 text-2xl font-semibold">Log unavailable</h1>
        <p className="mt-3 text-sm leading-6 text-muted-foreground">{error}</p>
      </div>
    );
  }

  if (!value) {
    return (
      <div className="mx-auto flex min-h-dvh max-w-[480px] flex-col justify-center px-6">
        <p className="text-xs tracking-[0.22em] text-cyan uppercase">ShiftIron</p>
        <h1 className="mt-2 text-2xl font-semibold">Opening the log</h1>
        <p className="mt-3 text-sm text-muted-foreground">Reading programs saved on this phone.</p>
      </div>
    );
  }

  return <StoreContext.Provider value={value}>{children}</StoreContext.Provider>;
}

export function useStore(): StoreValue {
  const value = useContext(StoreContext);
  if (!value) throw new Error("useStore must be used inside StoreProvider");
  return value;
}

function mapBlock(
  exercises: SessionExercise[],
  exerciseId: string,
  recipe: (exercise: SessionExercise) => SessionExercise,
): SessionExercise[] {
  return exercises.map((exercise) =>
    exercise.exerciseId === exerciseId ? recipe(exercise) : exercise,
  );
}
