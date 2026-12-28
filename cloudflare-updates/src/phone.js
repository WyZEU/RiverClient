/*
  Global Phone: calls between River friends.

  Texts are the ordinary friend DMs, so the only new things here are the conversation list
  and the call handshake. Calls go straight between the two games (WebRTC); this only
  passes the offer, answer and addresses across and remembers who is in a call.
*/
export const RING_MS = 45_000;
/* A call nobody has touched for this long belongs to a game that closed or crashed. */
export const STALE_MS = 75_000;
const MAX_SIGNAL_BYTES = 32_000;
/* Signals are also held until the other game confirms them, within these limits. */
const MAX_HELD = 64;
const MAX_HELD_BYTES = 96_000;

const callKey = (id) => `call:${id}`;
const ofKey = (uuid) => `callof:${uuid}`;

export class PhoneCalls {
  constructor(store, { push, hasPhone, ice, now = () => Date.now() }) {
    this.store = store;
    this.push = push;
    this.hasPhone = hasPhone;
    this.ice = ice;
    this.now = now;
  }

  async handle(route, session, body) {
    switch (route) {
      case "/phone/access": return { ok: true, ice: await this.ice() };
      case "/phone/recent": return this.recent(session);
      case "/phone/state": return this.state(session, body);
      case "/phone/call/start": return this.start(session, body);
      case "/phone/call/accept": return this.accept(session, body);
      case "/phone/call/decline": return this.finish(session, body, "declined");
      case "/phone/call/end": return this.finish(session, body, "hangup");
      case "/phone/call/signal": return this.signal(session, body);
      case "/phone/call/media": return this.media(session, body);
      case "/phone/call/ping": return this.ping(session, body);
      default: return { ok: false, code: "not_found", message: "Unknown phone route." };
    }
  }

  /** The newest message with each friend, so the Messages screen is filled on sign-in. */
  async recent(session) {
    const { friends = [] } = await this.store.friendList(session);
    const conversations = [];
    for (const friend of friends.slice(0, 100)) {
      const [last] = (await this.store.history(session, friend.uuid, 1)).messages || [];
      if (last) conversations.push({ uuid: friend.uuid, last });
    }
    conversations.sort((a, b) => b.last.at - a.last.at);
    return { ok: true, conversations };
  }

  /** Tells friends this player is holding their phone, or that it is ringing. */
  async state(session, body) {
    const state = ["hold", "ring"].includes(body.state) ? body.state : "";
    const hand = ["left", "right"].includes(body.hand) ? { hand: body.hand } : {};
    for (const friend of await this.store.friendsOf(session.uuid)) {
      if (this.hasPhone(friend)) this.push(friend, { type: "phone.state", uuid: session.uuid, state, ...hand });
    }
    return { ok: true };
  }

  async current(uuid) {
    const id = await this.store.storage.get(ofKey(uuid));
    if (!id) return null;
    const call = await this.store.storage.get(callKey(id));
    if (!call) { await this.store.storage.delete(ofKey(uuid)); return null; }
    const limit = call.accepted ? STALE_MS : RING_MS + 5_000;
    if (this.now() - call.seenAt > limit) {
      await this.drop(call);
      this.push(call.caller, { type: "call.ended", callId: call.id, reason: "gone" });
      this.push(call.callee, { type: "call.ended", callId: call.id, reason: "gone" });
      return null;
    }
    return call;
  }

  async drop(call) {
    await this.store.storage.delete(callKey(call.id));
    await this.store.storage.delete(ofKey(call.caller));
    await this.store.storage.delete(ofKey(call.callee));
  }

  async start(session, body) {
    const to = String(body.uuid || "").toLowerCase();
    const { friends = [] } = await this.store.friendList(session);
    const friend = friends.find((entry) => entry.uuid === to);
    if (!friend) return { ok: false, code: "not_friends", message: "You can only call your River friends." };
    if (await this.current(session.uuid)) return { ok: false, code: "busy", message: "You are already in a call." };
    if (!this.hasPhone(to)) return { ok: false, code: "offline", message: `${friend.name} is not online.` };
    if (await this.current(to)) return { ok: false, code: "busy", message: `${friend.name} is on another call.` };

    const call = { id: crypto.randomUUID(), caller: session.uuid, callerName: session.name, callee: to, video: body.video === true, accepted: false, createdAt: this.now(), seenAt: this.now() };
    await this.store.storage.put(callKey(call.id), call);
    await this.store.storage.put(ofKey(call.caller), call.id);
    await this.store.storage.put(ofKey(call.callee), call.id);
    this.push(to, { type: "call.incoming", callId: call.id, from: { uuid: session.uuid, name: session.name }, video: call.video });
    return { ok: true, callId: call.id };
  }

  /** The call named in the body, only if this player is in it. */
  async mine(session, body) {
    const call = await this.current(session.uuid);
    if (!call) return null;
    return !body.callId || body.callId === call.id ? call : null;
  }

  other(call, uuid) {
    return call.caller === uuid ? call.callee : call.caller;
  }

  async accept(session, body) {
    const call = await this.mine(session, body);
    if (!call || call.callee !== session.uuid || call.accepted) return { ok: false, code: "gone", message: "This call has ended." };
    call.accepted = true;
    call.seenAt = this.now();
    await this.store.storage.put(callKey(call.id), call);
    const ice = await this.ice();
    this.push(call.caller, { type: "call.accepted", callId: call.id, ice });
    return { ok: true, ice };
  }

  async finish(session, body, reason) {
    const call = await this.mine(session, body);
    if (!call) return { ok: true };
    await this.drop(call);
    let why = reason;
    if (!call.accepted) why = session.uuid === call.callee ? "declined" : (body.reason === "no_answer" ? "no_answer" : "cancelled");
    this.push(this.other(call, session.uuid), { type: "call.ended", callId: call.id, reason: why });
    return { ok: true };
  }

  async signal(session, body) {
    const call = await this.mine(session, body);
    if (!call || !call.accepted) return { ok: false, code: "gone", message: "This call has ended." };
    if (!body.data || typeof body.data !== "object" || JSON.stringify(body.data).length > MAX_SIGNAL_BYTES) {
      return { ok: false, code: "bad_request", message: "Invalid call signal." };
    }
    const to = this.other(call, session.uuid);
    call.sent = call.sent || {};
    const n = (call.sent[to] || 0) + 1;
    call.sent[to] = n;
    const held = [...(call.held || []), { to, n, data: body.data }].slice(-MAX_HELD);
    while (held.length > 1 && JSON.stringify(held).length > MAX_HELD_BYTES) held.shift();
    call.held = held;
    await this.store.storage.put(callKey(call.id), call);
    this.push(to, { type: "call.signal", callId: call.id, data: body.data, n });
    return { ok: true };
  }

  async media(session, body) {
    const call = await this.mine(session, body);
    if (!call) return { ok: true };
    this.push(this.other(call, session.uuid), {
      type: "call.media", callId: call.id, mic: body.mic === true, cam: body.cam === true, source: String(body.source || "").slice(0, 16)
    });
    return { ok: true };
  }

  async ping(session, body) {
    const call = await this.mine(session, body);
    if (!call) return { ok: false, code: "gone", message: "This call has ended." };
    /*
      Events only travel down the live socket, so one sent while a game was reconnecting
      is gone. The ping is where that game picks it up again.
    */
    // Only an answered call is kept alive by pings; ringing still ends on its own clock.
    if (call.accepted) call.seenAt = this.now();
    const after = Number(body.after) || 0;
    if (call.held) call.held = call.held.filter((held) => held.to !== session.uuid || held.n > after);
    await this.store.storage.put(callKey(call.id), call);
    const reply = {
      ok: true, callId: call.id, accepted: call.accepted,
      signals: (call.held || []).filter((held) => held.to === session.uuid).map(({ n, data }) => ({ n, data }))
    };
    if (!call.accepted && call.callee === session.uuid) {
      reply.incoming = { from: { uuid: call.caller, name: call.callerName }, video: call.video };
    }
    if (body.waiting === true && call.accepted && call.caller === session.uuid) reply.ice = await this.ice();
    return reply;
  }
}

/*
  STUN only finds a direct route. Some networks need a relay: with TURN_KEY_ID and
  TURN_KEY_API_TOKEN set (Cloudflare Realtime TURN), each call gets short-lived relay
  credentials as well.
*/
export async function iceServers(env, fetcher = fetch) {
  const stun = [{ urls: ["stun:stun.cloudflare.com:3478", "stun:stun.l.google.com:19302"] }];
  if (!env.TURN_KEY_ID || !env.TURN_KEY_API_TOKEN) return stun;
  try {
    const response = await fetcher(`https://rtc.live.cloudflare.com/v1/turn/keys/${env.TURN_KEY_ID}/credentials/generate-ice-servers`, {
      method: "POST",
      headers: { Authorization: `Bearer ${env.TURN_KEY_API_TOKEN}`, "Content-Type": "application/json" },
      body: JSON.stringify({ ttl: 6 * 3600 })
    });
    const payload = response.ok ? await response.json() : null;
    const list = Array.isArray(payload?.iceServers) ? payload.iceServers : [payload?.iceServers].filter(Boolean);
    return list.length ? list : stun;
  } catch {
    return stun;
  }
}
