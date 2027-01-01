"use client";

import { useRef, useState } from "react";

const clock = (s: number) => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`;

/**
 * The full 2:35 Edgepad 5 film. The picture has captions burned in; the text track is
 * the same narration for screen readers and caption styling, off until chosen.
 * `preload="none"` keeps the 13 MB file off the wire until someone presses play.
 */
export function DemoVideo({
  chapters,
  text,
}: {
  /** In ascending order of `at`, the start in seconds. */
  chapters: { at: number; title: string }[];
  text: Record<
    "earlier" | "captions" | "fallback" | "nav" | "heading" | "download",
    string
  >;
}) {
  const video = useRef<HTMLVideoElement>(null);
  const [current, setCurrent] = useState(0);

  // The last chapter that has started.
  const track = (time: number) =>
    setCurrent(chapters.filter((chapter) => chapter.at <= time).length - 1);

  const seek = (index: number) => {
    const el = video.current;
    if (!el) return;
    // The chapter lights up on the tap, not on the first timeupdate: the file is
    // fetched on demand and that update can be seconds away on a slow link.
    setCurrent(index);
    el.currentTime = chapters[index]?.at ?? 0;
    void el.play().catch(() => {});
    // Only move the page when the video is not fully on screen already.
    const box = el.getBoundingClientRect();
    if (box.top >= 0 && box.bottom <= window.innerHeight) return;
    const still = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    el.scrollIntoView({ behavior: still ? "auto" : "smooth", block: "center" });
  };

  return (
    <div>
      <div className="shadow-lift overflow-hidden rounded-[var(--radius-panel)] bg-black">
        <video
          ref={video}
          className="block aspect-video w-full"
          src="/edgepad-demo6.mp4"
          poster="/edgepad-demo6-poster.jpg"
          controls
          preload="none"
          playsInline
          onTimeUpdate={(event) => track(event.currentTarget.currentTime)}
        >
          <track
            kind="captions"
            src="/edgepad-demo6.en.vtt"
            srcLang="en"
            label={text.captions}
          />
          <a href="/edgepad-demo6.mp4">{text.fallback}</a>
        </video>
      </div>
      <p className="text-dim mt-3 text-sm">{text.earlier}</p>

      <nav aria-label={text.nav} className="mt-6">
        <p className="label pb-2">{text.heading}</p>
        <ol className="grid gap-x-6 sm:grid-cols-3 lg:grid-cols-5">
          {chapters.map((chapter, index) => (
            <li key={chapter.at} className="border-line border-t">
              <button
                type="button"
                onClick={() => seek(index)}
                aria-current={index === current ? "true" : undefined}
                className="press hover:bg-faint aria-[current=true]:bg-accent-soft flex min-h-11 w-full items-center gap-3 rounded-lg px-2 text-start text-base transition-colors"
              >
                <span className="text-primary w-9 shrink-0 text-sm font-bold">
                  {clock(chapter.at)}
                </span>
                {chapter.title}
              </button>
            </li>
          ))}
        </ol>
        <a
          href="/edgepad-demo6.mp4"
          download
          className="text-primary mt-2 inline-flex min-h-11 items-center text-sm font-bold underline underline-offset-4"
        >
          {text.download}
        </a>
      </nav>
    </div>
  );
}
