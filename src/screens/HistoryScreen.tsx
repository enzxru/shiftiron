import { ChevronDown, ChevronUp } from "lucide-react";
import { useState } from "react";
import { Button } from "@/components/ui/button.tsx";
import { formatShortDate, todayISO } from "@/lib/dates.ts";
import { formatSetLoad, sessionVolume, trimNumber } from "@/lib/training.ts";
import { useStore } from "@/state/store.tsx";
import { shiftLabel } from "@/lib/training.ts";

export function HistoryScreen() {
  const store = useStore();
  const [openId, setOpenId] = useState<string | null>(null);
  const [pendingDelete, setPendingDelete] = useState<string | null>(null);
  const sessions = store.sessions
    .slice()
    .sort((a, b) => b.date.localeCompare(a.date) || b.startedAt.localeCompare(a.startedAt));

  return (
    <div className="flex flex-col gap-4 pt-2">
      <header>
        <p className="text-[11px] tracking-[0.18em] text-cyan uppercase">Log</p>
        <h1 className="text-3xl font-semibold">History</h1>
        <p className="mt-1 text-sm text-muted-foreground">
          Sessions stay when you archive or edit a plan.
        </p>
      </header>
      {sessions.length === 0 ? (
        <p className="rounded-2xl border border-border bg-card p-4 text-sm leading-6">
          No sessions yet. The first one lands after you clock out and open tonight's day.
        </p>
      ) : (
        sessions.map((session) => {
          const volume = sessionVolume(session);
          const open = openId === session.id;
          return (
            <article key={session.id} className="rounded-2xl border border-border bg-card p-4">
              <button
                type="button"
                className="flex w-full items-start justify-between gap-3 text-left"
                aria-expanded={open}
                onClick={() => setOpenId(open ? null : session.id)}
              >
                <span>
                <p className="text-xs tracking-wide text-steel uppercase">{formatShortDate(session.date)}</p>
                <h2 className="mt-1 text-lg font-semibold">{session.dayName}</h2>
                <p className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-sm text-muted-foreground">
                  <span>{session.programName}</span>
                  <span aria-hidden="true">·</span>
                  <span>{shiftLabel(session.shiftLoad)}</span>
                  <span aria-hidden="true">·</span>
                  <span>{session.completed ? "Finished" : "In progress"}</span>
                </p>
                {volume > 0 ? (
                  <p className="nums mt-1 text-sm text-cyan">{trimNumber(volume)} lb volume</p>
                ) : null}
                </span>
                {open ? <ChevronUp className="mt-1 size-5 shrink-0" /> : <ChevronDown className="mt-1 size-5 shrink-0" />}
              </button>
              {open ? (
                <div className="mt-3 space-y-3">
                  <label className="flex items-center justify-between gap-3 text-sm" htmlFor={`date-${session.id}`}>
                    Session date
                    <input
                      id={`date-${session.id}`}
                      type="date"
                      max={todayISO()}
                      value={session.date}
                      onChange={(event) => {
                        if (event.target.value) store.setSessionDate(session.id, event.target.value);
                      }}
                      className="nums h-11 rounded-xl border border-input bg-obsidian px-3 text-base outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
                    />
                  </label>
                  {session.exercises.map((exercise) => {
                    const done = exercise.sets.filter((set) => set.completed);
                    const load = store.exerciseById(exercise.exerciseId)?.load;
                    return (
                    <div key={exercise.exerciseId}>
                      <p className="font-medium">{exercise.name}</p>
                      {done.length === 0 ? (
                        <p className="text-sm text-muted-foreground">No sets logged</p>
                      ) : (
                      <ul className="mt-1 space-y-1 text-sm text-muted-foreground">
                        {done.map((set) => (
                          <li key={set.id} className="nums">
                            {formatSetLoad(set.weight, set.reps, load)} · RIR {set.rir ?? "—"}
                            {set.note ? ` · ${set.note}` : ""}
                          </li>
                        ))}
                      </ul>
                      )}
                      {exercise.note ? <p className="mt-1 text-sm">{exercise.note}</p> : null}
                    </div>
                    );
                  })}
                  {pendingDelete === session.id ? (
                    <div className="flex gap-2">
                      <Button
                        type="button"
                        variant="destructive"
                        size="touch"
                        className="flex-1"
                        onClick={() => {
                          store.discardSession(session.id);
                          setPendingDelete(null);
                        }}
                      >
                        Delete session
                      </Button>
                      <Button type="button" variant="outline" size="touch" className="flex-1" onClick={() => setPendingDelete(null)}>
                        Cancel
                      </Button>
                    </div>
                  ) : (
                    <Button type="button" variant="outline" size="touch" className="w-full" onClick={() => setPendingDelete(session.id)}>
                      Delete this session
                    </Button>
                  )}
                </div>
              ) : null}
            </article>
          );
        })
      )}
    </div>
  );
}
