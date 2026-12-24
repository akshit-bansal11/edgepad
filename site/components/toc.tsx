"use client";

import { useEffect, useState } from "react";
import type { NavGroup } from "@/lib/nav";
import { cn } from "@/lib/utils";

/**
 * Sidebar with scroll-spy. One IntersectionObserver over every section, with a top
 * margin that makes a section "current" once it reaches the upper third of the
 * viewport, so the highlight moves with reading rather than with the section's top
 * edge crossing zero.
 */
export function Toc({ groups, label }: { groups: NavGroup[]; label: string }) {
  const [active, setActive] = useState<string>(groups[0]?.items[0]?.id ?? "");

  useEffect(() => {
    const ids = groups.flatMap((group) => group.items.map((item) => item.id));
    const sections = ids
      .map((id) => document.getElementById(id))
      .filter((element): element is HTMLElement => element !== null);
    if (sections.length === 0) return;

    const observer = new IntersectionObserver(
      (entries) => {
        const visible = entries
          .filter((entry) => entry.isIntersecting)
          .sort((a, b) => a.boundingClientRect.top - b.boundingClientRect.top);
        const first = visible[0];
        if (first) setActive(first.target.id);
      },
      { rootMargin: "-88px 0px -66% 0px", threshold: 0 },
    );

    for (const section of sections) observer.observe(section);
    return () => observer.disconnect();
  }, [groups]);

  return (
    <nav aria-label={label} className="space-y-6">
      {groups.map((group) => (
        <div key={group.label}>
          <p className="label mb-1.5 px-3">{group.label}</p>
          <ul className="space-y-0.5">
            {group.items.map((item) => {
              const current = active === item.id;
              return (
                <li key={item.id}>
                  {/* Current is accent on the accent tint (4.6:1 light, 5.5:1 dark). */}
                  <a
                    href={`#${item.id}`}
                    onClick={() => setActive(item.id)}
                    aria-current={current ? "location" : undefined}
                    className={cn(
                      "press flex min-h-11 items-center rounded-xl px-3 text-[0.9375rem] transition-colors",
                      current
                        ? "bg-accent-soft text-primary font-bold"
                        : "text-foreground hover:bg-faint",
                    )}
                  >
                    {item.label}
                  </a>
                </li>
              );
            })}
          </ul>
        </div>
      ))}
    </nav>
  );
}
