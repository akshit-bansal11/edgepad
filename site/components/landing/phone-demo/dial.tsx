"use client";

import { type KeyboardEvent, type PointerEvent, useRef, useState } from "react";
import { DIALS, type DialKind } from "./state";

/*
  One corner's dial, drawn as the app draws it: a ruler of dots and bars that runs down
  one edge, round the bend and along the other, with a pill on the diagonal. Drawn for
  the top-left corner, 270 by 330 units (the app screenshot's own), and mirrored for the
  other three. The marks slide under the pill.
*/

const WIDE = 270;
const TALL = 330;
const BEND = 56;
const INSET = 12;
const NOTCH = 19;

const DOWN = TALL - BEND;
const ACROSS = WIDE - BEND;
const ARC = (Math.PI / 2) * (BEND - INSET);
const MIDDLE = DOWN + ARC / 2;
const LENGTH = DOWN + ARC + ACROSS;

/** The point `s` along the ruler, and the way inwards from it. */
function at(s: number): [number, number, number, number] {
  if (s < DOWN) return [INSET, TALL - s, 1, 0];
  if (s > DOWN + ARC) return [BEND + (s - DOWN - ARC), INSET, 0, 1];
  const angle = Math.PI + (s - DOWN) / (BEND - INSET);
  const cos = Math.cos(angle);
  const sin = Math.sin(angle);
  return [BEND + cos * (BEND - INSET), BEND + sin * (BEND - INSET), -cos, -sin];
}

/** A stroke across the ruler from `from` to `to`, measured inwards from its line. */
const mark = (s: number, from: number, to: number) => {
  const [x, y, nx, ny] = at(s);
  const point = (d: number) => `${(x + nx * d).toFixed(1)} ${(y + ny * d).toFixed(1)}`;
  return `M${point(from)}L${point(to)}`;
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

  // Marks are laid out from the middle, shifted by the value's fraction of a notch, and
  // slide the way the finger goes. A mirrored corner draws the ruler backwards.
  const way = corner % 2 === 0 ? 1 : -1;
  const shift = (((offset % 1) + 1) % 1) * NOTCH;
  const first = Math.floor(offset);
  let minor = "";
  let major = "";
  for (let n = -22; n <= 22; n++) {
    const along = MIDDLE + n * NOTCH + way * shift;
    if (along < 2 || along > LENGTH - 2 || Math.abs(along - MIDDLE) < 16) continue;
    if ((first - way * n) % 5 === 0) major += mark(along, -4, 22);
    else minor += mark(along, 0, 0.1);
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
        <svg viewBox={`0 0 ${WIDE} ${TALL}`} aria-hidden="true">
          <path className="dial-minor" d={minor} />
          <path className="dial-major" d={major} />
          <path className="dial-halo" d={mark(MIDDLE, -6, 40)} />
          <path className="dial-ind" d={mark(MIDDLE, -4, 38)} />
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
