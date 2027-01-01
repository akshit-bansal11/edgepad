import { readFileSync } from "node:fs";
import path from "node:path";
import "./intro.css";
import { IntroSkip } from "./intro-skip";

/*
  The logo introduction: thin lines fly in from every side and settle on the logo's
  outline, the outline is drawn, the colour fills it, and the whole mark turns like a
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

/**
 * One thin line per stretch of the tile's outline: where it lands [x1, y1, x2, y2], and
 * how far away it starts [dx, dy].
 */
const LINES: [number, number, number, number, number, number][] = [
  [355, 0, 512, 0, -1400, -900],
  [512, 0, 669, 0, 300, -1500],
  [869, 15, 1009, 155, 1200, -1100],
  [1024, 355, 1024, 512, 1700, -250],
  [1024, 512, 1024, 669, 1600, 420],
  [1009, 869, 869, 1009, 1100, 1200],
  [669, 1024, 512, 1024, 150, 1500],
  [512, 1024, 355, 1024, -500, 1400],
  [155, 1009, 15, 869, -1200, 1000],
  [0, 669, 0, 512, -1700, 300],
  [0, 512, 0, 355, -1600, -350],
  [15, 155, 155, 15, -1100, -1200],
];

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
            <path className="intro-outline" d={TILE} pathLength={1} />
            {STROKES.map(({ id, d, blue }, i) => (
              <path
                key={id}
                d={d}
                pathLength={1}
                className={blue ? "intro-stroke intro-blue" : "intro-stroke"}
                style={{ "--i": i } as React.CSSProperties}
              />
            ))}
          </g>
          <g className="intro-lines">
            {LINES.map(([x1, y1, x2, y2, dx, dy], i) => (
              <line
                key={`${x1}-${y1}`}
                x1={x1}
                y1={y1}
                x2={x2}
                y2={y2}
                style={
                  {
                    "--dx": `${dx}px`,
                    "--dy": `${dy}px`,
                    "--i": i,
                  } as React.CSSProperties
                }
              />
            ))}
          </g>
        </svg>
        <IntroSkip label={skip} />
      </div>
    </>
  );
}
