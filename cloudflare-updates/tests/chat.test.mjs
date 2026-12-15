import test from "node:test";
import assert from "node:assert/strict";
import { SocialStore, DELETED_PLACEHOLDER } from "../src/social.js";
import { getMedia, listReports, putMedia, readReport, reportKeys, reportMedia, MAX_MEDIA_BYTES, MAX_MEDIA_PER_CHAT } from "../src/chat.js";
import { PhoneCalls } from "../src/phone.js";

const A = "11111111-1111-1111-1111-111111111111";
const B = "22222222-2222-2222-2222-222222222222";
const C = "33333333-3333-3333-3333-333333333333";

class MemoryStorage {
  values = new Map();
  async get(key) { return structuredClone(this.values.get(key)); }
  async put(key, value) { this.values.set(key, structuredClone(value)); }
  async delete(key) { return this.values.delete(key); }
}

async function setup() {
  let now = 1_000_000;
  const storage = new MemoryStorage();
  const store = new SocialStore(storage, { now: () => now });
  for (const [uuid, name] of [[A, "Ann"], [B, "Ben"], [C, "Cat"]]) await storage.put(`u:${uuid}`, { uuid, name, lastSeen: now });
  await storage.put(`f:${A}`, [B]);
  await storage.put(`f:${B}`, [A]);
  const as = (uuid) => ({ uuid, name: { [A]: "Ann", [B]: "Ben", [C]: "Cat" }[uuid] });
  return { store, storage, as, tick: (ms) => { now += ms; } };
}

const sealed = (name) => JSON.stringify({ v: 1, iv: name, c: name });
const photo = Buffer.from("not really a picture").toString("base64");

test("a message can be edited by its sender only, and says so", async () => {
  const { store, as, tick } = await setup();
  const { sent } = await store.sendMessage(as(A), B, "helo");
  tick(1000);
  assert.equal((await store.editMessage(as(B), A, sent.id, "hacked")).ok, false);
  const edited = await store.editMessage(as(A), B, sent.id, "hello");
  assert.equal(edited.sent.text, "hello");
  assert.ok(edited.sent.editedAt > sent.at);
  assert.equal(edited.sent.old, undefined, "earlier versions are not handed out");
  const [seen] = (await store.history(as(B), A)).messages;
  assert.equal(seen.text, "hello");
  assert.equal(seen.old, undefined);
});

test("an encrypted message cannot be edited into a readable one", async () => {
  const { store, as } = await setup();
  const { sent } = await store.sendMessage(as(A), B, "", sealed("one"));
  assert.equal((await store.editMessage(as(A), B, sent.id, "plain")).ok, false);
  assert.equal((await store.editMessage(as(A), B, sent.id, "", sealed("two"))).sent.e2e, sealed("two"));
});

test("a deleted message is gone for both players and not announced", async () => {
  const { store, storage, as } = await setup();
  const { sent } = await store.sendMessage(as(A), B, "", sealed("one"));
  assert.equal((await store.deleteMessage(as(B), A, sent.id)).ok, false);
  const result = await store.deleteMessage(as(A), B, sent.id);
  assert.equal(result.sent.text, DELETED_PLACEHOLDER);
  assert.equal(result.sent.deleted, true);
  const [seen] = (await store.history(as(B), A)).messages;
  assert.equal(seen.e2e, undefined);
  assert.equal(seen.gone, undefined);
  assert.deepEqual(await storage.get(`in:${B}`), []);
  assert.equal((await store.editMessage(as(A), B, sent.id, "", sealed("two"))).ok, false);
});

test("photos go only between friends, encrypted, and are tied to one message", async () => {
  const { store, as } = await setup();
  assert.equal((await putMedia(store, as(C), A, photo)).ok, false);
  assert.equal((await putMedia(store, as(A), B, "x".repeat(MAX_MEDIA_BYTES * 2))).ok, false);
  const { media } = await putMedia(store, as(A), B, photo);
  assert.equal((await store.sendMessage(as(A), B, "Photo", "", { extra: sealed("meta"), media })).ok, false, "never unencrypted");
  const first = await store.sendMessage(as(A), B, "", sealed("text"), { extra: sealed("meta"), media });
  assert.equal(first.ok, true);
  assert.equal(first.sent.extra, sealed("meta"));
  assert.equal(first.sent.media, undefined);
  assert.equal((await store.sendMessage(as(A), B, "", sealed("t2"), { extra: sealed("m2"), media })).ok, false, "one message each");
  assert.equal((await store.editMessage(as(A), B, first.sent.id, "", sealed("t3"))).ok, false, "attachments are not edited");
  assert.equal((await getMedia(store, as(B), A, media)).data, photo);
  assert.equal((await getMedia(store, as(C), A, media)).ok, false, "not theirs");
});

test("old media is dropped when a chat is full, unless a report holds it", async () => {
  const { store, as } = await setup();
  const ids = [];
  const send = async () => {
    const { media } = await putMedia(store, as(A), B, photo);
    await store.sendMessage(as(A), B, "", sealed(`t${ids.length}`), { extra: sealed("m"), media });
    ids.push(media);
  };
  await send();
  await store.report(as(B), A, "spam", []);
  for (let i = 0; i < MAX_MEDIA_PER_CHAT; i += 1) await send();
  assert.equal((await getMedia(store, as(B), A, ids[0])).ok, true, "held by the report");
  assert.equal((await getMedia(store, as(B), A, ids[1])).ok, false, "the oldest free one went");
  assert.equal((await getMedia(store, as(B), A, ids.at(-1))).ok, true);
});

test("a report keeps the whole chat, deleted and edited messages included, and only the reporter adds keys", async () => {
  const { store, as } = await setup();
  const first = (await store.sendMessage(as(A), B, "", sealed("a"))).sent;
  await store.editMessage(as(A), B, first.id, "", sealed("b"));
  const second = (await store.sendMessage(as(A), B, "", sealed("c"))).sent;
  await store.deleteMessage(as(A), B, second.id);
  const { media } = await putMedia(store, as(A), B, photo);
  await store.sendMessage(as(A), B, "", sealed("d"), { extra: sealed("e"), media });

  const report = await store.report(as(B), A, "bullying", []);
  assert.deepEqual(report.sealed.map((part) => JSON.parse(part.e2e).iv).sort(), ["a", "b", "c", "d", "e"]);
  assert.equal((await reportKeys(store, as(A), report.reportId, { a: "k" })).ok, false, "not their report");
  assert.equal((await reportKeys(store, as(B), report.reportId, { a: "k", b: "k" })).ok, true);
  assert.equal((await reportKeys(store, as(B), report.reportId, { a: "other" })).ok, false, "keys are set once");

  const [listed] = (await listReports(store)).reports;
  assert.equal(listed.hasKeys, true);
  assert.equal(listed.targetName, "Ann");
  assert.equal(listed.keys, undefined);
  const read = await readReport(store, report.reportId);
  assert.equal(read.messages.length, 3);
  assert.equal(read.messages[1].gone.e2e, sealed("c"));
  assert.equal(read.report.keys.a, "k");
  assert.equal((await reportMedia(store, report.reportId, media)).data, photo);
});

test("phone state reaches friends who have the phone, and nobody else", async () => {
  const { store, as } = await setup();
  const pushed = [];
  const phone = new PhoneCalls(store, {
    push: (uuid, payload) => pushed.push([uuid, payload]),
    hasPhone: (uuid) => uuid === B,
    isTester: async () => true,
    ice: async () => []
  });
  await phone.handle("/phone/state", as(A), { state: "hold" });
  assert.deepEqual(pushed, [[B, { type: "phone.state", uuid: A, state: "hold" }]]);
  await phone.handle("/phone/state", as(C), { state: "ring" });
  assert.equal(pushed.length, 1, "no friends, nobody told");
  await phone.handle("/phone/state", as(A), { state: "<b>" });
  assert.equal(pushed.at(-1)[1].state, "");
});
