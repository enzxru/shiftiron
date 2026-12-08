import { useEffect, useRef, useState } from "react";
import { ExerciseSheet } from "@/components/ExerciseSheet.tsx";
import { Button } from "@/components/ui/button.tsx";
import { Textarea } from "@/components/ui/textarea.tsx";
import { alertRestDone } from "@/lib/audio.ts";
import { formatMinutes, formatShortDate } from "@/lib/dates.ts";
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
        <p className="text-sm text-muted-foreground">Leave 1–2 RIR. Fat hard stop 85 g after you eat.</p>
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
              className="h-12 flex-1"
              onClick={() => {
                store.discardSession(session.id);
                store.setRestUntil(null);
                onDone();
              }}
            >
              Discard
            </Button>
            <Button type="button" variant="outline" className="h-12 flex-1" onClick={() => setConfirmDiscard(false)}>
              Keep logging
            </Button>
          </div>
        </div>
      ) : (
        <Button type="button" variant="ghost" className="h-11" onClick={() => setConfirmDiscard(true)}>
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
        <span className="nums rounded-full bg-obsidian px-2 py-1 text-xs text-cyan">
          {done}/{sets.length}
        </span>
      </button>
      {open ? (
        <div className="mt-3 flex flex-col gap-3">
          <div className="flex gap-2">
            <Button type="button" variant="outline" className="h-11 flex-1" onClick={onDemo}>
              Demo
            </Button>
            <p className="flex flex-1 items-center text-xs text-muted-foreground">
              {template ? `${template.repRange} · rest ${template.restSeconds}s` : "Custom"}
            </p>
          </div>
          {sets.map((set, index) => (
            <SetRow
              key={set.id}
              index={index}
              set={set}
              load={template?.load ?? "weight"}
              onChange={(patch) => store.updateSet(session.id, exerciseId, set.id, patch)}
              onLog={() => {
                store.logSet(session.id, exerciseId, set.id);
                store.setRestUntil(Date.now() + (template?.restSeconds ?? store.settings.restSeconds) * 1000);
              }}
              onRemove={() => store.removeSet(session.id, exerciseId, set.id)}
            />
          ))}
          <Button type="button" variant="outline" className="h-11" onClick={() => store.addSet(session.id, exerciseId)}>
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
  load,
  onChange,
  onLog,
  onRemove,
}: {
  index: number;
  set: SetLog;
  load: "weight" | "bodyweight";
  onChange: (patch: Partial<SetLog>) => void;
  onLog: () => void;
  onRemove: () => void;
}) {
  const [editing, setEditing] = useState(!set.completed);
  if (set.completed && !editing) {
    return (
      <button
        type="button"
        onClick={() => setEditing(true)}
        className="flex items-center justify-between rounded-xl bg-obsidian px-3 py-3 text-left"
      >
        <span className="text-sm text-muted-foreground">Set {index + 1}</span>
        <span className="nums text-base">
          {formatSetLoad(set.weight, set.reps, load)} · RIR {set.rir ?? "—"}
        </span>
      </button>
    );
  }
  const canLog = (set.reps ?? 0) > 0 && set.rir != null;
  return (
    <div className="rounded-xl border border-border p-3">
      <div className="mb-2 flex items-center justify-between">
        <p className="text-sm font-medium">Set {index + 1}</p>
        <button type="button" className="text-xs text-muted-foreground" onClick={onRemove}>
          Remove
        </button>
      </div>
      <Stepper
        label={load === "bodyweight" ? "Added weight (lb)" : "Weight (lb)"}
        value={set.weight}
        placeholder={load === "bodyweight" ? "BW" : "0"}
        onChange={(weight) => onChange({ weight })}
        steps={[-5, -2.5, 2.5, 5]}
      />
      <Stepper
        label="Reps"
        value={set.reps}
        placeholder="0"
        onChange={(reps) => onChange({ reps })}
        steps={[-1, 1]}
      />
      <div className="mt-2">
        <p className="mb-1 text-xs tracking-wide text-muted-foreground uppercase" id={`rir-${set.id}`}>
          Reps in reserve
        </p>
        <div role="radiogroup" aria-labelledby={`rir-${set.id}`} className="grid grid-cols-5 gap-1">
          {[0, 1, 2, 3, 4].map((rir) => (
            <button
              key={rir}
              type="button"
              role="radio"
              aria-checked={set.rir === rir}
              onClick={() => onChange({ rir })}
              className={`h-12 rounded-xl text-base font-semibold ${
                set.rir === rir
                  ? "bg-cyan text-primary-foreground"
                  : rir === 1 || rir === 2
                    ? "bg-accent text-foreground"
                    : "bg-secondary text-foreground"
              }`}
            >
              {rir === 4 ? "4+" : rir}
            </button>
          ))}
        </div>
        {set.rir === 0 ? (
          <p className="mt-1 text-xs text-warn">0 RIR is a grind. On these nights, leave 1–2.</p>
        ) : (
          <p className="mt-1 text-xs text-muted-foreground">Highlighted band is the target: 1–2 RIR.</p>
        )}
      </div>
      <Button
        type="button"
        size="touch"
        className="mt-3 w-full"
        disabled={!canLog}
        onClick={() => {
          onLog();
          setEditing(false);
        }}
      >
        {canLog ? "Log set" : "Enter reps and RIR"}
      </Button>
    </div>
  );
}

function Stepper({
  label,
  value,
  placeholder,
  steps,
  onChange,
}: {
  label: string;
  value: number | null;
  placeholder: string;
  steps: number[];
  onChange: (value: number | null) => void;
}) {
  const [text, setText] = useState(value == null ? "" : trimNumber(value));
  const field = useRef<HTMLInputElement>(null);
  const shown = text;
  useEffect(() => {
    if (field.current && document.activeElement === field.current) return;
    setText(value == null ? "" : trimNumber(value));
  }, [value]);
  const apply = (next: number | null) => {
    onChange(next);
    setText(next == null ? "" : trimNumber(next));
  };
  return (
    <div className="mt-2">
      <label className="text-xs tracking-wide text-muted-foreground uppercase">{label}</label>
      <div className="mt-1 flex items-center gap-1">
        {steps.filter((step) => step < 0).map((step) => (
          <Button
            key={step}
            type="button"
            variant="outline"
            className="h-12 w-12 shrink-0 px-0"
            onClick={() => apply(Math.max(0, (value ?? 0) + step))}
          >
            {step}
          </Button>
        ))}
        <input
          ref={field}
          inputMode="decimal"
          value={shown}
          placeholder={placeholder}
          aria-label={label}
          onChange={(event) => {
            setText(event.target.value);
            const parsed = Number(event.target.value);
            if (event.target.value.trim() === "") onChange(null);
            else if (Number.isFinite(parsed) && parsed >= 0) onChange(Math.round(parsed * 100) / 100);
          }}
          className="nums h-14 min-w-0 flex-1 rounded-xl border border-input bg-obsidian text-center text-2xl outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
        />
        {steps.filter((step) => step > 0).map((step) => (
          <Button
            key={step}
            type="button"
            variant="outline"
            className="h-12 w-12 shrink-0 px-0"
            onClick={() => apply((value ?? 0) + step)}
          >
            +{step}
          </Button>
        ))}
      </div>
    </div>
  );
}

function RestBanner() {
  const store = useStore();
  const until = store.restUntil;
  const [now, setNow] = useState(() => Date.now());
  const fired = useRef(false);

  useEffect(() => {
    if (!until) return;
    fired.current = false;
    const timer = window.setInterval(() => setNow(Date.now()), 200);
    return () => window.clearInterval(timer);
  }, [until]);

  useEffect(() => {
    if (!until || fired.current) return;
    if (Date.now() < until) return;
    fired.current = true;
    store.setRestUntil(null);
    alertRestDone();
  }, [until, now, store]);

  if (!until) return null;
  const remaining = Math.max(0, Math.ceil((until - now) / 1000));
  if (remaining <= 0) return null;
  return (
    <div className="sticky top-2 z-30 flex items-center justify-between rounded-2xl bg-cyan px-4 py-3 text-primary-foreground shadow-lg">
      <div>
        <p className="text-xs tracking-wide uppercase">Rest</p>
        <p className="nums text-3xl font-semibold">{formatMinutes(remaining)}</p>
      </div>
      <Button type="button" variant="secondary" className="h-12" onClick={() => store.setRestUntil(null)}>
        Skip
      </Button>
    </div>
  );
}
