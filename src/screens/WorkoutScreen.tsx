import { Calendar, Check, Clock, PlayCircle } from "lucide-react";
import { useEffect, useRef, useState, type PointerEvent as ReactPointerEvent } from "react";
import { ExerciseSheet } from "@/components/ExerciseSheet.tsx";
import { Button } from "@/components/ui/button.tsx";
import { Textarea } from "@/components/ui/textarea.tsx";
import { alertRestDone } from "@/lib/audio.ts";
import { formatMinutes, formatShortDate, todayISO } from "@/lib/dates.ts";
import { formatSetLoad, previousTopSet, trimNumber } from "@/lib/training.ts";
import { useStore } from "@/state/store.tsx";
import type { Exercise, Session, SetLog } from "@/types.ts";

export function WorkoutScreen({ onDone }: { onDone: (summary?: string) => void }) {
  const store = useStore();
  const session = store.activeSession;
  const [openExercise, setOpenExercise] = useState<string | null>(
    session?.exercises.find((exercise) => exercise.sets.some((set) => !set.completed))
      ?.exerciseId ?? session?.exercises[0]?.exerciseId ?? null,
  );
  const [demoId, setDemoId] = useState<string | null>(null);
  const [editingDate, setEditingDate] = useState(false);
  const [confirmDiscard, setConfirmDiscard] = useState(false);
  const [confirmEmptyFinish, setConfirmEmptyFinish] = useState(false);
  const [elapsedMin, setElapsedMin] = useState(0);
  const [restDuration, setRestDuration] = useState(90);
  const demo = demoId ? store.exerciseById(demoId) ?? null : null;

  const startedAt = session?.startedAt ?? null;
  const isTodaySession = session ? session.date === todayISO() : false;

  useEffect(() => {
    if (!startedAt || !isTodaySession) return;
    const sync = () => {
      const start = Date.parse(startedAt);
      if (Number.isFinite(start)) {
        setElapsedMin(Math.max(0, Math.floor((Date.now() - start) / 60_000)));
      }
    };
    sync();
    const timer = window.setInterval(sync, 15_000);
    return () => window.clearInterval(timer);
  }, [startedAt, isTodaySession]);

  if (!session) {
    return (
      <div className="pt-6">
        <h1 className="text-2xl font-semibold">No session open</h1>
        <p className="mt-2 text-sm text-muted-foreground">Start tonight's day from the home screen.</p>
        <Button type="button" size="touch" className="mt-4" onClick={() => onDone()}>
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
  const pct = totalSets > 0 ? Math.min(100, Math.round((doneSets / totalSets) * 100)) : 0;

  const finishNow = () => {
    const durationPart = isTodaySession && elapsedMin > 0 ? ` · ${elapsedMin}m` : "";
    const summary = `Saved ${session.dayName} · ${doneSets} ${doneSets === 1 ? "set" : "sets"}${durationPart}`;
    store.completeSession(session.id);
    store.setRestUntil(null);
    onDone(summary);
  };

  return (
    <div className="flex flex-col gap-3">
      <header className="rounded-2xl border border-border bg-card p-3.5">
        <p className="truncate text-[11px] tracking-[0.18em] text-cyan uppercase">
          {session.programName}
        </p>
        <div className="mt-1 flex items-center justify-between gap-2">
          <h1 className="min-w-0 truncate text-2xl font-semibold">{session.dayName}</h1>
          <div className="flex shrink-0 items-center gap-1.5">
            {isTodaySession ? (
              <span className="nums inline-flex items-center gap-1 whitespace-nowrap rounded-full border border-border bg-obsidian px-2.5 py-1 text-xs text-steel">
                <Clock className="size-3 text-cyan" />
                {elapsedMin}m
              </span>
            ) : null}
            <span
              className={`nums whitespace-nowrap rounded-full px-2.5 py-1 text-xs font-semibold ${
                doneSets > 0 && doneSets === totalSets
                  ? "bg-ok/15 text-ok"
                  : "bg-obsidian text-cyan"
              }`}
            >
              {doneSets}/{totalSets} sets
            </span>
          </div>
        </div>

        {/* Live session progress bar */}
        <div className="mt-3 h-1.5 overflow-hidden rounded-full bg-obsidian">
          <div
            className={`h-full rounded-full transition-all duration-300 ${
              doneSets > 0 && doneSets === totalSets ? "bg-ok" : "bg-cyan"
            }`}
            style={{ width: `${pct}%` }}
          />
        </div>

        <div className="mt-2.5 flex items-center justify-between gap-2 text-xs text-muted-foreground">
          <span>Leave 1–2 RIR · 85 g fat hard stop</span>
          <button
            type="button"
            onClick={() => setEditingDate((open) => !open)}
            className="inline-flex shrink-0 items-center gap-1 font-medium text-cyan"
          >
            <Calendar className="size-3" />
            {isTodaySession ? "Today" : formatShortDate(session.date)}
          </button>
        </div>

        {editingDate ? (
          <div className="mt-2.5 flex items-center justify-between gap-3 border-t border-border pt-2.5 text-sm">
            <label htmlFor="workout-date" className="text-muted-foreground">
              Session date
            </label>
            <input
              id="workout-date"
              type="date"
              max={todayISO()}
              value={session.date}
              onChange={(event) => {
                if (event.target.value) store.setSessionDate(session.id, event.target.value);
              }}
              className="nums h-10 rounded-xl border border-input bg-obsidian px-3 text-sm text-foreground outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
            />
          </div>
        ) : null}
      </header>

      <RestBanner totalSeconds={restDuration} />

      {session.exercises.map((block, blockIndex) => {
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
            onStartRest={(seconds) => {
              setRestDuration(seconds);
              store.setRestUntil(Date.now() + seconds * 1000);
            }}
            onExerciseComplete={() => {
              const nextIncomplete =
                session.exercises
                  .slice(blockIndex + 1)
                  .find((item) => item.sets.some((set) => !set.completed)) ??
                session.exercises.find(
                  (item) =>
                    item.exerciseId !== block.exerciseId &&
                    item.sets.some((set) => !set.completed),
                );
              if (nextIncomplete) {
                setOpenExercise(nextIncomplete.exerciseId);
              }
            }}
          />
        );
      })}

      {confirmEmptyFinish ? (
        <div className="rounded-2xl border border-warn/40 bg-warn/10 p-3">
          <p className="text-sm">No sets are marked done yet. Finish and save an empty session anyway?</p>
          <div className="mt-3 flex gap-2">
            <Button type="button" size="touch" className="flex-1" onClick={finishNow}>
              Finish anyway
            </Button>
            <Button type="button" variant="outline" size="touch" className="flex-1" onClick={() => setConfirmEmptyFinish(false)}>
              Keep logging
            </Button>
          </div>
        </div>
      ) : (
        <Button
          type="button"
          size="touch"
          onClick={() => {
            if (doneSets === 0) {
              setConfirmEmptyFinish(true);
              return;
            }
            finishNow();
          }}
        >
          {doneSets > 0 && doneSets === totalSets ? "Finish session ✓" : "Finish session"}
        </Button>
      )}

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
  onStartRest,
  onExerciseComplete,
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
  onStartRest: (seconds: number) => void;
  onExerciseComplete: () => void;
}) {
  const store = useStore();
  const done = sets.filter((set) => set.completed).length;
  const allDone = sets.length > 0 && done === sets.length;
  const previousText = previous
    ? `Last ${formatSetLoad(previous.weight, previous.reps, template?.load)} @ RIR ${previous.rir ?? "—"} · ${formatShortDate(previous.date)}`
    : "No previous session — start conservative and leave 2 RIR.";

  return (
    <section
      className={`rounded-2xl border bg-card p-3 transition-colors ${
        allDone ? "border-ok/35" : open ? "border-cyan/40" : "border-border"
      }`}
    >
      <button type="button" className="flex w-full items-start justify-between gap-3 text-left" onClick={onToggle}>
        <span className="min-w-0">
          <span className="flex items-center gap-2 text-lg font-semibold">
            {allDone ? (
              <span className="inline-flex size-5 shrink-0 items-center justify-center rounded-full bg-ok/15 text-ok">
                <Check className="size-3.5" />
              </span>
            ) : null}
            <span className="truncate">{name}</span>
          </span>
          <span className="mt-1 block text-sm text-steel">{previousText}</span>
        </span>
        <span
          className={`nums shrink-0 rounded-full px-2.5 py-1 text-xs font-medium ${
            allDone ? "bg-ok/15 text-ok" : "bg-obsidian text-cyan"
          }`}
        >
          {done}/{sets.length}
        </span>
      </button>
      {open ? (
        <div className="mt-3 flex flex-col gap-3">
          <div className="flex items-center justify-between gap-3">
            <p className="text-sm text-muted-foreground">
              {template ? `${template.repRange} · rest ${template.restSeconds}s` : "Custom"}
            </p>
            <Button type="button" variant="outline" className="h-10 gap-1.5 rounded-xl px-3.5 text-sm" onClick={onDemo}>
              <PlayCircle className="size-4 text-cyan" />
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
                const remainingBefore = sets.filter((item) => !item.completed).length;
                const willCompleteAll = !set.completed && remainingBefore === 1;
                store.logSet(session.id, exerciseId, set.id);
                onStartRest(template?.restSeconds ?? store.settings.restSeconds);
                if (willCompleteAll) onExerciseComplete();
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
            className="rounded-xl bg-obsidian"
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
        className={`flex min-h-14 items-center justify-between rounded-xl border px-3 py-3 text-left transition-colors ${
          set.completed
            ? "border-ok/30 bg-ok/5"
            : "border-transparent bg-obsidian"
        }`}
      >
        <span className="flex items-center gap-2 text-sm text-muted-foreground">
          {set.completed ? (
            <span className="inline-flex size-5 items-center justify-center rounded-full bg-ok/15 text-ok">
              <Check className="size-3.5" />
            </span>
          ) : null}
          <span>Set {index + 1}</span>
        </span>
        <span className={`nums text-base ${set.completed ? "text-foreground" : "text-muted-foreground"}`}>
          {formatSetLoad(set.weight, set.reps, load)} · RIR {set.rir ?? "—"}
        </span>
      </button>
    );
  }
  const repsReady = (set.reps ?? 0) > 0;
  const rir = set.rir ?? 2;
  return (
    <div ref={editor} className="rounded-xl border border-cyan/35 bg-obsidian/40 p-3">
      <div className="mb-2 flex items-center justify-between">
        <p className="text-sm font-medium text-cyan">Set {index + 1}</p>
        <button type="button" className="min-h-10 px-2 text-xs text-muted-foreground hover:text-foreground" onClick={onRemove}>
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
            className={`h-11 rounded-xl text-sm font-semibold transition-colors ${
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
              className={`h-14 rounded-xl text-lg font-semibold transition-colors ${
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

function RestBanner({ totalSeconds }: { totalSeconds: number }) {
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
  const pct = Math.min(100, Math.max(0, Math.round((remaining / Math.max(1, totalSeconds)) * 100)));

  const adjust = (deltaSec: number) => {
    const next = until + deltaSec * 1000;
    if (next <= Date.now()) {
      store.setRestUntil(null);
    } else {
      store.setRestUntil(next);
    }
  };

  return (
    <div className="sticky top-0 z-30 -mx-4 bg-obsidian/95 px-4 py-2 backdrop-blur">
      <div className="overflow-hidden rounded-xl bg-cyan text-primary-foreground shadow-lg">
        <div className="flex items-center justify-between gap-2 px-4 py-3">
          <div>
            <p className="text-[11px] font-semibold tracking-wider uppercase opacity-80">Rest</p>
            <p className="nums text-3xl leading-none font-semibold">{formatMinutes(remaining)}</p>
          </div>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => adjust(-15)}
              className="h-11 rounded-xl bg-primary-foreground/15 px-3 text-sm font-semibold transition-colors hover:bg-primary-foreground/25"
            >
              −15s
            </button>
            <button
              type="button"
              onClick={() => adjust(30)}
              className="h-11 rounded-xl bg-primary-foreground/15 px-3 text-sm font-semibold transition-colors hover:bg-primary-foreground/25"
            >
              +30s
            </button>
            <Button
              type="button"
              variant="secondary"
              className="h-11 rounded-xl px-3.5 text-sm font-semibold"
              onClick={() => store.setRestUntil(null)}
            >
              Skip
            </Button>
          </div>
        </div>
        <div className="h-1 bg-primary-foreground/20">
          <div
            className="h-full bg-primary-foreground/75 transition-all duration-200"
            style={{ width: `${pct}%` }}
          />
        </div>
      </div>
    </div>
  );
}
