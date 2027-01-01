import { readFileSync } from "node:fs";
import path from "node:path";
import "./intro.css";
import { IntroSkip } from "./intro-skip";

/*
  The logo introduction: thin lines fly in from every side and lock into the
  outline of the mark itself, the colour fills it, and the whole mark turns like a
  dial before it leaves. All CSS, so it runs from the first paint on a slow connection.
  It plays once per tab session, never under reduced motion, and a press skips it.
  The page is painted underneath the whole time.
*/

const svg = readFileSync(
  path.join(process.cwd(), "public", "edgepad-logo.svg"),
  "utf8",
);
const dOf = (id: string) => {
  const d = new RegExp(`id="${id}"[^>]* d="([^"]+)"`).exec(svg)?.[1];
  if (!d) throw new Error(`edgepad-logo.svg has no path "${id}"`);
  return d;
};

const TILE = dOf("bg");
const STROKES = ["arc", "tick-1", "tick-2", "needle", "tick-3", "tick-4"].map((id) => ({
  id,
  d: dOf(id),
  blue: id === "arc" || id === "needle",
}));

/** Half the mark's stroke: how far its outline stands from its centre line. */
const HALF = 44;
/** The pivot the arc turns about, and its radius, as drawn in the SVG. */
const PIVOT = 881.8;
const RADIUS = 288;

/** A straight stroke's outline in four pieces: two long sides and two round ends. */
function capsule(id: string): string[] {
  const [x1 = 0, y1 = 0, x2 = 0, y2 = 0] = (dOf(id).match(/[\d.]+/g) ?? []).map(Number);
  const length = Math.hypot(x2 - x1, y2 - y1);
  const nx = (-(y2 - y1) / length) * HALF;
  const ny = ((x2 - x1) / length) * HALF;
  const p = (x: number, y: number) => `${x.toFixed(1)} ${y.toFixed(1)}`;
  const cap = `A${HALF} ${HALF} 0 0 0`;
  return [
    `M${p(x1 + nx, y1 + ny)}L${p(x2 + nx, y2 + ny)}`,
    `M${p(x2 + nx, y2 + ny)}${cap} ${p(x2 - nx, y2 - ny)}`,
    `M${p(x2 - nx, y2 - ny)}L${p(x1 - nx, y1 - ny)}`,
    `M${p(x1 - nx, y1 - ny)}${cap} ${p(x1 + nx, y1 + ny)}`,
  ];
}

/** The quarter arc's outline: an outer curve, an inner one and two round ends. */
function band(): string[] {
  const out = PIVOT - RADIUS - HALF;
  const inner = PIVOT - RADIUS + HALF;
  const big = RADIUS + HALF;
  const small = RADIUS - HALF;
  const cap = `A${HALF} ${HALF} 0 0 1`;
  return [
    `M${out} ${PIVOT}A${big} ${big} 0 0 1 ${PIVOT} ${out}`,
    `M${PIVOT} ${out}${cap} ${PIVOT} ${inner}`,
    `M${PIVOT} ${inner}A${small} ${small} 0 0 0 ${inner} ${PIVOT}`,
    `M${inner} ${PIVOT}${cap} ${out} ${PIVOT}`,
  ];
}

/** Every thin line, each with its own far place to fly in from: all round the screen. */
const LINES = [
  ...band(),
  ...["tick-1", "tick-2", "needle", "tick-3", "tick-4"].flatMap(capsule),
].map((d, i) => {
  const angle = (i * 137.5 * Math.PI) / 180;
  const far = 1300 + (i % 5) * 180;
  return {
    d,
    style: {
      "--dx": `${Math.round(Math.cos(angle) * far)}px`,
      "--dy": `${Math.round(Math.sin(angle) * far)}px`,
      "--turn": `${((i * 47) % 180) - 90}deg`,
      "--i": i,
    } as React.CSSProperties,
  };
});

/** The tick ring the turning mark clicks through. */
const RING = Array.from({ length: 48 }, (_, i) => i * 7.5);

/** Runs before the overlay is parsed: a repeat visit in this tab, or a deep link, skips it. */
export const INTRO_SCRIPT =
  'try{var s=sessionStorage;if(s.getItem("ep-intro")||location.hash)document.documentElement.dataset.intro="seen";else s.setItem("ep-intro","1")}catch(e){}';

export function Intro({ skip }: { skip: string }) {
  return (
    <>
      {/* biome-ignore lint/security/noDangerouslySetInnerHtml: a constant, hashed into the CSP by the build. */}
      <script dangerouslySetInnerHTML={{ __html: INTRO_SCRIPT }} />
      <div className="intro" dir="ltr">
        <svg viewBox="0 0 1024 1024" aria-hidden="true" focusable="false">
          <g className="intro-ring">
            {RING.map((angle, i) => (
              <path
                key={angle}
                d={i % 4 === 0 ? "M512 -250v90" : "M512 -215v28"}
                transform={`rotate(${angle} 512 512)`}
              />
            ))}
          </g>
          <g className="intro-mark">
            <path className="intro-tile" d={TILE} />
            {STROKES.map(({ id, d, blue }, i) => (
              <path
                key={id}
                d={d}
                className={blue ? "intro-stroke intro-blue" : "intro-stroke"}
                style={{ "--i": i } as React.CSSProperties}
              />
            ))}
            <g className="intro-lines">
              {LINES.map(({ d, style }) => (
                <path key={d} d={d} style={style} />
              ))}
            </g>
          </g>
        </svg>
        <IntroSkip label={skip} />
      </div>
    </>
  );
}
