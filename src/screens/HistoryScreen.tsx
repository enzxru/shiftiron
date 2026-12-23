import { ChevronDown, ChevronUp } from "lucide-react";
import { useState } from "react";
import { Button } from "@/components/ui/button.tsx";
import { formatShortDate, todayISO } from "@/lib/dates.ts";
import {
  formatSetLoad,
  sessionDurationMinutes,
  sessionsLast7Days,
  sessionVolume,
  shiftLabel,
  trimNumber,
} from "@/lib/training.ts";
import { useStore } from "@/state/store.tsx";

export function HistoryScreen() {
  const store = useStore();
  const [openId, setOpenId] = useState<string | null>(null);
  const [pendingDelete, setPendingDelete] = useState<string | null>(null);
  const sessions = store.sessions
    .slice()
    .sort((a, b) => b.date.localeCompare(a.date) || b.startedAt.localeCompare(a.startedAt));

  const completed = sessions.filter((session) => session.completed);
  const weekCount = sessionsLast7Days(sessions, todayISO());
  const totalSetsLogged = completed.reduce(
    (sum, session) =>
      sum +
      session.exercises.reduce(
        (exSum, ex) => exSum + ex.sets.filter((set) => set.completed).length,
        0,
      ),
    0,
  );

  return (
    <div className="flex flex-col gap-4 pt-1">
      <header>
        <p className="text-[11px] tracking-[0.18em] text-cyan uppercase">Log</p>
        <h1 className="text-3xl font-semibold">History</h1>
        <p className="mt-1 text-sm text-muted-foreground">
          Sessions stay when you archive or edit a plan.
        </p>
      </header>

      {sessions.length > 0 ? (
        <dl className="grid grid-cols-3 gap-2 rounded-2xl border border-border bg-card p-3">
          <StatTile label="Sessions" value={String(completed.length)} />
          <StatTile label="Last 7d" value={String(weekCount)} accent />
          <StatTile label="Sets" value={String(totalSetsLogged)} />
        </dl>
      ) : null}

      {sessions.length === 0 ? (
        <p className="rounded-2xl border border-border bg-card p-4 text-sm leading-6">
          No sessions yet. The first one lands after you clock out and open tonight's day.
        </p>
      ) : (
        sessions.map((session) => {
          const volume = sessionVolume(session);
          const duration = sessionDurationMinutes(session.startedAt, session.finishedAt);
          const completedSets = session.exercises.reduce(
            (sum, ex) => sum + ex.sets.filter((set) => set.completed).length,
            0,
          );
          const open = openId === session.id;
          return (
            <article key={session.id} className="rounded-2xl border border-border bg-card p-4">
              <button
                type="button"
                className="flex w-full items-start justify-between gap-3 text-left"
                aria-expanded={open}
                onClick={() => setOpenId(open ? null : session.id)}
              >
                <span className="min-w-0">
                  <span className="flex items-center gap-2 text-xs tracking-wide text-steel uppercase">
                    <span>{formatShortDate(session.date)}</span>
                    {duration ? <span className="nums text-muted-foreground">· {duration} min</span> : null}
                  </span>
                  <h2 className="mt-1 text-lg font-semibold">{session.dayName}</h2>
                  <p className="mt-0.5 text-sm text-muted-foreground">{session.programName}</p>
                  <p className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs text-muted-foreground">
                    <span>{shiftLabel(session.shiftLoad)}</span>
                    <span aria-hidden="true">·</span>
                    <span className={session.completed ? "font-medium text-ok" : "font-medium text-warn"}>
                      {session.completed ? "Finished" : "In progress"}
                    </span>
                  </p>
                  <p className="nums mt-1.5 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs text-steel">
                    <span>
                      {completedSets} {completedSets === 1 ? "set" : "sets"}
                    </span>
                    {volume > 0 ? (
                      <>
                        <span aria-hidden="true">·</span>
                        <span className="text-cyan">{trimNumber(volume)} lb volume</span>
                      </>
                    ) : null}
                  </p>
                </span>
                {open ? <ChevronUp className="mt-1 size-5 shrink-0 text-muted-foreground" /> : <ChevronDown className="mt-1 size-5 shrink-0 text-muted-foreground" />}
              </button>
              {open ? (
                <div className="mt-3 space-y-3 border-t border-border pt-3">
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
                      <div key={exercise.exerciseId} className="rounded-xl bg-obsidian/60 p-3">
                        <p className="font-medium">{exercise.name}</p>
                        {done.length === 0 ? (
                          <p className="mt-1 text-sm text-muted-foreground">No sets logged</p>
                        ) : (
                          <ul className="mt-1.5 space-y-1 text-sm text-muted-foreground">
                            {done.map((set, index) => (
                              <li key={set.id} className="nums flex items-center justify-between gap-2">
                                <span className="text-xs text-steel">Set {index + 1}</span>
                                <span className="text-foreground">
                                  {formatSetLoad(set.weight, set.reps, load)} · RIR {set.rir ?? "—"}
                                </span>
                              </li>
                            ))}
                          </ul>
                        )}
                        {exercise.note ? <p className="mt-1.5 text-xs text-steel">{exercise.note}</p> : null}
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

function StatTile({ label, value, accent = false }: { label: string; value: string; accent?: boolean }) {
  return (
    <div className="rounded-xl bg-obsidian px-2 py-2.5 text-center">
      <dt className="text-[11px] tracking-wide text-muted-foreground uppercase">{label}</dt>
      <dd className={`nums mt-0.5 text-xl font-semibold ${accent ? "text-cyan" : "text-foreground"}`}>
        {value}
      </dd>
    </div>
  );
}
