// One account: a laptop and its phones. It introduces them to each other and never reads what they say.
// Wire rules: docs/PROTOCOL.md, "Remote access (direct)". Nothing here logs.
import { DurableObject } from "cloudflare:workers";

const KEY = "acc";
const MAX_BYTES = 16_384;
const MAX_PHONES = 6;
const MAX_UNSIGNED = 4;
const UNSIGNED_MS = 10_000;
const NONCE_MS = 30_000;
const BUCKET = 20;
const REFILL_PER_MS = 0.5 / 1000;
const DAY_MS = 86_400_000;
const EXPIRY_MS = 365 * DAY_MS;

const CLOSE = { replaced: 4001, protocol: 4400, denied: 4401, expired: 4408, removed: 4410, rate: 4429 } as const;

type ErrorCode = "denied" | "offline" | "full" | "rate" | "update" | "bad";

type Device = { dev: string; role: "laptop" | "phone"; pk: string; added: number; seen: number };
type Stored = { v: 1; devices: Device[] };

// What a socket carries across hibernation.
type Socket = {
  acc: string;
  host: string;
  // Null once one sign-in was tried.
  nonce: string | null;
  at: number;
  // Null until signed in.
  dev: string | null;
  tokens: number;
  last: number;
  over: number;
  // Closed by us: frames already on the way are ignored.
  dead: boolean;
};

type SignIn = { t: "create"; dev: string; pk: string; sig: string } | { t: "auth"; dev: string; sig: string };
type Command =
  | { t: "add"; dev: string; pk: string }
  | { t: "remove"; dev: string }
  | { t: "msg"; to: string; sid: string; body: string };

const ID = /^[0-9a-f]{32}$/;
const PK = /^[A-Za-z0-9_-]{87}$/;
const SIG = /^[A-Za-z0-9_-]{86}$/;
const BODY = /^[A-Za-z0-9_-]{1,8192}$/;

const shaped = (value: unknown, pattern: RegExp): value is string => typeof value === "string" && pattern.test(value);

// Exactly the fields of one message type, each of its shape; anything else is null.
function parse(raw: string): SignIn | Command | "update" | null {
  let value: unknown;
  try {
    value = JSON.parse(raw);
  } catch {
    return null;
  }
  if (typeof value !== "object" || value === null || Array.isArray(value)) return null;
  const m: Record<string, unknown> = Object.fromEntries(Object.entries(value));
  const only = (count: number) => Object.keys(m).length === count;
  const { t, v, dev, pk, sig, to, sid, body } = m;
  if ((t === "create" || t === "auth") && typeof v === "number" && v !== 1) return "update";
  if (t === "create" && only(5) && v === 1 && shaped(dev, ID) && shaped(pk, PK) && shaped(sig, SIG)) {
    return { t, dev, pk, sig };
  }
  if (t === "auth" && only(4) && v === 1 && shaped(dev, ID) && shaped(sig, SIG)) return { t, dev, sig };
  if (t === "add" && only(3) && shaped(dev, ID) && shaped(pk, PK)) return { t, dev, pk };
  if (t === "remove" && only(2) && shaped(dev, ID)) return { t, dev };
  if (t === "msg" && only(4) && shaped(to, ID) && shaped(sid, ID) && shaped(body, BODY)) return { t, to, sid, body };
  return null;
}

function toBase64Url(bytes: Uint8Array): string {
  return btoa(String.fromCharCode(...bytes))
    .replaceAll("+", "-")
    .replaceAll("/", "_")
    .replaceAll("=", "");
}

function fromBase64Url(text: string): Uint8Array {
  return Uint8Array.from(atob(text.replaceAll("-", "+").replaceAll("_", "/")), (c) => c.charCodeAt(0));
}

// Null when the text is not an uncompressed point on P-256.
async function publicKey(pk: string): Promise<CryptoKey | null> {
  try {
    const raw = fromBase64Url(pk);
    if (raw.length !== 65 || raw[0] !== 4) return null;
    return await crypto.subtle.importKey("raw", raw, { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"]);
  } catch {
    return null;
  }
}

async function signed(pk: string, sig: string, text: string): Promise<boolean> {
  const key = await publicKey(pk);
  if (key === null) return false;
  try {
    const data = new TextEncoder().encode(text);
    return await crypto.subtle.verify({ name: "ECDSA", hash: "SHA-256" }, key, fromBase64Url(sig), data);
  } catch {
    return false;
  }
}

const today = () => Math.floor(Date.now() / DAY_MS);

function read(ws: WebSocket): Socket {
  return ws.deserializeAttachment();
}

function isOpen(ws: WebSocket): boolean {
  return ws.readyState === WebSocket.READY_STATE_OPEN && !read(ws).dead;
}

function send(ws: WebSocket, message: object): void {
  if (isOpen(ws)) ws.send(JSON.stringify(message));
}

function fail(ws: WebSocket, code: ErrorCode): void {
  send(ws, { t: "err", code });
}

function shut(ws: WebSocket, code: number): void {
  if (!isOpen(ws)) return;
  ws.serializeAttachment({ ...read(ws), dead: true });
  ws.close(code);
}

export class Account extends DurableObject<Cloudflare.Env> {
  constructor(ctx: DurableObjectState, env: Cloudflare.Env) {
    super(ctx, env);
    ctx.setWebSocketAutoResponse(new WebSocketRequestResponsePair('{"t":"ping"}', '{"t":"pong"}'));
  }

  override async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    this.makeRoom();
    const [client, server] = Object.values(new WebSocketPair());
    const nonce = toBase64Url(crypto.getRandomValues(new Uint8Array(32)));
    const now = Date.now();
    this.ctx.acceptWebSocket(server);
    server.serializeAttachment({
      acc: url.pathname.slice(url.pathname.lastIndexOf("/") + 1),
      host: url.host,
      nonce,
      at: now,
      dev: null,
      tokens: BUCKET,
      last: now,
      over: 0,
      dead: false,
    } satisfies Socket);
    send(server, { t: "hello", v: 1, nonce });
    return new Response(null, { status: 101, webSocket: client });
  }

  // One message at a time, start to end. Checking a signature is not a storage call, so without this another
  // message (a removal, a second sign-in) could run between reading the list and acting on it.
  override webSocketMessage(ws: WebSocket, message: string | ArrayBuffer): Promise<void> {
    return this.ctx.blockConcurrencyWhile(() => this.receive(ws, message));
  }

  override async alarm(): Promise<void> {
    await this.wipe();
  }

  private async receive(ws: WebSocket, message: string | ArrayBuffer): Promise<void> {
    if (!isOpen(ws)) return;
    const socket = read(ws);
    const now = Date.now();
    socket.tokens = Math.min(BUCKET, socket.tokens + (now - socket.last) * REFILL_PER_MS);
    socket.last = now;
    const over = socket.tokens < 1;
    if (over) socket.over += 1;
    else socket.tokens -= 1;
    ws.serializeAttachment(socket);
    if (over) {
      fail(ws, "rate");
      if (socket.over >= 3) shut(ws, CLOSE.rate);
      return;
    }
    // The length in characters first, so a huge frame is never encoded.
    if (typeof message !== "string" || message.length > MAX_BYTES) return shut(ws, CLOSE.protocol);
    if (new TextEncoder().encode(message).length > MAX_BYTES) return shut(ws, CLOSE.protocol);
    const parsed = parse(message);
    if (parsed === null) return shut(ws, CLOSE.protocol);
    if (parsed === "update") {
      fail(ws, "update");
      return shut(ws, CLOSE.protocol);
    }
    if (parsed.t === "create" || parsed.t === "auth") return this.signIn(ws, socket, parsed);
    if (socket.dev === null) return shut(ws, CLOSE.protocol);
    // Membership and role come from the stored list each time, never from the socket.
    const record = this.load();
    const me = record?.devices.find((d) => d.dev === socket.dev);
    if (record === undefined || me === undefined) return shut(ws, CLOSE.removed);
    if (parsed.t === "add") return this.add(ws, record, me, parsed);
    if (parsed.t === "remove") return this.remove(ws, record, parsed.dev);
    const to = record.devices.find((d) => d.dev === parsed.to);
    // Only laptop to phone and phone to laptop.
    if (to === undefined || to.role === me.role) return fail(ws, "denied");
    const peer = this.online(to.dev)[0];
    if (peer === undefined) return fail(ws, "offline");
    send(peer, { t: "msg", from: me.dev, sid: parsed.sid, body: parsed.body });
  }

  private async signIn(ws: WebSocket, socket: Socket, message: SignIn): Promise<void> {
    const { nonce } = socket;
    if (socket.dev !== null || nonce === null) return shut(ws, CLOSE.protocol);
    if (Date.now() - socket.at > NONCE_MS) return shut(ws, CLOSE.expired);
    ws.serializeAttachment({ ...socket, nonce: null });

    let record = this.load();
    const known = record?.devices.find((d) => d.dev === message.dev);
    const pk = message.t === "create" ? message.pk : known?.pk;
    const parts = [`edgepad-${message.t}-v1`, socket.host, socket.acc, message.dev, nonce];
    if (message.t === "create") parts.push(message.pk);
    const proven = pk !== undefined && (await signed(pk, message.sig, parts.join("\n")));
    // The same answer for an unknown account, an unknown device, a bad signature and a taken account.
    if (!proven || (message.t === "create" && record !== undefined)) {
      fail(ws, "denied");
      return shut(ws, CLOSE.denied);
    }
    // The client may have hung up while the signature was checked.
    if (!isOpen(ws)) return;

    const day = today();
    let changed = false;
    if (message.t === "create") {
      record = { v: 1, devices: [{ dev: message.dev, role: "laptop", pk: message.pk, added: day, seen: day }] };
      changed = true;
    }
    const device = record?.devices.find((d) => d.dev === message.dev);
    if (record === undefined || device === undefined) return shut(ws, CLOSE.denied);
    if (device.seen !== day) {
      device.seen = day;
      changed = true;
    }
    // The newest socket of a device wins.
    for (const old of this.online(device.dev)) shut(old, CLOSE.replaced);
    ws.serializeAttachment({ ...read(ws), dev: device.dev });
    if (changed) {
      this.ctx.storage.kv.put(KEY, record);
      await this.ctx.storage.setAlarm(Date.now() + EXPIRY_MS);
    }
    this.list(ws, record);
  }

  private async add(ws: WebSocket, record: Stored, me: Device, message: { dev: string; pk: string }): Promise<void> {
    if (me.role !== "laptop") return fail(ws, "denied");
    if ((await publicKey(message.pk)) === null) return fail(ws, "bad");
    const listed = record.devices.find((d) => d.dev === message.dev);
    if (listed !== undefined) {
      // Never a new key or role for an id already listed.
      if (listed.role !== "phone" || listed.pk !== message.pk) return fail(ws, "bad");
    } else {
      if (record.devices.filter((d) => d.role === "phone").length >= MAX_PHONES) return fail(ws, "full");
      record.devices.push({ dev: message.dev, role: "phone", pk: message.pk, added: today(), seen: 0 });
      this.ctx.storage.kv.put(KEY, record);
    }
    this.list(ws, record);
  }

  private async remove(ws: WebSocket, record: Stored, dev: string): Promise<void> {
    const target = record.devices.find((d) => d.dev === dev);
    if (target === undefined) return fail(ws, "denied");
    for (const socket of this.ctx.getWebSockets()) {
      if (isOpen(socket) && read(socket).dev !== null) send(socket, { t: "removed", dev });
    }
    if (target.role === "laptop") return this.wipe();
    this.ctx.storage.kv.put(KEY, { v: 1, devices: record.devices.filter((d) => d.dev !== dev) } satisfies Stored);
    for (const socket of this.online(dev)) shut(socket, CLOSE.removed);
  }

  private load(): Stored | undefined {
    return this.ctx.storage.kv.get<Stored>(KEY);
  }

  private online(dev: string): WebSocket[] {
    return this.ctx.getWebSockets().filter((ws) => isOpen(ws) && read(ws).dev === dev);
  }

  private list(ws: WebSocket, record: Stored): void {
    const devices = record.devices.map(({ dev, role, added, seen }) => {
      return { dev, role, added, seen, online: this.online(dev).length > 0 };
    });
    send(ws, { t: "ok", devices });
  }

  // Keeps fewer than MAX_UNSIGNED sockets that have not signed in, dropping the oldest. Refusing the newcomer
  // instead would let anyone who knows the account id hold every place and keep its own devices out.
  private makeRoom(): void {
    const waiting = this.ctx
      .getWebSockets()
      .filter((ws) => isOpen(ws) && read(ws).dev === null)
      .sort((a, b) => read(a).at - read(b).at);
    let left = waiting.length;
    for (const ws of waiting) {
      if (left < MAX_UNSIGNED && Date.now() - read(ws).at <= UNSIGNED_MS) break;
      shut(ws, CLOSE.expired);
      left -= 1;
    }
  }

  // Everything goes: sockets, record and alarm. No soft delete.
  private async wipe(): Promise<void> {
    for (const ws of this.ctx.getWebSockets()) shut(ws, CLOSE.removed);
    await this.ctx.storage.deleteAlarm();
    await this.ctx.storage.deleteAll();
  }
}
