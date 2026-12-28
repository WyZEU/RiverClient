/**
 * River social backend: friends, direct messages, presence and moderation.
 *
 * Runs as a Durable Object with persistent storage (declared as a SQLite class in
 * wrangler.toml). This is deliberately separate from the Presence DO, which is in-memory
 * and ephemeral by design - friendships and messages must survive eviction.
 *
 * Identity is NOT taken on trust. Presence today accepts whatever name/uuid a client
 * sends, which is harmless for a cosmetic badge but would let anyone send chat messages
 * as anyone else. Instead every session is proven with the Mojang-signed player
 * certificate that also underpins signed chat:
 *
 *   1. client asks River for a one-time nonce             POST /social/auth/begin
 *   2. client fetches its certificate from Mojang          (works: the player's own IP)
 *   3. client signs the nonce with the certificate key
 *   4. client sends certificate + signature                POST /social/auth/complete
 *   5. River checks Mojang's signature OFFLINE, then the nonce signature
 *
 * The original design called Mojang's hasJoined from here, which cannot work: Mojang
 * answers every Cloudflare Worker request with 403 while the same call from an ordinary
 * IP succeeds. Verifying the certificate needs no outbound Mojang call at all, so the
 * UUID on every message stays authentic without a server of our own.
 */

import { MOJANG_PLAYER_CERTIFICATE_KEYS } from "./mojang-keys.js";
import { BLOCKED_MESSAGE, isBlocked } from "./blocklist.js";
import { EVENTS, advanceEventPlay, currentEvent, eventStatus } from "./events.js";
import { grantCosmetic, plusOf } from "./cosmetics.js";
import { MusicJams } from "./music-jam.js";
import { PhoneCalls, iceServers } from "./phone.js";
import { Feed } from "./feed.js";
import {
  claimMedia, dropMedia, fileReport, getMedia, listReports, pairOf, putMedia, readReport, reportKeys, reportMedia, shown
} from "./chat.js";

const MAX_FRIENDS = 200;
const MAX_REQUESTS = 100;
const MAX_BLOCKS = 200;
const MAX_MESSAGES_PER_CONVERSATION = 500;
const MAX_MESSAGE_LENGTH = 512;
/** An end-to-end encrypted message: the 512 characters plus a wrapped key per device. */
const MAX_SEALED_LENGTH = 6000;
/** How many earlier versions of an edited message are kept for reports. */
const MAX_OLD_VERSIONS = 20;
export const DELETED_PLACEHOLDER = "Message deleted";
/** Kept under the storage value limit however long the messages are. */
const MAX_CONVERSATION_CHARS = 1_500_000;
/** What an app too old to decrypt shows in place of the message. */
export const SEALED_PLACEHOLDER = "Encrypted message. Update River to read it.";
const MAX_DEVICE_KEYS = 5;
const SESSION_TTL_MS = 7 * 24 * 60 * 60 * 1000;
/** Sign-in attempts allowed per IP per window, before /auth/* starts returning 429. */
const AUTH_WINDOW_MS = 60 * 1000;
const AUTH_MAX_PER_WINDOW = 12;
const PENDING_AUTH_TTL_MS = 2 * 60 * 1000;
/** A user counts as online this long after their last heartbeat. */
const ONLINE_WINDOW_MS = 60 * 1000;
const ACTION_LIMITS = {
  "/phone/access": [[10, 60_000]],
  "/phone/recent": [[6, 60_000]],
  "/phone/call/start": [[6, 60_000], [40, 60 * 60_000]],
  "/phone/call/signal": [[120, 10_000]],
  "/phone/call/media": [[20, 10_000]],
  "/phone/call/ping": [[20, 10_000]],
  "/jam/create": [[3, 60_000]],
  "/jam/invite": [[8, 60_000]],
  "/jam/join": [[8, 60_000]],
  "/jam/leave": [[8, 60_000]],
  "/jam/state": [[6, 60_000]],
  "/jam/publish": [[8, 10_000], [60, 60_000]],
  "/dm/send": [[8, 10_000], [60, 5 * 60_000]],
  "/dm/edit": [[8, 10_000], [60, 5 * 60_000]],
  "/dm/delete": [[10, 10_000], [100, 10 * 60_000]],
  "/dm/media/put": [[5, 10_000], [60, 60 * 60_000]],
  "/dm/media/get": [[30, 10_000], [300, 10 * 60_000]],
  "/feed/list": [[30, 60_000]],
  "/feed/image": [[40, 10_000], [400, 10 * 60_000]],
  "/feed/post": [[3, 10 * 60_000], [12, 24 * 60 * 60_000]],
  "/feed/like": [[30, 60_000]],
  "/feed/comments": [[30, 60_000]],
  "/feed/comment": [[6, 60_000], [60, 60 * 60_000]],
  "/feed/delete": [[10, 60_000]],
  "/feed/report": [[5, 10 * 60_000], [20, 24 * 60 * 60_000]],
  "/phone/state": [[12, 10_000], [500, 60 * 60_000]],
  "/report/keys": [[3, 10 * 60_000], [10, 24 * 60 * 60_000]],
  "/keys/publish": [[6, 60_000]],
  "/keys/get": [[120, 60_000]],
  "/friends/request": [[5, 60_000], [20, 60 * 60_000]],
  "/report": [[3, 10 * 60_000], [10, 24 * 60 * 60_000]]
};

// Whole words only: a substring filter would reject ordinary words like "class".
// This blocks the message itself without assigning strikes or punishing the sender.
const PROFANITY = /\b(?:fuck(?:ing|ed|er|s)?|shit(?:ty|ting|s)?|bitch(?:es)?|asshole(?:s)?|cunt(?:s)?|nigg(?:er|a)(?:s)?|faggot(?:s)?|retard(?:ed|s)?)\b/i;
export function containsProfanity(text) {
  return PROFANITY.test(String(text || "").normalize("NFKC").replace(/[\u200b-\u200d\u2060\ufeff]/g, ""));
}

const KEY = {
  user: (uuid) => `u:${uuid}`,
  nameIndex: (name) => `nm:${String(name).toLowerCase()}`,
  friends: (uuid) => `f:${uuid}`,
  requests: (uuid) => `rq:${uuid}`,
  blocks: (uuid) => `bl:${uuid}`,
  session: (token) => `s:${token}`,
  pendingAuth: (serverId) => `pa:${serverId}`,
  report: (id) => `rp:${id}`,
  /** Unseen message notices, drained by the recipient's next heartbeat. */
  inbox: (uuid) => `in:${uuid}`,
  deviceKeys: (uuid) => `dk:${uuid}`,
  conversation: (a, b) => `dm:${[a, b].sort().join("|")}`
};

/*
  Offered by the in-game client and echoed back, which completes the handshake and gates
  the route. Named for what rides it rather than the version of the client, so it can
  carry more than messages later without a second connection.
*/
export const SOCIAL_PROTOCOL = "river.social.v1";

// These responses are authenticated, so they must not be readable by any origin that
// happens to hold a session token. The only callers are the in-game Java client and the
// launcher's main process, neither of which enforces CORS, so scoping this to the site
// costs nothing. Security headers match the Worker's, since the DO answers directly.
const json = (body, status = 200, extraHeaders = {}) => Response.json(body, {
  status,
  headers: {
    "Access-Control-Allow-Origin": "https://riverclient.xyz",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    "Referrer-Policy": "no-referrer",
    "Strict-Transport-Security": "max-age=31536000; includeSubDomains",
    ...extraHeaders
  }
});
const fail = (message, status = 400) => json({ ok: false, message }, status);

function normalizeUuid(raw) {
  const hex = String(raw || "").replace(/-/g, "").toLowerCase();
  if (hex.length !== 32) return "";
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

function cleanText(raw) {
  // Strip control characters: they corrupt in-game rendering and can smuggle
  // section-sign colour codes into other players' chat.
  return String(raw || "")
    .replace(/[\u0000-\u001f\u007f\u00a7]/g, "")
    .trim()
    .slice(0, MAX_MESSAGE_LENGTH);
}

const b64ToBytes = (value) => Uint8Array.from(atob(String(value || "")), (c) => c.charCodeAt(0));

/** UUID text to its 16 raw bytes, the form Mojang signs over. */
function uuidToBytes(uuid) {
  const hex = String(uuid || "").replace(/-/g, "");
  if (hex.length !== 32) return null;
  const out = new Uint8Array(16);
  for (let i = 0; i < 16; i += 1) out[i] = parseInt(hex.slice(i * 2, i * 2 + 2), 16);
  return out;
}

/**
 * Verifies a Mojang player certificate and the holder's proof of possession, entirely
 * offline.
 *
 * Two independent things have to hold:
 *   1. Mojang signed (uuid || expiresAt || publicKey), so this key really belongs to that
 *      account. Their signature is SHA1withRSA over exactly that layout.
 *   2. The caller can sign our one-time nonce with the matching private key, so they are
 *      the account holder rather than someone replaying a certificate they saw.
 *
 * Neither step contacts Mojang, which is the point: Cloudflare's egress is 403'd by them.
 */
async function verifyCertificate({ uuid, publicKey, publicKeySignature, expiresAt, nonce, nonceSignature }) {
  const uuidBytes = uuidToBytes(uuid);
  if (!uuidBytes) return { ok: false, message: "Malformed account id." };

  const expiryMs = Date.parse(expiresAt);
  if (!Number.isFinite(expiryMs)) return { ok: false, message: "Malformed certificate expiry." };
  if (expiryMs <= Date.now()) return { ok: false, message: "That Minecraft certificate has expired. Restart the game." };

  let publicKeyDer;
  let mojangSig;
  let nonceSig;
  try {
    publicKeyDer = b64ToBytes(publicKey);
    mojangSig = b64ToBytes(publicKeySignature);
    nonceSig = b64ToBytes(nonceSignature);
  } catch {
    return { ok: false, message: "Malformed certificate." };
  }

  // uuid(16) || expiresAt(8, big-endian millis) || publicKey DER
  const payload = new Uint8Array(16 + 8 + publicKeyDer.length);
  payload.set(uuidBytes, 0);
  new DataView(payload.buffer).setBigInt64(16, BigInt(expiryMs), false);
  payload.set(publicKeyDer, 24);

  let signedByMojang = false;
  for (const keyB64 of MOJANG_PLAYER_CERTIFICATE_KEYS) {
    try {
      const mojangKey = await crypto.subtle.importKey(
        "spki", b64ToBytes(keyB64),
        { name: "RSASSA-PKCS1-v1_5", hash: "SHA-1" }, false, ["verify"]
      );
      if (await crypto.subtle.verify("RSASSA-PKCS1-v1_5", mojangKey, mojangSig, payload)) {
        signedByMojang = true;
        break;
      }
    } catch {
      // Try the next published key rather than failing the whole sign-in.
    }
  }
  if (!signedByMojang) return { ok: false, message: "Mojang did not sign that certificate." };

  try {
    const holderKey = await crypto.subtle.importKey(
      "spki", publicKeyDer,
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]
    );
    const proved = await crypto.subtle.verify(
      "RSASSA-PKCS1-v1_5", holderKey, nonceSig, new TextEncoder().encode(nonce)
    );
    if (!proved) return { ok: false, message: "Could not prove you hold that account." };
  } catch {
    return { ok: false, message: "Could not check your proof of ownership." };
  }

  return { ok: true, uuid: normalizeUuid(uuid) };
}

/**
 * All state access lives here so it can be driven against a plain Map in tests as well as
 * real Durable Object storage.
 */
export class SocialStore {
  constructor(storage, {
    now = () => Date.now(),
    fetchImpl,
    verifyImpl = verifyCertificate,
    isBlocked = async () => false,
    grantCosmetic = async () => false,
    plusOf = async () => new Set()
  } = {}) {
    this.storage = storage;
    this.now = now;
    this.fetchImpl = fetchImpl;
    /** Swappable so tests can drive sign-in without real RSA material. */
    this.verifyImpl = verifyImpl;
    /** Accounts on the blocklist (see blocklist.js) get no session and lose the ones they had. */
    this.isBlocked = isBlocked;
    /** Hands out an event reward for good (see events.js). */
    this.grantCosmetic = grantCosmetic;
    /** Which friends have River Plus, from the cosmetics store (never from the friend). */
    this.plusOf = plusOf;
  }

  async get(key, fallback) {
    const value = await this.storage.get(key);
    return value === undefined || value === null ? fallback : value;
  }

  put(key, value) { return this.storage.put(key, value); }

  // ------------------------------------------------------------------ auth

  /**
   * Hands out a one-time nonce for the client to sign. Single-use and short-lived so a
   * captured signature cannot be replayed by someone else later.
   */
  async beginAuth() {
    const nonce = crypto.randomUUID().replace(/-/g, "") + crypto.randomUUID().replace(/-/g, "");
    await this.put(KEY.pendingAuth(nonce), { at: this.now() });
    // serverId is kept in the response purely so older clients still parse it.
    return { nonce, serverId: nonce };
  }

  /**
   * Completes sign-in from a Mojang-signed player certificate plus a signature over the
   * nonce from [beginAuth]. The UUID is whatever Mojang signed - never what the caller
   * claims - so it cannot be forged.
   *
   * The display name IS self-asserted (Mojang's certificate binds the UUID only, not the
   * name), so it is treated as a label rather than identity: a name is only indexed for
   * friend lookups while no other account already holds it.
   */
  async completeAuth(name, certificate = {}) {
    const nonce = String(certificate.nonce || "");
    const pending = await this.get(KEY.pendingAuth(nonce), null);
    if (!pending) return { ok: false, message: "That sign-in attempt is unknown or already used." };
    await this.storage.delete(KEY.pendingAuth(nonce));
    if (this.now() - pending.at > PENDING_AUTH_TTL_MS) {
      return { ok: false, message: "That sign-in attempt expired. Try again." };
    }

    const verified = await this.verifyImpl({ ...certificate, nonce });
    if (!verified.ok) return { ok: false, message: verified.message };

    const uuid = verified.uuid;
    if (await this.isBlocked(uuid)) return { ok: false, blocked: true, message: BLOCKED_MESSAGE };
    const claimedName = String(name || "").slice(0, 32) || uuid.slice(0, 8);

    const token = crypto.randomUUID();
    const expiresAt = this.now() + SESSION_TTL_MS;
    await this.put(KEY.session(token), { uuid, name: claimedName, expiresAt });

    const user = await this.get(KEY.user(uuid), {});
    await this.put(KEY.user(uuid), { ...user, uuid, name: claimedName, lastSeen: this.now() });

    // Only claim the name if it is free or already ours, so nobody can squat someone
    // else's username and receive their friend requests.
    const nameOwner = await this.get(KEY.nameIndex(claimedName), null);
    if (!nameOwner || nameOwner === uuid) await this.put(KEY.nameIndex(claimedName), uuid);

    return { ok: true, token, uuid, name: claimedName, expiresAt };
  }

  async sessionFor(token) {
    if (!token) return null;
    const session = await this.get(KEY.session(token), null);
    if (!session) return null;
    if (session.expiresAt <= this.now()) {
      await this.storage.delete(KEY.session(token));
      return null;
    }
    // Checked on every request rather than only at sign-in, so blocking someone also ends
    // the session they already hold; their next sign-in then says why.
    if (await this.isBlocked(session.uuid)) {
      await this.storage.delete(KEY.session(token));
      return null;
    }
    return session;
  }

  // ------------------------------------------------------------------ friends

  async friendsOf(uuid) { return this.get(KEY.friends(uuid), []); }
  async blocksOf(uuid) { return this.get(KEY.blocks(uuid), []); }

  async isBlockedEitherWay(a, b) {
    const [aBlocks, bBlocks] = await Promise.all([this.blocksOf(a), this.blocksOf(b)]);
    return aBlocks.includes(b) || bBlocks.includes(a);
  }

  /**
   * [targetUuidHint] is the UUID the sender's own client resolved from Mojang.
   *
   * It matters because the worker cannot resolve names itself (Mojang 403s Cloudflare),
   * and because requiring the target to already exist here meant you could only add people
   * who had opened River before you. With a client-resolved UUID the request is simply
   * filed against that account; the moment they first sign in, it is waiting for them.
   *
   * Lying about the UUID only misdirects your own request - the SENDER is always the
   * verified session, so a request can never be forged as coming from someone else.
   */
  async sendFriendRequest(session, targetName, targetUuidHint = "") {
    const targetUuid = normalizeUuid(targetUuidHint) || await this.get(KEY.nameIndex(targetName), null);
    if (!targetUuid) return { ok: false, message: "Could not find a Minecraft account with that name." };
    if (targetUuid === session.uuid) return { ok: false, message: "You cannot add yourself." };

    if (await this.isBlockedEitherWay(session.uuid, targetUuid)) {
      // Deliberately identical to the not-found case: revealing that you are blocked
      // just invites people to work around it.
      return { ok: false, message: "Could not find a Minecraft account with that name." };
    }

    const existing = await this.friendsOf(session.uuid);
    if (existing.includes(targetUuid)) return { ok: false, message: "You are already friends." };
    if (existing.length >= MAX_FRIENDS) return { ok: false, message: "Your friends list is full." };

    // If they already asked you, treat this as accepting instead of creating a loop.
    const mine = await this.get(KEY.requests(session.uuid), []);
    if (mine.some((entry) => entry.from === targetUuid)) {
      return this.acceptFriendRequest(session, targetUuid);
    }

    const theirs = await this.get(KEY.requests(targetUuid), []);
    if (theirs.some((entry) => entry.from === session.uuid)) {
      return { ok: true, message: "Request already sent.", pending: true };
    }
    if (theirs.length >= MAX_REQUESTS) return { ok: false, message: "That player has too many pending requests." };

    theirs.push({ from: session.uuid, name: session.name, at: this.now() });
    await this.put(KEY.requests(targetUuid), theirs);
    return { ok: true, message: "Friend request sent.", pending: true, to: targetUuid };
  }

  async acceptFriendRequest(session, fromUuid) {
    const mine = await this.get(KEY.requests(session.uuid), []);
    const index = mine.findIndex((entry) => entry.from === fromUuid);
    if (index === -1) return { ok: false, message: "No request from that player." };
    mine.splice(index, 1);
    await this.put(KEY.requests(session.uuid), mine);

    if (await this.isBlockedEitherWay(session.uuid, fromUuid)) {
      return { ok: false, message: "That request is no longer available." };
    }

    const [ours, theirs] = await Promise.all([this.friendsOf(session.uuid), this.friendsOf(fromUuid)]);
    if (!ours.includes(fromUuid)) ours.push(fromUuid);
    if (!theirs.includes(session.uuid)) theirs.push(session.uuid);
    await Promise.all([this.put(KEY.friends(session.uuid), ours), this.put(KEY.friends(fromUuid), theirs)]);
    return { ok: true, message: "Friend added." };
  }

  /**
   * Turns a request down without blocking. Silent by design - the sender is not told,
   * so declining cannot be used to bait someone into re-adding you.
   */
  async declineFriendRequest(session, fromUuid) {
    const mine = await this.get(KEY.requests(session.uuid), []);
    const remaining = mine.filter((entry) => entry.from !== fromUuid);
    if (remaining.length === mine.length) return { ok: false, message: "No request from that player." };
    await this.put(KEY.requests(session.uuid), remaining);
    return { ok: true, message: "Request declined." };
  }

  async removeFriend(session, otherUuid) {
    const [ours, theirs] = await Promise.all([this.friendsOf(session.uuid), this.friendsOf(otherUuid)]);
    await Promise.all([
      this.put(KEY.friends(session.uuid), ours.filter((id) => id !== otherUuid)),
      this.put(KEY.friends(otherUuid), theirs.filter((id) => id !== session.uuid))
    ]);
    return { ok: true, message: "Friend removed." };
  }

  /** Friends with live status, plus incoming requests. */
  async friendList(session) {
    const [ids, requests] = await Promise.all([
      this.friendsOf(session.uuid),
      this.get(KEY.requests(session.uuid), [])
    ]);
    const now = this.now();
    const friends = [];
    for (const id of ids) {
      const user = await this.get(KEY.user(id), null);
      if (!user) continue;
      const online = now - (user.lastSeen || 0) < ONLINE_WINDOW_MS;
      friends.push({
        uuid: id,
        name: user.name,
        online,
        status: online ? (user.status || "online") : "offline",
        // Only shared when the friend opted in via their heartbeat.
        server: user.shareServer ? user.server || "" : ""
      });
    }
    const plus = await this.plusOf(friends.map((f) => f.uuid));
    for (const friend of friends) friend.plus = plus.has(friend.uuid.replace(/-/g, ""));
    friends.sort((a, b) => (b.online - a.online) || a.name.localeCompare(b.name));
    return { ok: true, friends, requests };
  }

  /**
   * Heartbeat. [server] is only stored when the player opted into sharing it - presence
   * deliberately hashes server addresses, so joining a friend is strictly opt-in.
   */
  async heartbeat(session, { server = "", shareServer = false, status = "online", playing = false } = {}) {
    const user = await this.get(KEY.user(session.uuid), {});
    const now = this.now();

    // Season event play time. [playing] is sent by the game while a world is open.
    // Only an event that is running counts anything (advanceEventPlay checks the dates).
    const events = { ...(user.events || {}) };
    for (const event of EVENTS) {
      if (now < event.startsAt || now >= event.endsAt) continue;
      const play = advanceEventPlay(events[event.id], now, playing, event);
      let record = play.record;
      if (play.completed && await this.grantCosmetic(session.uuid, event.cosmetic)) {
        record = { ...record, done: true };
      }
      events[event.id] = record;
    }
    const shown = currentEvent(now);
    const record = events[shown.id];

    // Availability travels with the heartbeat so idle/do-not-disturb reach friends
    // instead of everyone simply reading as "online".
    const availability = ["online", "idle", "dnd", "invisible"].includes(status) ? status : "online";
    await this.put(KEY.user(session.uuid), {
      ...user,
      uuid: session.uuid,
      name: session.name,
      // Invisible must not merely relabel you - it has to actually read as offline, so the
      // heartbeat is not recorded as a sighting at all.
      lastSeen: availability === "invisible" ? 0 : now,
      status: availability,
      shareServer: Boolean(shareServer),
      server: shareServer ? String(server || "").slice(0, 100) : "",
      events
    });

    // Hand over and clear any message notices, so each one is announced once.
    const inbox = await this.get(KEY.inbox(session.uuid), []);
    if (inbox.length) await this.put(KEY.inbox(session.uuid), []);

    const roster = await this.friendList(session);
    return { ...roster, inbox, event: eventStatus(record, shown) };
  }

  // ------------------------------------------------------------------ moderation

  async block(session, targetUuid) {
    const blocks = await this.blocksOf(session.uuid);
    if (!blocks.includes(targetUuid)) {
      if (blocks.length >= MAX_BLOCKS) return { ok: false, message: "Block list is full." };
      blocks.push(targetUuid);
      await this.put(KEY.blocks(session.uuid), blocks);
    }
    // Blocking implies unfriending, and drops any pending request from them.
    await this.removeFriend(session, targetUuid);
    const requests = await this.get(KEY.requests(session.uuid), []);
    await this.put(KEY.requests(session.uuid), requests.filter((entry) => entry.from !== targetUuid));
    return { ok: true, message: "Player blocked." };
  }

  /**
   * Who you have blocked, with names where we know them. Someone you blocked before they
   * ever signed in has no stored name, so their id is shown instead - still unblockable.
   */
  async blockedList(session) {
    const ids = await this.blocksOf(session.uuid);
    const blocked = [];
    for (const id of ids) {
      const user = await this.get(KEY.user(id), null);
      blocked.push({ uuid: id, name: user?.name || id.slice(0, 8) });
    }
    blocked.sort((a, b) => a.name.localeCompare(b.name));
    return { ok: true, blocked };
  }

  async unblock(session, targetUuid) {
    const blocks = await this.blocksOf(session.uuid);
    await this.put(KEY.blocks(session.uuid), blocks.filter((id) => id !== targetUuid));
    return { ok: true, message: "Player unblocked." };
  }

  /*
    Public keys for end-to-end encrypted messages and calls. Each entry is signed by the
    player's Mojang certificate and the apps check that signature themselves, so River only
    stores and hands them out: a key it made up would be refused.
  */
  async publishDeviceKey(session, entry = {}) {
    const fields = { device: 64, cert: 800, certSig: 900, expiresAt: 40, sig: 900 };
    const clean = {};
    for (const [field, max] of Object.entries(fields)) {
      const value = entry[field];
      if (typeof value !== "string" || !value || value.length > max) return { ok: false, message: "Invalid key." };
      clean[field] = value;
    }
    const kept = (await this.get(KEY.deviceKeys(session.uuid), [])).filter((key) => key.device !== clean.device);
    kept.push(clean);
    await this.put(KEY.deviceKeys(session.uuid), kept.slice(-MAX_DEVICE_KEYS));
    return { ok: true };
  }

  async deviceKeys(session, uuid) {
    if (uuid !== session.uuid) {
      const friends = await this.friendsOf(session.uuid);
      if (!friends.includes(uuid) || await this.isBlockedEitherWay(session.uuid, uuid)) return { ok: false, message: "You can only message friends." };
    }
    return { ok: true, keys: await this.get(KEY.deviceKeys(uuid), []) };
  }

  async report(session, targetUuid, reason, copy) {
    const { id, sealed } = await fileReport(this, session, targetUuid, {
      reason: cleanText(reason).slice(0, 300),
      targetName: (await this.get(KEY.user(targetUuid), {})).name || "",
      // Older apps cannot hand over keys, so they still send what they show.
      reporterCopy: (Array.isArray(copy) ? copy : []).slice(-20).map((entry) => ({
        from: normalizeUuid(entry?.from), text: cleanText(entry?.text), at: Number(entry?.at) || 0
      }))
    });
    return { ok: true, message: "Report submitted. Thanks - staff will review it.", reportId: id, sealed };
  }

  // ------------------------------------------------------------------ direct messages

  async conversation(a, b) { return this.get(KEY.conversation(a, b), []); }

  /** Why this player may not send anything to that one, or null. */
  async cannotMessage(session, toUuid) {
    const friends = await this.friendsOf(session.uuid);
    // Friends-only messaging: without this anyone who learned a UUID could DM anyone.
    if (!friends.includes(toUuid)) return "You can only message friends.";
    // A friend who was blacklisted from River (see blocklist.js) stays on friend lists. Say
    // why they cannot be reached: otherwise the message just vanishes into someone who
    // never answers.
    if (await this.isBlocked(toUuid)) {
      const name = (await this.get(KEY.user(toUuid), {})).name || "That account";
      return `${name} has been blacklisted from River Client. Ask the owner why.`;
    }
    if (await this.isBlockedEitherWay(session.uuid, toUuid)) return "You cannot message that player.";
    return null;
  }

  /** The text to store for a message, sealed or not, or why it cannot be taken. */
  messageBody(text, e2e) {
    // [e2e] is opaque here: only the two players' devices can open it.
    const sealed = typeof e2e === "string" ? e2e : "";
    if (sealed && (sealed.length > MAX_SEALED_LENGTH || !sealed.startsWith("{"))) return { error: "Message is too long." };
    const body = sealed ? SEALED_PLACEHOLDER : cleanText(text);
    if (!body) return { error: "Message is empty." };
    if (!sealed && containsProfanity(body)) return { error: "That message contains language River does not allow." };
    return { body, sealed };
  }

  /** Stores a conversation, dropping the oldest messages (and their media) when it is full. */
  async saveConversation(a, b, messages) {
    // Ring-buffer the history so one conversation cannot grow without bound.
    const stored = messages.slice(-MAX_MESSAGES_PER_CONVERSATION);
    const dropped = messages.slice(0, messages.length - stored.length);
    let size = JSON.stringify(stored).length;
    while (stored.length > 1 && size > MAX_CONVERSATION_CHARS) {
      const oldest = stored.shift();
      dropped.push(oldest);
      size -= JSON.stringify(oldest).length + 1;
    }
    await this.put(KEY.conversation(a, b), stored);
    await dropMedia(this, pairOf(a, b), dropped.map((message) => message.media).filter(Boolean));
  }

  /*
    Queues a notice for the recipient. Kept separate from history so their client can learn
    about a message without polling every conversation it has, and drained on their next
    heartbeat so a notification is shown exactly once.
  */
  async notice(toUuid, message) {
    const inbox = await this.get(KEY.inbox(toUuid), []);
    inbox.push({
      id: message.id, from: message.from, fromName: message.fromName, to: toUuid,
      text: message.e2e ? message.text : message.text.slice(0, 120), ...(message.e2e ? { e2e: message.e2e } : {}), at: message.at
    });
    await this.put(KEY.inbox(toUuid), inbox.slice(-20));
  }

  /*
    [extra] is a second sealed part describing an attachment (a photo, a voice message or a
    location); the message text stays readable on its own for apps that cannot show it.
  */
  async sendMessage(session, toUuid, text, e2e = "", { extra = "", replyTo = "", media = "" } = {}) {
    const checked = this.messageBody(text, e2e);
    if (checked.error) return { ok: false, message: checked.error };
    const problem = await this.cannotMessage(session, toUuid);
    if (problem) return { ok: false, message: problem };

    const attached = typeof extra === "string" ? extra : "";
    // Attachments are only ever stored encrypted.
    if (attached && (!checked.sealed || attached.length > MAX_SEALED_LENGTH || !attached.startsWith("{"))) {
      return { ok: false, message: "That could not be sent." };
    }
    if (media && (!attached || !await claimMedia(this, session, toUuid, String(media)))) {
      return { ok: false, message: "That upload has expired. Send it again." };
    }

    const messages = await this.conversation(session.uuid, toUuid);
    const message = {
      id: crypto.randomUUID(),
      from: session.uuid,
      fromName: session.name,
      to: toUuid,
      text: checked.body,
      ...(checked.sealed ? { e2e: checked.sealed } : {}),
      ...(attached ? { extra: attached } : {}),
      ...(media ? { media: String(media) } : {}),
      ...(replyTo ? { replyTo: String(replyTo).slice(0, 64) } : {}),
      at: this.now()
    };
    messages.push(message);
    await this.saveConversation(session.uuid, toUuid, messages);
    await this.notice(toUuid, message);

    return { ok: true, message: "Sent.", sent: shown(message) };
  }

  async editMessage(session, toUuid, id, text, e2e = "") {
    const checked = this.messageBody(text, e2e);
    if (checked.error) return { ok: false, message: checked.error };
    const problem = await this.cannotMessage(session, toUuid);
    if (problem) return { ok: false, message: problem };

    const messages = await this.conversation(session.uuid, toUuid);
    const message = messages.find((entry) => entry.id === id);
    if (!message || message.from !== session.uuid || message.deleted) return { ok: false, message: "That message cannot be edited." };
    if (message.extra) return { ok: false, message: "Photos, voice messages and locations cannot be edited." };
    // An encrypted message never turns into a readable one.
    if (message.e2e && !checked.sealed) return { ok: false, message: "Could not encrypt that edit." };

    message.old = [...(message.old || []), { text: message.text, ...(message.e2e ? { e2e: message.e2e } : {}), at: message.editedAt || message.at }]
      .slice(-MAX_OLD_VERSIONS);
    message.text = checked.body;
    delete message.e2e;
    if (checked.sealed) message.e2e = checked.sealed;
    message.editedAt = this.now();
    await this.saveConversation(session.uuid, toUuid, messages);
    return { ok: true, sent: shown(message) };
  }

  /*
    Gone for both players straight away. River keeps the sealed original with the
    conversation, so deleting something does not take it out of a later report.
  */
  async deleteMessage(session, toUuid, id) {
    const messages = await this.conversation(session.uuid, toUuid);
    const message = messages.find((entry) => entry.id === id);
    if (!message || message.from !== session.uuid) return { ok: false, message: "That message cannot be deleted." };
    if (!message.deleted) {
      message.gone = { text: message.text, ...(message.e2e ? { e2e: message.e2e } : {}), ...(message.extra ? { extra: message.extra } : {}) };
      delete message.e2e;
      delete message.extra;
      delete message.editedAt;
      message.text = DELETED_PLACEHOLDER;
      message.deleted = true;
      await this.saveConversation(session.uuid, toUuid, messages);
      // A notice not yet collected must not announce what was taken back.
      const inbox = await this.get(KEY.inbox(toUuid), []);
      await this.put(KEY.inbox(toUuid), inbox.filter((entry) => entry.id !== id));
    }
    return { ok: true, sent: shown(message) };
  }

  async history(session, otherUuid, limit = 50) {
    const messages = await this.conversation(session.uuid, otherUuid);
    const capped = Math.max(1, Math.min(500, Number(limit) || 50));
    return { ok: true, messages: messages.slice(-capped).map(shown) };
  }
}

/** Durable Object entry point. Routes /social/* onto {@link SocialStore}. */
export class Social {
  constructor(state, env) {
    this.state = state;
    this.env = env;
    // Sign-in verifies Mojang-signed player certificates offline, so no Mojang call is
    // made from here at all - which is what makes this work on Cloudflare.
    this.store = new SocialStore(state.storage, {
      isBlocked: (uuid) => isBlocked(env, uuid),
      grantCosmetic: (uuid, cosmetic) => grantCosmetic(env, uuid, cosmetic),
      plusOf: (uuids) => plusOf(env, uuids)
    });
    /*
      Connected players are not tracked in a map here.

      Hibernation drops this object from memory between messages while keeping its
      sockets, so anything held in a field would be gone by the time a message needed
      delivering and every push would silently reach nobody. The uuid is attached to the
      socket itself instead, which survives eviction, and push() reads it back off.
    */
    // Answered by the runtime without waking this object, so an idle client costs nothing.
    try {
      this.state.setWebSocketAutoResponse(new WebSocketRequestResponsePair("ping", "pong"));
    } catch {}
    /** ip -> number[] of recent auth attempt timestamps. See rateLimited(). */
    this.authHits = new Map();
    /** Verified UUID and action -> timestamps. No IP or message text is stored here. */
    this.actionHits = new Map();
    this.now = () => Date.now();
    this.jamQueue = Promise.resolve();
    this.phoneQueue = Promise.resolve();
    this.feedQueue = Promise.resolve();
  }

  feed() {
    return new Feed(this.store, {
      isProfane: containsProfanity,
      now: () => this.now(),
      // Optional: a Discord webhook that tells staff something is waiting. No names, no pictures.
      notify: (content) => {
        const hook = this.env?.MODERATION_WEBHOOK;
        if (!hook) return;
        const sent = fetch(hook, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ content }) })
          .catch(() => {});
        this.state?.waitUntil?.(sent);
      }
    });
  }

  actionRetryAfter(uuid, route) {
    const limits = ACTION_LIMITS[route];
    if (!limits) return 0;
    const key = `${uuid}:${route}`;
    const now = this.now();
    const longestWindow = limits.at(-1)[1];
    const hits = (this.actionHits.get(key) || []).filter((at) => at > now - longestWindow);
    for (const [max, windowMs] of limits) {
      const recent = hits.filter((at) => at > now - windowMs);
      if (recent.length >= max) {
        return Math.max(1, Math.ceil((recent[0] + windowMs - now) / 1000));
      }
    }
    hits.push(now);
    this.actionHits.set(key, hits);
    if (this.actionHits.size > 5000) {
      for (const [account, times] of this.actionHits) {
        if (times.every((at) => at <= now - 24 * 60 * 60_000)) this.actionHits.delete(account);
      }
    }
    return 0;
  }

  /**
   * Sliding-window limit on the sign-in endpoints.
   *
   * /auth/begin mints a nonce and /auth/complete runs two RSA verifications, so an
   * unthrottled caller can burn Worker CPU and farm nonces for free. Everything
   * routes through the single "global" Durable Object, so an in-memory counter here
   * sees every attempt and needs no storage writes.
   */
  rateLimited(request) {
    const ip = request.headers.get("cf-connecting-ip") || "unknown";
    const now = Date.now();
    const cutoff = now - AUTH_WINDOW_MS;

    const hits = (this.authHits.get(ip) || []).filter((t) => t > cutoff);
    hits.push(now);
    this.authHits.set(ip, hits);

    // Drop idle entries so one DO instance cannot accumulate every IP it ever saw.
    if (this.authHits.size > 5000) {
      for (const [key, times] of this.authHits) {
        if (!times.some((t) => t > cutoff)) this.authHits.delete(key);
      }
    }

    return hits.length > AUTH_MAX_PER_WINDOW;
  }

  /** Delivers to every socket that player has open, across however many machines. */
  push(uuid, payload) {
    if (!uuid) return;
    const text = JSON.stringify(payload);
    let sockets = [];
    try { sockets = this.state.getWebSockets(); } catch { return; }
    for (const socket of sockets) {
      let attached = null;
      try { attached = socket.deserializeAttachment(); } catch {}
      if (attached?.uuid !== uuid) continue;
      try { socket.send(text); } catch {}
    }
  }

  /*
    Clients are not asked to say anything: the only direction that carries meaning is
    server to client. A ping is answered by hand for runtimes without auto-response.
  */
  webSocketMessage(ws, message) {
    if (message === "ping") { try { ws.send("pong"); } catch {} return; }
    // A game with the phone says so, so a call is only offered to one that can ring.
    if (message === "phone") {
      try { ws.serializeAttachment({ ...ws.deserializeAttachment(), phone: true }); } catch {}
    }
  }

  hasPhone(uuid) {
    let sockets = [];
    try { sockets = this.state.getWebSockets(); } catch { return false; }
    return sockets.some((socket) => {
      try { const attached = socket.deserializeAttachment(); return attached?.uuid === uuid && attached.phone === true; }
      catch { return false; }
    });
  }

  webSocketClose(ws) { try { ws.close(); } catch {} }
  webSocketError(ws) { try { ws.close(1011, "socket error"); } catch {} }

  async fetch(request) {
    const url = new URL(request.url);
    const route = url.pathname.replace(/^\/social/, "");

    if (route === "/auth/begin" || route === "/auth/complete") {
      if (this.rateLimited(request)) {
        return json(
          { ok: false, message: "Too many sign-in attempts. Wait a minute and try again." },
          429
        );
      }
    }

    if (route === "/auth/begin") return json({ ok: true, ...(await this.store.beginAuth()) });

    // Only the worker itself can build a request for this host, after checking the moderator key.
    if (route.startsWith("/mod/")) {
      if (url.hostname !== "river.internal") return fail("Unknown social route.", 404);
      const [, , what, id, media] = route.split("/");
      if (what === "feed") {
        const feed = this.feed();
        if (id === "queue") return json(await feed.queue());
        if (id === "image") return json(await feed.staffImage(media));
        if (id === "act" && request.method === "POST") {
          const action = await request.json().catch(() => ({}));
          const operation = this.feedQueue.then(() => feed.act(action));
          this.feedQueue = operation.catch(() => {});
          return json(await operation);
        }
        return fail("Unknown social route.", 404);
      }
      if (what !== "reports") return fail("Unknown social route.", 404);
      if (!id) return json(await listReports(this.store));
      return json(media ? await reportMedia(this.store, id, media) : await readReport(this.store, id));
    }

    let body = {};
    if (request.method === "POST") {
      if (route.startsWith("/jam/")) {
        const reader = request.body?.getReader();
        let bytes = 0;
        const chunks = [];
        if (reader) while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          bytes += value.length;
          if (bytes > 96_000) { await reader.cancel(); return fail("Music Jam message is too large.", 413); }
          chunks.push(value);
        }
        const data = new Uint8Array(bytes);
        let offset = 0;
        for (const chunk of chunks) { data.set(chunk, offset); offset += chunk.length; }
        try { body = JSON.parse(new TextDecoder().decode(data)); } catch { return fail("Invalid Music Jam message.", 400); }
        if (!body || typeof body !== "object" || Array.isArray(body)) return fail("Invalid Music Jam message.", 400);
      } else body = await request.json().catch(() => ({}));
    }

    if (route === "/auth/complete") {
      const result = await this.store.completeAuth(String(body.name || ""), {
        uuid: String(body.uuid || ""),
        publicKey: String(body.publicKey || ""),
        publicKeySignature: String(body.publicKeySignature || ""),
        expiresAt: String(body.expiresAt || ""),
        nonce: String(body.nonce || body.serverId || ""),
        nonceSignature: String(body.nonceSignature || "")
      });
      return json(result, result.ok ? 200 : result.blocked ? 403 : 401);
    }

    // Everything past this point requires a verified session.
    /*
      A WebSocket handshake can also carry the token as a subprotocol. That is not a
      preference, it is the only option the launcher has: Node cannot set headers on a
      handshake, and a session token has no business in a URL where it would be logged.
      The in-game client is Java, can set headers, and uses Authorization like every
      other route here.
    */
    const offeredProtocols = (request.headers.get("Sec-WebSocket-Protocol") || "").split(",").map((value) => value.trim());
    const protocolToken = offeredProtocols.find((value) => value.startsWith("bearer."))?.slice("bearer.".length) || "";
    const token = (request.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "") || protocolToken || String(body.token || "");
    const session = await this.store.sessionFor(token);
    if (!session) return fail("Sign in again.", 401);

    const retryAfter = this.actionRetryAfter(session.uuid, route);
    if (retryAfter) return json(
      { ok: false, message: "You're doing that too quickly. Try again in a moment." },
      429,
      { "Retry-After": String(retryAfter) }
    );

    const target = normalizeUuid(body.uuid);

    if (route.startsWith("/jam/")) {
      if (request.method !== "POST") return fail("Expected POST.", 405);
      if (JSON.stringify(body).length > 70_000) return fail("Music Jam message is too large.", 413);
      const operation = this.jamQueue.then(async () => {
        let notices = [];
        const run = async (storage) => {
          notices = [];
          const store = Object.assign(Object.create(this.store), { storage });
          return new MusicJams(store, (uuid, payload) => notices.push([uuid, payload]), () => this.now()).handle(route, session, body);
        };
        const storage = this.store.storage;
        const result = storage.transaction ? await storage.transaction(run) : await run(storage);
        for (const [uuid, payload] of notices) this.push(uuid, payload);
        return result;
      });
      this.jamQueue = operation.catch(() => {});
      try { return json(await operation); }
      catch (error) { return fail(error.message); }
    }

    if (route.startsWith("/feed/")) {
      if (request.method !== "POST") return fail("Expected POST.", 405);
      // One at a time, so two likes or comments arriving together cannot overwrite each other.
      const operation = this.feedQueue.then(() => this.feed().handle(route, session, body));
      this.feedQueue = operation.catch(() => {});
      try { return json(await operation); }
      catch (error) { return fail(error.message); }
    }

    if (route.startsWith("/phone/")) {
      if (request.method !== "POST") return fail("Expected POST.", 405);
      const phone = new PhoneCalls(this.store, {
        push: (uuid, payload) => this.push(uuid, payload),
        hasPhone: (uuid) => this.hasPhone(uuid),
        ice: () => iceServers(this.env),
        now: () => this.now()
      });
      const operation = this.phoneQueue.then(() => phone.handle(route, session, body));
      this.phoneQueue = operation.catch(() => {});
      try { return json(await operation); }
      catch (error) { return fail(error.message); }
    }

    switch (route) {
      // Lets the worker resolve a session to a verified UUID (used for tester builds).
      case "/whoami":
        return json({ ok: true, uuid: session.uuid, name: session.name });
      case "/friends":
        return json(await this.store.friendList(session));
      case "/friends/request":
        return json(await this.store.sendFriendRequest(session, String(body.name || ""), String(body.uuid || "")));
      case "/friends/accept": {
        const result = await this.store.acceptFriendRequest(session, target);
        if (result.ok) this.push(target, { type: "friend-added", uuid: session.uuid, name: session.name });
        return json(result);
      }
      case "/friends/decline":
        return json(await this.store.declineFriendRequest(session, target));
      case "/friends/remove":
        return json(await this.store.removeFriend(session, target));
      case "/presence":
        return json(await this.store.heartbeat(session, {
          server: String(body.server || ""),
          shareServer: body.shareServer === true,
          status: String(body.status || "online"),
          playing: body.playing === true
        }));
      case "/blocked":
        return json(await this.store.blockedList(session));
      case "/block":
        return json(await this.store.block(session, target));
      case "/unblock":
        return json(await this.store.unblock(session, target));
      case "/report":
        return json(await this.store.report(session, target, String(body.reason || ""), body.messages));
      case "/report/keys":
        return json(await reportKeys(this.store, session, body.id, body.keys));
      case "/dm/send": {
        const result = await this.store.sendMessage(session, target, String(body.text || ""), body.e2e,
          { extra: body.extra, replyTo: body.replyTo, media: body.media });
        if (result.ok) this.push(target, { type: "dm", message: result.sent });
        return json(result);
      }
      case "/dm/edit":
      case "/dm/delete": {
        const result = route === "/dm/edit"
          ? await this.store.editMessage(session, target, String(body.id || ""), String(body.text || ""), body.e2e)
          : await this.store.deleteMessage(session, target, String(body.id || ""));
        if (result.ok) this.push(target, { type: "dm-edit", message: result.sent });
        return json(result);
      }
      case "/dm/media/put":
        return json(await putMedia(this.store, session, target, body.data));
      case "/dm/media/get":
        return json(await getMedia(this.store, session, target, body.id));
      case "/keys/publish":
        return json(await this.store.publishDeviceKey(session, body));
      case "/keys/get":
        return json(await this.store.deviceKeys(session, target));
      case "/dm/history":
        return json(await this.store.history(session, target, body.limit));
      /*
        A friend request or a direct message arrives here rather than being found by the
        next poll. The in-game client refreshed every ten seconds, so a message could sit
        unseen that long and the poll ran regardless of whether anything had happened.

        Authenticated by the same bearer token as every other route above: unlike Node,
        Java can set headers on a WebSocket handshake, so the session travels properly
        rather than being smuggled through the URL.
      */
      case "/ws": {
        if (request.headers.get("Upgrade") !== "websocket") return fail("Expected a WebSocket upgrade.", 426);
        const offered = (request.headers.get("Sec-WebSocket-Protocol") || "").split(",").map((value) => value.trim());
        if (!offered.includes(SOCIAL_PROTOCOL)) return fail("Not found.", 404);
        const pair = new WebSocketPair();
        const [client, server] = Object.values(pair);
        this.state.acceptWebSocket(server);
        // The identity lives on the socket, not in a field - see the constructor.
        try { server.serializeAttachment({ uuid: session.uuid, name: session.name }); } catch {}
        return new Response(null, {
          status: 101,
          webSocket: client,
          headers: { "Sec-WebSocket-Protocol": SOCIAL_PROTOCOL }
        });
      }
      default:
        return fail("Unknown social route.", 404);
    }
  }
}
