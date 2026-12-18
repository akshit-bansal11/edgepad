/**
 * The page's table of contents. One list, used three times: by the sidebar, by the
 * mobile menu, and by the scroll-spy. Every `id` here must exist as a section anchor
 * on the page, which is why the sections take their heading from this list rather
 * than repeating it.
 */
export type NavItem = { id: string; label: string };
/** One heading of a docs sidebar and the sections under it. */
export type NavGroup = { label: string; items: NavItem[] };

/** /docs: the user guide, plus the reference list (limits and licence are for users too). */
export const DOCS_NAV: NavGroup[] = [
  {
    label: "Start here",
    items: [
      { id: "overview", label: "What Edgepad is" },
      { id: "install", label: "Download and install" },
      { id: "using", label: "Using it" },
      { id: "settings", label: "Settings" },
      { id: "troubleshooting", label: "Troubleshooting" },
    ],
  },
  {
    label: "Reference",
    items: [
      { id: "decisions", label: "Design decisions" },
      { id: "limits", label: "Known limits" },
      { id: "history", label: "Version history" },
      { id: "credits", label: "Licence and credits" },
    ],
  },
];

/** /docs/developers: protocol, architecture and the quality gate. */
export const DEV_NAV: NavGroup[] = [
  {
    label: "How it works",
    items: [
      { id: "split", label: "The split" },
      { id: "transport", label: "Transport" },
      { id: "architecture", label: "Architecture" },
      { id: "threads", label: "Threads and latency" },
      { id: "protocol", label: "Wire protocol" },
      { id: "actions", label: "Actions and controls" },
      { id: "security", label: "Security and trust" },
    ],
  },
  {
    label: "Developing",
    items: [
      { id: "repo", label: "Repository layout" },
      { id: "prerequisites", label: "Prerequisites" },
      { id: "gate", label: "The quality gate" },
      { id: "run-locally", label: "Running it locally" },
      { id: "tests", label: "Tests" },
      { id: "contributing", label: "Contributing" },
      { id: "releases", label: "Releases" },
    ],
  },
];

/** /planned: what is planned after the current release. */
export const PLANNED_NAV: NavGroup[] = [
  { label: "After 5.5.0", items: [{ id: "planned", label: "Planned features" }] },
];

const ids = (groups: NavGroup[]): string[] =>
  groups.flatMap((group) => group.items.map((item) => item.id));

/**
 * Every section id on /docs and on /docs/developers, so an old landing-page hash can be
 * sent to the right page.
 */
export const DOCS_NAV_IDS: string[] = ids(DOCS_NAV);
export const DEV_NAV_IDS: string[] = ids(DEV_NAV);

/** The repository, and the page of its newest release. */
export const REPO = "https://github.com/akshit-bansal11/edgepad";
/** The Edgepad Discord server, a permanent invite. */
export const DISCORD = "https://discord.gg/3TmAEYzX5";
/** Where people write to for help. */
export const SUPPORT_EMAIL = "support@getedgepad.com";
export const LATEST_RELEASE = `${REPO}/releases/latest`;

/** The site's one origin. Canonical links, the sitemap and robots.txt all resolve against it. */
export const SITE = "https://getedgepad.com";

/** The card a shared link unfurls into: the repository's own social preview, 1280×640. */
export const SOCIAL_IMAGE = {
  url: "/social-preview.png",
  width: 1280,
  height: 640,
  alt: "Edgepad: your phone as a trackpad, media remote and control panel for a Windows, Mac or Linux laptop. No account, no server, no cloud.",
};
