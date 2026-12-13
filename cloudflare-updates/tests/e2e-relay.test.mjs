import test from "node:test";
import assert from "node:assert/strict";
import { SocialStore, SEALED_PLACEHOLDER } from "../src/social.js";

const A = "a".repeat(32), B = "b".repeat(32), C = "c".repeat(32);
function store() {
  const map = new Map();
  const storage = { get: async (k) => structuredClone(map.get(k)), put: async (k, v) => void map.set(k, structuredClone(v)), delete: async (k) => void map.delete(k) };
  map.set(`f:${A}`, [B]); map.set(`f:${B}`, [A]);
  return { map, social: new SocialStore(storage) };
}
const session = (uuid, name) => ({ uuid, name });

test("an encrypted message is stored sealed, with a plain note for old apps", async () => {
  const { map, social } = store();
  const sealed = JSON.stringify({ v: 1, c: "x".repeat(200) });
  const result = await social.sendMessage(session(A, "Alice"), B, "this must not be kept", sealed);
  assert.equal(result.sent.text, SEALED_PLACEHOLDER);
  assert.equal(result.sent.e2e, sealed);
  assert.ok(!JSON.stringify([...map.values()]).includes("this must not be kept"));
  assert.equal(map.get(`in:${B}`)[0].e2e, sealed);
});

test("an oversized or malformed sealed message is refused", async () => {
  const { social } = store();
  assert.equal((await social.sendMessage(session(A, "Alice"), B, "", "{" + "x".repeat(6000))).ok, false);
  assert.equal((await social.sendMessage(session(A, "Alice"), B, "", "not json")).ok, false);
});

test("a long conversation is trimmed to fit storage", async () => {
  const { map, social } = store();
  const sealed = "{" + "x".repeat(5998);
  for (let i = 0; i < 300; i++) await social.sendMessage(session(A, "Alice"), B, "", sealed);
  const [key] = [...map.keys()].filter((k) => k.startsWith("dm:"));
  assert.ok(JSON.stringify(map.get(key)).length <= 1_500_000);
  assert.ok(map.get(key).length > 200);
});

test("only friends get a player's device keys, and only five are kept", async () => {
  const { social } = store();
  const entry = (n) => ({ device: `device${n}`, cert: "c", certSig: "s", expiresAt: "2026-01-01T00:00:00Z", sig: "g" });
  for (let i = 0; i < 7; i++) assert.equal((await social.publishDeviceKey(session(A, "Alice"), entry(i))).ok, true);
  const keys = (await social.deviceKeys(session(B, "Bob"), A)).keys;
  assert.deepEqual(keys.map((k) => k.device), ["device2", "device3", "device4", "device5", "device6"]);
  assert.equal((await social.deviceKeys(session(C, "Carol"), A)).ok, false);
  assert.equal((await social.publishDeviceKey(session(A, "Alice"), { device: "x" })).ok, false);
});

test("a report keeps the reporter's readable copy", async () => {
  const { map, social } = store();
  await social.report(session(B, "Bob"), A, "rude", [{ from: A, text: "what was said", at: 5 }]);
  const report = [...map.entries()].find(([k]) => k.startsWith("rp:"))[1];
  assert.equal(report.reporterCopy[0].text, "what was said");
});
