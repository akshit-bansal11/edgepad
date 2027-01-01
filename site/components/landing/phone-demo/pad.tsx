"use client";

import { type PointerEvent, useEffect, useRef, useState } from "react";

export type Cursor = { x: number; y: number };

/**
 * The trackpad. One finger moves the laptop's pointer, written straight to its style so
 * nothing re-renders; a tap clicks; two fingers, or a wheel, scroll. On a touch screen
 * it asks for one tap first, so a swipe over it still scrolls the page until then.
 */
export function Pad({
  onMove,
  locked,
  label,
  ask,
  onClick,
  onScroll,
}: {
  /** Finger travel, in percent of the pad. */
  onMove: (dx: number, dy: number) => void;
  locked: boolean;
  label: string;
  ask: string;
  onClick: () => void;
  onScroll: (by: number) => void;
}) {
  const fingers = useRef(new Map<number, Cursor>());
  const travel = useRef(0);
  const [awake, setAwake] = useState(false);
  const [touch, setTouch] = useState<Cursor | null>(null);

  const pad = useRef<HTMLDivElement>(null);
  const scroll = useRef(onScroll);
  useEffect(() => {
    scroll.current = onScroll;
  });
  // The wheel scrolls the laptop only after the pad was pressed, so a page scroll that
  // merely passes over the phone is never trapped.
  useEffect(() => {
    const el = pad.current;
    if (!el || !awake || locked) return;
    const wheel = (event: WheelEvent) => {
      event.preventDefault();
      scroll.current(event.deltaY / 12);
    };
    el.addEventListener("wheel", wheel, { passive: false });
    return () => el.removeEventListener("wheel", wheel);
  }, [awake, locked]);

  const down = (event: PointerEvent<HTMLDivElement>) => {
    if (locked) return;
    if (event.pointerType !== "mouse" && !awake) return;
    setAwake(true);
    event.currentTarget.setPointerCapture(event.pointerId);
    if (fingers.current.size === 0) travel.current = 0;
    fingers.current.set(event.pointerId, { x: event.clientX, y: event.clientY });
  };
  const drag = (event: PointerEvent<HTMLDivElement>) => {
    const from = fingers.current.get(event.pointerId);
    if (!from) return;
    const box = event.currentTarget.getBoundingClientRect();
    const dx = ((event.clientX - from.x) / box.width) * 100;
    const dy = ((event.clientY - from.y) / box.height) * 100;
    travel.current += Math.abs(dx) + Math.abs(dy);
    fingers.current.set(event.pointerId, { x: event.clientX, y: event.clientY });
    if (fingers.current.size > 1) onScroll(-dy / 2);
    else onMove(dx, dy);
    setTouch({ x: event.clientX - box.left, y: event.clientY - box.top });
  };
  const up = (event: PointerEvent<HTMLDivElement>) => {
    const had = fingers.current.delete(event.pointerId);
    setTouch(null);
    if (had && fingers.current.size === 0 && travel.current < 3) onClick();
  };

  return (
    <div
      ref={pad}
      className="pad"
      data-pad
      data-awake={awake || undefined}
      onPointerDown={down}
      onPointerMove={drag}
      onPointerUp={up}
      onPointerCancel={(event) => {
        fingers.current.delete(event.pointerId);
        setTouch(null);
      }}
      onPointerLeave={(event) => event.pointerType === "mouse" && setAwake(false)}
    >
      <span className="pad-label">{label}</span>
      {!awake && !locked ? (
        <button type="button" className="pad-ask" onClick={() => setAwake(true)}>
          {ask}
        </button>
      ) : null}
      {touch ? (
        <i className="pad-touch" style={{ translate: `${touch.x}px ${touch.y}px` }} />
      ) : null}
    </div>
  );
}
