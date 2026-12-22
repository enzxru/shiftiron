import { useState } from "react";
import { DIAGRAMS } from "@/data/diagrams.ts";
import { isStoredImage, readExerciseImage } from "@/lib/images.ts";
import { uid } from "@/lib/ids.ts";
import { MUSCLE_LABEL, MUSCLES, type Exercise, type Muscle } from "@/types.ts";
import { Button } from "@/components/ui/button.tsx";
import { Input } from "@/components/ui/input.tsx";
import { Label } from "@/components/ui/label.tsx";
import { Textarea } from "@/components/ui/textarea.tsx";

export function blankExercise(): Exercise {
  return {
    id: uid("ex"),
    name: "",
    equipment: "",
    muscles: [],
    cues: [],
    diagramId: "generic",
    notes: "",
    customImage: null,
    defaultSets: 3,
    repRange: "8–10",
    restSeconds: 90,
    load: "weight",
    seeded: false,
  };
}

export function ExerciseForm({
  initial,
  onSave,
  onCancel,
}: {
  initial: Exercise;
  onSave: (exercise: Exercise) => void;
  onCancel: () => void;
}) {
  const [draft, setDraft] = useState(initial);
  const [setsText, setSetsText] = useState(String(initial.defaultSets));
  const [restText, setRestText] = useState(String(initial.restSeconds));
  const [cueText, setCueText] = useState(initial.cues.join("\n"));
  const [imageError, setImageError] = useState<string | null>(null);

  const toggleMuscle = (muscle: Muscle) => {
    setDraft((current) => ({
      ...current,
      muscles: current.muscles.includes(muscle)
        ? current.muscles.filter((item) => item !== muscle)
        : [...current.muscles, muscle],
    }));
  };

  return (
    <form
      className="flex flex-col gap-3"
      onSubmit={(event) => {
        event.preventDefault();
        if (!draft.name.trim()) return;
        const parsedSets = Number(setsText);
        const parsedRest = Number(restText);
        onSave({
          ...draft,
          name: draft.name.trim(),
          defaultSets: Number.isFinite(parsedSets) && parsedSets > 0
            ? Math.min(8, Math.max(1, Math.round(parsedSets)))
            : initial.defaultSets,
          restSeconds: Number.isFinite(parsedRest) && parsedRest > 0
            ? Math.min(600, Math.max(15, Math.round(parsedRest)))
            : initial.restSeconds,
          cues: cueText
            .split("\n")
            .map((line) => line.trim())
            .filter(Boolean)
            .slice(0, 8),
        });
      }}
    >
      <div className="grid gap-1.5">
        <Label htmlFor="ex-name">Name</Label>
        <Input
          id="ex-name"
          value={draft.name}
          onChange={(event) => setDraft({ ...draft, name: event.target.value })}
          required
          className="h-12 rounded-xl bg-obsidian px-3"
        />
      </div>
      <div className="grid gap-1.5">
        <Label htmlFor="ex-gear">Equipment</Label>
        <Input
          id="ex-gear"
          value={draft.equipment}
          onChange={(event) => setDraft({ ...draft, equipment: event.target.value })}
          className="h-12 rounded-xl bg-obsidian px-3"
        />
      </div>
      <fieldset>
        <legend className="mb-2 text-sm font-medium">Target muscles</legend>
        <div className="flex flex-wrap gap-1.5">
          {MUSCLES.map((muscle) => {
            const on = draft.muscles.includes(muscle);
            return (
              <button
                key={muscle}
                type="button"
                aria-pressed={on}
                onClick={() => toggleMuscle(muscle)}
                className={`rounded-full px-3 py-1.5 text-xs ${on ? "bg-cyan text-primary-foreground" : "bg-secondary text-foreground"}`}
              >
                {MUSCLE_LABEL[muscle]}
              </button>
            );
          })}
        </div>
      </fieldset>
      <div className="grid grid-cols-3 gap-2">
        <div className="grid gap-1.5">
          <Label htmlFor="ex-sets">Sets</Label>
          <Input
            id="ex-sets"
            inputMode="numeric"
            value={setsText}
            onChange={(event) => setSetsText(event.target.value.replace(/[^\d]/g, ""))}
            className="nums h-12 rounded-xl bg-obsidian px-3"
          />
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor="ex-reps">Reps</Label>
          <Input
            id="ex-reps"
            value={draft.repRange}
            onChange={(event) => setDraft({ ...draft, repRange: event.target.value })}
            className="h-12 rounded-xl bg-obsidian px-3"
          />
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor="ex-rest">Rest sec</Label>
          <Input
            id="ex-rest"
            inputMode="numeric"
            value={restText}
            onChange={(event) => setRestText(event.target.value.replace(/[^\d]/g, ""))}
            className="nums h-12 rounded-xl bg-obsidian px-3"
          />
        </div>
      </div>
      <div className="grid gap-1.5">
        <Label htmlFor="ex-load">Load</Label>
        <select
          id="ex-load"
          value={draft.load}
          onChange={(event) =>
            setDraft({
              ...draft,
              load: event.target.value === "bodyweight" ? "bodyweight" : "weight",
            })
          }
          className="h-12 w-full min-w-0 rounded-xl border border-input bg-obsidian px-3 text-base outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
        >
          <option value="weight">External weight</option>
          <option value="bodyweight">Bodyweight</option>
        </select>
      </div>
      <div className="grid gap-1.5">
        <Label htmlFor="ex-diagram">Demo diagram</Label>
        <select
          id="ex-diagram"
          value={draft.diagramId}
          onChange={(event) => setDraft({ ...draft, diagramId: event.target.value })}
          className="h-12 w-full min-w-0 rounded-xl border border-input bg-obsidian px-3 text-base outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
        >
          {DIAGRAMS.map((diagram) => (
            <option key={diagram.id} value={diagram.id}>
              {diagram.name}
            </option>
          ))}
        </select>
      </div>
      <div className="grid gap-1.5">
        <Label htmlFor="ex-cues">Cues, one per line</Label>
        <Textarea
          id="ex-cues"
          value={cueText}
          onChange={(event) => setCueText(event.target.value)}
          className="min-h-24 rounded-xl bg-obsidian"
        />
      </div>
      <div className="grid gap-1.5">
        <Label htmlFor="ex-notes">Notes</Label>
        <Textarea
          id="ex-notes"
          value={draft.notes}
          onChange={(event) => setDraft({ ...draft, notes: event.target.value })}
          className="rounded-xl bg-obsidian"
        />
      </div>
      <div className="grid gap-1.5">
        <span className="text-sm font-medium">Reference photo</span>
        <label
          htmlFor="ex-photo"
          className="inline-flex h-12 cursor-pointer items-center justify-center gap-2 rounded-xl border border-input bg-input/30 px-4 text-base font-medium transition-all select-none hover:bg-input/50"
        >
          {isStoredImage(draft.customImage) ? "Replace photo" : "Choose photo"}
        </label>
        <input
          id="ex-photo"
          type="file"
          accept="image/*"
          className="sr-only"
          onChange={(event) => {
            const file = event.target.files?.[0];
            event.target.value = "";
            if (!file) return;
            readExerciseImage(file)
              .then((customImage) => {
                setImageError(null);
                setDraft((current) => ({ ...current, customImage }));
              })
              .catch((reason: unknown) => {
                setImageError(reason instanceof Error ? reason.message : "Could not add that photo.");
              });
          }}
        />
        {imageError ? <p className="text-sm text-destructive">{imageError}</p> : null}
        {isStoredImage(draft.customImage) ? (
          <div className="flex items-center gap-3">
            <img src={draft.customImage} alt="" className="h-16 w-16 rounded-lg object-cover" />
            <Button
              type="button"
              variant="outline"
              size="touch"
              onClick={() => setDraft({ ...draft, customImage: null })}
            >
              Remove photo
            </Button>
          </div>
        ) : null}
      </div>
      <div className="flex gap-2 pt-1">
        <Button type="button" variant="outline" size="touch" className="flex-1" onClick={onCancel}>
          Cancel
        </Button>
        <Button type="submit" size="touch" className="flex-1">
          Save exercise
        </Button>
      </div>
    </form>
  );
}
