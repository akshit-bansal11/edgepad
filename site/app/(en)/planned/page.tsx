import type { Metadata } from "next";
import { DocsShell } from "@/components/docs-shell";
import { socialImage } from "@/components/root-document";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { DISCORD, PLANNED_NAV } from "@/lib/nav";

const TITLE = "Planned features";
const DESCRIPTION =
  "What Edgepad plans to add after 6.0.0: the phone as a microphone, and more ways to use one device as a screen for another.";

// A page's openGraph replaces the layout's whole object rather than merging into it,
// hence type, site name and image again here.
export const metadata: Metadata = {
  title: TITLE,
  description: DESCRIPTION,
  alternates: { canonical: "/planned" },
  openGraph: {
    title: TITLE,
    description: DESCRIPTION,
    type: "website",
    url: "/planned",
    siteName: "Edgepad",
    images: [socialImage("en")],
  },
};

const PLANNED: { name: string; text: string }[] = [
  {
    name: "Phone as microphone",
    text: "Use your phone as the microphone of your laptop.",
  },
  {
    name: "More screens",
    text: "Use the phone as a second screen of your laptop, and one laptop as a screen for another.",
  },
];

export default function PlannedPage() {
  return (
    <DocsShell
      groups={PLANNED_NAV}
      crumbs={[
        { name: "Home", path: "/" },
        { name: "Planned features", path: "/planned" },
      ]}
      eyebrow="After 6.0.0"
      title="What comes next."
      intro="Nothing here is built yet. Tell us which of these you want first."
    >
      <Section id="planned" title="Planned features">
        <ul className="grid gap-4 md:grid-cols-2">
          {PLANNED.map((item) => (
            <li key={item.name} className="flex">
              <Card className="w-full">
                <CardHeader>
                  <Badge variant="solid">Planned</Badge>
                  <CardTitle>{item.name}</CardTitle>
                </CardHeader>
                <CardContent className="text-dim text-base leading-relaxed">
                  {item.text}
                </CardContent>
              </Card>
            </li>
          ))}
        </ul>
        <Button asChild>
          <a href={DISCORD} target="_blank" rel="noreferrer noopener">
            Vote on Discord
            <span className="sr-only"> (opens in a new tab)</span>
          </a>
        </Button>
      </Section>
    </DocsShell>
  );
}
