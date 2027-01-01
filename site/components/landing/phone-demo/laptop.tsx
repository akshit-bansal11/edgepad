"use client";

import { Lock, Moon, MousePointer2, Power, Sun, Volume2, ZoomIn } from "lucide-react";
import type { RefObject } from "react";
import type { DemoText } from "./keys";
import type { Cursor } from "./pad";
import { APPS, SLIDES, type State, TABS, TRACKS } from "./state";

const LINES = [78, 92, 64, 85, 40, 88, 70, 95, 52, 81, 60, 90];

export function Laptop({
  state,
  text,
  pointer,
  laser,
  home,
}: {
  state: State;
  text: DemoText;
  pointer: RefObject<HTMLDivElement | null>;
  laser: RefObject<HTMLDivElement | null>;
  home: Cursor;
}) {
  const { power } = state;
  const app = APPS[Math.round(state.app)] ?? "editor";
  const track = TRACKS[state.track] ?? TRACKS[0];
  const presenting = state.screen === "presenter";
  const gaming = state.screen === "gamepad";
  const level =
    state.osd?.kind === "volume"
      ? state.muted
        ? 0
        : state.volume / 100
      : state.osd?.kind === "brightness"
        ? state.brightness / 100
        : (state.zoom + 5) / 15;
  const OsdIcon =
    state.osd?.kind === "volume" ? Volume2 : state.osd?.kind === "zoom" ? ZoomIn : Sun;

  return (
    <div className="laptop" dir="ltr">
      <div className="laptop-lid">
        <div className="laptop-screen" data-laptop>
          <div className="tabs-strip">
            {TABS.map((tab, i) => (
              <span key={tab} data-on={i === Math.round(state.tab) || undefined}>
                {tab}
              </span>
            ))}
          </div>

          <div className="window" data-app={app}>
            <div
              className="doc"
              style={{
                scale: `${1 + state.zoom * 0.06}`,
                translate: `0 ${-state.scroll * 0.5}%`,
              }}
            >
              <b />
              {state.typed ? <p data-typed>{state.typed}</p> : null}
              {app === "music" ? (
                <div className="cover" data-art={state.track} />
              ) : null}
              {app === "browser" ? <div className="banner" /> : null}
              {LINES.map((width) => (
                <i key={width} style={{ width: `${width}%` }} />
              ))}
            </div>
          </div>

          {presenting ? (
            <div key={state.slide} className="slide">
              <strong>Edgepad</strong>
              <i />
              <i />
              <span>
                {state.slide + 1} / {SLIDES}
              </span>
            </div>
          ) : null}

          {gaming ? (
            <div className="game">
              <i style={{ left: `${state.game.x}%`, top: `${state.game.y}%` }}>
                <b key={state.game.hits} data-hit={state.game.hits > 0 || undefined} />
              </i>
            </div>
          ) : null}

          {state.strokes.length > 0 ? (
            <svg
              className="ink"
              viewBox="0 0 100 100"
              preserveAspectRatio="none"
              aria-hidden="true"
            >
              {state.strokes.map((d, i) => (
                // biome-ignore lint/suspicious/noArrayIndexKey: strokes are only appended.
                <path key={i} d={d} />
              ))}
            </svg>
          ) : null}

          {track ? (
            <div className="player">
              <i data-art={state.track} data-playing={state.playing || undefined} />
              <span>{track.title}</span>
              <div>
                <b style={{ scale: `${state.scrub / track.seconds} 1` }} />
              </div>
            </div>
          ) : null}

          {state.switcher ? (
            <div className="switcher">
              {APPS.map((name) => (
                <span key={name} data-on={name === app || undefined}>
                  <i />
                  {name}
                </span>
              ))}
            </div>
          ) : null}

          {state.osd ? (
            <div key={state.osd.n} className="osd">
              <OsdIcon />
              <div>
                <i style={{ scale: `${level} 1` }} />
              </div>
              <strong>
                {state.osd.kind === "volume" && state.muted
                  ? text["try.muted"]
                  : state.osd.kind === "zoom"
                    ? Math.round(state.zoom)
                    : Math.round(level * 100)}
              </strong>
            </div>
          ) : null}

          {state.toast ? (
            <div key={state.toast.n} className="toast">
              {state.toast.text}
            </div>
          ) : null}

          <div ref={laser} className="laser" aria-hidden="true">
            <i />
          </div>
          <div
            ref={pointer}
            data-pointer
            className="cursor"
            style={{ transform: `translate(${home.x}%, ${home.y}%)` }}
          >
            <MousePointer2 aria-hidden="true" />
          </div>

          <div
            className="dim"
            style={{ opacity: ((100 - state.brightness) / 100) * 0.75 }}
          />

          {power.kind !== "on" ? (
            <div className="power" data-kind={power.kind} role="status">
              {power.kind === "counting" ? (
                <>
                  <Power />
                  {text[
                    power.action === "restart" ? "try.restarting" : "try.shuttingDown"
                  ].replace("{seconds}", String(power.left))}
                </>
              ) : power.kind === "locked" ? (
                <>
                  <Lock />
                  {text["try.locked"]}
                </>
              ) : power.kind === "asleep" ? (
                <>
                  <Moon />
                  {text["try.asleep"]}
                </>
              ) : (
                <Power />
              )}
            </div>
          ) : null}
        </div>
      </div>
      <div className="laptop-base">
        <i />
      </div>
    </div>
  );
}
