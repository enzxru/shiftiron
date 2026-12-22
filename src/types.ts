export type ShiftLoad = "tour" | "patrol";

export type Muscle =
  | "quads"
  | "glutes"
  | "hamstrings"
  | "calves"
  | "adductors"
  | "abductors"
  | "chest"
  | "lats"
  | "upper-back"
  | "shoulders"
  | "biceps"
  | "triceps"
  | "core";

export type Gear =
  | { type: "barbell" }
  | { type: "dumbbell" }
  | { type: "cable"; anchor: "high" | "mid" | "low" }
  | { type: "belt" }
  | { type: "pullup" }
  | { type: "none" }
  | {
      type: "machine";
      pad: "seat" | "back" | "legpress" | "ghd" | "reverse-hyper" | "hip";
    };

export type Pose = {
  torso: number;
  thighL: number;
  kneeL: number;
  thighR: number;
  kneeR: number;
  armL: number;
  elbowL: number;
  armR: number;
  elbowR: number;
  hipX?: number;
  hipY?: number;
  plant: "feet" | "fixed";
  muscles: Muscle[];
  gear: Gear;
  arc: "knee" | "hip" | "elbow" | "shoulder";
};

export type Diagram = {
  id: string;
  name: string;
  start: Pose;
  end: Pose;
  startLabel: string;
  endLabel: string;
  motion: string;
};

export type LoadType = "weight" | "bodyweight";

export type Exercise = {
  id: string;
  name: string;
  equipment: string;
  muscles: Muscle[];
  cues: string[];
  diagramId: string;
  notes: string;
  customImage: string | null;
  defaultSets: number;
  repRange: string;
  restSeconds: number;
  load: LoadType;
  seeded: boolean;
};

export type ProgramDay = {
  id: string;
  name: string;
  focus: string;
  lowerBodyHeavy: boolean;
  exerciseIds: string[];
};

export type Program = {
  id: string;
  name: string;
  description: string;
  archived: boolean;
  createdAt: string;
  nextDayIndex: number;
  days: ProgramDay[];
};

export type SetLog = {
  id: string;
  weight: number | null;
  reps: number | null;
  rir: number | null;
  note: string;
  completed: boolean;
};

export type SessionExercise = {
  exerciseId: string;
  name: string;
  note: string;
  sets: SetLog[];
};

export type Session = {
  id: string;
  programId: string;
  programName: string;
  dayId: string;
  dayName: string;
  date: string;
  shiftLoad: ShiftLoad;
  startedAt: string;
  finishedAt: string | null;
  completed: boolean;
  exercises: SessionExercise[];
};

export type Settings = {
  activeProgramId: string | null;
  shiftLoad: ShiftLoad;
  reminderEnabled: boolean;
  reminderTime: string;
  restSeconds: number;
  patrolDismissedOn: string;
  activeSessionId: string | null;
  lastReminderOn: string;
};

export type ReminderBlob = {
  enabled: boolean;
  time: string;
  title: string;
  body: string;
  lastFiredOn: string;
};

export type BackupFile = {
  version: 1;
  exportedAt: string;
  app: "shiftiron";
  exercises: Exercise[];
  programs: Program[];
  sessions: Session[];
  settings: Settings;
};

export const MUSCLE_LABEL: Record<Muscle, string> = {
  quads: "Quads",
  glutes: "Glutes",
  hamstrings: "Hamstrings",
  calves: "Calves",
  adductors: "Adductors",
  abductors: "Abductors",
  chest: "Chest",
  lats: "Lats",
  "upper-back": "Upper back",
  shoulders: "Shoulders",
  biceps: "Biceps",
  triceps: "Triceps",
  core: "Core",
};

export const MUSCLES: Muscle[] = [
  "quads",
  "glutes",
  "hamstrings",
  "calves",
  "adductors",
  "abductors",
  "chest",
  "lats",
  "upper-back",
  "shoulders",
  "biceps",
  "triceps",
  "core",
];

export const FUEL = {
  kcal: 2000,
  protein: 130,
  carbs: 212,
  fat: 70,
  fatGuardrail: 85,
} as const;
