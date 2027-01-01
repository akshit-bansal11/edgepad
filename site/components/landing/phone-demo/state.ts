/** What the demo phone and the demo laptop share. Nothing leaves the page. */

export const DIALS = ["volume", "brightness", "zoom", "scrub", "apps", "tabs"] as const;
export type DialKind = (typeof DIALS)[number];

export const SCREENS = [
  "surface",
  "controls",
  "keyboard",
  "presenter",
  "power",
  "clipboard",
  "send",
  "annotate",
  "stats",
  "gamepad",
  "macros",
  "settings",
] as const;
export type Screen = (typeof SCREENS)[number];

export const TRACKS = [
  { title: "Open Water", artist: "North Pier", seconds: 215 },
  { title: "Night Shift", artist: "Glass Harbour", seconds: 184 },
  { title: "Paper Maps", artist: "The Low Tides", seconds: 242 },
];

export const APPS = ["editor", "browser", "music"] as const;
export const TABS = ["edgepad", "docs", "inbox", "news"];
export const SLIDES = 4;

/** The laptop's power is one state, never two flags that could disagree. */
export type Power =
  | { kind: "on" }
  | { kind: "locked" }
  | { kind: "asleep" }
  | { kind: "counting"; action: "restart" | "shutdown"; left: number }
  | { kind: "off" };

/** The lock button's three steps: everything, trackpad only, trackpad locked. */
export type Surface = "all" | "padOnly" | "padLocked";

export type State = {
  screen: Screen;
  surface: Surface;
  slots: [DialKind, DialKind, DialKind, DialKind];
  volume: number;
  muted: boolean;
  brightness: number;
  zoom: number;
  scrub: number;
  playing: boolean;
  track: number;
  app: number;
  switcher: boolean;
  tab: number;
  typed: string;
  scroll: number;
  slide: number;
  power: Power;
  hideDials: boolean;
  hideMedia: boolean;
  clock: boolean;
  /** The last thing the laptop announced, and a count so a repeat shows again. */
  toast: { text: string; n: number } | null;
  osd: { kind: "volume" | "brightness" | "zoom"; n: number } | null;
  sending: number;
  game: { x: number; y: number; hits: number };
  strokes: string[];
};

export const INITIAL: State = {
  screen: "surface",
  surface: "all",
  slots: ["volume", "brightness", "zoom", "scrub"],
  volume: 35,
  muted: false,
  brightness: 85,
  zoom: 0,
  scrub: 12,
  playing: true,
  track: 0,
  app: 0,
  switcher: false,
  tab: 0,
  typed: "",
  scroll: 0,
  slide: 0,
  power: { kind: "on" },
  hideDials: false,
  hideMedia: false,
  clock: true,
  toast: null,
  osd: null,
  sending: 0,
  game: { x: 50, y: 50, hits: 0 },
  strokes: [],
};

export type Update = (change: (state: State) => Partial<State>) => void;

export const clamp = (value: number, low: number, high: number) =>
  Math.max(low, Math.min(high, value));

export const clock = (seconds: number) =>
  `${Math.floor(seconds / 60)}:${String(Math.floor(seconds % 60)).padStart(2, "0")}`;

export const say = (state: State, text: string): Partial<State> => ({
  toast: { text, n: (state.toast?.n ?? 0) + 1 },
});

const osd = (state: State, kind: "volume" | "brightness" | "zoom") => ({
  kind,
  n: (state.osd?.n ?? 0) + 1,
});

/** A dial's position as the text beside it. */
export function dialValue(state: State, kind: DialKind): string {
  if (kind === "volume") return state.muted ? "0" : String(Math.round(state.volume));
  if (kind === "brightness") return String(Math.round(state.brightness));
  if (kind === "zoom") return String(Math.round(state.zoom));
  if (kind === "scrub") return clock(state.scrub);
  return "";
}

/** Where the ruler sits under the indicator, in notches. */
export function dialOffset(state: State, kind: DialKind): number {
  if (kind === "volume") return state.volume / 4;
  if (kind === "brightness") return state.brightness / 4;
  if (kind === "zoom") return state.zoom + 5;
  if (kind === "scrub") return state.scrub / 5;
  if (kind === "apps") return state.app * 5;
  return state.tab * 5;
}

/** [steps] notches of travel on a dial; clockwise is positive. */
export function turnDial(state: State, kind: DialKind, steps: number): Partial<State> {
  if (kind === "volume") {
    return {
      volume: clamp(state.volume + steps * 2, 0, 100),
      muted: false,
      osd: osd(state, "volume"),
    };
  }
  if (kind === "brightness") {
    return {
      brightness: clamp(state.brightness + steps * 2, 10, 100),
      osd: osd(state, "brightness"),
    };
  }
  if (kind === "zoom") {
    return { zoom: clamp(state.zoom + steps / 3, -5, 10), osd: osd(state, "zoom") };
  }
  if (kind === "scrub") {
    const end = TRACKS[state.track]?.seconds ?? 0;
    return { scrub: clamp(state.scrub + steps * 3, 0, end) };
  }
  if (kind === "apps") {
    const app = clamp(state.app + steps / 5, 0, APPS.length - 1);
    return { app, switcher: true };
  }
  return { tab: clamp(state.tab + steps / 5, 0, TABS.length - 1) };
}

/** What a tap on a dial does. */
export function tapDial(state: State, kind: DialKind): Partial<State> {
  if (kind === "volume") return { muted: !state.muted, osd: osd(state, "volume") };
  if (kind === "scrub") return { playing: !state.playing };
  if (kind === "zoom") return { zoom: 0, osd: osd(state, "zoom") };
  if (kind === "apps") return { switcher: !state.switcher };
  if (kind === "brightness") return { brightness: 85, osd: osd(state, "brightness") };
  return { tab: (Math.round(state.tab) + 1) % TABS.length };
}

export const skip = (state: State, by: number): Partial<State> => ({
  track: (state.track + by + TRACKS.length) % TRACKS.length,
  scrub: 0,
  playing: true,
});
