import { useEffect, useRef, useState, type PointerEvent as ReactPointerEvent } from "react";
import { ExerciseSheet } from "@/components/ExerciseSheet.tsx";
import { Button } from "@/components/ui/button.tsx";
import { Textarea } from "@/components/ui/textarea.tsx";
import { alertRestDone } from "@/lib/audio.ts";
import { formatMinutes, formatShortDate, todayISO } from "@/lib/dates.ts";
import { formatSetLoad, previousTopSet, trimNumber } from "@/lib/training.ts";
import { useStore } from "@/state/store.tsx";
import type { Exercise, Session, SetLog } from "@/types.ts";

export function WorkoutScreen({ onDone }: { onDone: () => void }) {
  const store = useStore();
  const session = store.activeSession;
  const [openExercise, setOpenExercise] = useState<string | null>(
    session?.exercises.find((exercise) => exercise.sets.some((set) => !set.completed))
      ?.exerciseId ?? session?.exercises[0]?.exerciseId ?? null,
  );
  const [demoId, setDemoId] = useState<string | null>(null);
  const [confirmDiscard, setConfirmDiscard] = useState(false);
  const demo = demoId ? store.exerciseById(demoId) ?? null : null;

  if (!session) {
    return (
      <div className="pt-6">
        <h1 className="text-2xl font-semibold">No session open</h1>
        <p className="mt-2 text-sm text-muted-foreground">Start tonight's day from the home screen.</p>
        <Button type="button" size="touch" className="mt-4" onClick={onDone}>
          Back to today
        </Button>
      </div>
    );
  }

  const doneSets = session.exercises.reduce(
    (sum, exercise) => sum + exercise.sets.filter((set) => set.completed).length,
    0,
  );
  const totalSets = session.exercises.reduce((sum, exercise) => sum + exercise.sets.length, 0);

  return (
    <div className="flex flex-col gap-3">
      <header className="pt-2">
        <p className="text-[11px] tracking-[0.18em] text-cyan uppercase">
          {session.programName} · {doneSets}/{totalSets} sets
        </p>
        <h1 className="text-2xl font-semibold">{session.dayName}</h1>
        <label className="mt-2 flex items-center justify-between gap-3 text-sm text-muted-foreground" htmlFor="workout-date">
          Session date
          <input
            id="workout-date"
            type="date"
            max={todayISO()}
            value={session.date}
            onChange={(event) => {
              if (event.target.value) store.setSessionDate(session.id, event.target.value);
            }}
            className="nums h-11 rounded-xl border border-input bg-obsidian px-3 text-base text-foreground outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
            style={{ colorScheme: "dark" }}
          />
        </label>
        <p className="mt-2 text-sm text-muted-foreground">Leave 1–2 RIR. Fat hard stop 85 g after you eat.</p>
      </header>
      <RestBanner />
      {session.exercises.map((block) => {
        const template = store.exerciseById(block.exerciseId);
        const previous = previousTopSet(store.sessions, block.exerciseId, session.id);
        return (
          <ExerciseCard
            key={block.exerciseId}
            session={session}
            exerciseId={block.exerciseId}
            name={template?.name ?? block.name}
            template={template}
            note={block.note}
            sets={block.sets}
            open={openExercise === block.exerciseId}
            previous={previous}
            onToggle={() =>
              setOpenExercise((current) => (current === block.exerciseId ? null : block.exerciseId))
            }
            onDemo={() => setDemoId(block.exerciseId)}
          />
        );
      })}
      <Button
        type="button"
        size="touch"
        onClick={() => {
          store.completeSession(session.id);
          store.setRestUntil(null);
          onDone();
        }}
      >
        Finish session
      </Button>
      {confirmDiscard ? (
        <div className="rounded-2xl border border-destructive/40 p-3">
          <p className="text-sm">Discard this session? Logged sets from tonight are removed. Older history stays.</p>
          <div className="mt-3 flex gap-2">
            <Button
              type="button"
              variant="destructive"
              size="touch"
              className="flex-1"
              onClick={() => {
                store.discardSession(session.id);
                store.setRestUntil(null);
                onDone();
              }}
            >
              Discard
            </Button>
            <Button type="button" variant="outline" size="touch" className="flex-1" onClick={() => setConfirmDiscard(false)}>
              Keep logging
            </Button>
          </div>
        </div>
      ) : (
        <Button type="button" variant="ghost" size="touch" onClick={() => setConfirmDiscard(true)}>
          Discard session
        </Button>
      )}
      <ExerciseSheet exercise={demo} open={Boolean(demo)} onOpenChange={(open) => !open && setDemoId(null)} />
    </div>
  );
}

function ExerciseCard({
  session,
  exerciseId,
  name,
  template,
  note,
  sets,
  open,
  previous,
  onToggle,
  onDemo,
}: {
  session: Session;
  exerciseId: string;
  name: string;
  template: Exercise | undefined;
  note: string;
  sets: SetLog[];
  open: boolean;
  previous: ReturnType<typeof previousTopSet>;
  onToggle: () => void;
  onDemo: () => void;
}) {
  const store = useStore();
  const done = sets.filter((set) => set.completed).length;
  const previousText = previous
    ? `Last ${formatSetLoad(previous.weight, previous.reps, template?.load)} @ RIR ${previous.rir ?? "—"} · ${formatShortDate(previous.date)}`
    : "No previous session — start conservative and leave 2 RIR.";

  return (
    <section className="rounded-2xl border border-border bg-card p-3">
      <button type="button" className="flex w-full items-start justify-between gap-3 text-left" onClick={onToggle}>
        <span>
          <span className="block text-lg font-semibold">{name}</span>
          <span className="mt-1 block text-sm text-steel">{previousText}</span>
        </span>
        <span className="nums shrink-0 rounded-full bg-obsidian px-2.5 py-1 text-xs text-cyan">
          {done}/{sets.length}
        </span>
      </button>
      {open ? (
        <div className="mt-3 flex flex-col gap-3">
          <div className="flex items-center justify-between gap-3">
            <p className="text-sm text-muted-foreground">
              {template ? `${template.repRange} · rest ${template.restSeconds}s` : "Custom"}
            </p>
            <Button type="button" variant="outline" className="h-10 rounded-xl px-4 text-sm" onClick={onDemo}>
              Demo
            </Button>
          </div>
          {sets.map((set, index) => (
            <SetRow
              key={set.id}
              index={index}
              set={set}
              primary={index === sets.findIndex((item) => !item.completed)}
              load={template?.load ?? "weight"}
              onChange={(patch) => store.updateSet(session.id, exerciseId, set.id, patch)}
              onLog={() => {
                store.logSet(session.id, exerciseId, set.id);
                store.setRestUntil(Date.now() + (template?.restSeconds ?? store.settings.restSeconds) * 1000);
              }}
              onRemove={() => store.removeSet(session.id, exerciseId, set.id)}
            />
          ))}
          <Button type="button" variant="outline" size="touch" onClick={() => store.addSet(session.id, exerciseId)}>
            Add set
          </Button>
          <Textarea
            value={note}
            placeholder="Notes for this exercise"
            onChange={(event) => store.updateExerciseNote(session.id, exerciseId, event.target.value)}
          />
        </div>
      ) : null}
    </section>
  );
}

function SetRow({
  index,
  set,
  primary,
  load,
  onChange,
  onLog,
  onRemove,
}: {
  index: number;
  set: SetLog;
  primary: boolean;
  load: "weight" | "bodyweight";
  onChange: (patch: Partial<SetLog>) => void;
  onLog: () => void;
  onRemove: () => void;
}) {
  const [editing, setEditing] = useState(false);
  const [plate, setPlate] = useState(5);
  const editor = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!primary || set.completed || editing) return;
    editor.current?.scrollIntoView({ block: "nearest", behavior: "smooth" });
  }, [primary, set.completed, editing]);
  if (!editing && (!primary || set.completed)) {
    return (
      <button
        type="button"
        onClick={() => setEditing(true)}
        className="flex min-h-14 items-center justify-between rounded-xl bg-obsidian px-3 py-3 text-left"
      >
        <span className="text-sm text-muted-foreground">Set {index + 1}</span>
        <span className="nums text-base">
          {formatSetLoad(set.weight, set.reps, load)} · RIR {set.rir ?? "—"}
        </span>
      </button>
    );
  }
  const repsReady = (set.reps ?? 0) > 0;
  const rir = set.rir ?? 2;
  return (
    <div ref={editor} className="rounded-xl border border-border p-3">
      <div className="mb-2 flex items-center justify-between">
        <p className="text-sm font-medium">Set {index + 1}</p>
        <button type="button" className="min-h-11 px-2 text-xs text-muted-foreground" onClick={onRemove}>
          Remove
        </button>
      </div>
      <TapValue
        label={load === "bodyweight" ? "Added weight" : "Weight"}
        value={set.weight}
        empty={load === "bodyweight" ? "BW" : "—"}
        unit="lb"
        step={plate}
        onChange={(weight) => onChange({ weight })}
      />
      <div className="mt-2 grid grid-cols-3 gap-2" role="group" aria-label="Weight step">
        {[2.5, 5, 10].map((size) => (
          <button
            key={size}
            type="button"
            aria-pressed={plate === size}
            onClick={() => setPlate(size)}
            className={`h-11 rounded-xl text-sm font-semibold ${
              plate === size ? "bg-cyan text-primary-foreground" : "bg-secondary text-foreground"
            }`}
          >
            {trimNumber(size)} lb
          </button>
        ))}
      </div>
      <TapValue
        label="Reps"
        value={set.reps}
        empty="—"
        unit=""
        step={1}
        onChange={(reps) => onChange({ reps })}
      />
      <div className="mt-3">
        <p className="mb-1 text-xs tracking-wide text-muted-foreground uppercase" id={`rir-${set.id}`}>
          Reps in reserve
        </p>
        <div role="radiogroup" aria-labelledby={`rir-${set.id}`} className="grid grid-cols-5 gap-1.5">
          {[0, 1, 2, 3, 4].map((choice) => (
            <button
              key={choice}
              type="button"
              role="radio"
              aria-checked={set.rir === choice}
              onClick={() => onChange({ rir: choice })}
              className={`h-14 rounded-xl text-lg font-semibold ${
                set.rir === choice
                  ? "bg-cyan text-primary-foreground"
                  : choice === 1 || choice === 2
                    ? "bg-accent text-foreground"
                    : "bg-secondary text-foreground"
              }`}
            >
              {choice === 4 ? "4+" : choice}
            </button>
          ))}
        </div>
        {rir === 0 ? (
          <p className="mt-1 text-xs text-warn">0 RIR is a grind. On these nights, leave 1–2.</p>
        ) : (
          <p className="mt-1 text-xs text-muted-foreground">Hold − or + to keep moving. Target is 1–2 RIR.</p>
        )}
      </div>
      <Button
        type="button"
        size="touch"
        className="mt-3 w-full"
        disabled={!repsReady}
        onClick={() => {
          if (set.rir == null) onChange({ rir });
          onLog();
          setEditing(false);
        }}
      >
        {repsReady ? `Log set · ${rir === 4 ? "4+" : rir} RIR` : "Add reps"}
      </Button>
    </div>
  );
}

function TapValue({
  label,
  value,
  empty,
  unit,
  step,
  onChange,
}: {
  label: string;
  value: number | null;
  empty: string;
  unit: string;
  step: number;
  onChange: (value: number) => void;
}) {
  const valueRef = useRef(value);
  useEffect(() => {
    valueRef.current = value;
  }, [value]);
  const timers = useRef<{ delay?: number; repeat?: number }>({});
  const stop = () => {
    window.clearTimeout(timers.current.delay);
    window.clearInterval(timers.current.repeat);
    timers.current = {};
  };
  useEffect(() => stop, []);
  const bump = (dir: number) => {
    const base = valueRef.current ?? 0;
    const next = Math.max(0, Math.round((base + dir * step) * 4) / 4);
    valueRef.current = next;
    onChange(next);
  };
  const start = (dir: number) => (event: ReactPointerEvent<HTMLButtonElement>) => {
    event.preventDefault();
    stop();
    bump(dir);
    timers.current.delay = window.setTimeout(() => {
      timers.current.repeat = window.setInterval(() => bump(dir), 80);
    }, 320);
  };
  return (
    <div className="mt-3">
      <p className="text-xs tracking-wide text-muted-foreground uppercase">{label}</p>
      <div className="mt-1 grid grid-cols-[4.5rem_1fr_4.5rem] items-center gap-2">
        <button
          type="button"
          aria-label={`Decrease ${label}`}
          className="h-14 touch-none rounded-xl bg-secondary text-2xl font-semibold select-none"
          onPointerDown={start(-1)}
          onPointerUp={stop}
          onPointerLeave={stop}
          onPointerCancel={stop}
          onContextMenu={(event) => event.preventDefault()}
        >
          −
        </button>
        <p className="nums text-center text-3xl leading-none" aria-live="polite">
          {value == null ? empty : trimNumber(value)}
          {unit && value != null ? <span className="ml-1 text-base text-muted-foreground">{unit}</span> : null}
        </p>
        <button
          type="button"
          aria-label={`Increase ${label}`}
          className="h-14 touch-none rounded-xl bg-cyan text-2xl font-semibold text-primary-foreground select-none"
          onPointerDown={start(1)}
          onPointerUp={stop}
          onPointerLeave={stop}
          onPointerCancel={stop}
          onContextMenu={(event) => event.preventDefault()}
        >
          +
        </button>
      </div>
    </div>
  );
}

function RestBanner() {
  const store = useStore();
  const until = store.restUntil;
  const [remaining, setRemaining] = useState(0);
  const fired = useRef(false);

  useEffect(() => {
    if (!until) return;
    fired.current = false;
    const sync = () => {
      const left = Math.max(0, Math.ceil((until - Date.now()) / 1000));
      setRemaining(left);
      if (left <= 0 && !fired.current) {
        fired.current = true;
        store.setRestUntil(null);
        alertRestDone();
      }
    };
    sync();
    const timer = window.setInterval(sync, 200);
    return () => window.clearInterval(timer);
  }, [until, store]);

  if (!until || remaining <= 0) return null;
  return (
    <div className="sticky top-0 z-30 -mx-4 bg-obsidian/95 px-4 py-2 backdrop-blur">
      <div className="flex items-center justify-between rounded-xl bg-cyan px-4 py-3 text-primary-foreground shadow-lg">
        <div>
          <p className="text-xs tracking-wide uppercase">Rest</p>
          <p className="nums text-3xl font-semibold">{formatMinutes(remaining)}</p>
        </div>
        <Button type="button" variant="secondary" size="touch" onClick={() => store.setRestUntil(null)}>
          Skip
        </Button>
      </div>
    </div>
  );
}
