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

export async function loadSnapshot(): Promise<Snapshot> {
  const db = await open();
  const seeded = await db.get("kv", "seeded");
  if (!seeded) {
    const snapshot = freshSnapshot();
    await saveSnapshot(snapshot);
    return snapshot;
  }
  const [exercises, programs, sessions, settingsValue, reminderValue] =
    await Promise.all([
      db.getAll("exercises"),
      db.getAll("programs"),
      db.getAll("sessions"),
      db.get("kv", "settings"),
      db.get("kv", "reminder"),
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
  return {
    exercises,
    programs,
    sessions,
    settings,
    reminder,
  };
}

function isSettings(value: unknown): value is Settings {
  return Boolean(value && typeof value === "object" && "shiftLoad" in value);
}

function isReminder(value: unknown): value is ReminderBlob {
  return Boolean(value && typeof value === "object" && "lastFiredOn" in value);
}
