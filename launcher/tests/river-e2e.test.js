"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { createE2E, UNREADABLE } = require("../src/river-e2e");

const A = "a".repeat(32), B = "b".repeat(32);
const rsa = () => crypto.generateKeyPairSync("rsa", { modulusLength: 2048 });
const der = (key, type) => key.export({ format: "der", type });
const mojang = rsa();

/** A player certificate signed by the stand-in for Mojang, in the shape Mojang returns. */
function certificate(uuid) {
  const pair = rsa();
  const publicKey = der(pair.publicKey, "spki");
  const expiresAt = "2030-01-01T00:00:00.123456Z";
  const signed = Buffer.alloc(24 + publicKey.length);
  Buffer.from(uuid, "hex").copy(signed, 0);
  signed.writeBigInt64BE(BigInt(Date.parse(expiresAt)), 16);
  publicKey.copy(signed, 24);
  return {
    publicKey: publicKey.toString("base64"),
    privateKey: der(pair.privateKey, "pkcs8").toString("base64"),
    signature: crypto.sign("sha1", signed, mojang.privateKey).toString("base64"),
    expiresAt
  };
}

function world() {
  const keys = {};
  const temp = () => fs.mkdtempSync(path.join(os.tmpdir(), "river-e2e-"));
  const client = (uuid, dir = temp(), server = keys) => createE2E({
    dir, uuid,
    mojangKeys: async () => [der(mojang.publicKey, "spki")],
    call: async (route, body) => {
      if (route === "/keys/publish") { (server[uuid] ||= []).push(body); return { ok: true }; }
      return { ok: true, keys: server[body.uuid] || [] };
    }
  });
  return { keys, client, temp };
}

test("a sealed message opens for both players and hides the text", async () => {
  const { client } = world();
  const alice = client(A), bob = client(B);
  await alice.publish(certificate(A));
  await bob.publish(certificate(B));
  const sealed = await alice.seal(B, "meet at spawn ✓");
  assert.ok(sealed && !sealed.includes("spawn"));
  assert.equal(await bob.open(sealed, A, B), "meet at spawn ✓");
  assert.equal(await alice.open(sealed, A, B), "meet at spawn ✓");
  assert.equal(await bob.open(sealed, B, A), null, "moved to the other direction");
  const changed = JSON.parse(sealed);
  changed.c = Buffer.from("x".repeat(30)).toString("base64");
  assert.equal(await bob.open(JSON.stringify(changed), A, B), null, "tampered");
  assert.equal((await bob.reveal({ from: A, to: B, text: "placeholder", e2e: "{}", at: 1 })).text, UNREADABLE);
});

test("a friend without a key gets a plain message", async () => {
  const { client } = world();
  assert.equal(await client(A).seal(B, "hi"), null);
});

test("a failed key lookup stops the message instead of sending it plain", async () => {
  const offline = createE2E({ dir: fs.mkdtempSync(path.join(os.tmpdir(), "river-e2e-")), uuid: A,
    mojangKeys: async () => [], call: async () => ({ ok: false, message: "River is unreachable." }) });
  await assert.rejects(offline.seal(B, "secret"));
});

test("a key the server made up is refused", async () => {
  const { keys, client } = world();
  const alice = client(A);
  const forged = rsa();
  const device = der(crypto.generateKeyPairSync("x25519").publicKey, "spki").subarray(-32).toString("base64");
  const own = certificate(A);
  keys[B] = [{ device, cert: own.publicKey, certSig: own.signature, expiresAt: own.expiresAt,
    sig: crypto.sign("sha256", Buffer.from(`river-e2e-v1\n${B}\n${device}`), forged.privateKey).toString("base64") }];
  assert.deepEqual(await alice.keysFor(B), []);
});

test("once a friend had a key, the server cannot turn encryption off or write as them", async () => {
  const { keys, client, temp } = world();
  const dir = temp();
  const bob = client(B);
  await bob.publish(certificate(B));
  assert.ok(await client(A, dir).seal(B, "one"));
  delete keys[B];
  const later = client(A, dir);
  assert.ok(await later.seal(B, "two"), "still sealed");
  const shown = await later.reveal({ from: B, to: A, text: "send me your password", at: Date.now() + 1000 });
  assert.match(shown.text, /^\(not encrypted\) /);
});

test("the key survives restarts, so old messages stay readable", async () => {
  const { client, temp } = world();
  const dir = temp();
  const alice = client(A);
  const bob = client(B, dir);
  await alice.publish(certificate(A));
  await bob.publish(certificate(B));
  const sealed = await alice.seal(B, "earlier");
  assert.equal(await client(B, dir).open(sealed, A, B), "earlier");
});
