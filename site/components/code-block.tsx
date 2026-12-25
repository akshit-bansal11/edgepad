import { CopyButton } from "@/components/copy-button";
import { getDocs } from "@/i18n/dictionaries";
import { fill } from "@/i18n/fill";
import type { Lang } from "@/i18n/languages";

/**
 * A command or a file listing. `title` names what the block is, which is also what the
 * copy button announces, so a screen reader hears "Copy the quality gate" rather than
 * "Copy code".
 */
export function CodeBlock({
  title,
  code,
  caption,
  lang = "en",
}: {
  title: string;
  code: string;
  caption?: string;
  lang?: Lang;
}) {
  const t = getDocs(lang);
  return (
    <figure className="bg-card shadow-card overflow-hidden rounded-[var(--radius-card)]">
      <figcaption className="border-line flex items-center justify-between gap-3 border-b py-1.5 ps-4 pe-1.5">
        <span className="truncate text-[0.8125rem] font-bold">{title}</span>
        <CopyButton
          text={code}
          label={fill(t["docs.shell.copy"], { label: title })}
          copied={t["docs.shell.copied"]}
          failed={t["docs.shell.copyFailed"]}
        />
      </figcaption>
      {/* A named section is a region; focusable so a keyboard can scroll it. biome.json
          allows the tabIndex for this file only. */}
      <section
        tabIndex={0}
        aria-label={fill(t["docs.shell.codeScroll"], { title })}
        className="scroll-fade-x overflow-x-auto"
      >
        <pre dir="ltr" className="p-4 font-mono text-[0.8125rem] leading-relaxed">
          <code>{code}</code>
        </pre>
      </section>
      {caption ? (
        <p className="border-line text-dim border-t px-4 py-3 text-sm leading-relaxed">
          {caption}
        </p>
      ) : null}
    </figure>
  );
}
