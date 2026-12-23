import { Calendar, ChevronRight, PlayCircle } from "lucide-react";
import { useEffect, useState } from "react";
import { ExerciseSheet } from "@/components/ExerciseSheet.tsx";
import { ShiftFuelCard } from "@/components/ShiftFuelCard.tsx";
import { Button } from "@/components/ui/button.tsx";
import { formatClock, formatShortDate, todayISO } from "@/lib/dates.ts";
import { sessionsLast7Days, shiftLabel } from "@/lib/training.ts";
import { useStore } from "@/state/store.tsx";
import type { Exercise, ShiftLoad } from "@/types.ts";

export function TodayScreen({
  onStart,
  onPlans,
  onHistory,
}: {
  onStart: (date: string, dayId: string) => void;
  onPlans: () => void;
  onHistory: () => void;
}) {
  const store = useStore();
  const [now, setNow] = useState(() => new Date());
  const [sessionDate, setSessionDate] = useState(() => todayISO());
  const [editingDate, setEditingDate] = useState(false);
  const [dayId, setDayId] = useState<string | null>(null);
  const [demo, setDemo] = useState<Exercise | null>(null);

  useEffect(() => {
    const timer = window.setInterval(() => setNow(new Date()), 30_000);
    return () => window.clearInterval(timer);
  }, []);

  const today = todayISO(now);
  const program = store.activeProgram;
  const queued = store.nextDay;
  const day = program?.days.find((item) => item.id === dayId) ?? queued;
  const loggingPast = sessionDate < today;
  const isQueuedDay = Boolean(day && queued && day.id === queued.id);
  const canDefer = Boolean(!loggingPast && isQueuedDay && day?.lowerBodyHeavy);
  const patrolWarn =
    canDefer &&
    store.settings.shiftLoad === "patrol" &&
    store.settings.patrolDismissedOn !== today;

  const completedSessions = store.sessions
    .filter((s) => s.completed)
    .sort((a, b) => b.date.localeCompare(a.date) || b.startedAt.localeCompare(a.startedAt));
  const lastSession = completedSessions[0] ?? null;
  const weekCount = sessionsLast7Days(store.sessions, today);

  const handleDefer = () => {
    setDayId(null);
    store.deferHeavyDay();
  };

  return (
    <div className="flex flex-col gap-4">
      <header className="pt-1">
        <div className="flex items-start justify-between gap-3">
          <div>
            <p className="text-[11px] tracking-[0.22em] text-cyan uppercase">Main Line · Paoli</p>
            <h1 className="text-3xl font-semibold tracking-tight">ShiftIron</h1>
          </div>
          <time
            className="nums shrink-0 whitespace-nowrap rounded-full border border-border bg-card px-3 py-1 text-xs font-medium text-steel"
            dateTime={now.toISOString()}
          >
            {formatClock(now)}
          </time>
        </div>
        <p className="mt-1 text-sm text-muted-foreground">
          GSK 2:30–10:30 · gym window ~11:00 PM
        </p>
      </header>

      <div
        role="radiogroup"
        aria-label="Today's step load"
        className="grid grid-cols-2 gap-2 rounded-2xl border border-border bg-card p-1"
      >
        <ShiftOption
          current={store.settings.shiftLoad}
          value="tour"
          title="Tour day"
          detail="~5,000 steps"
          onSelect={store.setShiftLoad}
        />
        <ShiftOption
          current={store.settings.shiftLoad}
          value="patrol"
          title="Patrol day"
          detail="~10,000 steps"
          onSelect={store.setShiftLoad}
        />
      </div>

      {lastSession ? (
        <button
          type="button"
          onClick={onHistory}
          className="flex items-center justify-between gap-3 rounded-2xl border border-border bg-card px-4 py-3 text-left transition-colors hover:border-cyan/40"
        >
          <div className="min-w-0">
            <p className="text-[11px] tracking-[0.16em] text-steel uppercase">
              Last 7 days · <span className="nums text-cyan">{weekCount}</span> {weekCount === 1 ? "session" : "sessions"}
            </p>
            <p className="mt-0.5 truncate text-sm text-foreground">
              Last: {lastSession.dayName} · {formatShortDate(lastSession.date)}
            </p>
          </div>
          <ChevronRight className="size-4 shrink-0 text-muted-foreground" />
        </button>
      ) : null}

      <section className="rounded-2xl border border-border bg-card p-4">
        <div className="flex items-center justify-between gap-2">
          <p className="text-[11px] tracking-[0.18em] text-steel uppercase">
            {loggingPast || !isQueuedDay ? "Logging" : "Up next"}
          </p>
          {program && day ? (
            <span className="text-xs text-muted-foreground">
              {day.exerciseIds.length} exercises · ~45–55m
            </span>
          ) : null}
        </div>

        {program && day ? (
          <>
            <h2 className="mt-1 text-2xl font-semibold">{day.name}</h2>
            <p className="mt-1 text-sm text-muted-foreground">
              {program.name} · {day.focus}
            </p>

            {/* Quick split rotation selector */}
            {!store.activeSession && program.days.length > 1 ? (
              <div
                role="tablist"
                aria-label="Choose plan day"
                className="mt-3 grid grid-cols-2 gap-1.5"
              >
                {program.days.map((item) => {
                  const selected = item.id === day.id;
                  const isNext = item.id === queued?.id;
                  return (
                    <button
                      key={item.id}
                      type="button"
                      role="tab"
                      aria-selected={selected}
                      onClick={() => setDayId(item.id === queued?.id ? null : item.id)}
                      className={`flex items-center justify-between gap-2 rounded-xl border px-3 py-2 text-left text-xs font-medium transition-colors ${
                        selected
                          ? "border-cyan/60 bg-accent text-foreground"
                          : "border-border bg-obsidian/70 text-muted-foreground hover:text-foreground"
                      }`}
                    >
                      <span className="truncate">{item.name}</span>
                      {isNext ? (
                        <span className="shrink-0 rounded-full bg-cyan/15 px-1.5 py-0.5 text-[10px] font-semibold text-cyan">
                          Next
                        </span>
                      ) : null}
                    </button>
                  );
                })}
              </div>
            ) : null}

            <p className="mt-3 text-xs text-steel">
              {day.lowerBodyHeavy ? "Heavy lower" : "Upper or lighter"} · {shiftLabel(store.settings.shiftLoad)} · Tap any exercise for demo
            </p>

            <ol className="mt-2.5 space-y-1.5">
              {day.exerciseIds.map((id, index) => {
                const exercise = store.exerciseById(id);
                return (
                  <li key={id}>
                    <button
                      type="button"
                      disabled={!exercise}
                      onClick={() => exercise && setDemo(exercise)}
                      className="flex w-full items-center justify-between gap-3 rounded-xl bg-obsidian/70 px-3 py-2.5 text-left text-sm transition-colors hover:bg-obsidian disabled:opacity-60"
                    >
                      <span className="flex min-w-0 items-center gap-2">
                        <span className="nums text-xs text-steel">{index + 1}.</span>
                        <span className="truncate text-foreground">{exercise?.name ?? "Missing exercise"}</span>
                      </span>
                      <span className="flex shrink-0 items-center gap-2 text-xs text-muted-foreground">
                        <span className="nums">
                          {exercise ? `${exercise.defaultSets}×${exercise.repRange}` : ""}
                        </span>
                        {exercise ? <PlayCircle className="size-3.5 text-cyan/80" /> : null}
                      </span>
                    </button>
                  </li>
                );
              })}
            </ol>
          </>
        ) : (
          <div className="mt-2">
            <h2 className="text-xl font-semibold">No day queued</h2>
            <p className="mt-2 text-sm leading-6 text-muted-foreground">
              The active plan is empty or archived. Open Plans and switch one on, or build a new block.
            </p>
          </div>
        )}

        {patrolWarn ? (
          <div className="mt-4 rounded-xl border border-warn/40 bg-warn/10 p-3">
            <p className="text-sm leading-6">
              Vehicle patrol already put ~10,000 steps on the legs. This is a heavy lower day. Defer it one tap, or train it anyway and keep 2 reps in reserve.
            </p>
            <div className="mt-3 flex gap-2">
              <Button type="button" size="touch" className="flex-1" onClick={handleDefer}>
                Defer tonight
              </Button>
              <Button type="button" variant="outline" size="touch" className="flex-1" onClick={store.dismissPatrol}>
                Train it
              </Button>
            </div>
          </div>
        ) : null}

        <div className="mt-4 flex flex-col gap-2">
          {store.activeSession ? (
            <Button type="button" size="touch" onClick={() => onStart(sessionDate, day?.id ?? "")}>
              Resume {store.activeSession.dayName}
            </Button>
          ) : (
            <>
              <Button
                type="button"
                size="touch"
                disabled={!day || day.exerciseIds.length === 0 || sessionDate > today}
                onClick={() => day && onStart(sessionDate, day.id)}
              >
                {loggingPast ? `Log for ${formatShortDate(sessionDate)}` : "Start session"}
              </Button>

              {/* Compact collapsible date selector for logging past days */}
              <div className="rounded-xl border border-border bg-obsidian/60 px-3 py-2">
                <div className="flex items-center justify-between gap-2">
                  <span className="flex items-center gap-2 text-xs text-muted-foreground">
                    <Calendar className="size-3.5 text-steel" />
                    <span>
                      Date:{" "}
                      <strong className="font-medium text-foreground">
                        {loggingPast ? formatShortDate(sessionDate) : "Today"}
                      </strong>
                    </span>
                  </span>
                  <div className="flex items-center gap-2">
                    {loggingPast ? (
                      <button
                        type="button"
                        onClick={() => {
                          setSessionDate(today);
                          setEditingDate(false);
                        }}
                        className="text-xs font-medium text-steel hover:text-foreground"
                      >
                        Reset
                      </button>
                    ) : null}
                    <button
                      type="button"
                      onClick={() => setEditingDate((open) => !open)}
                      className="text-xs font-medium text-cyan"
                    >
                      {editingDate ? "Done" : "Change"}
                    </button>
                  </div>
                </div>
                {editingDate ? (
                  <div className="mt-2">
                    <label className="sr-only" htmlFor="session-date">
                      Session date
                    </label>
                    <input
                      id="session-date"
                      type="date"
                      max={today}
                      value={sessionDate}
                      onChange={(event) => {
                        const next = event.target.value;
                        if (next) setSessionDate(next);
                      }}
                      className="nums h-11 w-full min-w-0 rounded-xl border border-input bg-obsidian px-3 text-base outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
                    />
                  </div>
                ) : null}
              </div>
            </>
          )}

          {!patrolWarn && canDefer ? (
            <Button type="button" variant="outline" size="touch" onClick={handleDefer}>
              Swap with the next lighter day
            </Button>
          ) : null}
          <Button type="button" variant="ghost" size="touch" onClick={onPlans}>
            Edit plans
          </Button>
        </div>
      </section>

      <ShiftFuelCard />
      <ExerciseSheet exercise={demo} open={Boolean(demo)} onOpenChange={(open) => !open && setDemo(null)} />
    </div>
  );
}

function ShiftOption({
  current,
  value,
  title,
  detail,
  onSelect,
}: {
  current: ShiftLoad;
  value: ShiftLoad;
  title: string;
  detail: string;
  onSelect: (value: ShiftLoad) => void;
}) {
  const selected = current === value;
  return (
    <button
      type="button"
      role="radio"
      aria-checked={selected}
      onClick={() => onSelect(value)}
      className={`rounded-xl px-3 py-2.5 text-left transition-colors ${selected ? "bg-cyan text-primary-foreground" : "text-foreground hover:bg-obsidian/50"}`}
    >
      <span className="block text-sm font-semibold">{title}</span>
      <span className={`block text-xs ${selected ? "text-primary-foreground/80" : "text-muted-foreground"}`}>
        {detail}
      </span>
    </button>
  );
}
