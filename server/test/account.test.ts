import { runDurableObjectAlarm, runInDurableObject } from "cloudflare:test";
import { env } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import worker, { limitKey } from "../src/index";

const HOST = "signal.test";

type Frame = { t: string; code?: string; dev?: string; nonce?: string; [key: string]: unknown };
type Device = { dev: string; pk: string; key: CryptoKey };

const b64 = (bytes: ArrayBuffer | Uint8Array) =>
  btoa(String.fromCharCode(...new Uint8Array(bytes)))
    .replaceAll("+", "-")
    .replaceAll("/", "_")
    .replaceAll("=", "");

const hex = () => crypto.randomUUID().replaceAll("-", "");

// Each connection from its own address, so the per-address limit stays out of the way.
let address = 0;
const nextAddress = () => `10.0.${Math.floor(++address / 250)}.${address % 250}`;

function request(path: string, headers: Record<string, string> = {}) {
  const all = { Upgrade: "websocket", "CF-Connecting-IP": nextAddress(), ...headers };
  return worker.fetch(new Request(`https://${HOST}${path}`, { headers: all }), env);
}

async function connect(account: string) {
  const response = await request(`/v1/a/${account}`);
  const ws = response.webSocket;
  if (!ws) throw new Error(`no socket: ${response.status}`);
  const queue: (Frame | number)[] = [];
  let wake = () => {};
  ws.addEventListener("message", (event) => {
    queue.push(JSON.parse(String(event.data)));
    wake();
  });
  ws.addEventListener("close", (event) => {
    queue.push(event.code);
    wake();
  });
  ws.accept();
  // The next frame, or the close code.
  const next = async (): Promise<Frame | number> => {
    for (;;) {
      const item = queue.shift();
      if (item !== undefined) return item;
      await new Promise<void>((resolve) => {
        wake = resolve;
      });
    }
  };
  const hello = await next();
  if (typeof hello === "number" || hello.nonce === undefined) throw new Error("no hello");
  return {
    nonce: hello.nonce,
    next,
    send: (message: object | string) => ws.send(typeof message === "string" ? message : JSON.stringify(message)),
  };
}

type Client = Awaited<ReturnType<typeof connect>>;

async function device(): Promise<Device> {
  const pair = await crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, false, ["sign", "verify"]);
  if (!("privateKey" in pair)) throw new Error("no key pair");
  const raw = await crypto.subtle.exportKey("raw", pair.publicKey);
  if (!(raw instanceof ArrayBuffer)) throw new Error("no raw key");
  return { dev: hex(), pk: b64(raw), key: pair.privateKey };
}

async function sign(who: Device, parts: string[]) {
  const data = new TextEncoder().encode(parts.join("\n"));
  return b64(await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, who.key, data));
}

async function signIn(client: Client, t: "create" | "auth", account: string, who: Device) {
  const parts = [`edgepad-${t}-v1`, HOST, account, who.dev, client.nonce];
  if (t === "create") parts.push(who.pk);
  const sig = await sign(who, parts);
  client.send({ t, v: 1, dev: who.dev, ...(t === "create" ? { pk: who.pk } : {}), sig });
  return client.next();
}

// A new account with its laptop signed in.
async function account() {
  const id = hex();
  const laptop = await device();
  const client = await connect(id);
  expect(await signIn(client, "create", id, laptop)).toMatchObject({ t: "ok" });
  return { id, laptop, client };
}

async function addPhone(home: Awaited<ReturnType<typeof account>>) {
  const phone = await device();
  home.client.send({ t: "add", dev: phone.dev, pk: phone.pk });
  expect(await home.client.next()).toMatchObject({ t: "ok" });
  const client = await connect(home.id);
  expect(await signIn(client, "auth", home.id, phone)).toMatchObject({ t: "ok" });
  return { phone, client };
}

const stub = (id: string) => env.ACCOUNT.get(env.ACCOUNT.idFromName(id));

const stored = (id: string) =>
  runInDurableObject(stub(id), async (_, state) => ({
    keys: [...state.storage.kv.list()].length,
    alarm: await state.storage.getAlarm(),
  }));

const DENIED = { t: "err", code: "denied" };

describe("worker", () => {
  it("answers health and nothing else", async () => {
    const health = await worker.fetch(new Request(`https://${HOST}/v1/health`), env);
    expect(await health.json()).toEqual({ data: { ok: true } });
    expect((await request("/v1/a/abc")).status).toBe(404);
    expect((await request(`/v1/a/${hex()}`, { Upgrade: "h2c" })).status).toBe(404);
  });

  it("refuses a browser", async () => {
    expect((await request(`/v1/a/${hex()}`, { Origin: "https://example.com" })).status).toBe(403);
  });

  it("limits one address", async () => {
    let status = 101;
    for (let i = 0; i < 40 && status !== 429; i++) {
      status = (await request(`/v1/a/${hex()}`, { "CF-Connecting-IP": "203.0.113.9" })).status;
    }
    expect(status).toBe(429);
  });

  it("counts an IPv6 /64 as one address", () => {
    expect(limitKey("192.0.2.1")).toBe("192.0.2.1");
    expect(limitKey("2001:db8:1:2:3:4:5:6")).toBe("2001:db8:1:2");
    expect(limitKey("2001:db8:1:2::9")).toBe("2001:db8:1:2");
    expect(limitKey("2001:db8::1")).toBe("2001:db8:0:0");
    expect(limitKey("::1")).toBe("0:0:0:0");
  });
});

describe("sign-in", () => {
  it("creates once", async () => {
    const home = await account();
    const second = await connect(home.id);
    expect(await signIn(second, "create", home.id, await device())).toEqual(DENIED);
    expect(await second.next()).toBe(4401);
  });

  it("lets the laptop back in and replaces its old socket", async () => {
    const home = await account();
    const second = await connect(home.id);
    expect(await signIn(second, "auth", home.id, home.laptop)).toMatchObject({ t: "ok" });
    expect(await home.client.next()).toBe(4001);
  });

  it("answers a wrong key, an unknown device and an unknown account alike", async () => {
    const home = await account();
    const other = await device();
    const attempts: [string, Device][] = [
      [home.id, { ...home.laptop, key: other.key }],
      [home.id, other],
      [hex(), other],
    ];
    for (const [id, who] of attempts) {
      const client = await connect(id);
      expect(await signIn(client, "auth", id, who)).toEqual(DENIED);
      expect(await client.next()).toBe(4401);
    }
  });

  it("refuses a signature made for another socket", async () => {
    const home = await account();
    const first = await connect(home.id);
    const parts = ["edgepad-auth-v1", HOST, home.id, home.laptop.dev, first.nonce];
    const sig = await sign(home.laptop, parts);
    const second = await connect(home.id);
    second.send({ t: "auth", v: 1, dev: home.laptop.dev, sig });
    expect(await second.next()).toEqual(DENIED);
  });

  it("refuses an expired nonce", async () => {
    const id = hex();
    const client = await connect(id);
    await runInDurableObject(stub(id), (_, state) => {
      for (const ws of state.getWebSockets()) {
        const socket = ws.deserializeAttachment();
        ws.serializeAttachment({ ...socket, at: socket.at - 31_000 });
      }
    });
    const laptop = await device();
    expect(await signIn(client, "create", id, laptop)).toBe(4408);
  });

  it("allows one sign-in for each socket", async () => {
    const home = await account();
    expect(await signIn(home.client, "auth", home.id, home.laptop)).toBe(4400);
  });

  it("tells another version to update", async () => {
    const client = await connect(hex());
    client.send({ t: "auth", v: 2, dev: hex(), sig: "x" });
    expect(await client.next()).toEqual({ t: "err", code: "update" });
    expect(await client.next()).toBe(4400);
  });

  it("stores nothing for a probe", async () => {
    const id = hex();
    const client = await connect(id);
    expect(await signIn(client, "auth", id, await device())).toEqual(DENIED);
    expect(await stored(id)).toEqual({ keys: 0, alarm: null });
  });

  it("keeps a place for the real device when unsigned sockets pile up", async () => {
    const home = await account();
    const squatters = [];
    for (let i = 0; i < 4; i++) squatters.push(await connect(home.id));
    const real = await connect(home.id);
    expect(await squatters[0]?.next()).toBe(4408);
    expect(await signIn(real, "auth", home.id, home.laptop)).toMatchObject({ t: "ok" });
  });
});

describe("members", () => {
  it("passes messages between laptop and phone only", async () => {
    const home = await account();
    const first = await addPhone(home);
    const second = await addPhone(home);
    const sid = hex();
    first.client.send({ t: "msg", to: home.laptop.dev, sid, body: "abc" });
    expect(await home.client.next()).toEqual({ t: "msg", from: first.phone.dev, sid, body: "abc" });
    home.client.send({ t: "msg", to: first.phone.dev, sid, body: "def" });
    expect(await first.client.next()).toEqual({ t: "msg", from: home.laptop.dev, sid, body: "def" });
    first.client.send({ t: "msg", to: second.phone.dev, sid, body: "abc" });
    expect(await first.client.next()).toEqual(DENIED);
  });

  it("says when the other side is offline", async () => {
    const home = await account();
    const phone = await device();
    home.client.send({ t: "add", dev: phone.dev, pk: phone.pk });
    await home.client.next();
    home.client.send({ t: "msg", to: phone.dev, sid: hex(), body: "abc" });
    expect(await home.client.next()).toEqual({ t: "err", code: "offline" });
  });

  it("lets only the laptop add", async () => {
    const home = await account();
    const { client } = await addPhone(home);
    const extra = await device();
    client.send({ t: "add", dev: extra.dev, pk: extra.pk });
    expect(await client.next()).toEqual(DENIED);
  });

  it("never changes a listed key and refuses a point that is not on the curve", async () => {
    const home = await account();
    const { phone } = await addPhone(home);
    const other = await device();
    home.client.send({ t: "add", dev: phone.dev, pk: other.pk });
    expect(await home.client.next()).toEqual({ t: "err", code: "bad" });
    home.client.send({ t: "add", dev: other.dev, pk: "A".repeat(87) });
    expect(await home.client.next()).toEqual({ t: "err", code: "bad" });
  });

  it("holds six phones", async () => {
    const home = await account();
    for (let i = 0; i < 6; i++) {
      const phone = await device();
      home.client.send({ t: "add", dev: phone.dev, pk: phone.pk });
      expect(await home.client.next()).toMatchObject({ t: "ok" });
    }
    const seventh = await device();
    home.client.send({ t: "add", dev: seventh.dev, pk: seventh.pk });
    expect(await home.client.next()).toEqual({ t: "err", code: "full" });
  });

  it("shuts a removed phone out", async () => {
    const home = await account();
    const { phone, client } = await addPhone(home);
    home.client.send({ t: "remove", dev: phone.dev });
    expect(await home.client.next()).toEqual({ t: "removed", dev: phone.dev });
    expect(await client.next()).toEqual({ t: "removed", dev: phone.dev });
    expect(await client.next()).toBe(4410);
    const again = await connect(home.id);
    expect(await signIn(again, "auth", home.id, phone)).toEqual(DENIED);
  });

  it("deletes the account when a phone removes the laptop", async () => {
    const home = await account();
    const { client } = await addPhone(home);
    client.send({ t: "remove", dev: home.laptop.dev });
    expect(await client.next()).toEqual({ t: "removed", dev: home.laptop.dev });
    expect(await client.next()).toBe(4410);
    expect(await stored(home.id)).toEqual({ keys: 0, alarm: null });
  });

  it("wipes on the alarm", async () => {
    const home = await account();
    expect((await stored(home.id)).alarm).not.toBeNull();
    expect(await runDurableObjectAlarm(stub(home.id))).toBe(true);
    expect(await home.client.next()).toBe(4410);
    expect(await stored(home.id)).toEqual({ keys: 0, alarm: null });
  });
});

describe("limits", () => {
  it("closes on an oversize frame", async () => {
    const client = await connect(hex());
    client.send("a".repeat(16_385));
    expect(await client.next()).toBe(4400);
  });

  it("closes on an unknown field or type", async () => {
    for (const message of [{ t: "remove", dev: hex(), extra: 1 }, { t: "nope" }]) {
      const home = await account();
      home.client.send(message);
      expect(await home.client.next()).toBe(4400);
    }
  });

  it("answers a ping", async () => {
    const home = await account();
    home.client.send('{"t":"ping"}');
    expect(await home.client.next()).toEqual({ t: "pong" });
  });

  it("closes on the third message over the bucket", async () => {
    const home = await account();
    const message = { t: "remove", dev: hex() };
    // The create above spent one of 20.
    for (let i = 0; i < 22; i++) home.client.send(message);
    for (let i = 0; i < 19; i++) expect(await home.client.next()).toEqual(DENIED);
    for (let i = 0; i < 3; i++) expect(await home.client.next()).toEqual({ t: "err", code: "rate" });
    expect(await home.client.next()).toBe(4429);
  });
});
