import test from "node:test";
import assert from "node:assert/strict";
import { SocialStore } from "../src/social.js";
import { PhoneCalls, iceServers, RING_MS, STALE_MS } from "../src/phone.js";

const A = "11111111-1111-1111-1111-111111111111";
const B = "22222222-2222-2222-2222-222222222222";
const C = "33333333-3333-3333-3333-333333333333";

class MemoryStorage {
  values = new Map();
  async get(key) { return this.values.get(key); }
  async put(key, value) { this.values.set(key, structuredClone(value)); }
  async delete(key) { return this.values.delete(key); }
}

async function setup({ phones = [A, B, C] } = {}) {
  let now = 1_000_000;
  const storage = new MemoryStorage();
  const store = new SocialStore(storage, { now: () => now });
  for (const [uuid, name] of [[A, "Ann"], [B, "Ben"], [C, "Cat"]]) await storage.put(`u:${uuid}`, { uuid, name, lastSeen: now });
  await storage.put(`f:${A}`, [B]);
  await storage.put(`f:${B}`, [A]);
  const pushed = [];
  const phone = new PhoneCalls(store, {
    push: (uuid, payload) => pushed.push([uuid, payload]),
    hasPhone: (uuid) => phones.includes(uuid),
    ice: async () => [{ urls: ["stun:example"] }],
    now: () => now
  });
  const as = (uuid) => ({ uuid, name: { [A]: "Ann", [B]: "Ben", [C]: "Cat" }[uuid] });
  return { phone, store, pushed, as, tick: (ms) => { now += ms; } };
}

test("a call rings a friend, is answered, passes signals and ends", async () => {
  const { phone, pushed, as } = await setup();
  const started = await phone.handle("/phone/call/start", as(A), { uuid: B, video: true });
  assert.equal(started.ok, true);
  assert.deepEqual(pushed.at(-1), [B, { type: "call.incoming", callId: started.callId, from: { uuid: A, name: "Ann" }, video: true }]);
  const early = await phone.handle("/phone/call/signal", as(A), { callId: started.callId, data: { type: "offer" } });
  assert.equal(early.ok, false, "nothing is relayed before the call is answered");

  const answered = await phone.handle("/phone/call/accept", as(B), { callId: started.callId });
  assert.equal(answered.ok, true);
  assert.equal(pushed.at(-1)[0], A);
  assert.equal(pushed.at(-1)[1].type, "call.accepted");

  await phone.handle("/phone/call/signal", as(A), { callId: started.callId, data: { type: "offer", sdp: "x" } });
  assert.deepEqual(pushed.at(-1), [B, { type: "call.signal", callId: started.callId, data: { type: "offer", sdp: "x" }, n: 1 }]);

  await phone.handle("/phone/call/end", as(B), { callId: started.callId });
  assert.deepEqual(pushed.at(-1), [A, { type: "call.ended", callId: started.callId, reason: "hangup" }]);
  assert.equal((await phone.handle("/phone/call/start", as(A), { uuid: B })).ok, true, "both are free again");
});

test("strangers and games without the phone cannot be rung", async () => {
  const stranger = await setup();
  assert.equal((await stranger.phone.handle("/phone/call/start", stranger.as(A), { uuid: C })).code, "not_friends");
  const closed = await setup({ phones: [A] });
  assert.equal((await closed.phone.handle("/phone/call/start", closed.as(A), { uuid: B })).code, "offline");
});

test("someone outside the call cannot touch it", async () => {
  const { phone, pushed, as } = await setup();
  const { callId } = await phone.handle("/phone/call/start", as(A), { uuid: B });
  await phone.handle("/phone/call/accept", as(B), { callId });
  const before = pushed.length;
  assert.equal((await phone.handle("/phone/call/signal", as(C), { callId, data: {} })).ok, false);
  await phone.handle("/phone/call/end", as(C), { callId });
  assert.equal(pushed.length, before);
});

test("the caller giving up reads as cancelled, the callee refusing as declined", async () => {
  const { phone, pushed, as } = await setup();
  await phone.handle("/phone/call/start", as(A), { uuid: B });
  await phone.handle("/phone/call/end", as(A), {});
  assert.equal(pushed.at(-1)[1].reason, "cancelled");
  const { callId } = await phone.handle("/phone/call/start", as(A), { uuid: B });
  await phone.handle("/phone/call/decline", as(B), { callId });
  assert.equal(pushed.at(-1)[1].reason, "declined");
});

test("an abandoned call stops counting as busy", async () => {
  const { phone, as, tick } = await setup();
  await phone.handle("/phone/call/start", as(A), { uuid: B });
  tick(RING_MS + 6_000);
  const second = await phone.handle("/phone/call/start", as(A), { uuid: B });
  assert.equal(second.ok, true);
  await phone.handle("/phone/call/accept", as(B), { callId: second.callId });
  tick(STALE_MS - 1_000);
  await phone.handle("/phone/call/ping", as(A), { callId: second.callId });
  tick(STALE_MS - 1_000);
  assert.equal((await phone.handle("/phone/call/start", as(A), { uuid: B })).code, "busy", "a ping keeps it alive");
  tick(STALE_MS);
  assert.equal((await phone.handle("/phone/call/start", as(A), { uuid: B })).ok, true);
});

test("the conversation list holds the newest text with each friend", async () => {
  const { phone, store, as } = await setup();
  await store.sendMessage(as(B), A, "hi");
  await store.sendMessage(as(B), A, "there");
  const recent = await phone.handle("/phone/recent", as(A), {});
  assert.deepEqual(recent.conversations.map((c) => [c.uuid, c.last.text]), [[B, "there"]]);
});

test("relay credentials are only asked for when a key is configured", async () => {
  let asked = 0;
  const plain = await iceServers({}, async () => { asked++; });
  assert.equal(asked, 0);
  assert.match(plain[0].urls[0], /^stun:/);
  const relayed = await iceServers({ TURN_KEY_ID: "k", TURN_KEY_API_TOKEN: "t" },
    async () => ({ ok: true, json: async () => ({ iceServers: [{ urls: ["turn:x"], username: "u", credential: "c" }] }) }));
  assert.equal(relayed[0].urls[0], "turn:x");
  const failed = await iceServers({ TURN_KEY_ID: "k", TURN_KEY_API_TOKEN: "t" }, async () => { throw new Error("down"); });
  assert.match(failed[0].urls[0], /^stun:/);
});

test("a game that missed events on the socket picks them up with its ping", async () => {
  const { phone, as, tick } = await setup();
  const { callId } = await phone.handle("/phone/call/start", as(A), { uuid: B, video: true });
  const ringing = await phone.handle("/phone/call/ping", as(B), {});
  assert.deepEqual(ringing.incoming, { from: { uuid: A, name: "Ann" }, video: true });
  assert.equal(ringing.callId, callId);

  await phone.handle("/phone/call/accept", as(B), { callId });
  const caller = await phone.handle("/phone/call/ping", as(A), { callId, waiting: true });
  assert.equal(caller.accepted, true);
  assert.ok(caller.ice.length, "a caller that missed the answer still gets the relay list");

  await phone.handle("/phone/call/signal", as(A), { callId, data: { type: "offer", sdp: "x" } });
  await phone.handle("/phone/call/signal", as(A), { callId, data: { candidate: "c" } });
  const first = await phone.handle("/phone/call/ping", as(B), { callId });
  assert.deepEqual(first.signals.map((s) => s.n), [1, 2]);
  const second = await phone.handle("/phone/call/ping", as(B), { callId, after: 2 });
  assert.deepEqual(second.signals, [], "confirmed signals are dropped");
  assert.deepEqual((await phone.handle("/phone/call/ping", as(A), { callId })).signals, []);

  await phone.handle("/phone/call/end", as(A), { callId });
  assert.equal((await phone.handle("/phone/call/ping", as(B), { callId })).code, "gone");
  });

test("polling while ringing does not keep an unanswered call alive", async () => {
  const { phone, as, tick } = await setup();
  const { callId } = await phone.handle("/phone/call/start", as(A), { uuid: B });
  tick(RING_MS);
  await phone.handle("/phone/call/ping", as(B), { callId });
  tick(10_000);
  assert.equal((await phone.handle("/phone/call/ping", as(B), { callId })).code, "gone");
});

test("friends are told which hand holds the phone", async () => {
  const { phone, as, pushed } = await setup();
  await phone.handle("/phone/state", as(A), { state: "hold", hand: "left" });
  assert.deepEqual(pushed.at(-1), [B, { type: "phone.state", uuid: A, state: "hold", hand: "left" }]);
  await phone.handle("/phone/state", as(A), { state: "hold", hand: "nose" });
  assert.deepEqual(pushed.at(-1), [B, { type: "phone.state", uuid: A, state: "hold" }]);
});
