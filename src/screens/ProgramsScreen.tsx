import { useMemo, useState } from "react";
import { ExerciseForm, blankExercise } from "@/components/ExerciseForm.tsx";
import { ExerciseSheet } from "@/components/ExerciseSheet.tsx";
import { ReorderList } from "@/components/ReorderList.tsx";
import { Button } from "@/components/ui/button.tsx";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog.tsx";
import { Input } from "@/components/ui/input.tsx";
import { Label } from "@/components/ui/label.tsx";
import { Textarea } from "@/components/ui/textarea.tsx";
import { useStore } from "@/state/store.tsx";
import type { Exercise } from "@/types.ts";

export function ProgramsScreen({
  onOpenProgram,
}: {
  onOpenProgram: (programId: string) => void;
}) {
  const store = useStore();
  const [showArchived, setShowArchived] = useState(false);
  const [creating, setCreating] = useState(false);
  const visible = store.programs.filter((program) => showArchived || !program.archived);
  const archivedCount = store.programs.filter((program) => program.archived).length;

  return (
    <div className="flex flex-col gap-4 pt-2">
      <header>
        <p className="text-[11px] tracking-[0.18em] text-cyan uppercase">Plans</p>
        <h1 className="text-3xl font-semibold">Programs</h1>
        <p className="mt-1 text-sm text-muted-foreground">
          Swap blocks without losing the log. The late-night split is fully editable.
        </p>
      </header>
      {visible.length === 0 ? (
        <p className="rounded-2xl border border-border bg-card p-4 text-sm leading-6">
          Nothing active. Restore an archived plan or create one.
        </p>
      ) : (
        visible.map((program) => (
          <article key={program.id} className="rounded-2xl border border-border bg-card p-4">
            <div className="flex items-start justify-between gap-3">
              <div>
                <h2 className="text-lg font-semibold">{program.name}</h2>
                <p className="mt-1 text-sm text-muted-foreground">
                  {program.days.length} days
                  {program.archived ? " · archived" : ""}
                  {store.settings.activeProgramId === program.id ? " · active" : ""}
                </p>
              </div>
            </div>
            {program.description ? (
              <p className="mt-2 text-sm leading-6 text-steel">{program.description}</p>
            ) : null}
            <div className="mt-3 flex flex-wrap gap-2">
              <Button type="button" className="h-11 rounded-xl px-4 text-sm font-medium" onClick={() => onOpenProgram(program.id)}>
                Edit
              </Button>
              {store.settings.activeProgramId !== program.id && !program.archived ? (
                <Button type="button" variant="outline" className="h-11 rounded-xl px-4 text-sm" onClick={() => store.setActiveProgram(program.id)}>
                  Make active
                </Button>
              ) : null}
              <Button type="button" variant="outline" className="h-11 rounded-xl px-4 text-sm" onClick={() => store.duplicateProgram(program.id)}>
                Duplicate
              </Button>
              <Button
                type="button"
                variant="outline"
                className="h-11 rounded-xl px-4 text-sm text-muted-foreground"
                onClick={() => store.setArchived(program.id, !program.archived)}
              >
                {program.archived ? "Restore" : "Archive"}
              </Button>
            </div>
          </article>
        ))
      )}
      {archivedCount > 0 ? (
        <Button type="button" variant="ghost" size="touch" onClick={() => setShowArchived((value) => !value)}>
          {showArchived ? "Hide archived" : `Show archived (${archivedCount})`}
        </Button>
      ) : null}
      <Button type="button" size="touch" onClick={() => setCreating(true)}>
        New plan
      </Button>
      <NewPlanDialog open={creating} onOpenChange={setCreating} onCreated={onOpenProgram} />
    </div>
  );
}

function NewPlanDialog({
  open,
  onOpenChange,
  onCreated,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onCreated: (id: string) => void;
}) {
  const store = useStore();
  const [name, setName] = useState("");
  const [from, setFrom] = useState<"late-night" | "blank">("late-night");
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>New plan</DialogTitle>
          <DialogDescription>Start from the late-night split or a blank day.</DialogDescription>
        </DialogHeader>
        <form
          className="flex flex-col gap-3"
          onSubmit={(event) => {
            event.preventDefault();
            const id = store.createProgram(from, name);
            setName("");
            onOpenChange(false);
            onCreated(id);
          }}
        >
          <Label htmlFor="plan-name">Name</Label>
          <Input id="plan-name" value={name} onChange={(event) => setName(event.target.value)} className="h-12 rounded-xl bg-obsidian px-3" placeholder="Deload week" />
          <div className="grid grid-cols-2 gap-2">
            <Button type="button" variant={from === "late-night" ? "default" : "outline"} size="touch" onClick={() => setFrom("late-night")}>
              4-day split
            </Button>
            <Button type="button" variant={from === "blank" ? "default" : "outline"} size="touch" onClick={() => setFrom("blank")}>
              Blank
            </Button>
          </div>
          <Button type="submit" size="touch">
            Create
          </Button>
        </form>
      </DialogContent>
    </Dialog>
  );
}

export function ProgramEditor({
  programId,
  onBack,
  onOpenDay,
}: {
  programId: string;
  onBack: () => void;
  onOpenDay: (dayId: string) => void;
}) {
  const store = useStore();
  const program = store.programs.find((item) => item.id === programId);
  const [confirmDelete, setConfirmDelete] = useState(false);
  if (!program) {
    return (
      <div className="pt-4">
        <p>That plan is gone.</p>
        <Button type="button" size="touch" className="mt-3" onClick={onBack}>
          Back
        </Button>
      </div>
    );
  }
  return (
    <div className="flex flex-col gap-4 pt-2">
      <button type="button" className="text-left text-sm text-cyan" onClick={onBack}>
        All plans
      </button>
      <div className="grid gap-2">
        <Label htmlFor="program-name">Plan name</Label>
        <Input
          id="program-name"
          value={program.name}
          onChange={(event) => store.updateProgramMeta(program.id, { name: event.target.value })}
          className="h-12 rounded-xl bg-obsidian px-3"
        />
        <Label htmlFor="program-desc">Notes</Label>
        <Textarea
          id="program-desc"
          value={program.description}
          onChange={(event) => store.updateProgramMeta(program.id, { description: event.target.value })}
          className="rounded-xl bg-obsidian"
        />
      </div>
      <div className="flex items-center justify-between">
        <h2 className="text-lg font-semibold">Days</h2>
        <Button type="button" variant="outline" className="h-10 rounded-xl px-4 text-sm" onClick={() => store.addDay(program.id)}>
          Add day
        </Button>
      </div>
      {program.days.length === 0 ? (
        <p className="text-sm text-muted-foreground">Add a day, then drop exercises on it.</p>
      ) : (
        <ReorderList
          ids={program.days.map((day) => day.id)}
          onMove={(from, to) => store.moveDay(program.id, from, to)}
          render={(index) => {
            const day = program.days[index];
            if (!day) return null;
            return (
              <button
                type="button"
                onClick={() => onOpenDay(day.id)}
                className="flex h-full w-full flex-col justify-center rounded-2xl border border-border bg-card px-4 py-3 text-left"
              >
                <span className="block font-semibold">{day.name}</span>
                <span className="mt-1 block text-sm text-muted-foreground">
                  {day.focus || "No focus yet"} · {day.exerciseIds.length} exercises
                  {day.lowerBodyHeavy ? " · heavy lower" : ""}
                </span>
              </button>
            );
          }}
        />
      )}
      {store.settings.activeProgramId !== program.id && !program.archived ? (
        <Button type="button" size="touch" onClick={() => store.setActiveProgram(program.id)}>
          Make this the active plan
        </Button>
      ) : null}
      {confirmDelete ? (
        <div className="rounded-2xl border border-destructive/40 p-3 text-sm">
          <p>Delete this plan? Logged sessions stay in History.</p>
          <div className="mt-3 flex gap-2">
            <Button
              type="button"
              variant="destructive"
              size="touch"
              className="flex-1"
              onClick={() => {
                store.deleteProgram(program.id);
                onBack();
              }}
            >
              Delete plan
            </Button>
            <Button type="button" variant="outline" size="touch" className="flex-1" onClick={() => setConfirmDelete(false)}>
              Cancel
            </Button>
          </div>
        </div>
      ) : (
        <Button type="button" variant="ghost" size="touch" onClick={() => setConfirmDelete(true)}>
          Delete plan
        </Button>
      )}
    </div>
  );
}

export function DayEditor({
  programId,
  dayId,
  onBack,
}: {
  programId: string;
  dayId: string;
  onBack: () => void;
}) {
  const store = useStore();
  const program = store.programs.find((item) => item.id === programId);
  const day = program?.days.find((item) => item.id === dayId);
  const [picker, setPicker] = useState(false);
  const [editing, setEditing] = useState<Exercise | null>(null);
  const [demo, setDemo] = useState<Exercise | null>(null);
  const [query, setQuery] = useState("");
  const available = useMemo(
    () =>
      store.exercises.filter((exercise) =>
        exercise.name.toLowerCase().includes(query.trim().toLowerCase()),
      ),
    [store.exercises, query],
  );
  const isExistingExercise = Boolean(editing && store.exerciseById(editing.id));

  if (!program || !day) {
    return (
      <div className="pt-4">
        <p>That day is gone.</p>
        <Button type="button" size="touch" className="mt-3" onClick={onBack}>
          Back
        </Button>
      </div>
    );
  }

  return (
    <div className="flex flex-col gap-4 pt-2">
      <button type="button" className="text-left text-sm text-cyan" onClick={onBack}>
        {program.name}
      </button>
      <div className="grid gap-2">
        <Label htmlFor="day-name">Day name</Label>
        <Input
          id="day-name"
          value={day.name}
          className="h-12 rounded-xl bg-obsidian px-3"
          onChange={(event) => store.updateDay(program.id, day.id, { name: event.target.value })}
        />
        <Label htmlFor="day-focus">Focus</Label>
        <Input
          id="day-focus"
          value={day.focus}
          className="h-12 rounded-xl bg-obsidian px-3"
          onChange={(event) => store.updateDay(program.id, day.id, { focus: event.target.value })}
        />
        <button
          type="button"
          role="switch"
          aria-checked={day.lowerBodyHeavy}
          onClick={() => store.updateDay(program.id, day.id, { lowerBodyHeavy: !day.lowerBodyHeavy })}
          className={`flex h-12 items-center justify-between rounded-xl border px-3 text-left text-sm transition-colors ${day.lowerBodyHeavy ? "border-cyan/60 bg-accent" : "border-border bg-card"}`}
        >
          <span>Heavy lower-body day</span>
          <span
            className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${day.lowerBodyHeavy ? "bg-cyan text-primary-foreground" : "bg-secondary text-muted-foreground"}`}
          >
            {day.lowerBodyHeavy ? "On" : "Off"}
          </span>
        </button>
      </div>
      <div className="flex items-center justify-between">
        <h2 className="text-lg font-semibold">Exercises</h2>
        <Button type="button" variant="outline" className="h-10 rounded-xl px-4 text-sm" onClick={() => setPicker(true)}>
          Add
        </Button>
      </div>
      {day.exerciseIds.length === 0 ? (
        <p className="text-sm text-muted-foreground">This day has no exercises yet.</p>
      ) : (
        <ReorderList
          ids={day.exerciseIds}
          onMove={(from, to) => store.moveExercise(program.id, day.id, from, to)}
          render={(index) => {
            const exerciseId = day.exerciseIds[index];
            const exercise = exerciseId ? store.exerciseById(exerciseId) : undefined;
            if (!exerciseId) return null;
            return (
              <div className="flex h-full flex-col justify-center rounded-2xl border border-border bg-card p-3">
                <p className="font-semibold">{exercise?.name ?? "Missing exercise"}</p>
                <p className="text-sm text-muted-foreground">
                  {exercise ? `${exercise.defaultSets}×${exercise.repRange} · ${exercise.equipment}` : "Removed from the library"}
                </p>
                <div className="mt-2.5 flex flex-wrap gap-2">
                  {exercise ? (
                    <>
                      <Button type="button" variant="outline" className="h-10 rounded-xl px-3.5 text-sm" onClick={() => setDemo(exercise)}>
                        Demo
                      </Button>
                      <Button type="button" variant="outline" className="h-10 rounded-xl px-3.5 text-sm" onClick={() => setEditing(exercise)}>
                        Edit
                      </Button>
                    </>
                  ) : null}
                  <Button
                    type="button"
                    variant="outline"
                    className="h-10 rounded-xl px-3.5 text-sm text-muted-foreground"
                    onClick={() => store.removeExerciseFromDay(program.id, day.id, exerciseId)}
                  >
                    Remove
                  </Button>
                </div>
              </div>
            );
          }}
        />
      )}
      <Button
        type="button"
        variant="ghost"
        size="touch"
        onClick={() => {
          store.removeDay(program.id, day.id);
          onBack();
        }}
      >
        Delete day
      </Button>
      <Dialog open={picker} onOpenChange={setPicker}>
        <DialogContent className="max-h-[85dvh] overflow-y-auto sm:max-w-md">
          <DialogHeader>
            <DialogTitle>Add exercise</DialogTitle>
            <DialogDescription>Pick from the library or create one.</DialogDescription>
          </DialogHeader>
          <Input
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Search"
            className="h-12 rounded-xl bg-obsidian px-3"
            aria-label="Search exercises"
          />
          <div className="flex max-h-64 flex-col gap-2 overflow-y-auto">
            {available.map((exercise) => (
              <button
                key={exercise.id}
                type="button"
                className="rounded-xl bg-secondary px-3 py-3 text-left"
                onClick={() => {
                  store.addExerciseToDay(program.id, day.id, exercise.id);
                  setPicker(false);
                }}
              >
                <span className="block font-medium">{exercise.name}</span>
                <span className="text-xs text-muted-foreground">{exercise.equipment}</span>
              </button>
            ))}
            {available.length === 0 ? <p className="text-sm text-muted-foreground">No matches.</p> : null}
          </div>
          <Button
            type="button"
            size="touch"
            onClick={() => {
              setPicker(false);
              setEditing(blankExercise());
            }}
          >
            New exercise
          </Button>
        </DialogContent>
      </Dialog>
      <Dialog open={Boolean(editing)} onOpenChange={(open) => !open && setEditing(null)}>
        <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-md">
          <DialogHeader>
            <DialogTitle>{isExistingExercise ? "Edit exercise" : "New exercise"}</DialogTitle>
            <DialogDescription>Changes apply everywhere this exercise is used. Past logs keep their own names.</DialogDescription>
          </DialogHeader>
          {editing ? (
            <>
              <ExerciseForm
                key={editing.id}
                initial={editing}
                onCancel={() => setEditing(null)}
                onSave={(exercise) => {
                  store.saveExercise(exercise);
                  if (!day.exerciseIds.includes(exercise.id)) {
                    store.addExerciseToDay(program.id, day.id, exercise.id);
                  }
                  setEditing(null);
                }}
              />
              {isExistingExercise ? (
                <Button
                  type="button"
                  variant="destructive"
                  size="touch"
                  onClick={() => {
                    store.deleteExercise(editing.id);
                    setEditing(null);
                  }}
                >
                  Delete from library
                </Button>
              ) : null}
            </>
          ) : null}
        </DialogContent>
      </Dialog>
      <ExerciseSheet exercise={demo} open={Boolean(demo)} onOpenChange={(open) => !open && setDemo(null)} />
    </div>
  );
}
