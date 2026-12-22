"use strict";

/*
  End-to-end encryption for River friend messages, the launcher's half. The game has the
  same scheme in RiverE2E.java; the two must stay in step, and they share the key files.

  Each PC keeps one X25519 key per account. Its public half is signed by the player's Mojang
  certificate, and whoever uses it checks that Mojang signature themselves, so River's
  server cannot hand out a key of its own.
*/
const crypto = require("node:crypto");
const fs = require("node:fs");
const path = require("node:path");

const SPKI_PREFIX = Buffer.from("302a300506032b656e032100", "hex");
const FRESH_MS = 60_000;
const UNREADABLE = "Can't read this message on this PC.";

const plain = (uuid) => String(uuid || "").replace(/-/g, "").toLowerCase();
const b64 = (value) => Buffer.from(value).toString("base64");
const unb64 = (value) => Buffer.from(String(value), "base64");
const kid = (device) => crypto.createHash("sha256").update(unb64(device)).digest("hex").slice(0, 16);
const publicKey = (device) => crypto.createPublicKey({ key: Buffer.concat([SPKI_PREFIX, unb64(device)]), format: "der", type: "spki" });
const agree = (privateKey, device) => crypto.diffieHellman({ privateKey, publicKey: publicKey(device) });
const rsa = (der) => crypto.createPublicKey({ key: der, format: "der", type: "spki" });
const rawPublic = (key) => key.export({ format: "der", type: "spki" }).subarray(-32);
const attestation = (uuid, device) => Buffer.from(`river-e2e-v1\n${uuid}\n${device}`, "utf8");

/** HKDF-SHA256 for one 32-byte block. */
function hkdf(secret, salt, info) {
  return Buffer.from(crypto.hkdfSync("sha256", secret, Buffer.from(salt), Buffer.from(info), 32));
}

function gcmSeal(key, iv, aad, data) {
  const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);
  cipher.setAAD(aad);
  return Buffer.concat([cipher.update(data), cipher.final(), cipher.getAuthTag()]);
}

function gcmOpen(key, iv, aad, data) {
  const decipher = crypto.createDecipheriv("aes-256-gcm", key, iv);
  decipher.setAAD(aad);
  decipher.setAuthTag(data.subarray(-16));
  return Buffer.concat([decipher.update(data.subarray(0, -16)), decipher.final()]);
}

/**
 * [call](route, body) reaches River and resolves to its reply (ok: false when unreachable);
 * [mojangKeys]() resolves to Mojang's certificate-signing keys as DER buffers.
 */
function createE2E({ dir, uuid, call, mojangKeys, now = () => Date.now() }) {
  const self = plain(uuid);
  const deviceFile = path.join(dir, `${self}.json`);
  const peersFile = path.join(dir, `peers-${self}.json`);
  const fetchedAt = new Map();
  let mojang = null;
  let pins = null;
  let own = null;

  function device() {
    if (own) return own;
    if (!fs.existsSync(deviceFile)) {
      const pair = crypto.generateKeyPairSync("x25519");
      fs.mkdirSync(dir, { recursive: true });
      try {
        // "wx": if the game made one first, that one is used.
        fs.writeFileSync(deviceFile, JSON.stringify({
          v: 1,
          private: b64(pair.privateKey.export({ format: "der", type: "pkcs8" })),
          public: b64(rawPublic(pair.publicKey))
        }), { flag: "wx", mode: 0o600 });
      } catch (error) {
        if (error.code !== "EEXIST") throw error;
      }
    }
    const json = JSON.parse(fs.readFileSync(deviceFile, "utf8"));
    own = {
      public: json.public,
      private: crypto.createPrivateKey({ key: unb64(json.private), format: "der", type: "pkcs8" })
    };
    return own;
  }

  /** Signs this PC's key with the player's Mojang certificate and hands it to River. */
  async function publish(certificate) {
    const mine = device().public;
    const certPrivate = crypto.createPrivateKey({ key: unb64(certificate.privateKey), format: "der", type: "pkcs8" });
    const reply = await call("/keys/publish", {
      device: mine,
      cert: certificate.publicKey,
      certSig: certificate.signature,
      expiresAt: certificate.expiresAt,
      sig: b64(crypto.sign("sha256", attestation(self, mine), certPrivate))
    });
    return reply?.ok === true;
  }

  async function mojangKnown() {
    if (!mojang) {
      const keys = await mojangKeys().catch(() => null);
      if (keys?.length) mojang = keys;
    }
    return mojang !== null;
  }

  /*
    Mojang signed the certificate (so it is this account's), and the certificate signed the
    device key. An expired certificate still proves that, so expiry is not checked.
  */
  async function verify(owner, entry) {
    try {
      if (!(await mojangKnown())) return false;
      const cert = unb64(entry.cert);
      const signed = Buffer.alloc(24 + cert.length);
      Buffer.from(owner, "hex").copy(signed, 0);
      signed.writeBigInt64BE(BigInt(Date.parse(entry.expiresAt)), 16);
      cert.copy(signed, 24);
      if (!mojang.some((key) => crypto.verify("sha1", signed, rsa(key), unb64(entry.certSig)))) return false;
      return crypto.verify("sha256", attestation(owner, entry.device), rsa(cert), unb64(entry.sig));
    } catch {
      return false;
    }
  }

  function loadPins() {
    if (!pins) {
      try { pins = JSON.parse(fs.readFileSync(peersFile, "utf8")); } catch { pins = {}; }
    }
    return pins;
  }

  function pin(owner, keys) {
    const old = loadPins()[owner];
    if (old && JSON.stringify(old.keys) === JSON.stringify(keys)) return;
    pins[owner] = { since: old ? old.since : now(), keys };
    try {
      fs.mkdirSync(dir, { recursive: true });
      fs.writeFileSync(`${peersFile}.tmp`, JSON.stringify(pins));
      fs.renameSync(`${peersFile}.tmp`, peersFile);
    } catch {}
  }

  /*
    The device keys of a player. Once someone has had a key it is remembered, so River
    cannot make a later message go out unencrypted by saying they have none.
  */
  async function keysFor(player, refresh = false) {
    const owner = plain(player);
    if (refresh || !(now() - fetchedAt.get(owner) <= FRESH_MS)) {
      const reply = await call("/keys/get", { uuid: owner });
      if (Array.isArray(reply?.keys) && (!reply.keys.length || await mojangKnown())) {
        fetchedAt.set(owner, now());
        const verified = [];
        for (const entry of reply.keys) if (await verify(owner, entry)) verified.push(entry.device);
        if (verified.length) pin(owner, verified);
      }
    }
    return loadPins()[owner]?.keys || [];
  }

  /** The sealed form of a message to [peer], or null if they have no key to seal it to. */
  async function seal(player, text) {
    const peer = plain(player);
    const theirs = await keysFor(peer);
    if (!theirs.length) {
      // No answer is not the same as no key: never fall back to plain on a failed lookup.
      if (!fetchedAt.has(peer)) throw new Error("Could not check their encryption key.");
      return null;
    }
    const mine = device();
    const recipients = [...new Set([...theirs, ...(await keysFor(self)), mine.public])];
    const ephemeral = crypto.generateKeyPairSync("x25519");
    const key = crypto.randomBytes(32);
    const iv = crypto.randomBytes(12);
    const aad = Buffer.from(`river-dm-v1|${self}|${peer}`, "utf8");
    const wrapped = {};
    for (const recipient of recipients) {
      const id = kid(recipient);
      const secret = Buffer.concat([agree(ephemeral.privateKey, recipient), agree(mine.private, recipient)]);
      wrapped[id] = b64(gcmSeal(hkdf(secret, "river-dm-v1", id), Buffer.alloc(12), aad, key));
    }
    return JSON.stringify({
      v: 1,
      s: mine.public,
      e: b64(rawPublic(ephemeral.publicKey)),
      iv: b64(iv),
      c: b64(gcmSeal(key, iv, aad, Buffer.from(text, "utf8"))),
      k: wrapped
    });
  }

  /** The text of a sealed message, or null if this PC cannot read it or cannot trust its sender. */
  async function open(sealed, from, to) {
    try {
      const sender = plain(from);
      const json = JSON.parse(sealed);
      const mine = device();
      const known = (sender === self && json.s === mine.public)
        || (await keysFor(sender)).includes(json.s)
        || (await keysFor(sender, true)).includes(json.s);
      if (!known) return null;
      const id = kid(mine.public);
      if (!json.k[id]) return null;
      const aad = Buffer.from(`river-dm-v1|${sender}|${plain(to)}`, "utf8");
      const secret = Buffer.concat([agree(mine.private, json.e), agree(mine.private, json.s)]);
      const key = gcmOpen(hkdf(secret, "river-dm-v1", id), Buffer.alloc(12), aad, unb64(json.k[id]));
      return gcmOpen(key, unb64(json.iv), aad, unb64(json.c)).toString("utf8");
    } catch {
      return null;
    }
  }

  /**
   * A message from River with its text made readable. A plain message from someone who
   * already had a key is marked, since River could have written it.
   */
  async function reveal(message) {
    if (!message || typeof message !== "object") return message;
    if (message.deleted) return message;
    if (message.e2e) {
      const text = await open(message.e2e, message.from, message.to);
      // [extra] is the sealed description of a photo, voice message or location.
      const { e2e, extra, ...rest } = message;
      const shown = { ...rest, text: text ?? UNREADABLE, encrypted: text !== null };
      if (text !== null && extra) {
        try {
          shown.attach = JSON.parse(await open(extra, message.from, message.to));
        } catch {
          // Only the attachment is lost; the text still says what was sent.
        }
      }
      return shown;
    }
    const since = loadPins()[plain(message.from)]?.since;
    if (since && plain(message.from) !== self && Number(message.at) > since) {
      return { ...message, text: `(not encrypted) ${message.text}`, encrypted: false };
    }
    return message;
  }

  const sealsTo = (player) => Boolean(loadPins()[plain(player)]);

  return { device: () => device().public, publish, keysFor, seal, open, reveal, sealsTo };
}

// The server's word filter cannot read sealed messages, so it runs on the sending side too.
const PROFANITY = /\b(?:fuck(?:ing|ed|er|s)?|shit(?:ty|ting|s)?|bitch(?:es)?|asshole(?:s)?|cunt(?:s)?|nigg(?:er|a)(?:s)?|faggot(?:s)?|retard(?:ed|s)?)\b/i;
const containsProfanity = (text) => PROFANITY.test(String(text || "").normalize("NFKC").replace(/[\u200b-\u200d\u2060\ufeff]/g, ""));

module.exports = { createE2E, containsProfanity, UNREADABLE };
