"use client";

import { MousePointer2, Volume2 } from "lucide-react";
import { type PointerEvent, type ReactNode, useEffect, useRef, useState } from "react";

/** The volume the drawing starts at, the same number the phone figure is drawn with. */
const VOLUME = 23;
/** Where the pointer starts, in percent of the laptop's screen. */
const HOME = { x: 44, y: 38 };
/** How far the pointer travels for a finger that crosses the whole pad. */
const GAIN = 1.4;

const clamp = (value: number) => Math.max(2, Math.min(94, value));

/**
 * The hero's stage: a drawn laptop with the phone figure in front of it. Dragging on the
 * phone's trackpad moves the laptop's pointer, and the volume range changes the number on
 * the phone and the bar on the laptop. Styles are written straight to the elements, so
 * nothing re-renders and nothing runs when nobody touches it. Before hydration (and
 * without JavaScript) it is a still picture: the range and the hint are not shown.
 */
export function HeroStage({
  children,
  text,
}: {
  /** The phone figure, rendered on the server. */
  children: ReactNode;
  text: Record<"volume" | "hint", string>;
}) {
  const [live, setLive] = useState(false);
  const phone = useRef<HTMLDivElement>(null);
  const pointer = useRef<HTMLDivElement>(null);
  const bar = useRef<HTMLDivElement>(null);
  const at = useRef(HOME);
  const last = useRef<{ x: number; y: number } | null>(null);

  useEffect(() => {
    const frame = requestAnimationFrame(() => setLive(true));
    return () => cancelAnimationFrame(frame);
  }, []);

  const down = (event: PointerEvent<HTMLDivElement>) => {
    event.currentTarget.setPointerCapture(event.pointerId);
    last.current = { x: event.clientX, y: event.clientY };
  };
  const move = (event: PointerEvent<HTMLDivElement>) => {
    const from = last.current;
    if (!from || !pointer.current) return;
    const pad = event.currentTarget.getBoundingClientRect();
    at.current = {
      x: clamp(at.current.x + ((event.clientX - from.x) / pad.width) * 100 * GAIN),
      y: clamp(at.current.y + ((event.clientY - from.y) / pad.height) * 100 * GAIN),
    };
    last.current = { x: event.clientX, y: event.clientY };
    pointer.current.style.transform = `translate(${at.current.x}%, ${at.current.y}%)`;
  };
  const up = () => {
    last.current = null;
  };

  const volume = (value: string) => {
    const number = phone.current?.querySelector("[data-volume]");
    if (number) number.textContent = value;
    if (bar.current) bar.current.style.transform = `scaleX(${Number(value) / 100})`;
  };

  return (
    <div>
      {/* A picture of two devices, so it does not mirror in right-to-left languages. */}
      <div dir="ltr" data-stage className="relative md:pb-10">
        <div aria-hidden className="-ml-[12%] w-[124%] md:ml-0 md:w-[88%]">
          <div className="border-line bg-card shadow-lift mx-[4%] rounded-t-[var(--radius-panel)] border p-2 md:p-3">
            <div className="bg-band relative aspect-[16/10] overflow-hidden rounded-lg">
              <div className="bg-card shadow-card absolute top-[22%] left-[8%] h-[56%] w-[52%] rounded-lg">
                <div className="bg-faint mx-[6%] mt-[7%] h-[6%] w-2/5 rounded-full" />
                <div className="bg-faint mx-[6%] mt-[6%] h-[4%] w-4/5 rounded-full" />
                <div className="bg-faint mx-[6%] mt-[4%] h-[4%] w-3/5 rounded-full" />
                <div className="bg-accent-soft mx-[6%] mt-[8%] h-[38%] rounded-lg" />
              </div>
              <div className="bg-card shadow-card absolute top-[36%] right-[8%] h-[48%] w-[34%] rounded-lg">
                <div className="bg-faint mx-[9%] mt-[10%] h-[7%] w-1/2 rounded-full" />
                <div className="bg-faint mx-[9%] mt-[9%] h-[5%] rounded-full" />
                <div className="bg-faint mx-[9%] mt-[7%] h-[5%] w-3/4 rounded-full" />
              </div>

              <div className="bg-card shadow-card absolute top-[5%] left-[34%] flex w-2/5 items-center gap-2 rounded-full px-3 py-2">
                <Volume2 className="text-primary size-4 shrink-0 md:size-5" />
                <div className="bg-faint h-1.5 flex-1 overflow-hidden rounded-full">
                  <div
                    ref={bar}
                    className="bg-primary h-full origin-left"
                    style={{ transform: `scaleX(${VOLUME / 100})` }}
                  />
                </div>
              </div>

              <div
                ref={pointer}
                data-pointer
                className="absolute inset-0"
                style={{ transform: `translate(${HOME.x}%, ${HOME.y}%)` }}
              >
                <MousePointer2 className="fill-primary text-primary-foreground size-6 md:size-9" />
              </div>
            </div>
          </div>
          <div className="border-line bg-faint h-3 rounded-b-2xl border md:h-5">
            <div className="bg-band mx-auto h-1/2 w-[16%] rounded-b-lg" />
          </div>
        </div>

        <div
          ref={phone}
          className="shadow-lift relative mx-auto -mt-24 w-[62%] max-w-64 rounded-[27px] md:absolute md:right-0 md:bottom-0 md:mx-0 md:mt-0 md:w-[25%] md:max-w-[17rem]"
        >
          {children}
          <div
            data-pad
            onPointerDown={down}
            onPointerMove={move}
            onPointerUp={up}
            onPointerCancel={up}
            className="absolute inset-x-[10%] top-[60%] bottom-[5%] cursor-grab touch-pan-y select-none active:cursor-grabbing"
          />
          {live ? (
            <div className="border-line bg-card shadow-card absolute inset-x-[14%] top-[18%] flex items-center gap-2 rounded-full border px-3">
              <Volume2 aria-hidden className="text-primary size-4 shrink-0" />
              <input
                type="range"
                min={0}
                max={100}
                defaultValue={VOLUME}
                aria-label={text.volume}
                onChange={(event) => volume(event.currentTarget.value)}
                className="accent-primary h-11 min-w-0 flex-1 cursor-pointer"
              />
            </div>
          ) : null}
        </div>
      </div>
      {/* Keeps its line before hydration, so nothing moves when it appears. */}
      <p
        className={
          live ? "text-dim mt-4 text-center text-sm" : "invisible mt-4 text-sm"
        }
      >
        {text.hint}
      </p>
    </div>
  );
}
