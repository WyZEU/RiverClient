/*
  Photos and voice messages between friends, and reports that moderators can read.

  River cannot read sealed messages or media. A report snapshots the whole conversation,
  with edited and deleted messages, and asks the reporter's app for the content key of each
  part. Moderators then decrypt River's own stored copy with those keys, so what they read
  is what was sent. No other conversation becomes readable.
*/

/** One photo or voice message, encrypted by the sender before it gets here. */
export const MAX_MEDIA_BYTES = 512 * 1024;
export const MAX_MEDIA_PER_CHAT = 100;
/** Uploaded but not yet sent; older ones are thrown away. */
const MAX_UNSENT = 3;
const MAX_REPORTS = 500;
/** Report logs are split so no single stored value gets near the storage limit. */
const LOG_CHUNK_CHARS = 500_000;

export const pairOf = (a, b) => [a, b].sort().join("|");
const blobKey = (pair, id) => `md:${pair}:${id}`;
const indexKey = (pair) => `mdi:${pair}`;
const reportKey = (id) => `rp:${id}`;
const logKey = (id, part) => `rpl:${id}:${part}`;
const REPORT_LIST = "rpi";

const fromBase64 = (value) => Uint8Array.from(atob(value), (c) => c.charCodeAt(0));
const toBase64 = (bytes) => {
  let text = "";
  for (let i = 0; i < bytes.length; i += 0x8000) text += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  return btoa(text);
};

/** A stored message as the two players may see it: no earlier versions, nothing deleted. */
export function shown(message) {
  const { old, gone, media, ...rest } = message;
  return rest;
}

export async function putMedia(store, session, to, data) {
  const problem = await store.cannotMessage(session, to);
  if (problem) return { ok: false, message: problem };
  if (typeof data !== "string" || !data || data.length > Math.ceil(MAX_MEDIA_BYTES / 3) * 4) {
    return { ok: false, message: "That is too big to send." };
  }
  let bytes;
  try { bytes = fromBase64(data); } catch { return { ok: false, message: "Could not read that upload." }; }

  const pair = pairOf(session.uuid, to);
  let index = await store.get(indexKey(pair), []);
  const unsent = index.filter((entry) => !entry.used && entry.by === session.uuid);
  const drop = new Set(unsent.slice(0, Math.max(0, unsent.length - MAX_UNSENT + 1)).map((entry) => entry.id));
  const spare = index.filter((entry) => !entry.held && !drop.has(entry.id));
  const over = index.length - drop.size + 1 - MAX_MEDIA_PER_CHAT;
  if (over > spare.length) return { ok: false, message: "This chat cannot hold more photos or voice messages." };
  for (const entry of spare.slice(0, Math.max(0, over))) drop.add(entry.id);
  for (const id of drop) await store.storage.delete(blobKey(pair, id));

  const id = crypto.randomUUID();
  index = index.filter((entry) => !drop.has(entry.id));
  index.push({ id, by: session.uuid, at: store.now(), used: false, held: false });
  await store.put(blobKey(pair, id), bytes);
  await store.put(indexKey(pair), index);
  return { ok: true, media: id };
}

export async function getMedia(store, session, other, id) {
  // The pair is built from the session, so only the two players can name this blob.
  const bytes = await store.get(blobKey(pairOf(session.uuid, other), String(id || "")), null);
  return bytes ? { ok: true, data: toBase64(bytes) } : { ok: false, message: "This is no longer available." };
}

/** Ties an upload to the message that sends it. */
export async function claimMedia(store, session, to, id) {
  const pair = pairOf(session.uuid, to);
  const index = await store.get(indexKey(pair), []);
  const entry = index.find((item) => item.id === id && item.by === session.uuid && !item.used);
  if (!entry) return false;
  entry.used = true;
  await store.put(indexKey(pair), index);
  return true;
}

/** Deletes the media of messages that have dropped out of the history. */
export async function dropMedia(store, pair, ids) {
  if (!ids.length) return;
  const index = await store.get(indexKey(pair), []);
  const gone = new Set(index.filter((entry) => ids.includes(entry.id) && !entry.held).map((entry) => entry.id));
  for (const id of gone) await store.storage.delete(blobKey(pair, id));
  await store.put(indexKey(pair), index.filter((entry) => !gone.has(entry.id)));
}

/** Every sealed part of a message, current and past. */
function sealedParts(message) {
  const versions = [message, ...(message.old || []), ...(message.gone ? [message.gone] : [])];
  return versions.flatMap((version) => [version.e2e, version.extra])
    .filter(Boolean)
    .map((e2e) => ({ from: message.from, to: message.to, e2e }));
}

/** Snapshots the conversation for moderators. Media in it is kept from then on. */
export async function fileReport(store, session, target, details) {
  const messages = await store.conversation(session.uuid, target);
  const id = crypto.randomUUID();

  let part = [];
  let size = 0;
  let parts = 0;
  for (const message of messages) {
    part.push(message);
    size += JSON.stringify(message).length;
    if (size >= LOG_CHUNK_CHARS) {
      await store.put(logKey(id, parts++), part);
      part = [];
      size = 0;
    }
  }
  if (part.length) await store.put(logKey(id, parts++), part);

  const pair = pairOf(session.uuid, target);
  const index = await store.get(indexKey(pair), []);
  for (const entry of index) entry.held = entry.held || entry.used;
  if (index.length) await store.put(indexKey(pair), index);

  await store.put(reportKey(id), {
    ...details, id, by: session.uuid, byName: session.name, target, at: store.now(), parts, count: messages.length, keys: null
  });
  const list = await store.get(REPORT_LIST, []);
  list.push(id);
  await store.put(REPORT_LIST, list.slice(-MAX_REPORTS));

  return { id, sealed: messages.flatMap(sealedParts) };
}

/** The content keys for one report, from the player who filed it. Accepted once. */
export async function reportKeys(store, session, id, keys) {
  const report = await store.get(reportKey(String(id || "")), null);
  if (!report || report.by !== session.uuid || report.keys) return { ok: false, message: "No report to add to." };
  if (!keys || typeof keys !== "object" || Array.isArray(keys)) return { ok: false, message: "Invalid report." };
  const clean = Object.entries(keys).slice(0, 12_000)
    .filter(([iv, key]) => iv.length <= 32 && typeof key === "string" && key.length <= 64);
  await store.put(reportKey(report.id), { ...report, keys: Object.fromEntries(clean) });
  return { ok: true, message: "Report submitted." };
}

// ---------------------------------------------------------------- moderators only

export async function listReports(store) {
  const reports = [];
  for (const id of (await store.get(REPORT_LIST, [])).slice().reverse()) {
    const report = await store.get(reportKey(id), null);
    if (!report) continue;
    const { keys, reporterCopy, recent, ...summary } = report;
    reports.push({ ...summary, hasKeys: Boolean(keys) });
  }
  return { ok: true, reports };
}

export async function readReport(store, id) {
  const report = await store.get(reportKey(String(id || "")), null);
  if (!report) return { ok: false, message: "No such report." };
  const messages = [];
  for (let part = 0; part < (report.parts || 0); part += 1) messages.push(...await store.get(logKey(report.id, part), []));
  return { ok: true, report, messages };
}

export async function reportMedia(store, reportId, mediaId) {
  const report = await store.get(reportKey(String(reportId || "")), null);
  if (!report) return { ok: false, message: "No such report." };
  return getMedia(store, { uuid: report.by }, report.target, mediaId);
}
