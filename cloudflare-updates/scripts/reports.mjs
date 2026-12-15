#!/usr/bin/env node
/*
  Reads reported chats. River only stores them encrypted; a report brings the keys for that
  one chat, and this decrypts it on your PC.

    node scripts/reports.mjs            list reports
    node scripts/reports.mjs <id>       write one report as a web page

  Needs MODERATION_KEY, from the environment or secrets.env. The pages hold private chats:
  they are written to RiverReports in your home folder, never into the repository.
*/
import { createDecipheriv } from "node:crypto";
import { existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";
import { pathToFileURL } from "node:url";

const RATE = 16000;
const STEP = [7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130,
  143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552,
  1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635,
  13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767];
const INDEX = [-1, -1, -1, -1, 2, 4, 6, 8];

const plain = (uuid) => String(uuid || "").replace(/-/g, "").toLowerCase();
const escape = (text) => String(text ?? "").replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
const when = (ms) => (ms ? new Date(ms).toISOString().replace("T", " ").slice(0, 19) + " UTC" : "");

function gcm(key, iv, data, aad) {
  const decipher = createDecipheriv("aes-256-gcm", key, iv);
  if (aad) decipher.setAAD(Buffer.from(aad));
  decipher.setAuthTag(data.subarray(data.length - 16));
  return Buffer.concat([decipher.update(data.subarray(0, data.length - 16)), decipher.final()]);
}

/** The text inside one sealed part, or null when there is no key for it. */
export function unseal(sealed, from, to, keys) {
  try {
    const envelope = JSON.parse(sealed);
    const key = keys?.[envelope.iv];
    if (!key) return null;
    return gcm(Buffer.from(key, "base64"), Buffer.from(envelope.iv, "base64"), Buffer.from(envelope.c, "base64"),
      `river-dm-v1|${plain(from)}|${plain(to)}`).toString("utf8");
  } catch {
    return null;
  }
}

/** A voice message as a WAV file. */
export function toWav(note) {
  const count = Math.max(0, Math.min(note.length >= 4 ? note.readUInt32LE(0) : 0, (note.length - 4) * 2));
  const wav = Buffer.alloc(44 + count * 2);
  wav.write("RIFF", 0);
  wav.writeUInt32LE(36 + count * 2, 4);
  wav.write("WAVEfmt ", 8);
  wav.writeUInt32LE(16, 16);
  wav.writeUInt16LE(1, 20);
  wav.writeUInt16LE(1, 22);
  wav.writeUInt32LE(RATE, 24);
  wav.writeUInt32LE(RATE * 2, 28);
  wav.writeUInt16LE(2, 32);
  wav.writeUInt16LE(16, 34);
  wav.write("data", 36);
  wav.writeUInt32LE(count * 2, 40);
  let value = 0;
  let index = 0;
  for (let i = 0; i < count; i += 1) {
    const code = (note[4 + (i >> 1)] >> (i % 2 ? 4 : 0)) & 15;
    const step = STEP[index];
    let change = step >> 3;
    if (code & 4) change += step;
    if (code & 2) change += step >> 1;
    if (code & 1) change += step >> 2;
    value = Math.max(-32768, Math.min(32767, value + (code & 8 ? -change : change)));
    index = Math.max(0, Math.min(STEP.length - 1, index + INDEX[code & 7]));
    wav.writeInt16LE(value, 44 + i * 2);
  }
  return wav;
}

/** One version of a message: what it says, and any photo, recording or place with it. */
async function render(version, message, keys, fetchMedia) {
  let html = "";
  if (version.e2e) {
    const text = unseal(version.e2e, message.from, message.to, keys);
    html += text === null ? "<i>Could not be opened: the reporter's app had no key for it.</i>" : `<p>${escape(text)}</p>`;
  } else {
    html += `<p>${escape(version.text)}</p><small>Sent without encryption.</small>`;
  }
  if (!version.extra) return html;

  let attach;
  try { attach = JSON.parse(unseal(version.extra, message.from, message.to, keys)); } catch { attach = null; }
  if (!attach) return html + "<i>Attachment could not be opened.</i>";
  if (attach.kind === "loc") {
    return html + `<p>Location: ${escape(`${attach.x} ${attach.y} ${attach.z} ${attach.dim} ${attach.server || ""}`)}</p>`;
  }
  try {
    const sealed = await fetchMedia(String(attach.media));
    const bytes = gcm(Buffer.from(attach.key, "base64"), Buffer.from(attach.iv, "base64"), sealed);
    if (attach.kind === "photo") return html + `<img src="data:image/jpeg;base64,${bytes.toString("base64")}" alt="Photo">`;
    if (attach.kind === "voice") return html + `<audio controls src="data:audio/wav;base64,${toWav(bytes).toString("base64")}"></audio>`;
    return html + `<i>Unknown attachment: ${escape(attach.kind)}</i>`;
  } catch {
    return html + "<i>The photo or recording could not be opened.</i>";
  }
}

export async function page({ report, messages }, fetchMedia) {
  const names = { [plain(report.by)]: report.byName || "Reporter", [plain(report.target)]: report.targetName || "Reported player" };
  const rows = [];
  for (const message of messages) {
    let body = "";
    for (const old of message.old || []) {
      body += `<div class="old"><small>Before an edit, ${escape(when(old.at))}</small>${await render(old, message, report.keys, fetchMedia)}</div>`;
    }
    if (message.deleted && message.gone) {
      body += `<div class="old"><small>Deleted by the sender. It said:</small>${await render(message.gone, message, report.keys, fetchMedia)}</div>`;
    } else {
      body += await render(message, message, report.keys, fetchMedia);
    }
    const side = plain(message.from) === plain(report.by) ? "reporter" : "reported";
    rows.push(`<article class="${side}"><header>${escape(names[plain(message.from)] || message.from)} · ${escape(when(message.at))}`
      + `${message.editedAt ? " · edited " + escape(when(message.editedAt)) : ""}</header>${body}</article>`);
  }
  return `<!doctype html><meta charset="utf-8">`
    + `<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src data:; media-src data:; style-src 'unsafe-inline'">`
    + `<title>River report</title><style>body{font:15px system-ui;max-width:640px;margin:24px auto;padding:0 12px;background:#0d0e11;color:#f3f4f6}`
    + `article{border:1px solid #2a2d35;padding:8px 12px;margin:8px 0}article.reported{border-left:3px solid #ff5c5c}header,small{color:#9aa0ac;font-size:12px}`
    + `p{white-space:pre-wrap;word-break:break-word;margin:6px 0}img{max-width:100%}.old{opacity:.65;border-bottom:1px dashed #444;margin-bottom:6px}</style>`
    + `<h2>${escape(names[plain(report.by)])} reported ${escape(names[plain(report.target)])}</h2>`
    + `<p>${escape(when(report.at))}<br>Reason: ${escape(report.reason)}<br>Reported player's id: ${escape(report.target)}</p>`
    + (report.keys ? "" : "<p><b>This report came without keys, so only the reporter's own copy of the last messages is readable.</b></p>"
      + (report.reporterCopy || []).map((m) => `<article><header>${escape(names[plain(m.from)] || m.from)} · ${escape(when(m.at))}</header><p>${escape(m.text)}</p></article>`).join(""))
    + rows.join("");
}

async function main() {
  let key = process.env.MODERATION_KEY || "";
  for (const file of [process.env.RIVER_SECRETS, "secrets.env", "../secrets.env"]) {
    if (!key && file && existsSync(file)) {
      key = /^\s*(?:export\s+)?MODERATION_KEY\s*=\s*"?([^"\r\n]+)"?/m.exec(readFileSync(file, "utf8"))?.[1].trim() || "";
    }
  }
  if (!key) throw new Error("Set MODERATION_KEY (environment or secrets.env).");

  const base = process.env.RIVER_BASE || "https://updates.riverclient.xyz";
  const get = async (path) => {
    const response = await fetch(`${base}/admin/reports${path}`, { headers: { Authorization: `Bearer ${key}` } });
    if (!response.ok) throw new Error(`River answered ${response.status}.`);
    const reply = await response.json();
    if (!reply.ok) throw new Error(reply.message || "River refused that.");
    return reply;
  };

  const id = process.argv[2];
  if (!id) {
    const { reports } = await get("");
    if (!reports.length) console.log("No reports.");
    for (const r of reports) console.log(`${r.id}  ${when(r.at)}  ${r.byName} reported ${r.targetName || r.target}: ${r.reason}`);
    return;
  }

  const found = await get(`/${encodeURIComponent(id)}`);
  const html = await page(found, async (media) =>
    Buffer.from((await get(`/${encodeURIComponent(id)}/${encodeURIComponent(media)}`)).data, "base64"));
  const folder = join(homedir(), "RiverReports");
  mkdirSync(folder, { recursive: true });
  const out = join(folder, `${found.report.id}.html`);
  writeFileSync(out, html);
  console.log(out);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  main().catch((error) => { console.error(error.message); process.exit(1); });
}
