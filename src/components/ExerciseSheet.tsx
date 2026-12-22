import { diagramFor } from "@/data/diagrams.ts";
import { isStoredImage } from "@/lib/images.ts";
import { MUSCLE_LABEL, type Exercise } from "@/types.ts";
import { PoseDiagram } from "@/components/PoseDiagram.tsx";
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet.tsx";

export function ExerciseSheet({
  exercise,
  open,
  onOpenChange,
}: {
  exercise: Exercise | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const diagram = exercise ? diagramFor(exercise.diagramId) : null;
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent
        side="bottom"
        className="max-h-[92dvh] overflow-y-auto rounded-t-3xl px-4 pb-[max(1.25rem,env(safe-area-inset-bottom))]"
      >
        {exercise && diagram ? (
          <>
            <SheetHeader className="px-0">
              <SheetTitle className="text-xl">{exercise.name}</SheetTitle>
              <SheetDescription>
                {exercise.equipment || "Custom exercise"} · {exercise.defaultSets} × {exercise.repRange} · {exercise.restSeconds}s rest
              </SheetDescription>
            </SheetHeader>
            {isStoredImage(exercise.customImage) ? (
              <img
                src={exercise.customImage}
                alt={`${exercise.name} reference`}
                className="max-h-64 w-full rounded-2xl object-cover"
              />
            ) : null}
            <PoseDiagram
              start={diagram.start}
              end={diagram.end}
              muscles={exercise.muscles}
              startLabel={diagram.startLabel}
              endLabel={diagram.endLabel}
              motion={diagram.motion}
            />
            {exercise.muscles.length > 0 ? (
              <div className="flex flex-wrap gap-1.5">
                {exercise.muscles.map((muscle) => (
                  <span
                    key={muscle}
                    className="rounded-full border border-cyan/35 bg-cyan/10 px-2.5 py-1 text-xs font-medium text-cyan"
                  >
                    {MUSCLE_LABEL[muscle]}
                  </span>
                ))}
              </div>
            ) : (
              <p className="text-sm text-steel">Add target muscles in the editor.</p>
            )}
            <ol className="list-decimal space-y-2 pl-5 text-sm leading-6">
              {exercise.cues.map((cue) => (
                <li key={cue}>{cue}</li>
              ))}
            </ol>
            {exercise.notes ? (
              <p className="rounded-xl bg-obsidian px-3 py-3 text-sm leading-6 text-muted-foreground">
                {exercise.notes}
              </p>
            ) : null}
            <p className="pb-2 text-sm text-warn">Stop the set at 1–2 reps in reserve. No grinding this late.</p>
          </>
        ) : null}
      </SheetContent>
    </Sheet>
  );
}
