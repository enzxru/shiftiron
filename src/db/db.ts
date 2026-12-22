import { openDB, type DBSchema, type IDBPDatabase } from "idb";
import { SEED_EXERCISES, lateNightProgram } from "@/data/seed.ts";
import { reminderCopy } from "@/lib/training.ts";
import type {
  Exercise,
  Program,
  ReminderBlob,
  Session,
  Settings,
} from "@/types.ts";

type ShiftDB = DBSchema & {
  exercises: { key: string; value: Exercise };
  programs: { key: string; value: Program };
  sessions: { key: string; value: Session; indexes: { "by-date": string } };
  kv: { key: string; value: unknown };
};

export type Snapshot = {
  exercises: Exercise[];
  programs: Program[];
  sessions: Session[];
  settings: Settings;
  reminder: ReminderBlob;
};

const DB_NAME = "shiftiron";
const DB_VERSION = 1;

let database: Promise<IDBPDatabase<ShiftDB>> | null = null;
let writer: Promise<unknown> = Promise.resolve();

export function defaultSettings(activeProgramId: string | null): Settings {
  return {
    activeProgramId,
    shiftLoad: "tour",
    reminderEnabled: false,
    reminderTime: "22:15",
    restSeconds: 90,
    patrolDismissedOn: "",
    activeSessionId: null,
    lastReminderOn: "",
  };
}

export function freshSnapshot(): Snapshot {
  const program = lateNightProgram();
  const settings = defaultSettings(program.id);
  const reminder = {
    enabled: false,
    time: settings.reminderTime,
    ...reminderCopy(program, settings.shiftLoad),
    lastFiredOn: "",
  };
  return {
    exercises: SEED_EXERCISES,
    programs: [program],
    sessions: [],
    settings,
    reminder,
  };
}

function open(): Promise<IDBPDatabase<ShiftDB>> {
  database ??= openDB<ShiftDB>(DB_NAME, DB_VERSION, {
    upgrade(db) {
      if (!db.objectStoreNames.contains("exercises")) {
        db.createObjectStore("exercises", { keyPath: "id" });
      }
      if (!db.objectStoreNames.contains("programs")) {
        db.createObjectStore("programs", { keyPath: "id" });
      }
      if (!db.objectStoreNames.contains("sessions")) {
        const store = db.createObjectStore("sessions", { keyPath: "id" });
        store.createIndex("by-date", "date");
      }
      if (!db.objectStoreNames.contains("kv")) {
        db.createObjectStore("kv");
      }
    },
  });
  return database;
}

export function saveSnapshot(snapshot: Snapshot): Promise<unknown> {
  const copy = structuredClone(snapshot);
  writer = writer.then(() => write(copy), () => write(copy));
  return writer;
}

async function write(snapshot: Snapshot): Promise<void> {
  const db = await open();
  const tx = db.transaction(
    ["exercises", "programs", "sessions", "kv"],
    "readwrite",
  );
  void tx.objectStore("exercises").clear();
  void tx.objectStore("programs").clear();
  void tx.objectStore("sessions").clear();
  for (const exercise of snapshot.exercises) {
    void tx.objectStore("exercises").put(exercise);
  }
  for (const program of snapshot.programs) {
    void tx.objectStore("programs").put(program);
  }
  for (const session of snapshot.sessions) {
    void tx.objectStore("sessions").put(session);
  }
  void tx.objectStore("kv").put(snapshot.settings, "settings");
  void tx.objectStore("kv").put(snapshot.reminder, "reminder");
  void tx.objectStore("kv").put(true, "seeded");
  await tx.done;
}

const LOWER_B_MIGRATION_KEY = "migration:lower-b-no-machine-v1";
const LEGACY_LOWER_B_ORDER = [
  "ex-rdl",
  "ex-reverse-hyper",
  "ex-bulgarian",
  "ex-ghd",
  "ex-hip-abduction",
];
const UPDATED_LOWER_B_ORDER = [
  "ex-rdl",
  "ex-bulgarian",
  "ex-glute-bridge",
  "ex-hamstring-walkout",
  "ex-hip-abduction",
];
const LOWER_B_REPLACEMENTS: Record<string, string> = {
  "ex-reverse-hyper": "ex-glute-bridge",
  "ex-ghd": "ex-hamstring-walkout",
};

function migrateLowerB(snapshot: Snapshot): { snapshot: Snapshot; changed: boolean } {
  const replacementIds = Object.values(LOWER_B_REPLACEMENTS);
  const existingIds = new Set(snapshot.exercises.map((exercise) => exercise.id));
  const additions = SEED_EXERCISES.filter(
    (exercise) => replacementIds.includes(exercise.id) && !existingIds.has(exercise.id),
  );

  let changed = additions.length > 0;
  const programs = snapshot.programs.map((program) => {
    let programChanged = false;
    const days = program.days.map((day) => {
      if (
        day.exerciseIds.length === LEGACY_LOWER_B_ORDER.length &&
        day.exerciseIds.every((id, index) => id === LEGACY_LOWER_B_ORDER[index])
      ) {
        programChanged = true;
        return { ...day, exerciseIds: [...UPDATED_LOWER_B_ORDER] };
      }
      if (!day.exerciseIds.some((id) => id in LOWER_B_REPLACEMENTS)) return day;
      const seen = new Set<string>();
      const nextIds: string[] = [];
      for (const id of day.exerciseIds) {
        const mapped = LOWER_B_REPLACEMENTS[id] ?? id;
        if (!seen.has(mapped)) {
          seen.add(mapped);
          nextIds.push(mapped);
        }
      }
      programChanged = true;
      return { ...day, exerciseIds: nextIds };
    });
    if (!programChanged) return program;
    changed = true;
    return { ...program, days };
  });

  const activeSession = snapshot.sessions.find(
    (session) => session.id === snapshot.settings.activeSessionId && !session.completed,
  );
  const keptLegacyIds = new Set<string>();
  for (const program of programs) {
    for (const day of program.days) {
      for (const id of day.exerciseIds) {
        if (id in LOWER_B_REPLACEMENTS) keptLegacyIds.add(id);
      }
    }
  }
  if (activeSession) {
    for (const item of activeSession.exercises) {
      if (item.exerciseId in LOWER_B_REPLACEMENTS) keptLegacyIds.add(item.exerciseId);
    }
  }

  const exercises = [...snapshot.exercises, ...additions].filter((exercise) => {
    if (!(exercise.id in LOWER_B_REPLACEMENTS)) return true;
    if (keptLegacyIds.has(exercise.id)) return true;
    changed = true;
    return false;
  });

  if (!changed) return { snapshot, changed: false };
  return {
    changed: true,
    snapshot: {
      ...snapshot,
      exercises,
      programs,
    },
  };
}

export async function loadSnapshot(): Promise<Snapshot> {
  const db = await open();
  const seeded = await db.get("kv", "seeded");
  if (!seeded) {
    const snapshot = freshSnapshot();
    await saveSnapshot(snapshot);
    await db.put("kv", true, LOWER_B_MIGRATION_KEY);
    return snapshot;
  }
  const [exercises, programs, sessions, settingsValue, reminderValue, migratedLowerB] =
    await Promise.all([
      db.getAll("exercises"),
      db.getAll("programs"),
      db.getAll("sessions"),
      db.get("kv", "settings"),
      db.get("kv", "reminder"),
      db.get("kv", LOWER_B_MIGRATION_KEY),
    ]);
  const settings = isSettings(settingsValue)
    ? settingsValue
    : defaultSettings(programs.find((program) => !program.archived)?.id ?? null);
  const reminder = isReminder(reminderValue)
    ? reminderValue
    : {
        enabled: settings.reminderEnabled,
        time: settings.reminderTime,
        title: "ShiftIron",
        body: "",
        lastFiredOn: settings.lastReminderOn,
      };
  if (reminder.lastFiredOn > settings.lastReminderOn) {
    settings.lastReminderOn = reminder.lastFiredOn;
  }
  const loaded: Snapshot = {
    exercises,
    programs,
    sessions,
    settings,
    reminder,
  };
  if (!migratedLowerB) {
    const { snapshot, changed } = migrateLowerB(loaded);
    if (changed) {
      await saveSnapshot(snapshot);
    }
    await db.put("kv", true, LOWER_B_MIGRATION_KEY);
    return snapshot;
  }
  return loaded;
}

function isSettings(value: unknown): value is Settings {
  return Boolean(value && typeof value === "object" && "shiftLoad" in value);
}

function isReminder(value: unknown): value is ReminderBlob {
  return Boolean(value && typeof value === "object" && "lastFiredOn" in value);
}
