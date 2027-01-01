"use client";

import { type KeyboardEvent, type PointerEvent, useRef, useState } from "react";
import { DIALS, type DialKind } from "./state";

/*
  One corner's dial: a ruler that wraps the bend, drawn for the top-left corner in a
  132-unit square and mirrored for the other three. The marks slide under a fixed
  indicator on the diagonal.
*/

const SIZE = 132;
const BEND = 58;
const INSET = 7;
const NOTCH = 10;

const STRAIGHT = SIZE - BEND;
const ARC = (Math.PI / 2) * (BEND - INSET);
const MIDDLE = STRAIGHT + ARC / 2;

/** The point `s` along the ruler (left edge upwards, round the bend, along the top). */
function at(s: number): [number, number, number, number] {
  if (s < STRAIGHT) return [INSET, SIZE - s, 1, 0];
  if (s > STRAIGHT + ARC) return [BEND + (s - STRAIGHT - ARC), INSET, 0, 1];
  const angle = Math.PI + (s - STRAIGHT) / (BEND - INSET);
  const cos = Math.cos(angle);
  const sin = Math.sin(angle);
  return [BEND + cos * (BEND - INSET), BEND + sin * (BEND - INSET), -cos, -sin];
}

const mark = (s: number, length: number) => {
  const [x, y, nx, ny] = at(s);
  return `M${x.toFixed(1)} ${y.toFixed(1)}l${(nx * length).toFixed(1)} ${(ny * length).toFixed(1)}`;
};

/** Which way is clockwise at each corner, as a unit step on screen. */
const DIAGONAL = Math.SQRT1_2;
const TANGENT: [number, number][] = [
  [DIAGONAL, -DIAGONAL],
  [DIAGONAL, DIAGONAL],
  [-DIAGONAL, DIAGONAL],
  [-DIAGONAL, -DIAGONAL],
];

export function Dial({
  corner,
  kind,
  name,
  value,
  offset,
  onTurn,
  onTap,
  onRelease,
  onPick,
  names,
}: {
  /** Clockwise from top left. */
  corner: 0 | 1 | 2 | 3;
  kind: DialKind;
  name: string;
  value: string;
  offset: number;
  onTurn: (steps: number) => void;
  onTap: () => void;
  onRelease: () => void;
  onPick: (kind: DialKind) => void;
  names: Record<DialKind, string>;
}) {
  const drag = useRef<{ x: number; y: number; moved: number } | null>(null);
  const hold = useRef<number | undefined>(undefined);
  const [picking, setPicking] = useState(false);
  const [held, setHeld] = useState(false);

  // Marks are laid out from the middle, shifted by the value's fraction of a notch.
  const shift = (((offset % 1) + 1) % 1) * NOTCH;
  const first = Math.floor(offset);
  let minor = "";
  let major = "";
  for (let n = -9; n <= 9; n++) {
    const s = MIDDLE + n * NOTCH - shift;
    if (s < 2 || s > STRAIGHT * 2 + ARC - 2 || Math.abs(s - MIDDLE) < 5) continue;
    if ((((first + n) % 5) + 5) % 5 === 0) major += mark(s, 14);
    else minor += mark(s, 0.1);
  }

  const stop = () => {
    window.clearTimeout(hold.current);
    drag.current = null;
    setHeld(false);
    onRelease();
  };

  const down = (event: PointerEvent<HTMLDivElement>) => {
    event.currentTarget.setPointerCapture(event.pointerId);
    drag.current = { x: event.clientX, y: event.clientY, moved: 0 };
    setHeld(true);
    hold.current = window.setTimeout(() => {
      drag.current = null;
      setHeld(false);
      setPicking(true);
    }, 550);
  };
  const move = (event: PointerEvent<HTMLDivElement>) => {
    const from = drag.current;
    if (!from) return;
    const [tx, ty] = TANGENT[corner] ?? [1, 0];
    const dx = event.clientX - from.x;
    const dy = event.clientY - from.y;
    from.moved += Math.hypot(dx, dy);
    if (from.moved > 6) window.clearTimeout(hold.current);
    onTurn((dx * tx + dy * ty) / 7);
    from.x = event.clientX;
    from.y = event.clientY;
  };
  const up = () => {
    const tapped = drag.current && drag.current.moved <= 6;
    stop();
    if (tapped) onTap();
  };

  const key = (event: KeyboardEvent) => {
    const step = { ArrowUp: 1, ArrowRight: 1, ArrowDown: -1, ArrowLeft: -1 }[event.key];
    if (step) {
      event.preventDefault();
      onTurn(step);
    } else if (event.key === "Enter" || event.key === " ") {
      event.preventDefault();
      onTap();
    }
  };

  return (
    <>
      <div
        role="slider"
        tabIndex={0}
        aria-label={name}
        aria-valuenow={Math.round(offset)}
        aria-valuetext={value || name}
        data-dial={kind}
        data-corner={corner}
        data-held={held || undefined}
        className="dial"
        onPointerDown={down}
        onPointerMove={move}
        onPointerUp={up}
        onPointerCancel={stop}
        onKeyDown={key}
        onKeyUp={onRelease}
        onContextMenu={(event) => event.preventDefault()}
      >
        <svg viewBox={`0 0 ${SIZE} ${SIZE}`} aria-hidden="true">
          <path className="dial-minor" d={minor} />
          <path className="dial-major" d={major} />
          <path className="dial-ind" d={mark(MIDDLE, 30)} />
        </svg>
        <span className="dial-label">
          <span>{name}</span>
          {value ? <strong data-value={kind}>{value}</strong> : null}
        </span>
      </div>
      {picking ? (
        <div className="picker">
          {DIALS.map((option) => (
            <button
              key={option}
              type="button"
              aria-pressed={option === kind}
              onClick={() => {
                onPick(option);
                setPicking(false);
              }}
            >
              {names[option]}
            </button>
          ))}
        </div>
      ) : null}
    </>
  );
}
