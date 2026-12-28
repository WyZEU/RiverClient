import test from "node:test";
import assert from "node:assert/strict";
import { SocialStore, containsProfanity } from "../src/social.js";
import { Feed, HIDE_AT } from "../src/feed.js";

const A = "11111111-1111-1111-1111-111111111111";
const B = "22222222-2222-2222-2222-222222222222";
const C = "33333333-3333-3333-3333-333333333333";
const D = "44444444-4444-4444-4444-444444444444";
const JPEG = btoa(String.fromCharCode(0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4));
const ann = { uuid: A, name: "Ann" };
const ben = { uuid: B, name: "Ben" };
const cat = { uuid: C, name: "Cat" };
const dan = { uuid: D, name: "Dan" };

class MemoryStorage {
  values = new Map();
  async get(key) { return structuredClone(this.values.get(key)); }
  async put(key, value) { this.values.set(key, structuredClone(value)); }
  async delete(key) { return this.values.delete(key); }
}

// Ann and Ben are friends. Cat and Dan are strangers to both.
async function setup() {
  let now = 1_000_000;
  const storage = new MemoryStorage();
  const store = new SocialStore(storage, { now: () => now });
  await storage.put(`f:${A}`, [B]);
  await storage.put(`f:${B}`, [A]);
  const notices = [];
  const feed = new Feed(store, { isProfane: containsProfanity, notify: (text) => notices.push(text), now: () => ++now });
  const call = (route, who, body = {}) => feed.handle(route, who, body);
  const post = async (who, extra = {}) => (await call("/feed/post", who, { data: JPEG, caption: "hi", w: 16, h: 9, ...extra })).post;
  const ids = async (who, tab) => (await call("/feed/list", who, { tab })).posts.map((p) => p.id);
  return { feed, store, call, post, ids, notices };
}

test("friends see a post at once, strangers only after staff approve it", async () => {
  const { feed, post, ids, call, notices } = await setup();
  const made = await post(ann, { everyone: true });
  assert.equal(made.state, "waiting");
  assert.deepEqual(await ids(ben, "friends"), [made.id]);
  assert.deepEqual(await ids(ben, "everyone"), []);
  assert.deepEqual(await ids(cat, "everyone"), []);
  assert.equal((await call("/feed/image", cat, { id: made.id })).ok, false, "not even by id");
  assert.equal(notices.length, 1);
  assert.equal((await feed.queue()).waiting.length, 1);

  await feed.act({ action: "approve", id: made.id });
  assert.deepEqual(await ids(cat, "everyone"), [made.id]);
  assert.deepEqual(await ids(cat, "friends"), []);
  assert.equal((await call("/feed/image", cat, { id: made.id })).data, JPEG);
});

test("a friends-only post never reaches strangers, approved or not", async () => {
  const { feed, post, ids } = await setup();
  const made = await post(ann);
  await feed.act({ action: "approve", id: made.id });
  assert.deepEqual(await ids(cat, "everyone"), []);
  assert.deepEqual(await ids(cat, "friends"), []);
});

test("only friends can comment, and links and bad words are refused", async () => {
  const { feed, post, call } = await setup();
  const made = await post(ann, { everyone: true });
  await feed.act({ action: "approve", id: made.id });
  assert.equal((await call("/feed/comment", cat, { id: made.id, text: "nice" })).code, "not_friends");
  assert.equal((await call("/feed/comment", ben, { id: made.id, text: "add me discord.gg/x" })).ok, false);
  assert.equal((await call("/feed/comment", ben, { id: made.id, text: "shit" })).ok, false);
  assert.equal((await call("/feed/comment", ben, { id: made.id, text: "mail me a@b.com" })).ok, false);
  assert.equal((await call("/feed/comment", ben, { id: made.id, text: "base at 1200 64 -3000" })).ok, true);
  assert.equal((await call("/feed/post", ann, { data: JPEG, caption: "www.free.example" })).ok, false);
});

test("reports hide a post from the reporter at once and from all after enough of them", async () => {
  const { feed, post, ids, call } = await setup();
  const made = await post(ann, { everyone: true });
  await feed.act({ action: "approve", id: made.id });
  await call("/feed/report", cat, { id: made.id, reason: "rude" });
  assert.deepEqual(await ids(cat, "everyone"), []);
  assert.deepEqual(await ids(ben, "everyone"), [made.id]);
  await call("/feed/report", cat, { id: made.id, reason: "again" });
  assert.deepEqual(await ids(ben, "everyone"), [made.id], "one account counts once");
  assert.equal(HIDE_AT, 2);
  await call("/feed/report", dan, { id: made.id, reason: "rude" });
  assert.deepEqual(await ids(ben, "everyone"), []);
  assert.equal((await call("/feed/list", ann, { tab: "friends" })).posts[0].state, "hidden");

  // Deleting a reported post keeps it for staff.
  await call("/feed/delete", ann, { id: made.id });
  assert.deepEqual(await ids(ann, "friends"), []);
  assert.equal((await feed.queue()).reported.length, 1);
  assert.equal((await feed.staffImage(made.id)).ok, true);
});

test("a banned account cannot post or comment and its posts leave the feeds", async () => {
  const { feed, post, ids, call } = await setup();
  const made = await post(ann);
  await feed.act({ action: "ban", id: made.id });
  assert.deepEqual(await ids(ben, "friends"), []);
  assert.equal((await call("/feed/post", ann, { data: JPEG })).code, "banned");
  await feed.act({ action: "unban", uuid: A });
  assert.equal((await call("/feed/post", ann, { data: JPEG })).ok, true);
});

test("blocking hides posts both ways, and only owners delete", async () => {
  const { store, post, ids, call } = await setup();
  const made = await post(ann);
  assert.equal((await call("/feed/delete", ben, { id: made.id })).ok, false);
  await store.put(`bl:${B}`, [A]);
  assert.deepEqual(await ids(ben, "friends"), []);
});

test("only a photo of a sensible size is accepted", async () => {
  const { call } = await setup();
  assert.equal((await call("/feed/post", ann, { data: btoa("<html>") })).ok, false);
  assert.equal((await call("/feed/post", ann, { data: "A".repeat(600_000) })).ok, false);
  assert.equal((await call("/feed/post", ann, {})).ok, false);
});
