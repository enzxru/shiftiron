import type { Gear, Muscle, Pose } from "@/types.ts";
import { MUSCLE_LABEL } from "@/types.ts";

type Point = { x: number; y: number };

type FigurePoints = {
  hip: Point;
  shoulder: Point;
  head: Point;
  kneeL: Point;
  ankleL: Point;
  kneeR: Point;
  ankleR: Point;
  elbowL: Point;
  handL: Point;
  elbowR: Point;
  handR: Point;
};

const TORSO = 74;
const THIGH = 68;
const SHIN = 64;
const UPPER = 44;
const FORE = 40;

function polar(origin: Point, deg: number, len: number): Point {
  const rad = (deg * Math.PI) / 180;
  return {
    x: origin.x + Math.sin(rad) * len,
    y: origin.y + Math.cos(rad) * len,
  };
}

function build(pose: Pose): FigurePoints {
  const hip = { x: pose.hipX ?? 140, y: pose.hipY ?? 180 };
  const shoulder = polar(hip, 180 - pose.torso, TORSO);
  const head = polar(shoulder, 180 - pose.torso, 26);
  const kneeL = polar(hip, pose.thighL, THIGH);
  const ankleL = polar(kneeL, pose.thighL - pose.kneeL, SHIN);
  const kneeR = polar(hip, pose.thighR, THIGH);
  const ankleR = polar(kneeR, pose.thighR - pose.kneeR, SHIN);
  const elbowL = polar(shoulder, pose.armL, UPPER);
  const handL = polar(elbowL, pose.armL + pose.elbowL, FORE);
  const elbowR = polar(shoulder, pose.armR, UPPER);
  const handR = polar(elbowR, pose.armR + pose.elbowR, FORE);
  const points = {
    hip,
    shoulder,
    head,
    kneeL,
    ankleL,
    kneeR,
    ankleR,
    elbowL,
    handL,
    elbowR,
    handR,
  };
  fit(points, pose.plant);
  return points;
}

function fit(points: FigurePoints, plant: Pose["plant"]): void {
  const all = Object.values(points);
  if (plant === "feet") {
    const low = Math.max(points.ankleL.y, points.ankleR.y);
    shift(points, 0, 332 - low);
  }
  const box = () => {
    const xs = all.map((point) => point.x);
    const ys = all.map((point) => point.y);
    return {
      minX: Math.min(...xs),
      maxX: Math.max(...xs),
      minY: Math.min(...ys),
      maxY: Math.max(...ys),
    };
  };
  let bounds = box();
  const pad = 28;
  const scale = Math.min(
    1,
    (280 - pad * 2) / Math.max(1, bounds.maxX - bounds.minX),
    (360 - pad) / Math.max(1, bounds.maxY - bounds.minY),
  );
  if (scale < 0.999) {
    const cx = (bounds.minX + bounds.maxX) / 2;
    const cy = (bounds.minY + bounds.maxY) / 2;
    for (const point of all) {
      point.x = cx + (point.x - cx) * scale;
      point.y = cy + (point.y - cy) * scale;
    }
    if (plant === "feet") {
      const low = Math.max(points.ankleL.y, points.ankleR.y);
      shift(points, 0, 332 - low);
    }
  }
  bounds = box();
  let dx = 0;
  if (bounds.minX < pad) dx = pad - bounds.minX;
  if (bounds.maxX + dx > 280 - pad) dx = 280 - pad - bounds.maxX;
  let dy = 0;
  if (plant === "fixed") {
    if (bounds.minY < 20) dy = 20 - bounds.minY;
    if (bounds.maxY + dy > 360) dy = 360 - bounds.maxY;
  }
  shift(points, dx, dy);
}

function shift(points: FigurePoints, dx: number, dy: number): void {
  for (const point of Object.values(points)) {
    point.x += dx;
    point.y += dy;
  }
}

function line(a: Point, b: Point): string {
  return `M ${a.x.toFixed(1)} ${a.y.toFixed(1)} L ${b.x.toFixed(1)} ${b.y.toFixed(1)}`;
}

function jointReading(pose: Pose): string {
  const angle = arcValue(pose);
  const n = angle.value;
  if (angle.at === "knee") {
    if (n < 20) return `Knee ${n}° · almost straight`;
    if (n < 55) return `Knee ${n}° · soft bend`;
    if (n < 95) return `Knee ${n}° · working bend`;
    return `Knee ${n}° · deep`;
  }
  if (angle.at === "hip") {
    const supine = pose.torso <= -60;
    if (n < 30) return `Hip ${n}° · ${supine ? "extended" : "standing tall"}`;
    if (n < 70) return `Hip ${n}° · ${supine ? "hips low" : "hinging"}`;
    return `Hip ${n}° · folded`;
  }
  if (angle.at === "shoulder") {
    if (n < 25) return `Shoulder ${n}° · arm at the side`;
    if (n < 70) return `Shoulder ${n}° · arm rising`;
    return `Shoulder ${n}° · arm out`;
  }
  if (n < 20) return `Elbow ${n}° · nearly straight`;
  if (n < 70) return `Elbow ${n}° · soft bend`;
  return `Elbow ${n}° · bent`;
}

function arcValue(pose: Pose): { label: string; value: number; at: "knee" | "hip" | "elbow" | "shoulder" } {
  if (pose.arc === "knee") return { label: "knee", value: Math.round(pose.kneeL), at: "knee" };
  if (pose.arc === "hip") {
    const value =
      pose.torso <= -60
        ? Math.abs(pose.thighL + pose.torso)
        : Math.abs(pose.thighL - pose.torso);
    return { label: "hip", value: Math.round(value), at: "hip" };
  }
  if (pose.arc === "shoulder") {
    return { label: "shoulder", value: Math.round(Math.abs(pose.armL)), at: "shoulder" };
  }
  return { label: "elbow", value: Math.round(pose.elbowL), at: "elbow" };
}

function Figure({
  pose,
  muscles,
  caption,
}: {
  pose: Pose;
  muscles: Muscle[];
  caption: string;
}) {
  const points = build(pose);
  const lit = new Set(muscles.length > 0 ? muscles : pose.muscles);
  const angle = arcValue(pose);
  const anchor =
    angle.at === "knee"
      ? points.kneeL
      : angle.at === "hip"
        ? points.hip
        : angle.at === "elbow"
          ? points.elbowL
          : points.shoulder;
  const forward = 90 - pose.torso;
  const nose = polar(points.head, forward, 18);

  return (
    <figure className="min-w-0">
      <svg viewBox="0 0 280 390" className="mx-auto h-auto max-h-64 w-full" role="img" aria-label={`${caption} position`}>
        <rect x="0" y="0" width="280" height="390" rx="18" fill="#10151c" />
        <line x1="24" y1="348" x2="256" y2="348" stroke="#2C3744" strokeWidth="2" />
        <Gear pose={pose} points={points} behind />
        <Support pose={pose} points={points} />
        <Limb a={points.hip} b={points.kneeR} hot={false} width={9} />
        <Limb a={points.kneeR} b={points.ankleR} hot={false} width={8} />
        <Limb
          a={points.hip}
          b={points.shoulder}
          hot={lit.has("lats") || lit.has("chest") || lit.has("core") || lit.has("upper-back")}
          width={12}
        />
        <Limb
          a={points.hip}
          b={points.kneeL}
          hot={
            lit.has("quads") ||
            lit.has("hamstrings") ||
            lit.has("glutes") ||
            lit.has("adductors") ||
            lit.has("abductors")
          }
          width={11}
        />
        <Limb a={points.kneeL} b={points.ankleL} hot={lit.has("calves")} width={9} />
        <Limb
          a={points.shoulder}
          b={points.elbowL}
          hot={lit.has("shoulders") || lit.has("biceps") || lit.has("triceps")}
          width={8}
        />
        <Limb a={points.elbowL} b={points.handL} hot={lit.has("biceps") || lit.has("triceps")} width={7} />
        <Limb a={points.shoulder} b={points.elbowR} hot={false} width={7} />
        <Limb a={points.elbowR} b={points.handR} hot={false} width={6} />
        <line
          x1={points.shoulder.x}
          y1={points.shoulder.y}
          x2={points.head.x}
          y2={points.head.y}
          stroke="#D5DEE8"
          strokeWidth="6"
          strokeLinecap="round"
        />
        <circle cx={points.head.x} cy={points.head.y} r="16" fill="#1B222C" stroke="#D5DEE8" strokeWidth="3" />
        <line
          x1={points.head.x}
          y1={points.head.y}
          x2={nose.x}
          y2={nose.y}
          stroke="#00D4FF"
          strokeWidth="3"
          strokeLinecap="round"
        />
        <Foot at={points.ankleL} />
        <Foot at={points.ankleR} />
        {(
          [
            ["hip", points.hip],
            ["shoulder", points.shoulder],
            ["knee", points.kneeL],
            ["ankle", points.ankleL],
            ["elbow", points.elbowL],
          ] as const
        ).map(([name, point]) => (
          <circle key={name} cx={point.x} cy={point.y} r="4.5" fill="#F4F7FB" />
        ))}
        <circle cx={anchor.x} cy={anchor.y} r="11" fill="none" stroke="#00D4FF" strokeWidth="2" />
        <Gear pose={pose} points={points} behind={false} />
      </svg>
      <figcaption className="mt-1 text-center text-xs leading-5 text-steel">
        <span className="block text-foreground">{caption}</span>
        <span className="mt-0.5 block">{jointReading(pose)}</span>
      </figcaption>
    </figure>
  );
}

function Foot({ at }: { at: Point }) {
  return (
    <path
      d={`M ${at.x.toFixed(1)} ${at.y.toFixed(1)} l 16 4`}
      stroke="#D5DEE8"
      strokeWidth="4"
      strokeLinecap="round"
      fill="none"
    />
  );
}

function Limb({
  a,
  b,
  hot,
  width,
}: {
  a: Point;
  b: Point;
  hot: boolean;
  width: number;
}) {
  return (
    <g>
      {hot ? (
        <path
          d={line(a, b)}
          stroke="#00D4FF"
          strokeWidth={width + 8}
          strokeLinecap="round"
          opacity="0.45"
          fill="none"
        />
      ) : null}
      <path
        d={line(a, b)}
        stroke={hot ? "#E7EEF5" : "#9AABBC"}
        strokeWidth={width}
        strokeLinecap="round"
        fill="none"
      />
    </g>
  );
}

function Gear({
  pose,
  points,
  behind,
}: {
  pose: Pose;
  points: FigurePoints;
  behind: boolean;
}) {
  const gear = pose.gear;
  if (behind && gear.type === "machine") return <Machine gear={gear} points={points} />;
  if (behind) return null;
  if (gear.type === "barbell") return <Bar points={points} />;
  if (gear.type === "dumbbell") return <Bells points={points} />;
  if (gear.type === "cable") return <Cable gear={gear} points={points} />;
  if (gear.type === "belt") {
    return (
      <ellipse
        cx={points.hip.x}
        cy={points.hip.y + 8}
        rx="22"
        ry="10"
        fill="none"
        stroke="#00D4FF"
        strokeWidth="3"
      />
    );
  }
  if (gear.type === "pullup") {
    const y = Math.min(points.handL.y, points.handR.y) - 10;
    return (
      <g>
        <line x1="70" y1={y} x2="210" y2={y} stroke="#8FB4D4" strokeWidth="6" strokeLinecap="round" />
        <line x1="78" y1={y} x2="78" y2={y - 28} stroke="#8FB4D4" strokeWidth="4" />
        <line x1="202" y1={y} x2="202" y2={y - 28} stroke="#8FB4D4" strokeWidth="4" />
      </g>
    );
  }
  return null;
}

function Bar({ points }: { points: FigurePoints }) {
  const hand = points.handL.y < points.handR.y ? points.handL : points.handR;
  const towardCenter = hand.x > 150 ? -1 : 1;
  const plate = { x: hand.x + towardCenter * 18, y: hand.y };
  return (
    <g>
      <line
        x1={hand.x - towardCenter * 4}
        y1={hand.y}
        x2={plate.x}
        y2={plate.y}
        stroke="#C5D0DC"
        strokeWidth="4"
        strokeLinecap="round"
      />
      <circle cx={plate.x} cy={plate.y} r="13" fill="#161B22" stroke="#8FB4D4" strokeWidth="4" />
      <circle cx={plate.x} cy={plate.y} r="4" fill="#8FB4D4" />
    </g>
  );
}

function Bells({ points }: { points: FigurePoints }) {
  return (
    <g>
      <Bell at={points.handL} />
      <Bell at={points.handR} />
    </g>
  );
}

function Bell({ at }: { at: Point }) {
  return (
    <g>
      <line x1={at.x - 12} y1={at.y} x2={at.x + 12} y2={at.y} stroke="#C5D0DC" strokeWidth="3" />
      <rect x={at.x - 18} y={at.y - 7} width="7" height="14" rx="1.5" fill="#00D4FF" />
      <rect x={at.x + 11} y={at.y - 7} width="7" height="14" rx="1.5" fill="#00D4FF" />
    </g>
  );
}

function Cable({
  gear,
  points,
}: {
  gear: Extract<Gear, { type: "cable" }>;
  points: FigurePoints;
}) {
  const anchor =
    gear.anchor === "high"
      ? { x: 34, y: 36 }
      : gear.anchor === "mid"
        ? { x: 34, y: 150 }
        : { x: 34, y: 300 };
  const hand = points.handL.x <= points.handR.x ? points.handL : points.handR;
  return (
    <g>
      <rect x="18" y="24" width="16" height="300" rx="4" fill="#243140" />
      <circle cx={anchor.x} cy={anchor.y} r="5" fill="#8FB4D4" />
      <line
        x1={anchor.x}
        y1={anchor.y}
        x2={hand.x}
        y2={hand.y}
        stroke="#00D4FF"
        strokeWidth="2"
        strokeDasharray="4 3"
      />
    </g>
  );
}

function Support({ pose, points }: { pose: Pose; points: FigurePoints }) {
  if (pose.torso > -60) return null;
  const left = Math.min(points.head.x, points.hip.x) - 8;
  const width = Math.abs(points.hip.x - points.head.x) + 36;
  const y = Math.max(points.hip.y, points.shoulder.y) + 8;
  return <rect x={left} y={y} width={width} height="12" rx="4" fill="#243140" />;
}

function Machine({
  gear,
  points,
}: {
  gear: Extract<Gear, { type: "machine" }>;
  points: FigurePoints;
}) {
  if (gear.pad === "legpress") {
    return (
      <g>
        <rect x="150" y="70" width="92" height="16" rx="6" fill="#243140" transform="rotate(-28 196 78)" />
        <rect x="36" y={points.hip.y - 20} width="70" height="18" rx="6" fill="#243140" />
      </g>
    );
  }
  if (gear.pad === "ghd" || gear.pad === "reverse-hyper") {
    return (
      <rect
        x={points.hip.x - 46}
        y={points.hip.y - 8}
        width="92"
        height="16"
        rx="6"
        fill="#243140"
      />
    );
  }
  return (
    <g>
      <rect x={points.hip.x - 70} y={points.hip.y + 6} width="78" height="16" rx="6" fill="#243140" />
      <rect x={points.shoulder.x - 18} y={points.shoulder.y - 10} width="16" height="70" rx="6" fill="#243140" />
    </g>
  );
}

export function PoseDiagram({
  start,
  end,
  muscles,
  startLabel,
  endLabel,
  motion,
}: {
  start: Pose;
  end: Pose;
  muscles: Muscle[];
  startLabel: string;
  endLabel: string;
  motion: string;
}) {
  const labels = muscles.map((muscle) => MUSCLE_LABEL[muscle]);
  const from = arcValue(start);
  const to = arcValue(end);
  const delta = to.value - from.value;
  const joint = from.label.charAt(0).toUpperCase() + from.label.slice(1);
  const travel =
    Math.abs(delta) < 8
      ? `${joint} stays near ${to.value}°`
      : `${joint} moves from ${from.value}° to ${to.value}°`;
  return (
    <div>
      <p className="mb-2 text-sm leading-6">{motion}</p>
      <div className="grid grid-cols-2 gap-2">
        <Figure pose={{ ...start, muscles }} muscles={muscles} caption={startLabel} />
        <Figure pose={{ ...end, muscles }} muscles={muscles} caption={endLabel} />
      </div>
      <p className="mt-2 text-center text-xs leading-5 text-steel">
        {travel}. Cyan marks {labels.join(" · ") || "the working muscles"}. The ring sits on that joint.
      </p>
    </div>
  );
}
