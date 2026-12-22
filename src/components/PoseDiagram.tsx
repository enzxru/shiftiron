import { Pause, Play } from "lucide-react";
import { useEffect, useId, useMemo, useState } from "react";
import type { Gear, Muscle, Pose } from "@/types.ts";
import { MUSCLE_LABEL } from "@/types.ts";

type Point = { x: number; y: number };

type FigurePoints = {
  hip: Point;
  shoulder: Point;
  neck: Point;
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

type FrameBox = {
  scale: number;
  tx: number;
  ty: number;
  floorY: number;
};

const TORSO = 72;
const THIGH = 66;
const SHIN = 62;
const UPPER = 42;
const FORE = 38;

function polar(origin: Point, deg: number, len: number): Point {
  const rad = (deg * Math.PI) / 180;
  return {
    x: origin.x + Math.sin(rad) * len,
    y: origin.y + Math.cos(rad) * len,
  };
}

function lerp(a: number, b: number, t: number): number {
  return a + (b - a) * t;
}

function interpolatePose(start: Pose, end: Pose, t: number): Pose {
  return {
    ...start,
    torso: lerp(start.torso, end.torso, t),
    thighL: lerp(start.thighL, end.thighL, t),
    kneeL: lerp(start.kneeL, end.kneeL, t),
    thighR: lerp(start.thighR, end.thighR, t),
    kneeR: lerp(start.kneeR, end.kneeR, t),
    armL: lerp(start.armL, end.armL, t),
    elbowL: lerp(start.elbowL, end.elbowL, t),
    armR: lerp(start.armR, end.armR, t),
    elbowR: lerp(start.elbowR, end.elbowR, t),
    hipX:
      start.hipX != null || end.hipX != null
        ? lerp(start.hipX ?? 140, end.hipX ?? 140, t)
        : undefined,
    hipY:
      start.hipY != null || end.hipY != null
        ? lerp(start.hipY ?? 180, end.hipY ?? 180, t)
        : undefined,
  };
}

function rawPoints(pose: Pose): FigurePoints {
  const hip = { x: pose.hipX ?? 140, y: pose.hipY ?? 180 };
  const upAngle = 180 - pose.torso;
  const shoulder = polar(hip, upAngle, TORSO);
  const neck = polar(shoulder, upAngle, 10);
  const head = polar(shoulder, upAngle, 25);
  const kneeL = polar(hip, pose.thighL, THIGH);
  const ankleL = polar(kneeL, pose.thighL - pose.kneeL, SHIN);
  const kneeR = polar(hip, pose.thighR, THIGH);
  const ankleR = polar(kneeR, pose.thighR - pose.kneeR, SHIN);
  const elbowL = polar(shoulder, pose.armL, UPPER);
  const handL = polar(elbowL, pose.armL + pose.elbowL, FORE);
  const elbowR = polar(shoulder, pose.armR, UPPER);
  const handR = polar(elbowR, pose.armR + pose.elbowR, FORE);
  const points: FigurePoints = {
    hip,
    shoulder,
    neck,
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

  if (pose.gear.type === "pullup") {
    const barY = Math.min(points.handL.y, points.handR.y);
    shiftPoints(points, 0, 56 - barY);
  } else if (pose.plant === "feet") {
    const lowestFoot = Math.max(points.ankleL.y, points.ankleR.y);
    shiftPoints(points, 0, 320 - lowestFoot);
  }
  return points;
}

function shiftPoints(points: FigurePoints, dx: number, dy: number): void {
  for (const point of Object.values(points)) {
    point.x += dx;
    point.y += dy;
  }
}

function cableOnRight(start: Pose): boolean {
  if (start.gear.type !== "cable") return false;
  return start.armL >= 0;
}

function computeFrame(start: Pose, end: Pose, width: number, height: number): FrameBox {
  const samples = [0, 0.5, 1].map((t) => rawPoints(interpolatePose(start, end, t)));
  let minX = Infinity;
  let maxX = -Infinity;
  let minY = Infinity;
  let maxY = -Infinity;

  for (const pts of samples) {
    for (const point of Object.values(pts)) {
      if (point.x < minX) minX = point.x;
      if (point.x > maxX) maxX = point.x;
      if (point.y < minY) minY = point.y;
      if (point.y > maxY) maxY = point.y;
    }
  }

  const cableRight = cableOnRight(start);
  const cableLeft = start.gear.type === "cable" && !cableRight;

  // Reserve comfortable margin for head, shoes, and attached gear.
  minX -= cableLeft ? 58 : 30;
  maxX += cableRight ? 62 : 34;
  minY -= start.gear.type === "pullup" ? 36 : 32;
  maxY += 20;

  const floorRaw =
    start.gear.type === "pullup"
      ? maxY + 8
      : start.plant === "feet"
        ? 330
        : maxY - 2;
  if (floorRaw > maxY) maxY = floorRaw;

  const padX = 18;
  const padTop = 36;
  const padBottom = 16;
  const availW = width - padX * 2;
  const availH = height - padTop - padBottom;
  const spanW = Math.max(1, maxX - minX);
  const spanH = Math.max(1, maxY - minY);
  const scale = Math.min(1.28, availW / spanW, availH / spanH);

  const cx = (minX + maxX) / 2;
  const tx = width / 2 - cx * scale;
  const usedH = spanH * scale;
  // Slightly below vertical center so grounded exercises feel anchored without excess top void.
  const ty = padTop + (availH - usedH) * 0.62 - minY * scale;
  const floorY = floorRaw * scale + ty;

  return { scale, tx, ty, floorY };
}

function project(points: FigurePoints, frame: FrameBox): FigurePoints {
  const map = (p: Point): Point => ({
    x: p.x * frame.scale + frame.tx,
    y: p.y * frame.scale + frame.ty,
  });
  return {
    hip: map(points.hip),
    shoulder: map(points.shoulder),
    neck: map(points.neck),
    head: map(points.head),
    kneeL: map(points.kneeL),
    ankleL: map(points.ankleL),
    kneeR: map(points.kneeR),
    ankleR: map(points.ankleR),
    elbowL: map(points.elbowL),
    handL: map(points.handL),
    elbowR: map(points.elbowR),
    handR: map(points.handR),
  };
}

function unitVec(a: Point, b: Point): { dx: number; dy: number; len: number } {
  const dx = b.x - a.x;
  const dy = b.y - a.y;
  const len = Math.hypot(dx, dy) || 1;
  return { dx: dx / len, dy: dy / len, len };
}

/** Tapered anatomical limb capsule connecting `a` (radius rA) to `b` (radius rB). */
function capsulePath(a: Point, b: Point, rA: number, rB: number): string {
  const { dx, dy } = unitVec(a, b);
  const nx = -dy;
  const ny = dx;

  const a1 = { x: a.x + nx * rA, y: a.y + ny * rA };
  const a2 = { x: a.x - nx * rA, y: a.y - ny * rA };
  const b1 = { x: b.x + nx * rB, y: b.y + ny * rB };
  const b2 = { x: b.x - nx * rB, y: b.y - ny * rB };

  return [
    `M ${a1.x.toFixed(1)} ${a1.y.toFixed(1)}`,
    `L ${b1.x.toFixed(1)} ${b1.y.toFixed(1)}`,
    `A ${rB.toFixed(1)} ${rB.toFixed(1)} 0 0 1 ${b2.x.toFixed(1)} ${b2.y.toFixed(1)}`,
    `L ${a2.x.toFixed(1)} ${a2.y.toFixed(1)}`,
    `A ${rA.toFixed(1)} ${rA.toFixed(1)} 0 0 1 ${a1.x.toFixed(1)} ${a1.y.toFixed(1)}`,
    "Z",
  ].join(" ");
}

/** Anatomical muscle belly strip along one side (front = +1, back = -1) of segment a -> b. */
function muscleBellyPath(
  a: Point,
  b: Point,
  side: 1 | -1,
  tStart: number,
  tEnd: number,
  offset: number,
  bulge: number,
): string {
  const { dx, dy } = unitVec(a, b);
  // Perpendicular to segment. When facing right, choose outward normal aligned with `side`.
  const nx = -dy * side;
  const ny = dx * side;
  const p0 = { x: lerp(a.x, b.x, tStart) + nx * offset, y: lerp(a.y, b.y, tStart) + ny * offset };
  const p1 = { x: lerp(a.x, b.x, tEnd) + nx * offset, y: lerp(a.y, b.y, tEnd) + ny * offset };
  const midT = (tStart + tEnd) / 2;
  const outer = {
    x: lerp(a.x, b.x, midT) + nx * (offset + bulge),
    y: lerp(a.y, b.y, midT) + ny * (offset + bulge),
  };
  const inner = {
    x: lerp(a.x, b.x, midT) + nx * (offset - bulge * 0.32),
    y: lerp(a.y, b.y, midT) + ny * (offset - bulge * 0.32),
  };
  return [
    `M ${p0.x.toFixed(1)} ${p0.y.toFixed(1)}`,
    `Q ${outer.x.toFixed(1)} ${outer.y.toFixed(1)} ${p1.x.toFixed(1)} ${p1.y.toFixed(1)}`,
    `Q ${inner.x.toFixed(1)} ${inner.y.toFixed(1)} ${p0.x.toFixed(1)} ${p0.y.toFixed(1)}`,
    "Z",
  ].join(" ");
}

/** Sculpted human torso silhouette (broad chest/lats tapering to waist and pelvis). */
function torsoPath(hip: Point, shoulder: Point, scale: number): string {
  const { dx, dy, len } = unitVec(hip, shoulder);
  // Front-facing normal: rotate (hip->shoulder) 90° clockwise in screen coords (x right, y down).
  const fx = -dy;
  const fy = dx;
  const pt = (t: number, f: number): Point => ({
    x: hip.x + dx * len * t + fx * f * scale,
    y: hip.y + dy * len * t + fy * f * scale,
  });

  const pelvF = pt(0.02, 10.5);
  const waistF = pt(0.42, 9);
  const chestF = pt(0.84, 13.5);
  const neckF = pt(1.03, 5.5);
  const neckB = pt(1.02, -6.5);
  const upperB = pt(0.82, -13);
  const lowB = pt(0.38, -8.5);
  const gluteB = pt(0.02, -13.5);
  const baseMid = pt(-0.08, -2);

  return [
    `M ${pelvF.x.toFixed(1)} ${pelvF.y.toFixed(1)}`,
    `Q ${waistF.x.toFixed(1)} ${waistF.y.toFixed(1)} ${chestF.x.toFixed(1)} ${chestF.y.toFixed(1)}`,
    `Q ${pt(0.98, 12).x.toFixed(1)} ${pt(0.98, 12).y.toFixed(1)} ${neckF.x.toFixed(1)} ${neckF.y.toFixed(1)}`,
    `L ${neckB.x.toFixed(1)} ${neckB.y.toFixed(1)}`,
    `Q ${pt(0.96, -12.5).x.toFixed(1)} ${pt(0.96, -12.5).y.toFixed(1)} ${upperB.x.toFixed(1)} ${upperB.y.toFixed(1)}`,
    `Q ${lowB.x.toFixed(1)} ${lowB.y.toFixed(1)} ${gluteB.x.toFixed(1)} ${gluteB.y.toFixed(1)}`,
    `Q ${baseMid.x.toFixed(1)} ${baseMid.y.toFixed(1)} ${pelvF.x.toFixed(1)} ${pelvF.y.toFixed(1)}`,
    "Z",
  ].join(" ");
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

function motionTrackPoint(pose: Pose, points: FigurePoints): Point {
  if (pose.gear.type === "barbell" || pose.gear.type === "dumbbell" || pose.gear.type === "cable") {
    if (pose.arc === "elbow" || pose.arc === "shoulder") return points.handL;
  }
  if (pose.arc === "knee") {
    return pose.torso <= -60 ? points.ankleL : points.hip;
  }
  if (pose.arc === "hip") {
    return pose.torso <= -60 ? points.hip : points.shoulder;
  }
  return points.handL;
}

function FigureSvg({
  pose,
  ghostPose,
  startPose,
  endPose,
  muscles,
  width,
  height,
  ariaLabel,
  badge,
}: {
  pose: Pose;
  ghostPose?: Pose;
  startPose: Pose;
  endPose: Pose;
  muscles: Muscle[];
  width: number;
  height: number;
  ariaLabel: string;
  badge?: string;
}) {
  const uid = useId().replace(/:/g, "");
  const frame = useMemo(
    () => computeFrame(startPose, endPose, width, height),
    [startPose, endPose, width, height],
  );
  const points = project(rawPoints(pose), frame);
  const startPts = useMemo(() => project(rawPoints(startPose), frame), [startPose, frame]);
  const endPts = useMemo(() => project(rawPoints(endPose), frame), [endPose, frame]);
  const ghostPts = ghostPose ? project(rawPoints(ghostPose), frame) : null;

  const lit = new Set(muscles.length > 0 ? muscles : pose.muscles);
  const s = frame.scale;

  // Motion guide arc between start and end tracked landmark.
  const trackA = motionTrackPoint(startPose, startPts);
  const trackB = motionTrackPoint(endPose, endPts);
  const trackDist = Math.hypot(trackB.x - trackA.x, trackB.y - trackA.y);
  const trackMid = {
    x: (trackA.x + trackB.x) / 2 + (trackB.y - trackA.y) * 0.14,
    y: (trackA.y + trackB.y) / 2 - (trackB.x - trackA.x) * 0.14,
  };

  // Head profile orientation.
  const forwardDeg = 90 - pose.torso;
  const headR = 13.5 * s;
  const brow = polar(points.head, forwardDeg, headR * 0.85);
  const chin = polar(points.head, forwardDeg - 36, headR * 0.92);

  // Check if rear foot is elevated (e.g., Bulgarian split squat) so we draw a low rear bench.
  const rearBench =
    pose.plant === "feet" &&
    pose.gear.type !== "pullup" &&
    pose.torso > -45 &&
    startPts.ankleR.y < frame.floorY - 20 * s;

  return (
    <svg
      viewBox={`0 0 ${width} ${height}`}
      className="h-auto w-full rounded-2xl border border-border/80 bg-[#0d1218]"
      role="img"
      aria-label={ariaLabel}
    >
      <defs>
        <radialGradient id={`bg-${uid}`} cx="50%" cy="42%" r="64%">
          <stop offset="0%" stopColor="#18222f" />
          <stop offset="100%" stopColor="#0c1117" />
        </radialGradient>
        <linearGradient id={`body-${uid}`} x1="0%" y1="0%" x2="100%" y2="100%">
          <stop offset="0%" stopColor="#46586d" />
          <stop offset="100%" stopColor="#283545" />
        </linearGradient>
        <linearGradient id={`body-back-${uid}`} x1="0%" y1="0%" x2="100%" y2="100%">
          <stop offset="0%" stopColor="#2c3948" />
          <stop offset="100%" stopColor="#1c2530" />
        </linearGradient>
        <linearGradient id={`muscle-${uid}`} x1="0%" y1="0%" x2="100%" y2="100%">
          <stop offset="0%" stopColor="#5ce6ff" />
          <stop offset="100%" stopColor="#00b8e6" />
        </linearGradient>
        <filter id={`glow-${uid}`} x="-40%" y="-40%" width="180%" height="180%">
          <feGaussianBlur stdDeviation="4" result="blur" />
          <feMerge>
            <feMergeNode in="blur" />
            <feMergeNode in="SourceGraphic" />
          </feMerge>
        </filter>
        <marker
          id={`arrow-${uid}`}
          viewBox="0 0 10 10"
          refX="7"
          refY="5"
          markerWidth="5.5"
          markerHeight="5.5"
          orient="auto-start-reverse"
        >
          <path d="M 1 2 L 8 5 L 1 8 z" fill="#00d4ff" opacity="0.85" />
        </marker>
      </defs>

      {/* Studio backdrop & subtle measurement grid */}
      <rect x="0" y="0" width={width} height={height} fill={`url(#bg-${uid})`} />
      <g stroke="#243140" strokeWidth="1" opacity="0.32">
        <line x1="0" y1={Math.round(height * 0.28)} x2={width} y2={Math.round(height * 0.28)} />
        <line x1="0" y1={Math.round(height * 0.56)} x2={width} y2={Math.round(height * 0.56)} />
        <line x1={Math.round(width * 0.5)} y1="12" x2={Math.round(width * 0.5)} y2={frame.floorY} strokeDasharray="3 5" />
      </g>

      {/* Ground plane & soft ambient shadow */}
      <line x1="16" y1={frame.floorY} x2={width - 16} y2={frame.floorY} stroke="#334355" strokeWidth="2" strokeLinecap="round" />
      {pose.gear.type !== "pullup" ? (
        <ellipse
          cx={points.hip.x}
          cy={frame.floorY + 1}
          rx={Math.max(24, 52 * s)}
          ry={3.5}
          fill="#06090d"
          opacity="0.65"
        />
      ) : null}

      {/* Ghost reference silhouette (subtle outline of the opposite phase during animation) */}
      {ghostPts ? (
        <g opacity="0.16" fill="#7aa0c4">
          <path d={torsoPath(ghostPts.hip, ghostPts.shoulder, s)} />
          <path d={capsulePath(ghostPts.hip, ghostPts.kneeL, 10 * s, 7.5 * s)} />
          <path d={capsulePath(ghostPts.kneeL, ghostPts.ankleL, 7 * s, 4.5 * s)} />
          <path d={capsulePath(ghostPts.shoulder, ghostPts.elbowL, 7 * s, 5.5 * s)} />
          <path d={capsulePath(ghostPts.elbowL, ghostPts.handL, 5 * s, 3.8 * s)} />
          <circle cx={ghostPts.head.x} cy={ghostPts.head.y} r={headR * 0.92} />
        </g>
      ) : null}

      {/* Equipment rendered behind the athlete */}
      <EquipmentBehind
        pose={pose}
        points={points}
        startPts={startPts}
        frame={frame}
        rearBench={rearBench}
      />

      {/* Far-side (right) leg & arm for crisp 3D depth separation */}
      <g fill={`url(#body-back-${uid})`} stroke="#141c25" strokeWidth="1.2">
        <path d={capsulePath(points.hip, points.kneeR, 10.5 * s, 7.2 * s)} />
        <path d={capsulePath(points.kneeR, points.ankleR, 7 * s, 4.4 * s)} />
        <Shoe at={points.ankleR} scale={s} back />
        <path d={capsulePath(points.shoulder, points.elbowR, 6.8 * s, 5.2 * s)} />
        <path d={capsulePath(points.elbowR, points.handR, 5 * s, 3.6 * s)} />
      </g>

      {/* Sculpted foreground torso + neck + anatomical head */}
      <g fill={`url(#body-${uid})`} stroke="#7a93ad" strokeWidth="1.25" strokeLinejoin="round">
        <path d={torsoPath(points.hip, points.shoulder, s)} />
        <path d={capsulePath(points.shoulder, points.neck, 6.5 * s, 5.2 * s)} stroke="none" />
        <circle cx={points.head.x} cy={points.head.y} r={headR} />
        {/* Subtle forward-facing brow/jaw silhouette mark */}
        <path
          d={`M ${brow.x.toFixed(1)} ${brow.y.toFixed(1)} L ${chin.x.toFixed(1)} ${chin.y.toFixed(1)}`}
          stroke="#b8cce0"
          strokeWidth={Math.max(1.5, 2 * s)}
          strokeLinecap="round"
        />
      </g>

      {/* Foreground (left) leg */}
      <g fill={`url(#body-${uid})`} stroke="#7a93ad" strokeWidth="1.25" strokeLinejoin="round">
        <path d={capsulePath(points.hip, points.kneeL, 11.5 * s, 7.8 * s)} />
        <path d={capsulePath(points.kneeL, points.ankleL, 7.5 * s, 4.6 * s)} />
        <Shoe at={points.ankleL} scale={s} back={false} />
      </g>

      {/* Target muscle anatomical overlays (torso + lower body) */}
      <MuscleHighlights
        points={points}
        scale={s}
        lit={lit}
        fillId={`muscle-${uid}`}
        glowId={`glow-${uid}`}
        layer="body"
      />

      {/* Foreground (left) arm */}
      <g fill={`url(#body-${uid})`} stroke="#7a93ad" strokeWidth="1.25" strokeLinejoin="round">
        <path d={capsulePath(points.shoulder, points.elbowL, 7.4 * s, 5.6 * s)} />
        <path d={capsulePath(points.elbowL, points.handL, 5.4 * s, 3.8 * s)} />
        <circle cx={points.handL.x} cy={points.handL.y} r={4.2 * s} fill="#53687e" />
      </g>

      {/* Target muscle anatomical overlays (shoulders + arms) */}
      <MuscleHighlights
        points={points}
        scale={s}
        lit={lit}
        fillId={`muscle-${uid}`}
        glowId={`glow-${uid}`}
        layer="arms"
      />

      {/* Directional motion arc */}
      {trackDist > 16 ? (
        <path
          d={`M ${trackA.x.toFixed(1)} ${trackA.y.toFixed(1)} Q ${trackMid.x.toFixed(1)} ${trackMid.y.toFixed(1)} ${trackB.x.toFixed(1)} ${trackB.y.toFixed(1)}`}
          fill="none"
          stroke="#00d4ff"
          strokeWidth="2"
          strokeDasharray="4 4"
          opacity="0.72"
          markerEnd={`url(#arrow-${uid})`}
        />
      ) : null}

      {/* Equipment rendered in front of the athlete */}
      <EquipmentFront pose={pose} startPose={startPose} points={points} frame={frame} width={width} />

      {/* Crisp corner step badge (e.g., "1 · START" / "2 · FINISH") */}
      {badge ? (
        <g>
          <rect x="10" y="10" width={badge.length * 7.2 + 16} height="22" rx="11" fill="#0d131b" fillOpacity="0.86" stroke="#2c3b4d" strokeWidth="1" />
          <text x="18" y="24.5" fill="#9cc2e3" fontSize="10.5" fontWeight="600" letterSpacing="0.06em">
            {badge}
          </text>
        </g>
      ) : null}
    </svg>
  );
}

function Shoe({ at, scale, back }: { at: Point; scale: number; back: boolean }) {
  const w = 17 * scale;
  const h = 6.5 * scale;
  return (
    <path
      d={`M ${(at.x - 4 * scale).toFixed(1)} ${(at.y - 1.5 * scale).toFixed(1)}
          L ${(at.x + w * 0.72).toFixed(1)} ${(at.y - 0.5 * scale).toFixed(1)}
          Q ${(at.x + w).toFixed(1)} ${(at.y + h * 0.4).toFixed(1)} ${(at.x + w * 0.92).toFixed(1)} ${(at.y + h).toFixed(1)}
          L ${(at.x - 5 * scale).toFixed(1)} ${(at.y + h).toFixed(1)}
          Q ${(at.x - 6.5 * scale).toFixed(1)} ${(at.y + h * 0.4).toFixed(1)} ${(at.x - 4 * scale).toFixed(1)} ${(at.y - 1.5 * scale).toFixed(1)} Z`}
      fill={back ? "#19222d" : "#222e3d"}
      stroke={back ? "#111820" : "#6c849d"}
      strokeWidth="1.1"
    />
  );
}

function MuscleHighlights({
  points,
  scale,
  lit,
  fillId,
  glowId,
  layer,
}: {
  points: FigurePoints;
  scale: number;
  lit: Set<Muscle>;
  fillId: string;
  glowId: string;
  layer: "body" | "arms";
}) {
  const s = scale;
  const paths: string[] = [];

  if (layer === "body") {
    if (lit.has("chest")) {
      paths.push(muscleBellyPath(points.hip, points.shoulder, 1, 0.56, 0.92, 5.2 * s, 8.5 * s));
    }
    if (lit.has("core")) {
      paths.push(muscleBellyPath(points.hip, points.shoulder, 1, 0.14, 0.54, 4.2 * s, 5.8 * s));
    }
    if (lit.has("lats")) {
      paths.push(muscleBellyPath(points.hip, points.shoulder, -1, 0.34, 0.84, 4.5 * s, 8.2 * s));
    }
    if (lit.has("upper-back")) {
      paths.push(muscleBellyPath(points.hip, points.shoulder, -1, 0.62, 0.96, 5.0 * s, 8.0 * s));
    }
    if (lit.has("glutes")) {
      paths.push(muscleBellyPath(points.hip, points.shoulder, -1, -0.05, 0.25, 5.2 * s, 9.8 * s));
    }
    if (lit.has("quads")) {
      // Along hip->kneeL, front side is -1 when thigh points downward/forward.
      paths.push(muscleBellyPath(points.hip, points.kneeL, -1, 0.16, 0.88, 3.2 * s, 7.6 * s));
    }
    if (lit.has("hamstrings")) {
      paths.push(muscleBellyPath(points.hip, points.kneeL, 1, 0.16, 0.86, 3.2 * s, 7.2 * s));
    }
    if (lit.has("adductors") || lit.has("abductors")) {
      paths.push(muscleBellyPath(points.hip, points.kneeL, -1, 0.08, 0.62, 1.0 * s, 6.2 * s));
      paths.push(muscleBellyPath(points.hip, points.kneeL, 1, 0.08, 0.62, 1.0 * s, 5.4 * s));
    }
    if (lit.has("calves")) {
      paths.push(muscleBellyPath(points.kneeL, points.ankleL, 1, 0.14, 0.72, 2.2 * s, 6.0 * s));
    }
  } else {
    if (lit.has("biceps")) {
      paths.push(muscleBellyPath(points.shoulder, points.elbowL, -1, 0.18, 0.84, 2.0 * s, 5.2 * s));
    }
    if (lit.has("triceps")) {
      paths.push(muscleBellyPath(points.shoulder, points.elbowL, 1, 0.18, 0.84, 2.0 * s, 5.2 * s));
    }
  }

  const showDeltoid = layer === "arms" && lit.has("shoulders");
  if (paths.length === 0 && !showDeltoid) return null;

  return (
    <g filter={`url(#${glowId})`} opacity="0.92">
      {paths.map((d, index) => (
        <path key={index} d={d} fill={`url(#${fillId})`} />
      ))}
      {showDeltoid ? (
        <circle cx={points.shoulder.x} cy={points.shoulder.y} r={9.2 * s} fill={`url(#${fillId})`} />
      ) : null}
    </g>
  );
}

function EquipmentBehind({
  pose,
  points,
  startPts,
  frame,
  rearBench,
}: {
  pose: Pose;
  points: FigurePoints;
  startPts: FigurePoints;
  frame: FrameBox;
  rearBench: boolean;
}) {
  const s = frame.scale;
  const gear = pose.gear;

  // Rear bench for Bulgarian split squat
  if (rearBench) {
    const bx = startPts.ankleR.x - 16 * s;
    const by = startPts.ankleR.y + 5 * s;
    return (
      <g>
        <rect x={bx} y={by} width={44 * s} height={9 * s} rx={4 * s} fill="#253241" stroke="#45586d" strokeWidth="1.2" />
        <line x1={bx + 8 * s} y1={by + 9 * s} x2={bx + 8 * s} y2={frame.floorY} stroke="#364657" strokeWidth={4 * s} strokeLinecap="round" />
        <line x1={bx + 36 * s} y1={by + 9 * s} x2={bx + 36 * s} y2={frame.floorY} stroke="#364657" strokeWidth={4 * s} strokeLinecap="round" />
      </g>
    );
  }

  // Flat or incline bench / gym floor mat when torso is reclined or supine
  if (gear.type !== "machine" && pose.torso <= -42) {
    // Floor mat for supine floor exercises (glute bridge, hamstring walkout)
    if (pose.plant === "feet" && pose.torso <= -85) {
      const left = Math.min(startPts.head.x, points.head.x) - 18 * s;
      const right = Math.max(startPts.ankleL.x, points.ankleL.x) + 24 * s;
      return (
        <rect
          x={left}
          y={frame.floorY - 6 * s}
          width={Math.max(80, right - left)}
          height={6 * s}
          rx={3 * s}
          fill="#223142"
          stroke="#3b5169"
          strokeWidth="1"
        />
      );
    }

    // Flat bench (bench press)
    if (pose.torso <= -80) {
      const left = Math.min(points.head.x, points.hip.x) - 14 * s;
      const right = Math.max(points.head.x, points.hip.x) + 18 * s;
      const padY = Math.max(points.hip.y, points.shoulder.y) + 10 * s;
      const width = Math.max(60, right - left);
      return (
        <g>
          <rect x={left} y={padY} width={width} height={11 * s} rx={5 * s} fill="#253344" stroke="#475c74" strokeWidth="1.2" />
          <line x1={left + 14 * s} y1={padY + 11 * s} x2={left + 14 * s} y2={frame.floorY} stroke="#364657" strokeWidth={5 * s} />
          <line x1={left + width - 14 * s} y1={padY + 11 * s} x2={left + width - 14 * s} y2={frame.floorY} stroke="#364657" strokeWidth={5 * s} />
        </g>
      );
    }

    // Incline bench (~30 deg)
    const seatY = points.hip.y + 11 * s;
    return (
      <g>
        <line
          x1={points.shoulder.x - 10 * s}
          y1={points.shoulder.y + 8 * s}
          x2={points.hip.x - 2 * s}
          y2={seatY}
          stroke="#253344"
          strokeWidth={12 * s}
          strokeLinecap="round"
        />
        <line
          x1={points.shoulder.x - 10 * s}
          y1={points.shoulder.y + 8 * s}
          x2={points.hip.x - 2 * s}
          y2={seatY}
          stroke="#475c74"
          strokeWidth={1.5}
          strokeLinecap="round"
        />
        <rect x={points.hip.x - 6 * s} y={seatY - 4 * s} width={34 * s} height={9 * s} rx={4 * s} fill="#253344" stroke="#475c74" strokeWidth="1.2" />
        <line x1={points.hip.x + 8 * s} y1={seatY + 5 * s} x2={points.hip.x + 8 * s} y2={frame.floorY} stroke="#364657" strokeWidth={5 * s} />
        <line x1={points.shoulder.x - 4 * s} y1={points.shoulder.y + 14 * s} x2={points.shoulder.x - 4 * s} y2={frame.floorY} stroke="#364657" strokeWidth={4.5 * s} />
      </g>
    );
  }

  // Seated bench for upright fixed dumbbell / cable exercises (e.g., seated shoulder press, seated row)
  if (gear.type !== "machine" && pose.plant === "fixed" && pose.torso > -42) {
    const seatY = points.hip.y + 11 * s;
    const hasBackrest = gear.type === "dumbbell";
    return (
      <g>
        <rect x={points.hip.x - 22 * s} y={seatY} width={52 * s} height={10 * s} rx={4.5 * s} fill="#253344" stroke="#475c74" strokeWidth="1.2" />
        <line x1={points.hip.x} y1={seatY + 10 * s} x2={points.hip.x} y2={frame.floorY} stroke="#364657" strokeWidth={5 * s} />
        {hasBackrest ? (
          <rect
            x={points.shoulder.x - 19 * s}
            y={points.shoulder.y - 6 * s}
            width={11 * s}
            height={Math.max(40 * s, seatY - points.shoulder.y + 10 * s)}
            rx={5 * s}
            fill="#253344"
            stroke="#475c74"
            strokeWidth="1.2"
          />
        ) : null}
      </g>
    );
  }

  if (gear.type === "machine") {
    return <MachineApparatus gear={gear} points={points} frame={frame} />;
  }

  return null;
}

function MachineApparatus({
  gear,
  points,
  frame,
}: {
  gear: Extract<Gear, { type: "machine" }>;
  points: FigurePoints;
  frame: FrameBox;
}) {
  const s = frame.scale;
  if (gear.pad === "legpress") {
    const plateCenter = { x: points.ankleL.x + 12 * s, y: points.ankleL.y - 2 * s };
    return (
      <g>
        {/* Slide rail */}
        <line
          x1={points.hip.x - 24 * s}
          y1={frame.floorY}
          x2={plateCenter.x + 18 * s}
          y2={plateCenter.y - 24 * s}
          stroke="#2c3b4c"
          strokeWidth={5 * s}
          strokeLinecap="round"
        />
        {/* Backrest + seat */}
        <line
          x1={points.shoulder.x - 10 * s}
          y1={points.shoulder.y + 8 * s}
          x2={points.hip.x - 8 * s}
          y2={points.hip.y + 10 * s}
          stroke="#253344"
          strokeWidth={14 * s}
          strokeLinecap="round"
        />
        <rect
          x={points.hip.x - 12 * s}
          y={points.hip.y + 6 * s}
          width={32 * s}
          height={10 * s}
          rx={4 * s}
          fill="#253344"
          stroke="#475c74"
          strokeWidth="1.2"
        />
        {/* Angled footplate sled */}
        <g transform={`rotate(-32 ${plateCenter.x} ${plateCenter.y})`}>
          <rect
            x={plateCenter.x - 8 * s}
            y={plateCenter.y - 34 * s}
            width={14 * s}
            height={68 * s}
            rx={5 * s}
            fill="#2b3a4b"
            stroke="#5a7490"
            strokeWidth="1.4"
          />
        </g>
      </g>
    );
  }

  if (gear.pad === "ghd" || gear.pad === "reverse-hyper") {
    const padY = points.hip.y + 2 * s;
    return (
      <g>
        <rect
          x={points.hip.x - 36 * s}
          y={padY - 8 * s}
          width={72 * s}
          height={16 * s}
          rx={7 * s}
          fill="#253344"
          stroke="#475c74"
          strokeWidth="1.2"
        />
        <line x1={points.hip.x - 22 * s} y1={padY + 8 * s} x2={points.hip.x - 26 * s} y2={frame.floorY} stroke="#364657" strokeWidth={5 * s} />
        <line x1={points.hip.x + 22 * s} y1={padY + 8 * s} x2={points.hip.x + 26 * s} y2={frame.floorY} stroke="#364657" strokeWidth={5 * s} />
      </g>
    );
  }

  // Seated hip adductor / abductor machine
  const seatY = points.hip.y + 10 * s;
  return (
    <g>
      <rect x={points.hip.x - 24 * s} y={seatY} width={54 * s} height={11 * s} rx={5 * s} fill="#253344" stroke="#475c74" strokeWidth="1.2" />
      <rect
        x={points.shoulder.x - 20 * s}
        y={points.shoulder.y - 6 * s}
        width={12 * s}
        height={Math.max(44 * s, seatY - points.shoulder.y + 12 * s)}
        rx={5 * s}
        fill="#253344"
        stroke="#475c74"
        strokeWidth="1.2"
      />
      <line x1={points.hip.x} y1={seatY + 11 * s} x2={points.hip.x} y2={frame.floorY} stroke="#364657" strokeWidth={5 * s} />
      {/* Thigh pad roller */}
      <circle cx={points.kneeL.x - 6 * s} cy={points.kneeL.y} r={7 * s} fill="#2d3e52" stroke="#627b97" strokeWidth="1.3" />
    </g>
  );
}

function EquipmentFront({
  pose,
  startPose,
  points,
  frame,
  width,
}: {
  pose: Pose;
  startPose: Pose;
  points: FigurePoints;
  frame: FrameBox;
  width: number;
}) {
  const s = frame.scale;
  const gear = pose.gear;

  if (gear.type === "barbell") {
    const hand = points.handL;
    return (
      <g>
        <circle cx={hand.x} cy={hand.y} r={16 * s} fill="#141c26" stroke="#9db4cc" strokeWidth={3.2 * s} />
        <circle cx={hand.x} cy={hand.y} r={9 * s} fill="none" stroke="#475d75" strokeWidth={1.3 * s} />
        <circle cx={hand.x} cy={hand.y} r={4 * s} fill="#c8d8e8" />
      </g>
    );
  }

  if (gear.type === "dumbbell") {
    return (
      <g>
        <Dumbbell at={points.handR} scale={s} back />
        <Dumbbell at={points.handL} scale={s} back={false} />
      </g>
    );
  }

  if (gear.type === "cable") {
    const onRight = cableOnRight(startPose);
    const colX = onRight ? width - 22 : 22;
    const topY = 38;
    const anchorY =
      gear.anchor === "high"
        ? topY + 10
        : gear.anchor === "mid"
          ? (topY + frame.floorY) / 2
          : frame.floorY - 22;
    const pulleyX = onRight ? colX - 10 : colX + 10;
    const cableStartX = onRight ? colX - 14 : colX + 14;
    const hand = onRight
      ? points.handL.x >= points.handR.x
        ? points.handL
        : points.handR
      : points.handL.x <= points.handR.x
        ? points.handL
        : points.handR;
    return (
      <g>
        {/* Cable tower & weight stack */}
        <rect
          x={colX - 8}
          y={topY}
          width="16"
          height={Math.max(40, frame.floorY - topY)}
          rx="4"
          fill="#1e2a37"
          stroke="#3c4f63"
          strokeWidth="1.2"
        />
        {[0.42, 0.5, 0.58, 0.66, 0.74].map((ratio) => {
          const y = topY + (frame.floorY - topY) * ratio;
          return <line key={ratio} x1={colX - 5} y1={y} x2={colX + 5} y2={y} stroke="#4e657d" strokeWidth="2" />;
        })}
        {/* Pulley wheel */}
        <circle cx={pulleyX} cy={anchorY} r="5.5" fill="#273647" stroke="#9db4cc" strokeWidth="1.6" />
        {/* Taut steel cable */}
        <line
          x1={cableStartX}
          y1={anchorY}
          x2={hand.x}
          y2={hand.y}
          stroke="#9db4cc"
          strokeWidth="2"
          strokeDasharray="4 2.5"
        />
        {/* Handle grip */}
        <circle cx={hand.x} cy={hand.y} r={4.5 * s} fill="#cbd5e1" stroke="#1e293b" strokeWidth="1.2" />
      </g>
    );
  }

  if (gear.type === "belt") {
    return (
      <g>
        <ellipse
          cx={points.hip.x}
          cy={points.hip.y + 4 * s}
          rx={18 * s}
          ry={7.5 * s}
          fill="none"
          stroke="#9db4cc"
          strokeWidth={3.2 * s}
        />
        <line
          x1={points.hip.x}
          y1={points.hip.y + 11 * s}
          x2={points.hip.x}
          y2={frame.floorY - 12 * s}
          stroke="#6b849f"
          strokeWidth={2.2 * s}
          strokeDasharray="4 3"
        />
        <rect
          x={points.hip.x - 14 * s}
          y={frame.floorY - 14 * s}
          width={28 * s}
          height={12 * s}
          rx={3 * s}
          fill="#22303f"
          stroke="#6b849f"
          strokeWidth="1.2"
        />
      </g>
    );
  }

  if (gear.type === "pullup") {
    const barY = Math.min(points.handL.y, points.handR.y) - 4 * s;
    return (
      <g>
        <line x1={points.handL.x - 56 * s} y1={barY} x2={points.handL.x + 56 * s} y2={barY} stroke="#9db4cc" strokeWidth={5 * s} strokeLinecap="round" />
        <line x1={points.handL.x - 48 * s} y1={barY} x2={points.handL.x - 48 * s} y2={Math.max(10, barY - 22 * s)} stroke="#546b84" strokeWidth={3.5 * s} />
        <line x1={points.handL.x + 48 * s} y1={barY} x2={points.handL.x + 48 * s} y2={Math.max(10, barY - 22 * s)} stroke="#546b84" strokeWidth={3.5 * s} />
      </g>
    );
  }

  return null;
}

function Dumbbell({ at, scale, back }: { at: Point; scale: number; back: boolean }) {
  const s = scale;
  const plateFill = back ? "#4c6178" : "#9db4cc";
  const plateStroke = back ? "#263342" : "#dce7f2";
  return (
    <g opacity={back ? 0.72 : 1}>
      <line
        x1={at.x - 11 * s}
        y1={at.y}
        x2={at.x + 11 * s}
        y2={at.y}
        stroke="#cbd5e1"
        strokeWidth={3.2 * s}
        strokeLinecap="round"
      />
      <rect x={at.x - 16.5 * s} y={at.y - 7 * s} width={6.5 * s} height={14 * s} rx={2 * s} fill={plateFill} stroke={plateStroke} strokeWidth="0.9" />
      <rect x={at.x + 10 * s} y={at.y - 7 * s} width={6.5 * s} height={14 * s} rx={2 * s} fill={plateFill} stroke={plateStroke} strokeWidth="0.9" />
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
  const reducedMotion =
    typeof window !== "undefined" &&
    window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const [view, setView] = useState<"motion" | "steps">(reducedMotion ? "steps" : "motion");
  const [playing, setPlaying] = useState(!reducedMotion);
  const [progress, setProgress] = useState(0);

  useEffect(() => {
    if (view !== "motion" || !playing) return;
    let frameId = 0;
    let origin: number | null = null;
    const cycleMs = 3000;

    const step = (ts: number) => {
      origin ??= ts;
      const elapsed = (ts - origin) % cycleMs;
      // Smooth cosine wave with a brief settle at start (0) and finish (1).
      const phase = (elapsed / cycleMs) * Math.PI * 2;
      const raw = 0.5 - 0.5 * Math.cos(phase);
      const eased = raw < 0.08 ? 0 : raw > 0.92 ? 1 : (raw - 0.08) / 0.84;
      setProgress(eased);
      frameId = window.requestAnimationFrame(step);
    };

    frameId = window.requestAnimationFrame(step);
    return () => window.cancelAnimationFrame(frameId);
  }, [view, playing]);

  const activeMuscles = muscles.length > 0 ? muscles : start.muscles;
  const labels = activeMuscles.map((muscle) => MUSCLE_LABEL[muscle]);
  const from = arcValue(start);
  const to = arcValue(end);
  const delta = to.value - from.value;
  const joint = from.label.charAt(0).toUpperCase() + from.label.slice(1);
  const travel =
    Math.abs(delta) < 8
      ? `${joint} stays near ${to.value}°`
      : `${joint} moves from ${from.value}° to ${to.value}°`;

  const currentPose = useMemo(
    () => interpolatePose(start, end, progress),
    [start, end, progress],
  );
  const atFinish = progress >= 0.5;

  return (
    <div className="space-y-3">
      <p className="text-sm leading-6">{motion}</p>

      {/* Mode toggle bar */}
      <div className="flex items-center justify-between gap-2">
        <p className="text-xs font-medium text-steel">{travel}</p>
        <div
          role="tablist"
          aria-label="Demo view"
          className="inline-flex rounded-xl border border-border bg-obsidian p-0.5 text-xs"
        >
          <button
            type="button"
            role="tab"
            aria-selected={view === "motion"}
            onClick={() => setView("motion")}
            className={`rounded-lg px-2.5 py-1.5 font-medium transition-colors ${
              view === "motion"
                ? "bg-cyan text-primary-foreground"
                : "text-muted-foreground hover:text-foreground"
            }`}
          >
            Motion
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={view === "steps"}
            onClick={() => setView("steps")}
            className={`rounded-lg px-2.5 py-1.5 font-medium transition-colors ${
              view === "steps"
                ? "bg-cyan text-primary-foreground"
                : "text-muted-foreground hover:text-foreground"
            }`}
          >
            2-Step
          </button>
        </div>
      </div>

      {view === "motion" ? (
        <div className="space-y-2.5">
          <div className="relative">
            <FigureSvg
              pose={{ ...currentPose, muscles: activeMuscles }}
              ghostPose={atFinish ? start : end}
              startPose={start}
              endPose={end}
              muscles={activeMuscles}
              width={320}
              height={230}
              ariaLabel={`Animated demonstration: ${startLabel} to ${endLabel}`}
              badge={atFinish ? "2 · FINISH" : "1 · START"}
            />
            <button
              type="button"
              onClick={() => setPlaying((p) => !p)}
              aria-label={playing ? "Pause motion" : "Play motion"}
              className="absolute top-2.5 right-2.5 inline-flex h-8 items-center gap-1.5 rounded-full border border-border bg-obsidian/90 px-3 text-xs font-medium text-foreground backdrop-blur transition-colors hover:border-cyan/60"
            >
              {playing ? <Pause className="size-3.5 text-cyan" /> : <Play className="size-3.5 text-cyan" />}
              {playing ? "Pause" : "Play"}
            </button>
          </div>

          {/* Tappable Start / Finish step cards */}
          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={() => {
                setPlaying(false);
                setProgress(0);
              }}
              className={`rounded-xl border p-2.5 text-left transition-colors ${
                !atFinish
                  ? "border-cyan/60 bg-accent/60"
                  : "border-border bg-obsidian/70 hover:border-border/80"
              }`}
            >
              <span className="block text-[11px] font-semibold tracking-wide text-cyan uppercase">
                1 · Start
              </span>
              <span className="mt-0.5 block text-xs leading-4 text-foreground">{startLabel}</span>
              <span className="mt-1 block text-[11px] text-steel">{jointReading(start)}</span>
            </button>
            <button
              type="button"
              onClick={() => {
                setPlaying(false);
                setProgress(1);
              }}
              className={`rounded-xl border p-2.5 text-left transition-colors ${
                atFinish
                  ? "border-cyan/60 bg-accent/60"
                  : "border-border bg-obsidian/70 hover:border-border/80"
              }`}
            >
              <span className="block text-[11px] font-semibold tracking-wide text-cyan uppercase">
                2 · Finish
              </span>
              <span className="mt-0.5 block text-xs leading-4 text-foreground">{endLabel}</span>
              <span className="mt-1 block text-[11px] text-steel">{jointReading(end)}</span>
            </button>
          </div>
        </div>
      ) : (
        <div className="grid grid-cols-2 gap-2.5">
          <figure className="min-w-0">
            <FigureSvg
              pose={{ ...start, muscles: activeMuscles }}
              startPose={start}
              endPose={end}
              muscles={activeMuscles}
              width={240}
              height={230}
              ariaLabel={`${startLabel} position`}
              badge="1 · START"
            />
            <figcaption className="mt-1.5 text-xs leading-4 text-steel">
              <span className="block text-foreground">{startLabel}</span>
              <span className="mt-0.5 block text-[11px]">{jointReading(start)}</span>
            </figcaption>
          </figure>
          <figure className="min-w-0">
            <FigureSvg
              pose={{ ...end, muscles: activeMuscles }}
              startPose={start}
              endPose={end}
              muscles={activeMuscles}
              width={240}
              height={230}
              ariaLabel={`${endLabel} position`}
              badge="2 · FINISH"
            />
            <figcaption className="mt-1.5 text-xs leading-4 text-steel">
              <span className="block text-foreground">{endLabel}</span>
              <span className="mt-0.5 block text-[11px]">{jointReading(end)}</span>
            </figcaption>
          </figure>
        </div>
      )}

      <p className="text-center text-xs leading-5 text-muted-foreground">
        Cyan glow marks {labels.join(" · ") || "working muscles"}. Dashed arrow traces the rep path.
      </p>
    </div>
  );
}
