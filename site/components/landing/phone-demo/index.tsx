"use client";

import { RotateCcw } from "lucide-react";
import { useCallback, useEffect, useRef, useState } from "react";
import type { DemoText } from "./keys";
import { Laptop } from "./laptop";
import { Phone } from "./phone";
import { clamp, INITIAL, type State, skip, TRACKS, type Update } from "./state";
import "./demo.css";

const HOME = { x: 46, y: 42 };
const GAIN = 1.5;

/** A working model of the phone and the laptop it drives, all in the page. */
export function PhoneDemo({ text }: { text: DemoText }) {
  const [state, setState] = useState<State>(INITIAL);
  const pointer = useRef<HTMLDivElement>(null);
  const laser = useRef<HTMLDivElement>(null);
  const at = useRef(HOME);
  const root = useRef<HTMLDivElement>(null);

  const update: Update = useCallback(
    (change) => setState((s) => ({ ...s, ...change(s) })),
    [],
  );

  // The pointer and the laser are written straight to their styles: a finger moving
  // must not re-render the demo.
  const place = useCallback((spot: { x: number; y: number }) => {
    at.current = spot;
    if (pointer.current) {
      pointer.current.style.transform = `translate(${spot.x}%, ${spot.y}%)`;
    }
  }, []);
  const move = useCallback(
    (dx: number, dy: number) =>
      place({
        x: clamp(at.current.x + dx * GAIN, 1, 97),
        y: clamp(at.current.y + dy * GAIN, 1, 95),
      }),
    [place],
  );
  const aim = useCallback((spot: { x: number; y: number } | null) => {
    const dot = laser.current;
    if (!dot) return;
    if (!spot) {
      delete dot.dataset.on;
      return;
    }
    dot.style.transform = `translate(${spot.x}%, ${spot.y}%)`;
    dot.dataset.on = "";
  }, []);

  // The track advances, and a power countdown counts, only while the demo is seen.
  const { playing, power } = state;
  const counting = power.kind === "counting";
  useEffect(() => {
    if (!playing && !counting) return;
    const timer = window.setInterval(() => {
      const box = root.current?.getBoundingClientRect();
      if (document.hidden || !box || box.bottom < 0 || box.top > window.innerHeight) {
        return;
      }
      update((s) => {
        const next: Partial<State> = {};
        if (s.playing) {
          if (s.scrub + 1 >= (TRACKS[s.track]?.seconds ?? 0)) {
            Object.assign(next, skip(s, 1));
          } else next.scrub = s.scrub + 1;
        }
        if (s.power.kind === "counting") {
          next.power =
            s.power.left > 1
              ? { ...s.power, left: s.power.left - 1 }
              : s.power.action === "restart"
                ? { kind: "locked" }
                : { kind: "off" };
        }
        return next;
      });
    }, 1000);
    return () => window.clearInterval(timer);
  }, [playing, counting, update]);

  const reset = () => {
    setState(INITIAL);
    place(HOME);
  };

  return (
    <div ref={root} className="demo">
      <figure className="demo-laptop">
        <Laptop state={state} text={text} pointer={pointer} laser={laser} home={HOME} />
        <figcaption className="sr-only">{text["try.laptop"]}</figcaption>
      </figure>
      <figure className="demo-phone">
        <Phone state={state} update={update} text={text} onMove={move} onLaser={aim} />
        <figcaption className="sr-only">{text["try.phone"]}</figcaption>
      </figure>
      <div className="demo-foot glass rounded-3xl px-5 py-3">
        <p>{text["try.hint"]}</p>
        <button type="button" className="pill press" onClick={reset}>
          <RotateCcw aria-hidden="true" className="size-3.5" />
          {text["try.reset"]}
        </button>
      </div>
    </div>
  );
}
