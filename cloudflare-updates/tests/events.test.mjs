import test from "node:test";
import assert from "node:assert/strict";
import { HALLOWEEN_EVENT, MAX_HEARTBEAT_GAP_MS, NEW_YEAR_EVENT, advanceEventPlay } from "../src/events.js";
import { Cosmetics, gatedCosmetics } from "../src/cosmetics.js";
import { SocialStore } from "../src/social.js";

class MemoryStorage {
  values = new Map();
  async get(key) { return this.values.get(key); }
  async put(key, value) { this.values.set(key, structuredClone(value)); }
  async delete(key) { this.values.delete(key); }
}

const START = Date.UTC(2026, 9, 20, 18, 0, 0);
const PLAYER = { uuid: "0c8205fb-037b-448e-a431-9c2c06301b0a", name: "Galaxysdc_Larp" };

test("play time counts heartbeat gaps, capped, and only while a world is open", () => {
  let { record } = advanceEventPlay(undefined, START, true);
  assert.equal(record.ms, 0);
  ({ record } = advanceEventPlay(record, START + 10_000, true));
  assert.equal(record.ms, 10_000);
  // The game was closed for an hour: only the capped gap counts.
  ({ record } = advanceEventPlay(record, START + 3_610_000, true));
  assert.equal(record.ms, 10_000 + MAX_HEARTBEAT_GAP_MS);
  // Heartbeats from the title screen count nothing and break the chain.
  ({ record } = advanceEventPlay(record, START + 3_620_000, false));
  assert.equal(record.last, 0);
  ({ record } = advanceEventPlay(record, START + 3_630_000, true));
  assert.equal(record.ms, 10_000 + MAX_HEARTBEAT_GAP_MS);
  // Nothing counts once the event is over.
  const late = advanceEventPlay({ ms: HALLOWEEN_EVENT.goalMs - 1, last: HALLOWEEN_EVENT.endsAt - 5_000 }, HALLOWEEN_EVENT.endsAt + 5_000, true);
  assert.equal(late.completed, false);
});

test("ten hours of heartbeats grant the Halloween cape once, and it stays", async () => {
  let clock = START;
  const grants = [];
  const store = new SocialStore(new MemoryStorage(), {
    now: () => clock,
    grantCosmetic: async (uuid, cosmetic) => { grants.push([uuid, cosmetic]); return true; }
  });
  let result;
  for (let beat = 0; beat <= HALLOWEEN_EVENT.goalMs / 10_000; beat++) {
    result = await store.heartbeat(PLAYER, { playing: true });
    clock += 10_000;
  }
  assert.equal(result.event.done, true);
  assert.deepEqual(grants, [[PLAYER.uuid, "halloween"]]);
  await store.heartbeat(PLAYER, { playing: true });
  assert.equal(grants.length, 1);
});

test("a failed grant is retried on the next heartbeat", async () => {
  let clock = START;
  let works = false;
  const store = new SocialStore(new MemoryStorage(), { now: () => clock, grantCosmetic: async () => works });
  await store.storage.put(`u:${PLAYER.uuid}`, { events: { [HALLOWEEN_EVENT.id]: { ms: HALLOWEEN_EVENT.goalMs - 5_000, last: clock } } });
  clock += 10_000;
  assert.equal((await store.heartbeat(PLAYER, { playing: true })).event.done, false);
  works = true;
  clock += 10_000;
  assert.equal((await store.heartbeat(PLAYER, { playing: true })).event.done, true);
});

test("the Halloween cape is only gated once the event is over, and a grant unlocks it", async () => {
  assert.equal(gatedCosmetics(START).has("halloween"), false);
  assert.equal(gatedCosmetics(HALLOWEEN_EVENT.endsAt).has("halloween"), true);
  assert.equal(gatedCosmetics(HALLOWEEN_EVENT.endsAt).has("axie"), true);

  const values = new Map();
  const cosmetics = new Cosmetics({ storage: { get: async (k) => values.get(k), put: async (k, v) => values.set(k, v) } });
  const grant = () => cosmetics.fetch(new Request("https://cosmetics/grant", { method: "POST", body: JSON.stringify({ uuid: PLAYER.uuid, cosmetic: "halloween" }) }));
  assert.equal((await (await grant()).json()).ok, true);
  await grant();
  assert.deepEqual(await cosmetics.ownedBy(PLAYER.uuid), ["halloween"]);
});

test("Christmas grants no playtime reward, even with old progress near completion", async () => {
  const clock = Date.UTC(2026, 11, 12, 18);
  const grants = [];
  const storage = new MemoryStorage();
  const store = new SocialStore(storage, {
    now: () => clock,
    grantCosmetic: async (uuid, cosmetic) => { grants.push(cosmetic); return true; }
  });
  const old = { ms: 36_000_000 - 5_000, last: clock - 10_000 };
  const halloween = { ms: HALLOWEEN_EVENT.goalMs, last: 0, done: true };
  const key = "u:" + PLAYER.uuid;
  await storage.put(key, { events: { [HALLOWEEN_EVENT.id]: halloween, christmas2026: old } });
  const result = await store.heartbeat(PLAYER, { playing: true });
  assert.equal(result.event.id, HALLOWEEN_EVENT.id);
  assert.equal(result.event.done, true);
  assert.deepEqual((await storage.get(key)).events.christmas2026, old);
  assert.deepEqual(grants, []);
});

test("the free Christmas window repeats from December 1 through January 2", () => {
  for (const year of [2026, 2027]) {
    const start = Date.UTC(year, 11, 1);
    const end = Date.UTC(year + 1, 0, 3);
    assert.equal(gatedCosmetics(start - 1).has("christmas"), true);
    assert.equal(gatedCosmetics(start).has("christmas"), false);
    assert.equal(gatedCosmetics(end - 1).has("christmas"), false);
    assert.equal(gatedCosmetics(end).has("christmas"), true);
  }
});

test("neither legacy Christmas ownership nor new grants bypass the window", async () => {
  const storage = new MemoryStorage();
  const cosmetics = new Cosmetics({ storage });
  const key = "own:" + PLAYER.uuid;
  await storage.put(key, ["christmas", "halloween"]);
  const post = async (path, body) => (await cosmetics.fetch(new Request("https://cosmetics/" + path, {
    method: "POST", body: JSON.stringify({ cosmetic: "christmas", ...body })
  }))).json();
  assert.equal((await post("grant", { uuid: PLAYER.uuid })).ok, false);
  assert.equal((await post("codes/create", { code: "XMAS" })).ok, false);
  assert.deepEqual((await post("entitled", { uuids: [PLAYER.uuid] })).allowed, []);
  assert.deepEqual(await cosmetics.wearable(PLAYER.uuid, Date.UTC(2027, 1, 1)), ["halloween"]);
  assert.deepEqual(await storage.get(key), ["christmas", "halloween"]);
});

test("being in a world on New Year's gives the New Year cape for good, once", async () => {
  let clock = Date.UTC(2026, 11, 29, 20, 0, 0);
  const grants = [];
  const store = new SocialStore(new MemoryStorage(), {
    now: () => clock,
    grantCosmetic: async (uuid, cosmetic) => { grants.push(cosmetic); return true; }
  });
  await store.heartbeat(PLAYER, { playing: true });
  assert.deepEqual(grants, [], "two days early");
  clock = Date.UTC(2026, 11, 31, 23, 59, 0);
  assert.equal((await store.heartbeat(PLAYER, { playing: false })).event.done, false, "the launcher or the title screen");
  const { event } = await store.heartbeat(PLAYER, { playing: true });
  assert.deepEqual([event.id, event.cosmetic, event.done], ["newyear2027", "newyear", true]);
  clock += 10_000;
  await store.heartbeat(PLAYER, { playing: true });
  assert.deepEqual(grants, ["newyear"]);
});

test("the New Year cape counts in every time zone and is over after that", async () => {
  const grantedAt = async (time) => {
    const grants = [];
    const store = new SocialStore(new MemoryStorage(), { now: () => time, grantCosmetic: async (_uuid, cosmetic) => { grants.push(cosmetic); return true; } });
    await store.heartbeat(PLAYER, { playing: true });
    return grants.length === 1;
  };
  const hour = 3_600_000;
  assert.equal(await grantedAt(Date.UTC(2026, 11, 31, 0, 1) - 14 * hour), true, "31 December begins, UTC+14");
  assert.equal(await grantedAt(Date.UTC(2027, 0, 1, 23, 59) + 12 * hour), true, "1 January ends, UTC-12");
  assert.equal(await grantedAt(Date.UTC(2027, 0, 3)), false);
});

test("nobody can wear the New Year cape without having shown up", async () => {
  for (const time of [Date.UTC(2026, 11, 20), NEW_YEAR_EVENT.startsAt + 1, NEW_YEAR_EVENT.endsAt + 1, Date.UTC(2027, 5, 1)]) assert.ok(gatedCosmetics(time).has("newyear"));
});
