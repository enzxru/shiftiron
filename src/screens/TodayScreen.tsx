import { useEffect, useState } from "react";
import { ShiftFuelCard } from "@/components/ShiftFuelCard.tsx";
import { Button } from "@/components/ui/button.tsx";
import { formatClock } from "@/lib/dates.ts";
import { shiftLabel } from "@/lib/training.ts";
import { todayISO } from "@/lib/dates.ts";
import { useStore } from "@/state/store.tsx";
import type { ShiftLoad } from "@/types.ts";

export function TodayScreen({
  onStart,
  onPlans,
}: {
  onStart: () => void;
  onPlans: () => void;
}) {
  const store = useStore();
  const [now, setNow] = useState(() => new Date());
  useEffect(() => {
    const timer = window.setInterval(() => setNow(new Date()), 30_000);
    return () => window.clearInterval(timer);
  }, []);

  const day = store.nextDay;
  const program = store.activeProgram;
  const patrolWarn =
    store.settings.shiftLoad === "patrol" &&
    Boolean(day?.lowerBodyHeavy) &&
    store.settings.patrolDismissedOn !== todayISO();

  return (
    <div className="flex flex-col gap-4">
      <header className="flex items-start justify-between gap-3 pt-2">
        <div>
          <p className="text-[11px] tracking-[0.22em] text-cyan uppercase">Main Line · Paoli</p>
          <h1 className="text-3xl font-semibold tracking-tight">ShiftIron</h1>
          <p className="mt-1 text-sm text-muted-foreground">
            GSK 2:30–10:30 · gym window ~11:00 PM
          </p>
        </div>
        <time className="nums text-sm text-steel" dateTime={now.toISOString()}>
          {formatClock(now)}
        </time>
      </header>

      <div
        role="radiogroup"
        aria-label="Today's step load"
        className="grid grid-cols-2 gap-2 rounded-2xl bg-card p-1"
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

      <section className="rounded-2xl border border-border bg-card p-4">
        <p className="text-[11px] tracking-[0.18em] text-steel uppercase">Up next</p>
        {program && day ? (
          <>
            <h2 className="mt-1 text-2xl font-semibold">{day.name}</h2>
            <p className="mt-1 text-sm text-muted-foreground">
              {program.name} · {day.focus}
            </p>
            <p className="mt-2 text-sm text-steel">
              {day.exerciseIds.length} exercises · {day.lowerBodyHeavy ? "Heavy lower" : "Upper or lighter"} · {shiftLabel(store.settings.shiftLoad)}
            </p>
            <ol className="mt-3 space-y-1.5 text-sm">
              {day.exerciseIds.map((id, index) => {
                const exercise = store.exerciseById(id);
                return (
                  <li key={id} className="flex justify-between gap-3">
                    <span>
                      {index + 1}. {exercise?.name ?? "Missing exercise"}
                    </span>
                    <span className="nums text-muted-foreground">
                      {exercise ? `${exercise.defaultSets}×${exercise.repRange}` : ""}
                    </span>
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
              <Button type="button" size="touch" className="flex-1" onClick={store.deferHeavyDay}>
                Defer tonight
              </Button>
              <Button type="button" variant="outline" className="h-12 flex-1" onClick={store.dismissPatrol}>
                Train it
              </Button>
            </div>
          </div>
        ) : null}

        <div className="mt-4 flex flex-col gap-2">
          {store.activeSession ? (
            <Button type="button" size="touch" onClick={onStart}>
              Resume {store.activeSession.dayName}
            </Button>
          ) : (
            <Button type="button" size="touch" disabled={!day || day.exerciseIds.length === 0} onClick={onStart}>
              Start session
            </Button>
          )}
          {!patrolWarn && day?.lowerBodyHeavy ? (
            <Button type="button" variant="outline" className="h-12" onClick={store.deferHeavyDay}>
              Swap with the next lighter day
            </Button>
          ) : null}
          <Button type="button" variant="ghost" className="h-11" onClick={onPlans}>
            Edit plans
          </Button>
        </div>
      </section>

      <ShiftFuelCard />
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
      className={`rounded-xl px-3 py-3 text-left ${selected ? "bg-cyan text-primary-foreground" : "text-foreground"}`}
    >
      <span className="block text-sm font-semibold">{title}</span>
      <span className={`block text-xs ${selected ? "text-primary-foreground/80" : "text-muted-foreground"}`}>
        {detail}
      </span>
    </button>
  );
}
