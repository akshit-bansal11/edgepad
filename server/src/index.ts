import type { Account } from "./account";

export { Account } from "./account";

declare global {
  namespace Cloudflare {
    interface Env {
      ACCOUNT: DurableObjectNamespace<Account>;
      RL: RateLimit;
    }
  }
}

const ACCOUNT_PATH = /^\/v1\/a\/([0-9a-f]{32})$/;

function error(status: number, code: string): Response {
  return Response.json({ error: { code } }, { status });
}

// One IPv6 host is handed a whole /64, so the limit counts the /64 and not the address.
export function limitKey(ip: string): string {
  if (!ip.includes(":")) return ip;
  const [head, tail] = ip.split("::");
  const groups = head ? head.split(":") : [];
  if (tail !== undefined) {
    const rest = tail ? tail.split(":") : [];
    // A dotted IPv4 ending stands for two groups.
    const width = rest.length + (tail.includes(".") ? 1 : 0);
    groups.push(...Array<string>(Math.max(0, 8 - groups.length - width)).fill("0"), ...rest);
  }
  return groups.slice(0, 4).join(":");
}

export default {
  async fetch(request: Request, env: Cloudflare.Env): Promise<Response> {
    const { pathname } = new URL(request.url);
    if (request.method !== "GET") return error(404, "not_found");
    if (pathname === "/v1/health") return Response.json({ data: { ok: true } });
    const id = ACCOUNT_PATH.exec(pathname)?.[1];
    if (id === undefined || request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return error(404, "not_found");
    }
    // The apps send no Origin; a browser always does.
    if (request.headers.has("Origin")) return error(403, "forbidden");
    // Set by Cloudflare, not by the client. No address, no service.
    const ip = request.headers.get("CF-Connecting-IP");
    if (ip === null || !(await env.RL.limit({ key: limitKey(ip) })).success) return error(429, "rate");
    return env.ACCOUNT.get(env.ACCOUNT.idFromName(id)).fetch(request);
  },
};
