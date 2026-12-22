import { ChevronDown, ChevronUp, GripVertical } from "lucide-react";
import { useRef, useState, type ReactNode } from "react";
import { Button } from "@/components/ui/button.tsx";

export function ReorderList({
  ids,
  onMove,
  render,
}: {
  ids: string[];
  onMove: (from: number, to: number) => void;
  render: (index: number) => ReactNode;
}) {
  return (
    <div className="flex flex-col gap-3">
      {ids.map((id, index) => (
        <ReorderRow key={id} index={index} count={ids.length} onMove={onMove}>
          {render(index)}
        </ReorderRow>
      ))}
    </div>
  );
}

function ReorderRow({
  index,
  count,
  onMove,
  children,
}: {
  index: number;
  count: number;
  onMove: (from: number, to: number) => void;
  children: ReactNode;
}) {
  const [offset, setOffset] = useState(0);
  const startY = useRef(0);
  const origin = useRef(index);

  return (
    <div
      className="flex items-stretch gap-2"
      style={{ transform: offset ? `translateY(${offset}px)` : undefined }}
    >
      <div className="flex flex-col justify-center gap-1">
        <Button
          type="button"
          variant="outline"
          size="icon"
          className="size-9 rounded-lg"
          aria-label="Move up"
          disabled={index === 0}
          onClick={() => onMove(index, index - 1)}
        >
          <ChevronUp />
        </Button>
        <button
          type="button"
          className="flex size-9 touch-none items-center justify-center rounded-lg border border-border text-steel select-none"
          aria-label="Drag to reorder"
          onPointerDown={(event) => {
            origin.current = index;
            startY.current = event.clientY;
            event.currentTarget.setPointerCapture(event.pointerId);
          }}
          onPointerMove={(event) => {
            if (!event.currentTarget.hasPointerCapture(event.pointerId)) return;
            const delta = event.clientY - startY.current;
            setOffset(delta);
            if (delta > 56 && origin.current < count - 1) {
              onMove(origin.current, origin.current + 1);
              origin.current += 1;
              startY.current = event.clientY;
              setOffset(0);
            } else if (delta < -56 && origin.current > 0) {
              onMove(origin.current, origin.current - 1);
              origin.current -= 1;
              startY.current = event.clientY;
              setOffset(0);
            }
          }}
          onPointerUp={(event) => {
            if (event.currentTarget.hasPointerCapture(event.pointerId)) {
              event.currentTarget.releasePointerCapture(event.pointerId);
            }
            setOffset(0);
          }}
          onPointerCancel={(event) => {
            if (event.currentTarget.hasPointerCapture(event.pointerId)) {
              event.currentTarget.releasePointerCapture(event.pointerId);
            }
            setOffset(0);
          }}
        >
          <GripVertical className="size-4" />
        </button>
        <Button
          type="button"
          variant="outline"
          size="icon"
          className="size-9 rounded-lg"
          aria-label="Move down"
          disabled={index === count - 1}
          onClick={() => onMove(index, index + 1)}
        >
          <ChevronDown />
        </Button>
      </div>
      <div className="min-w-0 flex-1">{children}</div>
    </div>
  );
}
