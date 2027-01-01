"use client";

import {
  ArrowLeft,
  BatteryFull,
  ChartColumn,
  ClipboardList,
  Delete,
  FileUp,
  Gamepad2,
  Keyboard,
  Laptop as LaptopIcon,
  LayoutGrid,
  Lock,
  Moon,
  Pause,
  PenLine,
  Play,
  Power,
  Presentation,
  RotateCcw,
  RotateCw,
  Settings,
  SkipBack,
  SkipForward,
  Smartphone,
  Zap,
} from "lucide-react";
import { type PointerEvent, useRef, useState, useSyncExternalStore } from "react";
import { Dial } from "./dial";
import type { DemoText } from "./keys";
import { type Cursor, Pad } from "./pad";
import {
  clamp,
  clock,
  type DialKind,
  dialOffset,
  dialValue,
  type Screen,
  SLIDES,
  type State,
  say,
  skip,
  TRACKS,
  tapDial,
  turnDial,
  type Update,
} from "./state";

type Props = {
  state: State;
  update: Update;
  text: DemoText;
  onMove: (dx: number, dy: number) => void;
  /** Where the laser dot is, in percent of the laptop's screen; null puts it away. */
  onLaser: (spot: Cursor | null) => void;
};

const ROWS = ["qwertyuiop", "asdfghjkl", "zxcvbnm,."];
const CLIPS = [
  "https://github.com/akshit-bansal11/edgepad",
  "Meeting moved to 4:30",
  "#0068D6",
];
const FILES = ["holiday.jpg", "slides.pdf", "notes.txt"];
const STATS = [
  ["CPU", 62],
  ["GPU", 13],
  ["RAM", 64],
] as const;

export function Phone(props: Props) {
  const { state, update, text } = props;
  const go = (screen: Screen) => () => update(() => ({ screen }));

  return (
    <div className="phone" dir="ltr">
      <i className="phone-side" aria-hidden="true" />
      <i className="phone-cam" aria-hidden="true" />
      <div className="phone-screen" data-screen={state.screen}>
        <div className="status" aria-hidden="true">
          {[LaptopIcon, Smartphone].map((Device, i) => (
            <span key={i === 0 ? "laptop" : "phone"}>
              <Device />
              <BatteryFull className="full" />
              100%
              <Zap className="bolt" />
            </span>
          ))}
        </div>
        {state.screen === "surface" ? (
          <Surface {...props} />
        ) : (
          <div key={state.screen} className="sheet">
            <div className="sheet-head">
              <button
                type="button"
                className="tool press"
                aria-label={text["try.back"]}
                onClick={go(state.screen === "controls" ? "surface" : "controls")}
              >
                <ArrowLeft />
              </button>
              <h3>{heading(state.screen, text)}</h3>
            </div>
            <Sheet {...props} />
          </div>
        )}
      </div>
    </div>
  );
}

function heading(screen: Screen, text: DemoText): string {
  const names: Record<Screen, string> = {
    surface: text["figure.trackpad"],
    controls: text["try.controls"],
    keyboard: text["feature.keyboard.title"],
    presenter: text["try.presenter"],
    power: text["feature.power.title"],
    clipboard: text["try.clipboard"],
    send: text["try.send"],
    annotate: text["try.annotate"],
    stats: text["feature.stats.title"],
    gamepad: text["feature.gamepad.title"],
    macros: text["feature.macros.title"],
    settings: text["try.settings"],
  };
  return names[screen];
}

function Surface({ state, update, text, onMove }: Props) {
  const names: Record<DialKind, string> = {
    volume: text["figure.volume"],
    brightness: text["figure.brightness"],
    zoom: text["figure.zoom"],
    scrub: text["figure.scrub"],
    apps: text["try.apps"],
    tabs: text["try.tabs"],
  };
  const full = state.surface === "all";
  const dials = full && !state.hideDials;
  const track = TRACKS[state.track] ?? TRACKS[0];
  const lockStep = () =>
    update((s) => ({
      surface:
        s.surface === "all" ? "padOnly" : s.surface === "padOnly" ? "padLocked" : "all",
    }));

  return (
    <>
      <Pad
        onMove={onMove}
        locked={state.surface === "padLocked"}
        label={text["figure.trackpad"]}
        ask={text["try.ask"]}
        onClick={() => update(() => ({ switcher: false }))}
        onScroll={(by) => update((s) => ({ scroll: clamp(s.scroll + by, 0, 100) }))}
      />

      <div className="tools">
        {(
          [
            ["controls", LayoutGrid, text["try.controls"]],
            ["keyboard", Keyboard, text["try.type"]],
            ["settings", Settings, text["try.settings"]],
          ] as const
        ).map(([screen, Icon, name]) => (
          <button
            key={screen}
            type="button"
            className="tool press"
            aria-label={name}
            title={name}
            onClick={() => update(() => ({ screen }))}
          >
            <Icon />
          </button>
        ))}
        <button
          type="button"
          className="tool press"
          aria-label={text["try.lock"]}
          title={text["try.lock"]}
          aria-pressed={!full}
          onClick={lockStep}
        >
          <Lock />
        </button>
      </div>

      {full && state.clock ? <Clock /> : null}
      {full ? <Widgets /> : null}

      {full && !state.hideMedia && track ? (
        <div className="media">
          <div className="media-card">
            <i data-art={state.track} />
            <div>
              <strong>{track.title}</strong>
              <span>
                {track.artist} · {clock(state.scrub)} / {clock(track.seconds)}
              </span>
            </div>
            <div className="media-line">
              <i style={{ scale: `${state.scrub / track.seconds} 1` }} />
            </div>
          </div>
          <div className="media-keys">
            <button
              type="button"
              className="press seek"
              aria-label="-5 s"
              onClick={() =>
                update((s) => ({ scrub: clamp(s.scrub - 5, 0, track.seconds) }))
              }
            >
              <RotateCcw />
              <b>5</b>
            </button>
            <button
              type="button"
              className="press"
              aria-label={text["try.previous"]}
              onClick={() => update((s) => skip(s, -1))}
            >
              <SkipBack />
            </button>
            <button
              type="button"
              className="press play"
              aria-label={text["try.play"]}
              aria-pressed={state.playing}
              onClick={() => update((s) => ({ playing: !s.playing }))}
            >
              {state.playing ? <Pause /> : <Play />}
            </button>
            <button
              type="button"
              className="press"
              aria-label={text["try.next"]}
              onClick={() => update((s) => skip(s, 1))}
            >
              <SkipForward />
            </button>
            <button
              type="button"
              className="press seek"
              aria-label="+10 s"
              onClick={() =>
                update((s) => ({ scrub: clamp(s.scrub + 10, 0, track.seconds) }))
              }
            >
              <RotateCw />
              <b>10</b>
            </button>
          </div>
        </div>
      ) : null}

      {dials
        ? state.slots.map((kind, corner) => (
            <Dial
              // biome-ignore lint/suspicious/noArrayIndexKey: the four corners never move.
              key={corner}
              corner={corner as 0 | 1 | 2 | 3}
              kind={kind}
              name={names[kind]}
              names={names}
              value={dialValue(state, kind)}
              offset={dialOffset(state, kind)}
              onTurn={(steps) => update((s) => turnDial(s, kind, steps))}
              onTap={() => update((s) => tapDial(s, kind))}
              onRelease={() =>
                update((s) =>
                  kind === "apps"
                    ? { app: Math.round(s.app), switcher: false }
                    : kind === "tabs"
                      ? { tab: Math.round(s.tab) }
                      : {},
                )
              }
              onPick={(next) =>
                update((s) => {
                  const slots = [...s.slots] as State["slots"];
                  slots[corner] = next;
                  return { slots };
                })
              }
            />
          ))
        : null}
    </>
  );
}

// The page is built once and read at any hour: the server writes the screenshot's time,
// and the browser swaps in its own after hydrating, without a mismatch.
const noUpdates = () => () => {};
const localTime = () => {
  const now = new Date();
  return [now.getHours(), now.getMinutes()]
    .map((part) => String(part).padStart(2, "0"))
    .join(" ");
};

/** The radius and share of each ring: AI usage on the left, the laptop on the right. */
const USAGE = [
  [72, 27],
  [55, 14],
] as const;
const LOAD = [
  ["CPU", 90, 62],
  ["GPU", 73, 13],
  ["RAM", 56, 64],
  ["VRAM", 39, 24],
] as const;

function Ring({ r, share }: { r: number; share: number }) {
  return (
    <>
      <circle r={r} className="track" />
      <circle r={r} pathLength={100} strokeDasharray={`${share} 100`} />
    </>
  );
}

/** The glanceable readings the app shows beside the trackpad. Pictures only. */
function Widgets() {
  return (
    <div className="widgets" aria-hidden="true">
      <div className="usage">
        <svg aria-hidden="true" viewBox="-80 -80 160 160">
          {USAGE.map(([r, share]) => (
            <Ring key={r} r={r} share={share} />
          ))}
          <text y="10">27%</text>
        </svg>
        <p>
          <b>5 h · 27%</b>
          <b>7 d · 14%</b>
        </p>
      </div>
      <div className="net">
        <strong>↓ 2.7 MB/s</strong>
        <span>↑ 71 KB/s</span>
      </div>
      <div className="load">
        <svg aria-hidden="true" viewBox="-98 -98 196 196">
          {LOAD.map(([name, r, share]) => (
            <Ring key={name} r={r} share={share} />
          ))}
        </svg>
        <dl>
          {LOAD.map(([name, , share]) => (
            <div key={name}>
              <dt>{name}</dt>
              <dd>{share}%</dd>
            </div>
          ))}
        </dl>
      </div>
    </div>
  );
}

function Clock() {
  const [hours, minutes] = useSyncExternalStore(
    noUpdates,
    localTime,
    () => "15 39",
  ).split(" ");
  return (
    <p className="clock" aria-hidden="true">
      {hours} <span>{minutes}</span>
    </p>
  );
}

function Sheet(props: Props) {
  const { state, update, text } = props;
  const open = (screen: Screen) => () => update(() => ({ screen }));

  switch (state.screen) {
    case "controls":
      return (
        <div className="tiles">
          {(
            [
              ["keyboard", Keyboard],
              ["presenter", Presentation],
              ["power", Power],
              ["clipboard", ClipboardList],
              ["send", FileUp],
              ["annotate", PenLine],
              ["stats", ChartColumn],
              ["gamepad", Gamepad2],
              ["macros", LayoutGrid],
            ] as const
          ).map(([screen, Icon], i) => (
            <button
              key={screen}
              type="button"
              className="tile press"
              style={{ "--i": i } as React.CSSProperties}
              onClick={open(screen)}
            >
              <Icon />
              {heading(screen, text)}
            </button>
          ))}
        </div>
      );
    case "keyboard":
      return (
        <div className="keys">
          <output aria-live="polite">{state.typed || " "}</output>
          {ROWS.map((row) => (
            <div key={row}>
              {[...row].map((key) => (
                <button
                  key={key}
                  type="button"
                  className="key press"
                  onClick={() =>
                    update((s) => ({ typed: (s.typed + key).slice(-120) }))
                  }
                >
                  {key}
                </button>
              ))}
            </div>
          ))}
          <div>
            <button
              type="button"
              className="key press wide"
              onClick={() => update((s) => ({ typed: `${s.typed} `.slice(-120) }))}
            >
              {text["try.space"]}
            </button>
            <button
              type="button"
              className="key press"
              aria-label={text["try.delete"]}
              onClick={() => update((s) => ({ typed: s.typed.slice(0, -1) }))}
            >
              <Delete />
            </button>
          </div>
        </div>
      );
    case "presenter":
      return <Presenter {...props} />;
    case "power": {
      const count = (action: "restart" | "shutdown") => () =>
        update(() => ({ power: { kind: "counting", action, left: 10 } }));
      return (
        <div className="list">
          {state.power.kind === "on" ? (
            <>
              <button
                type="button"
                className="row press"
                onClick={() => update(() => ({ power: { kind: "locked" } }))}
              >
                <Lock /> {text["try.lock"]}
              </button>
              <button
                type="button"
                className="row press"
                onClick={() => update(() => ({ power: { kind: "asleep" } }))}
              >
                <Moon /> {text["try.sleep"]}
              </button>
              <button type="button" className="row press" onClick={count("restart")}>
                <RotateCcw /> {text["try.restart"]}
              </button>
              <button type="button" className="row press" onClick={count("shutdown")}>
                <Power /> {text["try.shutdown"]}
              </button>
            </>
          ) : (
            <button
              type="button"
              className="row press primary"
              onClick={() => update(() => ({ power: { kind: "on" } }))}
            >
              <Power />
              {state.power.kind === "counting" ? text["try.cancel"] : text["try.wake"]}
            </button>
          )}
        </div>
      );
    }
    case "clipboard":
      return (
        <div className="list">
          {CLIPS.map((clip) => (
            <button
              key={clip}
              type="button"
              className="row press"
              onClick={() => update((s) => say(s, text["try.pasted"]))}
            >
              <ClipboardList /> <span>{clip}</span>
            </button>
          ))}
        </div>
      );
    case "send":
      return (
        <div className="list">
          {FILES.map((name) => (
            <button
              key={name}
              type="button"
              className="row press"
              onClick={() =>
                update((s) => ({
                  ...say(s, text["try.received"].replace("{name}", name)),
                  sending: s.sending + 1,
                }))
              }
            >
              <FileUp /> <span>{name}</span>
            </button>
          ))}
          {state.sending > 0 ? <i key={state.sending} className="transfer" /> : null}
        </div>
      );
    case "annotate":
      return <Annotate {...props} />;
    case "stats":
      return (
        <div className="list">
          {STATS.map(([name, value]) => (
            <div key={name} className="stat">
              <span>{name}</span>
              <div>
                <i style={{ scale: `${value / 100} 1` }} />
              </div>
              <strong>{value}%</strong>
            </div>
          ))}
        </div>
      );
    case "gamepad": {
      const walk = (x: number, y: number) => () =>
        update((s) => ({
          game: {
            ...s.game,
            x: clamp(s.game.x + x, 6, 94),
            y: clamp(s.game.y + y, 10, 90),
          },
        }));
      return (
        <div className="gamepad">
          <div className="dpad">
            {(
              [
                ["▲", 0, -9],
                ["◀", -9, 0],
                ["▶", 9, 0],
                ["▼", 0, 9],
              ] as const
            ).map(([glyph, x, y]) => (
              <button key={glyph} type="button" className="press" onClick={walk(x, y)}>
                {glyph}
              </button>
            ))}
          </div>
          <div className="abxy">
            {["Y", "X", "B", "A"].map((name) => (
              <button
                key={name}
                type="button"
                className="press"
                onClick={() =>
                  update((s) => ({ game: { ...s.game, hits: s.game.hits + 1 } }))
                }
              >
                {name}
              </button>
            ))}
          </div>
        </div>
      );
    }
    case "macros":
      return (
        <div className="tiles">
          {["VS Code", "Firefox", "Spotify"].map((name, i) => (
            <button
              key={name}
              type="button"
              className="tile press"
              style={{ "--i": i } as React.CSSProperties}
              onClick={() => update((s) => ({ ...say(s, name), app: i }))}
            >
              <LayoutGrid />
              {name}
            </button>
          ))}
        </div>
      );
    default:
      return (
        <div className="list">
          {(
            [
              ["hideDials", text["try.hideDials"]],
              ["hideMedia", text["try.hideMedia"]],
              ["clock", text["try.clock"]],
            ] as const
          ).map(([key, name]) => (
            <label key={key} className="row">
              <span>{name}</span>
              <input
                type="checkbox"
                role="switch"
                aria-checked={state[key]}
                checked={state[key]}
                onChange={() => update((s) => ({ [key]: !s[key] }))}
              />
            </label>
          ))}
        </div>
      );
  }
}

function Presenter({ update, text, onLaser }: Props) {
  const point = (event: PointerEvent<HTMLDivElement>) => {
    if (!event.currentTarget.hasPointerCapture(event.pointerId)) return;
    const box = event.currentTarget.getBoundingClientRect();
    onLaser({
      x: clamp(((event.clientX - box.left) / box.width) * 100, 0, 98),
      y: clamp(((event.clientY - box.top) / box.height) * 100, 0, 96),
    });
  };
  const off = () => onLaser(null);
  const step = (by: number) => () =>
    update((s) => ({ slide: clamp(s.slide + by, 0, SLIDES - 1) }));

  return (
    <div className="presenter">
      <button type="button" className="press" onClick={step(-1)}>
        <SkipBack />
        {text["try.prevSlide"]}
      </button>
      <div
        className="laser-pad"
        onPointerDown={(event) => {
          event.currentTarget.setPointerCapture(event.pointerId);
          point(event);
        }}
        onPointerMove={point}
        onPointerUp={off}
        onPointerCancel={off}
      >
        {text["try.laser"]}
      </div>
      <button type="button" className="press" onClick={step(1)}>
        <SkipForward />
        {text["try.nextSlide"]}
      </button>
    </div>
  );
}

function Annotate({ state, update, text }: Props) {
  const path = useRef("");
  const [live, setLive] = useState("");

  const where = (event: PointerEvent<SVGSVGElement>) => {
    const box = event.currentTarget.getBoundingClientRect();
    const x = ((event.clientX - box.left) / box.width) * 100;
    const y = ((event.clientY - box.top) / box.height) * 100;
    return `${x.toFixed(1)} ${y.toFixed(1)}`;
  };
  const end = () => {
    const done = path.current;
    path.current = "";
    setLive("");
    if (done) update((s) => ({ strokes: [...s.strokes.slice(-19), done] }));
  };

  return (
    <div className="annotate">
      <svg
        viewBox="0 0 100 100"
        preserveAspectRatio="none"
        role="img"
        aria-label={text["try.draw"]}
        onPointerDown={(event) => {
          event.currentTarget.setPointerCapture(event.pointerId);
          path.current = `M${where(event)}l0 0`;
          setLive(path.current);
        }}
        onPointerMove={(event) => {
          if (!path.current) return;
          path.current += `L${where(event)}`;
          setLive(path.current);
        }}
        onPointerUp={end}
        onPointerCancel={end}
      >
        {[...state.strokes, live].map((d, i) => (
          // biome-ignore lint/suspicious/noArrayIndexKey: strokes are only appended.
          <path key={i} d={d} />
        ))}
      </svg>
      <button
        type="button"
        className="row press"
        onClick={() => update(() => ({ strokes: [] }))}
      >
        {text["try.clear"]}
      </button>
    </div>
  );
}
