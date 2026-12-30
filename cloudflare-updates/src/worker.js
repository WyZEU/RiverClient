// CORS is scoped to the website, which is the only browser caller: it reads
// /latest.json, /presence/count and /downloads/. The launcher fetches from the
// Electron main process and the in-game client from Java, and neither enforces
// CORS, so narrowing this cannot break them. It does stop an arbitrary page from
// reading authenticated /social responses with a stolen session token.
const SITE_ORIGIN = "https://riverclient.xyz";
import { macDownloadResponse } from "./macos-downloads.js";
import { testerUuids } from "./testers.js";

const securityHeaders = {
  // The custom domain is HTTPS-only; tell browsers never to try plaintext.
  "Strict-Transport-Security": "max-age=31536000; includeSubDomains",
  "X-Content-Type-Options": "nosniff",
  "X-Frame-Options": "DENY",
  "Referrer-Policy": "no-referrer",
  // Nothing here is a document, so no script/style/frame source is ever legitimate.
  "Content-Security-Policy": "default-src 'none'; frame-ancestors 'none'"
};

const DASHBOARD_ORIGIN = "https://river-stats.pages.dev";

const headers = {
  "Access-Control-Allow-Origin": SITE_ORIGIN,
  "Access-Control-Allow-Methods": "GET, HEAD, POST, OPTIONS",
  // Authorization is needed so social clients can present their session token.
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
  "Cache-Control": "no-store",
  ...securityHeaders
};

export { Social } from "./social.js";

const discordInviteUrl = "https://discord.gg/neQzwBTvp3";
const publicUpdateBaseUrl = "https://updates.riverclient.xyz";

// The bucket also contains private crash reports. Only published release objects
// may be fetched through the public /downloads/ route.
/*
  An app package over Wrangler's 300 MiB upload limit only exists in R2 as numbered parts
  (River-Client-App-<v>.zip.001, .002, ...). Launchers from before the split only know the
  single packageUrl, and without this they had nothing to fall back to, which is how the
  0.1.9.3 launchers froze on 0.1.9.3.1. So a request for the whole zip that is not in the
  bucket is answered by streaming its parts back to back. The launcher still checks the
  whole-file hash from the manifest, so a bad join fails the update instead of installing.

  No Range support: only old launchers ask for this URL, and they always take it whole.
*/
export function joinedPackagePartKey(key, index) {
  return `${key}.${String(index).padStart(3, "0")}`;
}

async function serveJoinedPackage(env, ctx, key, headers) {
  if (!key.endsWith(".zip")) return null;
  const parts = [];
  for (let index = 1; index <= 50; index += 1) {
    const part = await env.UPDATES.head(joinedPackagePartKey(key, index));
    if (!part) break;
    parts.push(part);
  }
  if (!parts.length) return null;

  const total = parts.reduce((sum, part) => sum + part.size, 0);
  const { readable, writable } = new FixedLengthStream(total);
  const pump = (async () => {
    try {
      for (const part of parts) {
        const object = await env.UPDATES.get(part.key);
        if (!object) throw new Error(`Package part ${part.key} disappeared mid-download.`);
        await object.body.pipeTo(writable, { preventClose: true });
      }
      await writable.close();
    } catch (error) {
      await writable.abort(error).catch(() => {});
    }
  })();
  ctx.waitUntil(pump);

  const filename = (key.split("/").pop() || "").replace(/[^A-Za-z0-9._-]/g, "") || "River-Client-App.zip";
  return new Response(readable, {
    headers: {
      ...headers,
      "Content-Type": "application/zip",
      "Content-Disposition": `attachment; filename="${filename}"`,
      "Content-Length": String(total)
    }
  });
}

export function isPublicDownloadKey(key) {
  if (key === "River-Client-Setup.exe" || key === "River-Client-Linux.tar.gz") return true;
  const parts = key.split("/");
  return parts.length >= 3
    && parts[0] === "releases"
    && /^[0-9][A-Za-z0-9.+_-]{0,49}$/.test(parts[1])
    && parts.slice(2).every((part) => part && part !== "." && part !== ".." && !/[\\\x00-\x1f\x7f]/.test(part));
}

export function publishedInstallerTarget(manifest) {
  try {
    const target = new URL(manifest?.installerUrl);
    const key = decodeURIComponent(target.pathname.slice("/downloads/".length));
    return target.origin === publicUpdateBaseUrl && !target.username && !target.password && !target.search && !target.hash
      && target.pathname.startsWith("/downloads/releases/") && isPublicDownloadKey(key)
      && key.endsWith("/River-Client-Setup.exe") ? target.href : null;
  } catch { return null; }
}

export function publishedLinuxTarget(manifest) {
  try {
    const target = new URL(manifest?.linuxUrl);
    const key = decodeURIComponent(target.pathname.slice("/downloads/".length));
    return target.origin === publicUpdateBaseUrl && !target.username && !target.password && !target.search && !target.hash
      && target.pathname.startsWith("/downloads/releases/") && isPublicDownloadKey(key)
      && key.endsWith(`/River-Client-Linux-${manifest.version}.tar.gz`) ? target.href : null;
  } catch { return null; }
}

// A remote River user is considered "present" for this many ms after their last
// ping. KV's minimum expirationTtl is 60s, so entries are GC'd at 60s but filtered
// out of the roster sooner than that here.
const PRESENCE_FRESH_MS = 30_000;

/*
  Offered by the launcher on its presence socket and echoed back, which is what completes
  the handshake and doubles as the gate on the route. Separate from the update push
  protocol because the two sockets are different shapes: that one is an anonymous fanout
  to everybody, this one belongs to one signed-in player.
*/
const PRESENCE_PROTOCOL = "river.presence.v1";

/** Availability a player can broadcast. "invisible" is never stored - see /presence/status. */
const STATUS_VALUES = new Set(["online", "idle", "dnd", "invisible"]);

import { Referrals, referralSlug } from "./referrals.js";
import { Metrics } from "./metrics.js";
import { scrubCrashReport, crashReportId, MAX_CRASH_BYTES } from "./crash.js";
import { MAX_SCREENSHOT_BYTES, imageKind, isScreenshotId, screenshotId, screenshotPage } from "./screenshots.js";
import { Cosmetics, compactUuid, gatedCosmetics, normalizeUuid } from "./cosmetics.js";
import { Broadcast, PUSH_PROTOCOL } from "./broadcast.js";
import { blockedUuids } from "./blocklist.js";
import { feedPage } from "./feed-page.js";
import { tebexAction, tebexCheckout, tebexSignatureValid } from "./tebex.js";
import { FREE_PETS, isOrderId, PLUS_PETS, PLUS_WINGS, startStoreCheckout, STORE_PETS, storeCorsOrigin, storePayment, WING_COSMETICS, wingPair } from "./store.js";
import { CURSEFORGE_PREFIX, curseForgeProxy } from "./curseforge-proxy.js";
import { compareVersions, effectiveMinimum, readPolicy, releaseVersions, versionStatus, writePolicy } from "./update-policy.js";

export { Referrals, Metrics, Cosmetics, Broadcast };

/*
  Counting must never be able to fail a request. Everything measured here is a side effect
  of something the user actually wanted - a download, an update check, a launch - and a
  bookkeeping error is not a reason to take that away from them. waitUntil also keeps the
  write off the response path, so nothing waits on the Durable Object.
*/
function recordMetric(env, ctx, kind, request, extra = {}) {
  if (!env.METRICS_DO) return;
  const task = (async () => {
    try {
      const stub = env.METRICS_DO.get(env.METRICS_DO.idFromName("global"));
      await stub.fetch(`https://metrics/record?kind=${kind}`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          // request.cf and the UA do not survive into the stub call, so the few fields
          // the DO reads are forwarded explicitly.
          "User-Agent": request.headers.get("User-Agent") || "",
          "CF-Connecting-IP": request.headers.get("CF-Connecting-IP") || "",
          // A launcher that knows its own install id sends it, and the DO counts by that
          // instead of by address. Absent for downloads, which come from a browser.
          "X-River-Install": request.headers.get("X-River-Install") || ""
        },
        body: JSON.stringify({ ...extra, country: request.cf?.country || "" })
      });
    } catch {}
  })();
  if (ctx?.waitUntil) ctx.waitUntil(task);
}

/** Only the launcher's own update poll is an update check; the website reads this too. */
function isLauncher(request) {
  return /RiverClientLauncher\//.test(request.headers.get("User-Agent") || "");
}

/**
 * Compares two secrets without leaking, through how long the comparison took, how much of
 * one matched.
 *
 * `a === b` on a string stops at the first differing character, so in principle the time
 * it takes reveals the length of the matching prefix, and a secret can be recovered one
 * character at a time rather than guessed whole. Over the public internet that measurement
 * is buried in network noise and this is close to theoretical, but the fix is four lines.
 *
 * Both sides are hashed first so the digests are always the same length, and the whole
 * digest is always walked - the loop cannot exit early even when it already knows.
 */
async function secretsMatch(a, b) {
  if (!a || !b) return false;
  const encoder = new TextEncoder();
  const [left, right] = await Promise.all([
    crypto.subtle.digest("SHA-256", encoder.encode(a)),
    crypto.subtle.digest("SHA-256", encoder.encode(b))
  ]);
  const x = new Uint8Array(left);
  const y = new Uint8Array(right);
  let diff = 0;
  for (let i = 0; i < x.length; i++) diff |= x[i] ^ y[i];
  return diff === 0;
}

/*
  Shared gate for the dashboard's routes. The dashboard is not on riverclient.xyz, so the
  site-wide CORS origin does not cover it; rather than widen that for everything, these
  routes answer to the dashboard's own origin and nothing else, so a page elsewhere cannot
  read them even holding the key.
*/
async function adminGate(request, env, expected = env.REFERRAL_STATS_KEY || "") {
  const origin = request.headers.get("Origin") || "";
  const allowed = origin === DASHBOARD_ORIGIN || origin.endsWith(".river-stats.pages.dev");
  const adminHeaders = {
    ...headers,
    "Access-Control-Allow-Origin": allowed ? origin : SITE_ORIGIN,
    "Vary": "Origin"
  };

  const key = (request.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "").trim();

  /*
    The key is checked before the rate limiter is consulted, and a correct key is never
    turned away.

    Doing it the other way round locks the owner out of their own dashboard: the limit is
    per address, so eight mistyped attempts from the machine that holds the real key shut
    that machine out for a quarter of an hour. Refusing a request that proved it holds the
    secret buys nothing anyway - the limiter exists to make wrong guesses expensive, and a
    right answer is not a guess.

    A correct key also clears the record, so a fumbled password manager followed by a
    correct paste leaves nothing behind.
  */
  const ok = await secretsMatch(key, expected);
  let lockedOut = false;

  if (env.METRICS_DO) {
    try {
      const stub = env.METRICS_DO.get(env.METRICS_DO.idFromName("global"));
      const probe = await stub.fetch("https://metrics/gate", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          ip: request.headers.get("CF-Connecting-IP") || "",
          failed: !ok,
          clear: ok
        })
      });
      lockedOut = !ok && (await probe.json())?.lockedOut === true;
    } catch {
      // A broken counter must not refuse anyone. Failing open here only costs rate
      // limiting; the key check above has already decided whether this caller is allowed.
    }
  }

  return { ok, lockedOut, headers: adminHeaders };
}

const latestManifest = {
  "name": "River Client",
  "version": "0.3.0",
  "minimumVersion": "0.1.7",
  "required": false,
  "publishedAt": "2026-11-15T10:46:32.662Z",
  "pageUrl": "https://riverclient.xyz/",
  "installerUrl": "https://updates.riverclient.xyz/downloads/River-Client-Setup.exe",
  "portableUrl": "https://updates.riverclient.xyz/downloads/releases/0.3.0/River-Client-Portable-0.3.0.exe",
  "linuxUrl": "https://updates.riverclient.xyz/downloads/River-Client-Linux.tar.gz",
  "packageUrl": "https://updates.riverclient.xyz/downloads/releases/0.3.0/River-Client-App-0.3.0.zip",
  "packageParts": [
    {
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/River-Client-App-0.3.0.zip.001",
      "size": 262144000,
      "sha256": "c347c0c381cc86c8edda4779e1e5bf86e3536fcbfefa72d9fce206a749939edf"
    },
    {
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/River-Client-App-0.3.0.zip.002",
      "size": 46319114,
      "sha256": "887b7a577868c712554b718e2ed3fbe0a7d7c60f2c7585f34dd067fc71eff01f"
    }
  ],
  "fileManifestUrl": "https://updates.riverclient.xyz/downloads/releases/0.3.0/file-manifest.json",
  "appFileManifestUrl": "https://updates.riverclient.xyz/downloads/releases/0.3.0/file-manifest.json",
  "appFileBaseUrl": "https://updates.riverclient.xyz/downloads/releases/0.3.0/app/",
  "fileCount": 80,
  "files": {
    "installer": {
      "name": "River-Client-Setup.exe",
      "size": 244247707,
      "sha256": "01f50579efa1ff96d3a4430e98427f0398d07c00df198c1d3b1badd0980f9ebd"
    },
    "portable": {
      "name": "River-Client-Portable-0.3.0.exe",
      "size": 255848177,
      "sha256": "53301024ae15a46b5f21a1f0115e0d2f1146d74a6836a80a64c693c86fa38d80"
    },
    "linux": {
      "name": "River-Client-Linux-0.3.0.tar.gz",
      "size": 266855315,
      "sha256": "c5f5d635fae5d8201532f7c808fb771d4756eb56de890d48599547944e853836"
    },
    "package": {
      "name": "River-Client-App-0.3.0.zip",
      "size": 308463114,
      "sha256": "8218736a3f5d7516ff20730dfcaed6cb0a2b4c016f57a4d6a69698fc0ca02ab4"
    },
    "fileManifest": {
      "name": "file-manifest.json",
      "size": 24723,
      "sha256": "4029dc7d26d51aa2f55c64d0b5311d791b510596b1614d2df46412e44dd6a45a",
      "count": 80
    }
  },
  "mods": [
    {
      "minecraft": "26.3",
      "name": "clientcore-0.3.0+26.3.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B26.3.jar",
      "size": 34510170,
      "sha256": "3ba3df388d2a3eab8b2a169961aef12e1676c7f0da980c8ece93fe2b1ed13b23"
    },
    {
      "minecraft": "26.2",
      "name": "clientcore-0.3.0+26.2.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B26.2.jar",
      "size": 34505575,
      "sha256": "2835f1cae07b2739be097756726a846b565d3f14f8397da52c8de7f3d57f9b67"
    },
    {
      "minecraft": "26.1.2",
      "name": "clientcore-0.3.0+26.1.2.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B26.1.2.jar",
      "size": 34507235,
      "sha256": "c0bc1b7cf213057dba7aef29782c63585b90322c2bb9a1e84d96b81e4f71c688"
    },
    {
      "minecraft": "1.21.11",
      "name": "clientcore-0.3.0+1.21.11.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B1.21.11.jar",
      "size": 34560963,
      "sha256": "476e8d5edc7898528981f465a1661830703b666376322bffb1412c57eaae5018"
    },
    {
      "minecraft": "1.21.10",
      "name": "clientcore-0.3.0+1.21.10.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B1.21.10.jar",
      "size": 34550230,
      "sha256": "26d38732292c54eb864b831da3f77cda86bde3c4e39ce2e3d6cb59c7754ac298"
    },
    {
      "minecraft": "1.21.8",
      "name": "clientcore-0.3.0+1.21.8.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B1.21.8.jar",
      "size": 34545033,
      "sha256": "ee397b4ebbfb88d32555e895a3448d84edafcc3949089c27dad0647c3ae15494"
    },
    {
      "minecraft": "1.21.7",
      "name": "clientcore-0.3.0+1.21.7.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B1.21.7.jar",
      "size": 34545032,
      "sha256": "70aca47691fda7dbb449fa12e9344abc92842f31f170b5046ec37ae23e9effbd"
    },
    {
      "minecraft": "1.21.6",
      "name": "clientcore-0.3.0+1.21.6.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B1.21.6.jar",
      "size": 34545034,
      "sha256": "0cc64d479f3cacda2bd5e8ff0e4a16f1f30fd39e616538d56664393ec6c3a5d0"
    },
    {
      "minecraft": "1.21.5",
      "name": "clientcore-0.3.0+1.21.5.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B1.21.5.jar",
      "size": 34537149,
      "sha256": "1eacf4e2978d16f08bde10258c3bc1422be0379ee44aacf1f46bf6ffd941faba"
    },
    {
      "minecraft": "1.21.4",
      "name": "clientcore-0.3.0+1.21.4.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B1.21.4.jar",
      "size": 34535799,
      "sha256": "1587432dfba29e9a85f07832ccf3f6b52eac58d969c548444f4ea2459063dbe6"
    },
    {
      "minecraft": "1.21.3",
      "name": "clientcore-0.3.0+1.21.3.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B1.21.3.jar",
      "size": 34535734,
      "sha256": "ba776572abe497c368baf076c882fcf9a91700160cd27b119e3ccc112b8f2e75"
    },
    {
      "minecraft": "1.21.2",
      "name": "clientcore-0.3.0+1.21.2.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B1.21.2.jar",
      "size": 34535733,
      "sha256": "e4bf43cefca1a03c863bd6df4a1b911527c3071d2b545b493cb0d3beb1840cc9"
    },
    {
      "minecraft": "1.21.1",
      "name": "clientcore-0.3.0+1.21.1.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B1.21.1.jar",
      "size": 34536146,
      "sha256": "917c8bbb5f5cc2c8e5e9d3d6ee9419bed646a86c593d881de93cd41e2059d042"
    },
    {
      "minecraft": "1.21",
      "name": "clientcore-0.3.0+1.21.jar",
      "url": "https://updates.riverclient.xyz/downloads/releases/0.3.0/mod/clientcore-0.3.0%2B1.21.jar",
      "size": 34536143,
      "sha256": "247dcfa4cd20a191fc797060a523dc72ec97ac85ebfe92cd39cfefdcdeb492d2"
    }
  ],
  "changelog": {
    "version": "0.3.0",
    "title": "River Client 0.3.0",
    "summary": "A cleaner River menu, a Keybinds page, performance mods by default, 26.3 launching again, and the lyrics crash fixed.",
    "items": [
      "New: The River menu uses a smooth font and quieter cards. The Minecraft styles keep the pixel font.",
      "New: Clicking a module in the HUD editor opens its settings beside it, so changes show in place.",
      "New: Every River instance gets Sodium, Lithium, FerriteCore, ImmediatelyFast, Entity Culling and more once, on its next launch. Remove any of them and they stay removed. Skipped with OptiFine.",
      "New: Usage stats switch in launcher Settings.",
      "New: Keybinds page in the River menu. Every River key in one list, and the menu key can be changed.",
      "New: Custom Text module. Your own lines with live values like {fps} and {ping}.",
      "New: Teleport to a waypoint, when the server lets you use /tp.",
      "New: Realms button on River's main menu.",
      "New: HUD modules pushed against each other join into one panel.",
      "Improved: Start typing anywhere in the River menu to search, and it opens where you left it.",
      "Improved: River costs less FPS. Glass blur and Coordinates were the most expensive parts.",
      "Improved: River no longer reads your login token itself, and the launcher no longer has old certificate code, so fewer scanners flag it.",
      "Fixed: 26.3 instances not starting with \"1 confirmed mod compatibility issue\".",
      "Fixed: The game crashing on 26.3 when lyrics or waypoint names showed new letters.",
      "Fixed: Time Changer, module icons on the title screen, the cape in the main menu preview, GUI scale after leaving full screen, and River's HUD showing in Flashback replays.",
      "Fixed: Cancelling a launch before the game starts.",
      "Improved: Launcher updates are signed, so an altered update list is ignored."
    ]
  },
  "notes": "A cleaner River menu, a Keybinds page, performance mods by default, 26.3 launching again, and the lyrics crash fixed.",
  "signature": "4XprrzYAJkm8V29vbpEwJRBXa/eaWdg9YiVptZl4AfSBFYqysd6C1idbGI1HQjV7KE8GRpcp+1hFwVyYpLxDDQ=="
};

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    if (url.pathname === "/store/checkout" || url.pathname === "/store/order") {
      const origin = storeCorsOrigin(request, env);
      const cors = {
        ...securityHeaders,
        "Cache-Control": "no-store",
        "Vary": "Origin",
        "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
        "Access-Control-Allow-Headers": "Content-Type"
      };
      if (origin) cors["Access-Control-Allow-Origin"] = origin;
      if (request.method === "OPTIONS") return new Response(null, { status: origin ? 204 : 403, headers: cors });
      if (!origin) return Response.json({ ok: false }, { status: 403, headers: cors });
      if (!env.COSMETICS_DO) return Response.json({ ok: false }, { status: 503, headers: cors });

      const stub = env.COSMETICS_DO.get(env.COSMETICS_DO.idFromName("global"));
      let result;
      if (url.pathname === "/store/checkout" && request.method === "POST") {
        result = await startStoreCheckout(request, env, stub);
      } else if (url.pathname === "/store/order" && request.method === "GET") {
        const id = url.searchParams.get("id");
        if (!isOrderId(id)) return Response.json({ ok: false }, { status: 400, headers: cors });
        result = await stub.fetch(`https://cosmetics/store/order?id=${id}`);
      } else {
        return Response.json({ ok: false }, { status: 405, headers: cors });
      }
      const responseHeaders = new Headers(result.headers);
      for (const [key, value] of Object.entries(cors)) responseHeaders.set(key, value);
      return new Response(result.body, { status: result.status, headers: responseHeaders });
    }

    if (request.method === "OPTIONS") {
      // Answered here for every route, so the dashboard's origin has to be recognised at
      // this point - the admin route below never sees a preflight otherwise.
      const preflightOrigin = request.headers.get("Origin") || "";
      const dashboard = preflightOrigin === DASHBOARD_ORIGIN || preflightOrigin.endsWith(".river-stats.pages.dev");
      return new Response(null, {
        headers: dashboard
          ? { ...headers, "Access-Control-Allow-Origin": preflightOrigin, "Vary": "Origin" }
          : headers
      });
    }

    if (url.hostname === "discord.riverclient.xyz") {
      return Response.redirect(discordInviteUrl, 302);
    }

    if (url.pathname === "/release-capabilities.json" && request.method === "GET") {
      return Response.json({ publicationProtocol: 1, macosPublicationProtocol: 1, linuxPublicationProtocol: 1 }, { headers });
    }

    const macDownload = await macDownloadResponse(request, env, headers);
    if (macDownload) return macDownload;

    /*
      The in-game server browser's list (ServerDirectory in the client). Kept in the bucket at
      config/servers.json so servers can be added or featured without a release; with no file
      there this 404s and the client shows the list it ships with.
    */
    if (url.pathname === "/servers.json" && request.method === "GET") {
      const object = await env.UPDATES.get("config/servers.json");
      if (!object) return new Response("Not found.", { status: 404, headers });
      return new Response(object.body, {
        headers: { ...headers, "Content-Type": "application/json", "Cache-Control": "public, max-age=300" }
      });
    }

    // CurseForge lookups for the launcher, with River's key kept here (curseforge-proxy.js).
    if (url.pathname.startsWith(CURSEFORGE_PREFIX + "/")) {
      return curseForgeProxy(request, env, ctx);
    }

    /*
      Creator referral links. /r/<name> counts the click and sends the browser on to the
      installer, so a creator can put one link in a description and the partnership can
      be judged on something other than impressions. The redirect happens regardless of
      whether counting worked - a bookkeeping failure must never cost someone a download.
    */
    if (url.pathname.startsWith("/r/")) {
      const slug = referralSlug(url.pathname.slice("/r/".length));
      const target = latestManifest.installerUrl;
      if (!slug) return Response.redirect(target, 302);
      try {
        const stub = env.REFERRALS_DO.get(env.REFERRALS_DO.idFromName("referrals"));
        await stub.fetch(`https://referrals/hit?slug=${encodeURIComponent(slug)}`);
      } catch {}
      return Response.redirect(target, 302);
    }

    // Click counts per creator. Gated: it is not private data exactly, but which
    // partnerships are working is nobody else's business.
    if (url.pathname === "/referrals.json") {
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env);
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });
      const stub = env.REFERRALS_DO.get(env.REFERRALS_DO.idFromName("referrals"));
      if (request.method === "DELETE") {
        const slug = referralSlug(url.searchParams.get("slug"));
        const gone = await stub.fetch(`https://referrals/forget?slug=${encodeURIComponent(slug)}`);
        return new Response(gone.body, { status: gone.status, headers: { ...adminHeaders, "Content-Type": "application/json" } });
      }
      const res = await stub.fetch("https://referrals/stats");
      return new Response(res.body, { status: res.status, headers: { ...adminHeaders, "Content-Type": "application/json" } });
    }

    /*
      Everything the private dashboard shows, behind the same key as the referral stats.
      One request rather than four, so the page cannot half-load and show a partial
      picture that looks like a drop in usage.
    */
    if (url.pathname === "/admin/overview.json") {
      /*
        The dashboard is not on riverclient.xyz, so the site-wide CORS origin does not
        cover it. Rather than widen that for everything, this one route answers to the
        dashboard's own origin and nothing else - a page on any other origin still cannot
        read this even if it somehow had the key.
      */
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env);
      if (request.method === "OPTIONS") return new Response(null, { headers: adminHeaders });
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });

      const presenceStub = env.PRESENCE_DO.get(env.PRESENCE_DO.idFromName("global"));
      const referralStub = env.REFERRALS_DO.get(env.REFERRALS_DO.idFromName("referrals"));
      const [release, presence, referrals, metrics] = await Promise.all([
        publishedManifest(env).catch(() => latestManifest),
        presenceStub.fetch("https://presence/presence/history").then((r) => r.json()).catch(() => null),
        referralStub.fetch("https://referrals/stats").then((r) => r.json()).catch(() => null),
        env.METRICS_DO
          ? env.METRICS_DO.get(env.METRICS_DO.idFromName("global"))
              .fetch("https://metrics/summary").then((r) => r.json()).catch(() => null)
          : null
      ]);

      return Response.json({
        ok: true,
        generatedAt: Date.now(),
        release: {
          version: release.version,
          publishedAt: release.publishedAt,
          notes: release.notes,
          fileCount: release.fileCount,
          installerSize: release.files?.installer?.size ?? null
        },
        presence: presence || { online: null, days: [] },
        referrals: referrals?.creators || [],
        metrics: metrics?.ok ? { totals: metrics.totals, days: metrics.days } : null
      }, { headers: adminHeaders });
    }

    /*
      Fired by the publish script once the new manifest is actually live, which is what
      turns a release into a push. Announcing any earlier would tell a launcher to fetch
      a version the manifest does not yet describe.
    */
    if (url.pathname === "/admin/announce" && request.method === "POST") {
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env);
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });
      if (!env.BROADCAST_DO) return Response.json({ ok: false, message: "No broadcast binding." }, { status: 503, headers: adminHeaders });
      const stub = env.BROADCAST_DO.get(env.BROADCAST_DO.idFromName("global"));
      const result = await stub.fetch(new Request("https://broadcast/announce", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: await request.text()
      }));
      return new Response(result.body, { status: result.status, headers: adminHeaders });
    }

    // How many launchers are holding a push socket open right now, for the dashboard.
    if (url.pathname === "/admin/broadcast.json") {
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env);
      if (request.method === "OPTIONS") return new Response(null, { headers: adminHeaders });
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });
      if (!env.BROADCAST_DO) return Response.json({ ok: false, connected: 0 }, { headers: adminHeaders });
      const stub = env.BROADCAST_DO.get(env.BROADCAST_DO.idFromName("global"));
      const result = await stub.fetch(new Request("https://broadcast/status"));
      return new Response(result.body, { status: result.status, headers: adminHeaders });
    }

    // Zeroes the usage counters. Same key as the dashboard, and a POST so it cannot
    // happen by opening a URL. /admin/countries-reset clears only the country counts.
    if (
      (url.pathname === "/admin/metrics-reset" || url.pathname === "/admin/countries-reset")
      && request.method === "POST"
    ) {
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env);
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });
      if (!env.METRICS_DO) return Response.json({ ok: false }, { status: 503, headers: adminHeaders });
      const stub = env.METRICS_DO.get(env.METRICS_DO.idFromName("global"));
      const target = url.pathname.endsWith("countries-reset") ? "/countries/reset" : "/reset";
      const result = await stub.fetch(`https://metrics${target}`, { method: "POST" });
      return new Response(result.body, { headers: adminHeaders });
    }

    /*
      Crash reports. Listed separately from the overview because a list of reports grows
      without bound and the overview is polled - the dashboard asks for these only when
      the crash tab is opened, and for a report's body only when one is expanded.
    */
    if (url.pathname === "/admin/crash-reports.json") {
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env);
      if (request.method === "OPTIONS") return new Response(null, { headers: adminHeaders });
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });

      const id = url.searchParams.get("id");
      if (id) {
        // Ids are generated server-side, but this one arrived in a query string, so it
        // is checked against that shape rather than trusted into an object key.
        if (!/^[0-9]{14}-[0-9a-f]{8}$/.test(id)) {
          return Response.json({ ok: false }, { status: 400, headers: adminHeaders });
        }
        const object = await env.UPDATES.get(`crash-reports/${id}.json`);
        if (!object) return Response.json({ ok: false }, { status: 404, headers: adminHeaders });
        return new Response(object.body, {
          headers: { ...adminHeaders, "Content-Type": "application/json; charset=utf-8" }
        });
      }

      const listing = await env.UPDATES.list({ prefix: "crash-reports/", limit: 200 });
      const reports = listing.objects
        .map((o) => ({
          id: o.key.slice("crash-reports/".length).replace(/\.json$/, ""),
          size: o.size,
          uploadedAt: o.uploaded
        }))
        .sort((a, b) => (a.id < b.id ? 1 : -1));
      return Response.json({ ok: true, reports }, { headers: adminHeaders });
    }

    if (url.pathname === "/discord" || url.pathname === "/discord/") {
      return Response.redirect("https://discord.riverclient.xyz", 302);
    }

    // Tester-only builds. Gated on a verified River session rather than a shared password,
    // so access is tied to a Mojang-verified account and can be revoked per person.
    if (url.pathname === "/beta.json") {
      return serveTesterManifest(request, env);
    }

    /*
      The launcher holds one of these open instead of polling /latest.json, and is told
      when a release lands rather than asking.

      Deliberately anonymous. Node cannot set request headers on a WebSocket handshake,
      so this socket could not carry the User-Agent and install id the counters read even
      if it wanted to - and it does not need to. The launcher still makes one ordinary
      /latest.json request when it starts, which is counted properly with those headers
      and is a far better stand-in for "somebody opened River" than the hundreds of polls
      a day it used to file. So nothing is recorded here.

      The subprotocol is the only gate. Like the User-Agent check on /crash-report it
      proves nothing, but it keeps the route from being a free socket for anything that
      stumbles across it.
    */
    if (url.pathname === "/ws/updates") {
      if (!env.BROADCAST_DO) return new Response("Push updates unavailable.", { status: 503, headers });
      if (request.headers.get("Upgrade") !== "websocket") {
        return new Response("Expected a WebSocket upgrade.", { status: 426, headers });
      }
      const offered = (request.headers.get("Sec-WebSocket-Protocol") || "").split(",").map((value) => value.trim());
      if (!offered.includes(PUSH_PROTOCOL)) return new Response("Not found.", { status: 404, headers });
      const stub = env.BROADCAST_DO.get(env.BROADCAST_DO.idFromName("global"));
      return stub.fetch(new Request("https://broadcast/connect", request));
    }

    if (url.pathname === "/" || url.pathname === "/latest.json") {
      /*
        Counted only for the launcher. The website reads this route as well, and so does
        anything pointed at the domain - most of the traffic on it is one client polling
        every minute or so, which is not a person checking for an update and should not
        be counted as one. The launcher announces its version in the User-Agent, which is
        also where the version split comes from without asking the launcher for anything.
      */
      if (isLauncher(request)) recordMetric(env, ctx, "check", request);

      // Every field, including minimumVersion, is covered by the publisher's Ed25519
      // signature. Serve the published payload unchanged; a new launcher minimum must
      // be signed by the publisher. Dynamic mod policy belongs to /version-status.json.
      const manifest = await publishedManifest(env);
      return Response.json(manifest, {
        headers: {
          ...headers,
          "Content-Type": "application/json; charset=utf-8"
        }
      });
    }

    // For the standalone mod (no launcher to update it): the latest version, the oldest
    // one still allowed to run, and the recent releases to count how far behind it is.
    if (url.pathname === "/version-status.json") {
      const manifest = await publishedManifest(env);
      const minimum = await currentMinimum(env, manifest);
      return Response.json(
        versionStatus({
          latest: String(manifest.version || ""),
          minimum,
          releases: await releaseVersions(env),
          maxBehind: (await readPolicy(env)).maxBehind
        }),
        { headers: { ...headers, "Cache-Control": "public, max-age=60" } }
      );
    }

    /*
      The standalone mod's update policy, from the dashboard: how many releases behind
      an install may be, and an optional forced minimum. Saving it also prompts connected
      launchers to recheck, but their minimum comes only from the signed release manifest.
    */
    if (url.pathname === "/admin/update-policy.json") {
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env);
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });
      if (request.method === "POST") {
        const body = await request.json().catch(() => null);
        if (!body) return Response.json({ ok: false, message: "Bad request." }, { status: 400, headers: adminHeaders });
        await writePolicy(env, body);
      }
      const manifest = await publishedManifest(env);
      const minimum = await currentMinimum(env, manifest);
      const policy = await readPolicy(env);
      if (request.method === "POST" && env.BROADCAST_DO) {
        const stub = env.BROADCAST_DO.get(env.BROADCAST_DO.idFromName("global"));
        ctx.waitUntil(stub.fetch(new Request("https://broadcast/announce", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ version: manifest.version, minimumVersion: minimum, publishedAt: manifest.publishedAt })
        })).catch(() => null));
      }
      return Response.json({
        ok: true,
        policy,
        latest: manifest.version,
        minimumVersion: minimum,
        releases: (await releaseVersions(env)).slice(0, 12)
      }, { headers: adminHeaders });
    }

    if (url.pathname === "/news.json") {
      const object = await env.UPDATES.get("news.json");
      if (!object) return Response.json([], { headers });
      return new Response(object.body, {
        headers: {
          ...headers,
          "Content-Type": "application/json; charset=utf-8",
          "ETag": object.httpEtag
        }
      });
    }

    if (url.pathname.startsWith("/downloads/")) {
      let key;
      try { key = decodeURIComponent(url.pathname.slice("/downloads/".length)); }
      catch { return new Response("Invalid object key.", { status: 400, headers }); }
      if (!isPublicDownloadKey(key)) return new Response("Not found.", { status: 404, headers });

      if (key === "River-Client-Setup.exe") {
        // New releases use immutable installer URLs. The rolling website URL follows
        // the same atomic latest.json promotion as the updater; no second mutable
        // installer upload can expose a partially published or mismatched release.
        const target = publishedInstallerTarget(await publishedManifest(env));
        if (target) return new Response(null, { status: 302, headers: { ...headers, Location: target } });
        // Legacy manifests point back to this rolling key; continue serving it.
      }
      if (key === "River-Client-Linux.tar.gz") {
        const target = publishedLinuxTarget(await publishedManifest(env));
        if (target) return new Response(null, { status: 302, headers: { ...headers, Location: target } });
        // Older manifests still use the existing root object.
      }

      /*
        Range requests, so a client can ask for part of a file instead of all of it.

        An update currently re-sends whole files. Two of them are most of the download and
        barely change: the executable differs between releases by a single 64KB block out
        of three and a half thousand, because all that moves is the signature and the
        embedded integrity hash, and app.asar differs by about two percent. Being able to
        fetch just those ranges is what turns a 321MB download of those two files into
        roughly two.

        The header is parsed here rather than passed to R2 as-is because R2 wants an offset
        and a length while HTTP gives a first and last byte, and an open ended "bytes=N-"
        has no length at all.
      */
      const rangeHeader = request.headers.get("Range") || "";
      const match = /^bytes=(\d*)-(\d*)$/.exec(rangeHeader.trim());
      let range;
      if (match && (match[1] || match[2])) {
        if (match[1]) {
          const offset = Number(match[1]);
          range = match[2] ? { offset, length: Number(match[2]) - offset + 1 } : { offset };
        } else {
          // "bytes=-N" means the last N bytes.
          range = { suffix: Number(match[2]) };
        }
      }

      const object = await env.UPDATES.get(key, range ? { range } : undefined);
      if (!object) {
        const joined = await serveJoinedPackage(env, ctx, key, headers);
        return joined || new Response("Not found.", { status: 404, headers });
      }
      /*
        Only the installer counts as a download. Everything else under releases/ is fetched
        by installs that already exist: applying an update pulls the file manifest plus every
        changed file, so counting it all would report an update rolling out as a wave of new
        users. The website links to the release's own installer and the rolling address above
        redirects to it, so it is counted here, where the file is sent. A later range is the
        same download being resumed.
      */
      if (request.method === "GET" && key.split("/").pop() === "River-Client-Setup.exe" && !(range?.offset > 0 || range?.suffix)) {
        recordMetric(env, ctx, "install", request);
      }
      // The key is caller-controlled, so it cannot go into a quoted header value
      // as-is: a quote or newline in it would break out of the Content-Disposition
      // parameter. Keep only characters that are safe and meaningful in a filename.
      const filename =
        (key.split("/").pop() || "").replace(/[^A-Za-z0-9._-]/g, "") || "River-Client.exe";

      const baseHeaders = {
        ...headers,
        "Content-Type": object.httpMetadata?.contentType || "application/octet-stream",
        "Content-Disposition": `attachment; filename="${filename}"`,
        "ETag": object.httpEtag,
        // Advertised even on a whole-file response, so a client knows it may ask for part.
        "Accept-Ranges": "bytes"
      };

      if (range && object.range) {
        const start = object.range.offset ?? 0;
        const length = object.range.length ?? (object.size - start);
        return new Response(object.body, {
          status: 206,
          headers: {
            ...baseHeaders,
            "Content-Range": `bytes ${start}-${start + length - 1}/${object.size}`,
            "Content-Length": String(length)
          }
        });
      }

      return new Response(object.body, { headers: baseHeaders });
    }

    /*
      Cosmetic entitlements. Redeeming is public because the code itself is the credential:
      a creator hands it to an audience, so anyone holding it is meant to be able to use it.
      What stops it being a free-for-all is that the roster checks ownership before showing
      a gated cape to anybody else.
    */
    if (url.pathname === "/cosmetics/redeem" && request.method === "POST") {
      if (!env.COSMETICS_DO) return Response.json({ ok: false }, { status: 503, headers });
      const body = await request.json().catch(() => ({}));
      const stub = env.COSMETICS_DO.get(env.COSMETICS_DO.idFromName("global"));
      const result = await stub.fetch("https://cosmetics/redeem", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "X-River-Visitor": request.headers.get("CF-Connecting-IP") || "unknown"
        },
        body: JSON.stringify({ code: body?.code, uuid: body?.uuid })
      });
      const responseHeaders = { ...headers };
      if (result.status === 429) responseHeaders["Retry-After"] = result.headers.get("Retry-After") || "600";
      return new Response(result.body, { status: result.status, headers: responseHeaders });
    }

    /** A server cape's art and name. Needs the token, which only the redeemer was given. */
    if (url.pathname === "/cosmetics/cape" && request.method === "GET") {
      if (!env.COSMETICS_DO) return Response.json({ ok: false }, { status: 404, headers });
      const token = String(url.searchParams.get("token") || "").slice(0, 64);
      const stub = env.COSMETICS_DO.get(env.COSMETICS_DO.idFromName("global"));
      const result = await stub.fetch(`https://cosmetics/cape?token=${encodeURIComponent(token)}`);
      return new Response(result.body, { status: result.status, headers });
    }

    if (url.pathname === "/cosmetics/owned" && request.method === "GET") {
      if (!env.COSMETICS_DO) return Response.json({ ok: true, owned: [] }, { headers });
      const uuid = normalizeUuid(url.searchParams.get("uuid"));
      const stub = env.COSMETICS_DO.get(env.COSMETICS_DO.idFromName("global"));
      const result = await stub.fetch(`https://cosmetics/owned?uuid=${encodeURIComponent(uuid)}`);
      return new Response(result.body, { status: result.status, headers });
    }

    /**
     * Whether a player has River Plus. Public, like the badge it drives, so it says yes or
     * no and nothing else: when someone's subscription ends is theirs, not anyone's to look up.
     */
    if (url.pathname === "/plus/status" && request.method === "GET") {
      if (!env.COSMETICS_DO) return Response.json({ ok: true, plus: false }, { headers });
      const uuid = normalizeUuid(url.searchParams.get("uuid"));
      const stub = env.COSMETICS_DO.get(env.COSMETICS_DO.idFromName("global"));
      const result = await stub.fetch(`https://cosmetics/plus/status?uuid=${encodeURIComponent(uuid)}`);
      const body = await result.json().catch(() => ({}));
      return Response.json({ ok: body.ok === true, plus: body.plus === true }, { status: result.status, headers });
    }

    /*
      Tebex payments for River Plus. Only calls signed with the endpoint's secret count; the
      validation call Tebex makes when the endpoint is added gets its id echoed back. Each
      event is handled once, however often Tebex retries it.
    */
    /*
      A River Plus checkout link for one Minecraft account. The launcher, the site and the game
      ask for it; the account goes on the Tebex order so the payment webhook knows whose Plus
      it is. ?uuid=<uuid>&months=1|3
    */
    if (url.pathname === "/plus/checkout" && request.method === "GET") {
      const uuid = compactUuid(url.searchParams.get("uuid"));
      const months = Number(url.searchParams.get("months") || 1);
      if (!uuid) return Response.json({ ok: false, message: "Need a Minecraft account." }, { status: 400, headers });
      const result = await tebexCheckout(env.TEBEX_PUBLIC_TOKEN, uuid, months);
      return Response.json(result, { status: result.ok ? 200 : 502, headers });
    }

    if (url.pathname === "/tebex/webhook" && request.method === "POST") {
      const raw = await request.text();
      if (!env.TEBEX_WEBHOOK_SECRET) return new Response("Not set up.", { status: 503 });
      if (!(await tebexSignatureValid(raw, request.headers.get("X-Signature"), env.TEBEX_WEBHOOK_SECRET))) {
        return new Response("Bad signature.", { status: 401 });
      }
      let event;
      try { event = JSON.parse(raw); } catch { return new Response("Bad body.", { status: 400 }); }
      if (event?.type === "validation.webhook") return Response.json({ id: event.id });
      if (!env.COSMETICS_DO) return new Response("Unavailable.", { status: 503 });
      const { action, uuid, days } = tebexAction(event);
      const stub = env.COSMETICS_DO.get(env.COSMETICS_DO.idFromName("global"));
      const payment = action === "none" ? await storePayment(event, env) : null;
      if (action === "none" && !payment) return Response.json({ ok: true, outcome: "ignored" });
      const result = await stub.fetch(payment ? "https://cosmetics/store/payment" : "https://cosmetics/plus/tebex", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payment ?? { eventId: String(event?.id || ""), type: String(event?.type || ""), action, uuid, days })
      });
      return new Response(result.body, { status: result.status, headers: { "Content-Type": "application/json" } });
    }

    // Granting, revoking and listing River Plus. Plus is worth money, so it has its own
    // key (PLUS_ADMIN_KEY), not the stats dashboard's; with no key set nobody gets in.
    if (url.pathname.startsWith("/admin/plus")) {
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env, env.PLUS_ADMIN_KEY || "");
      if (request.method === "OPTIONS") return new Response(null, { headers: adminHeaders });
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });
      if (!env.COSMETICS_DO) return Response.json({ ok: false }, { status: 503, headers: adminHeaders });
      const stub = env.COSMETICS_DO.get(env.COSMETICS_DO.idFromName("global"));
      const action = url.pathname.slice("/admin/plus".length);
      const target = action === "/grant" ? "/plus/grant" : action === "/revoke" ? "/plus/revoke" : "/plus/list";
      const init = request.method === "POST"
        ? { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(await request.json().catch(() => ({}))) }
        : {};
      const result = await stub.fetch(`https://cosmetics${target}`, init);
      return new Response(result.body, { status: result.status, headers: adminHeaders });
    }

    // The Discord bot's two calls for the Booster cape: a link code for a booster, and the
    // list of who is boosting right now. Their own key (BOOSTER_ADMIN_KEY); with none set
    // nobody gets in.
    if (url.pathname === "/admin/booster/code" || url.pathname === "/admin/booster/sync") {
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env, env.BOOSTER_ADMIN_KEY || "");
      if (request.method === "OPTIONS") return new Response(null, { headers: adminHeaders });
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });
      if (request.method !== "POST") return new Response("POST only.", { status: 405, headers: adminHeaders });
      if (!env.COSMETICS_DO) return Response.json({ ok: false }, { status: 503, headers: adminHeaders });
      const stub = env.COSMETICS_DO.get(env.COSMETICS_DO.idFromName("global"));
      const result = await stub.fetch(`https://cosmetics${url.pathname === "/admin/booster/code" ? "/booster/code" : "/booster/sync"}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(await request.json().catch(() => ({})))
      });
      return new Response(result.body, { status: result.status, headers: adminHeaders });
    }

    /** Which cosmetics need redeeming at all, so the client can grey the right ones out. */
    if (url.pathname === "/cosmetics/gated") {
      return Response.json({ ok: true, gated: [...gatedCosmetics()] }, { headers });
    }

    // Minting and revoking codes. Key-gated: a code is the thing being handed out, so
    // anyone able to create one could grant any cosmetic to anybody.
    // Server capes: create the art and its code. Admin-only, the same key as the cape codes.
    if (url.pathname === "/admin/server-cape/create" && request.method === "POST") {
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env);
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });
      if (!env.COSMETICS_DO) return Response.json({ ok: false }, { status: 503, headers: adminHeaders });
      const stub = env.COSMETICS_DO.get(env.COSMETICS_DO.idFromName("global"));
      const result = await stub.fetch("https://cosmetics/server-cape/create", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(await request.json().catch(() => ({})))
      });
      return new Response(result.body, { status: result.status, headers: adminHeaders });
    }

    if (url.pathname.startsWith("/admin/cosmetic-codes")) {
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env);
      if (request.method === "OPTIONS") return new Response(null, { headers: adminHeaders });
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });
      if (!env.COSMETICS_DO) return Response.json({ ok: false }, { status: 503, headers: adminHeaders });

      const stub = env.COSMETICS_DO.get(env.COSMETICS_DO.idFromName("global"));
      const action = url.pathname.slice("/admin/cosmetic-codes".length);
      const target = action === "/create" ? "/codes/create"
        : action === "/revoke" ? "/codes/revoke"
        : "/codes";
      const init = request.method === "POST"
        ? { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(await request.json().catch(() => ({}))) }
        : {};
      const result = await stub.fetch(`https://cosmetics${target}`, init);
      return new Response(result.body, { status: result.status, headers: adminHeaders });
    }

    /*
      Launch reporting. The launcher posts once when the game starts and once if starting
      it failed, which is the only way to see either: a launch that never reaches the sign
      in screen sends no presence ping, so failures were previously invisible unless
      someone said something. The body carries no account and no machine identifier - the
      Minecraft version, the launcher version and, for a failure, a short reason.
    */
    if (url.pathname === "/metrics/launch" && request.method === "POST") {
      const body = await request.json().catch(() => ({}));
      const kind = body?.event === "failure" ? "failure" : "launch";
      recordMetric(env, ctx, kind, request, {
        mcVersion: body?.mcVersion,
        launcherVersion: body?.launcherVersion,
        reason: body?.reason
      });
      return Response.json({ ok: true }, { headers });
    }

    /*
      Crash reports, uploaded only when someone presses the button after a crash. The log
      is scrubbed here as well as in the launcher: this route is public, and a client is
      not in a position to promise what it sent.

      Restricting it to the launcher's User-Agent is not a security control, since a UA is
      trivially forged. It is here to keep the route from being a general purpose write
      into the bucket for anything that stumbles across it. The size cap is the real limit.
    */
    if (url.pathname === "/screenshots" && request.method === "POST") {
      return uploadScreenshot(request, env);
    }

    // /s/<id> is the page people are sent; /s/<id>.png (or .jpg) is the picture itself.
    if (url.pathname.startsWith("/s/") && (request.method === "GET" || request.method === "HEAD")) {
      return serveScreenshot(url.pathname.slice(3), env);
    }

    if (url.pathname === "/crash-report" && request.method === "POST") {
      if (!isLauncher(request)) return new Response("Not found.", { status: 404, headers });

      const declared = Number(request.headers.get("Content-Length") || 0);
      if (declared > MAX_CRASH_BYTES * 2) {
        return Response.json({ ok: false, message: "Report too large." }, { status: 413, headers });
      }

      if (!env.METRICS_DO) return Response.json({ ok: false, message: "Report uploads are temporarily unavailable." }, { status: 503, headers });
      try {
        const stub = env.METRICS_DO.get(env.METRICS_DO.idFromName("global"));
        const probe = await stub.fetch("https://metrics/crash-upload-limit", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ ip: request.headers.get("CF-Connecting-IP") || "" })
        });
        if (!probe.ok) throw new Error("Upload limiter unavailable");
        const retryAfter = Number((await probe.json())?.retryAfter || 0);
        if (retryAfter > 0) return Response.json({ ok: false, message: "Too many reports. Try again later." }, {
          status: 429, headers: { ...headers, "Retry-After": String(retryAfter) }
        });
      } catch {
        return Response.json({ ok: false, message: "Report uploads are temporarily unavailable." }, { status: 503, headers });
      }

      const body = await request.json().catch(() => null);
      const log = scrubCrashReport(body?.log);
      if (!log.trim()) return Response.json({ ok: false, message: "Empty report." }, { status: 400, headers });

      const id = crashReportId();
      const report = {
        id,
        receivedAt: Date.now(),
        mcVersion: String(body?.mcVersion || "").slice(0, 16),
        launcherVersion: String(body?.launcherVersion || "").slice(0, 24),
        // Free text the user typed about what they were doing, scrubbed the same way.
        note: scrubCrashReport(body?.note).slice(0, 2000),
        country: request.cf?.country || "",
        log
      };

      try {
        await env.UPDATES.put(`crash-reports/${id}.json`, JSON.stringify(report), {
          httpMetadata: { contentType: "application/json" }
        });
      } catch {
        return Response.json({ ok: false, message: "Could not store the report." }, { status: 502, headers });
      }

      return Response.json({ ok: true, id }, { headers });
    }

    // Presence must be handled before the workers.dev redirect: in-game clients on
    // older builds POST to the workers.dev hostname, and POST bodies don't survive
    // a 302 anyway.
    if (
      (url.pathname === "/presence" || url.pathname === "/presence/roster" || url.pathname === "/presence/status")
      && request.method === "POST"
    ) {
      return routePresence(request, env);
    }

    /*
      The launcher holds this open instead of announcing itself every 20 seconds. Being
      online is the socket being open, so closing River is noticed immediately rather
      than after the freshness window lapses.
    */
    if (url.pathname === "/presence/ws") {
      if (!env.PRESENCE_DO) return new Response("Presence unavailable.", { status: 503, headers });
      if (request.headers.get("Upgrade") !== "websocket") {
        return new Response("Expected a WebSocket upgrade.", { status: 426, headers });
      }
      return env.PRESENCE_DO.get(env.PRESENCE_DO.idFromName("global")).fetch(request);
    }

    // Public online count for riverclient.xyz. Separate from the POST routes
    // above because it takes no body and needs no account.
    if (url.pathname === "/presence/count" && request.method === "GET") {
      if (!env.PRESENCE_DO) return Response.json({ ok: true, online: 0 }, { headers });
      return env.PRESENCE_DO.get(env.PRESENCE_DO.idFromName("global")).fetch(request);
    }

    // Friends, DMs and moderation. Separate DO from presence: presence is intentionally
    // in-memory and disposable, whereas friendships and messages must persist.
    // Reported chats. Their own key: the stats dashboard's must not open anyone's messages,
    // and with no key set nobody gets in.
    if (url.pathname === "/admin/reports" || url.pathname.startsWith("/admin/reports/")) {
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env, env.MODERATION_KEY || "");
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });
      if (!env.SOCIAL_DO) return Response.json({ ok: false }, { status: 503, headers: adminHeaders });
      const stub = env.SOCIAL_DO.get(env.SOCIAL_DO.idFromName("global"));
      const result = await stub.fetch(new Request(`https://river.internal/social/mod/reports${url.pathname.slice("/admin/reports".length)}`));
      return new Response(result.body, { status: result.status, headers: { ...adminHeaders, "Content-Type": "application/json" } });
    }

    // Staff review of Chunk. The page is empty on its own; every call behind it needs the moderator key.
    if (url.pathname === "/admin/feed") {
      const nonce = crypto.randomUUID().replace(/-/g, "");
      return new Response(feedPage(nonce), {
        headers: {
          "Content-Type": "text/html; charset=utf-8",
          "Cache-Control": "no-store",
          "X-Content-Type-Options": "nosniff",
          "X-Frame-Options": "DENY",
          "Referrer-Policy": "no-referrer",
          "Content-Security-Policy": `default-src 'none'; script-src 'nonce-${nonce}'; style-src 'nonce-${nonce}'; img-src data:; connect-src 'self'; form-action 'none'; base-uri 'none'; frame-ancestors 'none'`
        }
      });
    }
    if (url.pathname.startsWith("/admin/feed/")) {
      const { ok: authorised, lockedOut, headers: adminHeaders } = await adminGate(request, env, env.MODERATION_KEY || "");
      if (!authorised) return new Response(lockedOut ? "Too many attempts." : "Unauthorized.", { status: lockedOut ? 429 : 401, headers: adminHeaders });
      if (!env.SOCIAL_DO) return Response.json({ ok: false }, { status: 503, headers: adminHeaders });
      const stub = env.SOCIAL_DO.get(env.SOCIAL_DO.idFromName("global"));
      const result = await stub.fetch(new Request(`https://river.internal/social/mod/feed/${url.pathname.slice("/admin/feed/".length)}`, {
        method: request.method,
        body: request.method === "POST" ? await request.text() : undefined
      }));
      return new Response(result.body, { status: result.status, headers: { ...adminHeaders, "Content-Type": "application/json" } });
    }

    if (url.pathname.startsWith("/social/")) {
      if (!env.SOCIAL_DO) {
        return Response.json({ ok: false, message: "Social features are not enabled yet." }, { status: 503, headers });
      }
      return env.SOCIAL_DO.get(env.SOCIAL_DO.idFromName("global")).fetch(request);
    }

    if (url.hostname.endsWith(".workers.dev")) {
      return Response.redirect(`${publicUpdateBaseUrl}${url.pathname}${url.search}`, 302);
    }

    return new Response("Not found.", { status: 404, headers });
  }
};

// Presence (badge/cape roster + friends online status) runs through a single in-memory
// Durable Object instead of KV. Every ping used to be 2 KV writes + 1 list, and the
// free tier caps each at 1,000/day, so presence 500'd after about an hour. The DO holds
// the roster in memory with no per-ping storage writes, so there is no daily cap.
/** The verified account behind a River session token, or null. */
async function sessionIdentity(request, env) {
  const token = (request.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "").trim();
  if (!token || !env.SOCIAL_DO) return null;
  const stub = env.SOCIAL_DO.get(env.SOCIAL_DO.idFromName("global"));
  const who = await stub.fetch(new Request("https://river.internal/social/whoami", {
    method: "POST",
    headers: { "Content-Type": "application/json", "Authorization": `Bearer ${token}` },
    body: "{}"
  }));
  const identity = await who.json().catch(() => null);
  return identity?.ok && identity.uuid ? { uuid: String(identity.uuid), name: String(identity.name || "") } : null;
}

async function uploadScreenshot(request, env) {
  const declared = Number(request.headers.get("Content-Length") || 0);
  if (declared > MAX_SCREENSHOT_BYTES) {
    return Response.json({ ok: false, message: "That screenshot is too big to share." }, { status: 413, headers });
  }
  const who = await sessionIdentity(request, env);
  if (!who) return Response.json({ ok: false, message: "Sign in to River to share screenshots." }, { status: 401, headers });

  if (env.METRICS_DO) {
    const stub = env.METRICS_DO.get(env.METRICS_DO.idFromName("global"));
    const probe = await stub.fetch("https://metrics/screenshot-upload-limit", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ uuid: who.uuid })
    }).catch(() => null);
    const retryAfter = Number((await probe?.json().catch(() => null))?.retryAfter || 0);
    if (retryAfter > 0) {
      return Response.json({ ok: false, message: "You've shared a lot of screenshots. Try again later." }, {
        status: 429, headers: { ...headers, "Retry-After": String(retryAfter) }
      });
    }
  }

  const bytes = await request.arrayBuffer();
  if (!bytes.byteLength || bytes.byteLength > MAX_SCREENSHOT_BYTES) {
    return Response.json({ ok: false, message: "That screenshot is too big to share." }, { status: 413, headers });
  }
  // Trust the bytes, not the Content-Type: only a real PNG or JPEG is ever stored.
  const kind = imageKind(bytes);
  if (!kind) return Response.json({ ok: false, message: "That is not a PNG or JPEG." }, { status: 415, headers });

  const id = screenshotId();
  await env.UPDATES.put(`screenshots/${id}.${kind.ext}`, bytes, {
    httpMetadata: { contentType: kind.type },
    customMetadata: { uuid: who.uuid, name: who.name.slice(0, 16), at: String(Date.now()) }
  });
  return Response.json({ ok: true, id, url: `${publicUpdateBaseUrl}/s/${id}` }, { headers });
}

async function serveScreenshot(path, env) {
  const match = /^([A-Za-z0-9]+)(?:\.(png|jpg))?$/.exec(path);
  if (!match || !isScreenshotId(match[1])) return new Response("Not found.", { status: 404, headers });
  const id = match[1];

  // The stored extension is not in the page URL, so look for either.
  let object = null;
  let ext = "";
  for (const candidate of match[2] ? [match[2]] : ["png", "jpg"]) {
    object = match[2]
      ? await env.UPDATES.get(`screenshots/${id}.${candidate}`)
      : await env.UPDATES.head(`screenshots/${id}.${candidate}`);
    if (object) { ext = candidate; break; }
  }
  if (!object) return new Response("Not found.", { status: 404, headers });

  // Screenshots never change, so both the page and the image cache for good.
  const cache = "public, max-age=31536000, immutable";
  if (match[2]) {
    return new Response(object.body, {
      headers: {
        ...securityHeaders,
        "Content-Type": object.httpMetadata?.contentType || (ext === "png" ? "image/png" : "image/jpeg"),
        "Cache-Control": cache,
        "ETag": object.httpEtag
      }
    });
  }

  const pageUrl = `${publicUpdateBaseUrl}/s/${id}`;
  const html = screenshotPage({
    id,
    pageUrl,
    imageUrl: `${pageUrl}.${ext}`,
    name: object.customMetadata?.name || "",
    takenAt: Number(object.customMetadata?.at || 0)
  });
  return new Response(html, {
    headers: {
      ...securityHeaders,
      // This one route is a document: an image from here and inline styles, nothing else.
      "Content-Security-Policy": "default-src 'none'; img-src 'self'; style-src 'unsafe-inline'; frame-ancestors 'none'",
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": cache
    }
  });
}

/**
 * Serves the tester build manifest to allow-listed accounts only.
 *
 * The caller presents a River session token, which only exists after a Mojang-signed
 * certificate was verified, so "who is a tester" is a list of real Minecraft UUIDs rather
 * than anyone who learned a URL. Removing a UUID from RIVER_TESTER_UUIDS revokes access
 * immediately - no build or key has to be rotated.
 */
/** latest.json as published to the bucket, or the copy built into this worker. */
async function publishedManifest(env) {
  const object = await env.UPDATES.get("latest.json");
  const parsed = object ? await object.json().catch(() => null) : null;
  return parsed && typeof parsed === "object" ? parsed : structuredClone(latestManifest);
}

async function currentMinimum(env, manifest) {
  return effectiveMinimum({
    latest: String(manifest.version || ""),
    manifestMinimum: String(manifest.minimumVersion || manifest.minVersion || ""),
    policy: await readPolicy(env),
    releases: await releaseVersions(env)
  });
}

async function serveTesterManifest(request, env) {
  const token = (request.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "").trim();
  if (!token) {
    return Response.json({ ok: false, message: "Tester builds need a signed-in River account." }, { status: 401, headers });
  }
  if (!env.SOCIAL_DO) {
    return Response.json({ ok: false, message: "Tester builds are not available right now." }, { status: 503, headers });
  }

  const stub = env.SOCIAL_DO.get(env.SOCIAL_DO.idFromName("global"));
  const who = await stub.fetch(new Request("https://river.internal/social/whoami", {
    method: "POST",
    headers: { "Content-Type": "application/json", "Authorization": `Bearer ${token}` },
    body: "{}"
  }));
  const identity = await who.json().catch(() => null);
  if (!identity?.ok || !identity.uuid) {
    return Response.json({ ok: false, message: "Sign in to River again." }, { status: 401, headers });
  }

  if (!(await testerUuids(env)).includes(String(identity.uuid).replace(/-/g, "").toLowerCase())) {
    return Response.json(
      { ok: false, message: "This account is not on the River tester list." },
      { status: 403, headers }
    );
  }

  const object = await env.UPDATES.get("beta.json");
  if (!object) {
    return Response.json({ ok: false, message: "No tester build has been published yet." }, { status: 404, headers });
  }
  const tester = await object.json();
  // The launcher takes this manifest over the public one, so once the public release is
  // newer testers have to be given that, or they stay on the old tester build.
  const stable = await publishedManifest(env);
  return Response.json(compareVersions(stable.version, tester.version) > 0 ? stable : tester, { headers });
}

function routePresence(request, env) {
  if (!env.PRESENCE_DO) return Response.json({ players: [] }, { headers });
  const id = env.PRESENCE_DO.idFromName("global");
  return env.PRESENCE_DO.get(id).fetch(request);
}

export class Presence {
  constructor(state, env) {
    /*
      In-memory, and deliberately still so. The in-game client re-announces every few
      seconds over HTTP, so anything lost to eviction on that path repopulates by itself.

      The launcher no longer works that way. It used to POST /presence/status every 20
      seconds - about 4,300 requests a day each, which became the largest polling loop
      River had left once the update poll was replaced by a push socket. It now holds a
      socket open instead, and being online simply means that socket is open: no
      heartbeat to send, no timeout to guess at, and a disconnect is observed rather than
      inferred 30 seconds late.

      That would have been a regression on its own, because a launcher with nothing to
      re-announce cannot repopulate this map after an eviction. Sockets and the data
      attached to them do survive it, so the roster is rebuilt from them on the way into
      any query - see syncFromSockets below.
    */
    this.players = new Map();
    // uuid -> { plus, at }: who has River Plus, cached so a roster sync is not a storage
    // round trip for every player every time.
    this.plusCache = new Map();
    // Storage is used for exactly one thing: the highest number of players seen at once
    // on a given day. That is a number, not a roster - no uuid, name or server is written.
    this.state = state;
    // Kept so the roster can ask the cosmetics store whether a gated cape is owned.
    this.env = env;

    // Answered by the runtime without waking this object, so an idle launcher holding a
    // socket open costs nothing between status changes.
    try {
      this.state.setWebSocketAutoResponse(new WebSocketRequestResponsePair("ping", "pong"));
    } catch {}
  }

  /**
   * Folds everyone holding an open socket back into the roster.
   *
   * Hibernation drops this object from memory between messages but keeps its sockets and
   * whatever was attached to them, so the sockets are the durable half of the roster and
   * this map is only a cache of them. Called before anything reads the roster.
   */
  syncFromSockets(now) {
    let sockets = [];
    try { sockets = this.state.getWebSockets(); } catch { return; }
    for (const socket of sockets) {
      let attached = null;
      try { attached = socket.deserializeAttachment(); } catch {}
      if (!attached?.uuid) continue;
      /*
        Appearing offline is the entire point of invisible, so a socket carrying it is
        skipped rather than folded back in. Without this the rebuild below would undo the
        removal on the very next read and invisible would do nothing at all.

        Skipped rather than deleted, so somebody signed in twice who is invisible on one
        machine and online on another still shows as online.
      */
      if (attached.status === "invisible") continue;
      const existing = this.players.get(attached.uuid) || {};
      this.players.set(attached.uuid, {
        ...existing,
        uuid: attached.uuid,
        name: attached.name || existing.name || "",
        status: attached.status || existing.status || "online",
        // Marks this entry as owned by a live socket so prune() leaves it alone: it is
        // online because the connection is open, not because a ping arrived recently.
        viaSocket: true,
        ts: now
      });
    }
  }

  /*
    A launcher says who it is once, then only when something changes. "invisible" is the
    point of appearing offline, so it drops the entry while leaving the socket open -
    the same meaning it has on the HTTP path.
  */
  webSocketMessage(ws, message) {
    if (typeof message !== "string") return;
    if (message === "ping") { try { ws.send("pong"); } catch {} return; }

    let payload = null;
    try { payload = JSON.parse(message); } catch { return; }
    if (!payload || typeof payload !== "object") return;

    const now = Date.now();
    let attached = null;
    try { attached = ws.deserializeAttachment(); } catch {}

    if (payload.type === "hello") {
      const uuid = String(payload.uuid ?? "").slice(0, 48);
      if (!uuid) return;
      attached = {
        uuid,
        name: String(payload.name ?? "").slice(0, 32),
        status: STATUS_VALUES.has(payload.status) ? payload.status : "online"
      };
    } else if (payload.type === "status" && attached?.uuid) {
      attached = { ...attached, status: STATUS_VALUES.has(payload.status) ? payload.status : "online" };
    } else {
      return;
    }

    try { ws.serializeAttachment(attached); } catch {}

    if (attached.status === "invisible") {
      this.players.delete(attached.uuid);
      return;
    }
    const existing = this.players.get(attached.uuid) || {};
    this.players.set(attached.uuid, {
      ...existing,
      uuid: attached.uuid,
      name: attached.name,
      status: attached.status,
      viaSocket: true,
      ts: now
    });
    this.recordPeak(now);
  }

  /*
    A closed socket is the only signal needed to know somebody has gone. This is the part
    the 30 second freshness window was standing in for, and it is exact rather than a
    guess that could be half a minute stale.
  */
  webSocketClose(ws) {
    this.dropSocket(ws);
  }

  webSocketError(ws) {
    this.dropSocket(ws);
  }

  dropSocket(ws) {
    let attached = null;
    try { attached = ws.deserializeAttachment(); } catch {}
    try { ws.close(); } catch {}
    if (!attached?.uuid) return;
    /*
      Only forget them if no other socket is still holding that uuid open. Somebody
      running River on two machines closes one of them without going offline.
    */
    let stillHere = false;
    try {
      for (const socket of this.state.getWebSockets()) {
        if (socket === ws) continue;
        let other = null;
        try { other = socket.deserializeAttachment(); } catch {}
        if (other?.uuid === attached.uuid) { stillHere = true; break; }
      }
    } catch {}
    if (!stillHere) this.players.delete(attached.uuid);
  }

  /**
   * Records today's peak concurrent player count.
   *
   * River already receives these announcements to build the live roster, so this counts
   * what is already arriving rather than asking clients for anything new, and keeps only
   * the high-water mark per day. Deliberately not a "unique users" figure: that would
   * mean storing something per player to deduplicate against, and a peak answers "how
   * many people use this" without keeping anything about who they are.
   *
   * Failure must never affect presence itself, so this is fire-and-forget.
   */
  async recordPeak(now) {
    try {
      const stamp = new Date(now);
      const day = stamp.toISOString().slice(0, 10);
      const key = `peak:${day}`;
      const current = this.players.size;
      const stored = (await this.state.storage.get(key)) || 0;
      if (current > stored) await this.state.storage.put(key, current);

      /*
        The same thing again by hour of the day, to answer when people actually play
        rather than how many played. Two numbers per hour, because at River's size the
        peak alone is nearly always 1 and would draw a flat line across the whole day:
        `pings` counts how much activity landed in that hour, which has a shape even when
        only one person is ever online at a time.

        Buckets are UTC. The dashboard converts them to whoever is reading.
      */
      const hourKey = `hour:${String(stamp.getUTCHours()).padStart(2, "0")}`;
      const hour = (await this.state.storage.get(hourKey)) || { peak: 0, pings: 0 };
      hour.pings += 1;
      if (current > hour.peak) hour.peak = current;
      await this.state.storage.put(hourKey, hour);
    } catch {}
  }

  /*
    Only entries that got here by announcing themselves expire. A socket-backed one is
    online for exactly as long as its socket is open, and is removed when it closes.
  */
  /** The players in `uuids` who have River Plus. Cached for five minutes; fails closed. */
  async plusSet(uuids, now = Date.now()) {
    const result = new Set();
    const stale = [];
    for (const raw of uuids) {
      const uuid = compactUuid(raw);
      if (!uuid) continue;
      const cached = this.plusCache.get(uuid);
      if (cached && now - cached.at < 5 * 60 * 1000) {
        if (cached.plus) result.add(uuid);
      } else {
        stale.push(uuid);
      }
    }
    if (stale.length && this.env?.COSMETICS_DO) {
      try {
        const stub = this.env.COSMETICS_DO.get(this.env.COSMETICS_DO.idFromName("global"));
        const res = await stub.fetch("https://cosmetics/plus/batch", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ uuids: stale })
        });
        const active = new Set((await res.json())?.plus ?? []);
        for (const uuid of stale) {
          this.plusCache.set(uuid, { plus: active.has(uuid), at: now });
          if (active.has(uuid)) result.add(uuid);
        }
      } catch {
        // Unreachable store: nobody gets the gold badge until it answers again.
      }
    }
    if (this.plusCache.size > 5000) this.plusCache.clear();
    return result;
  }

  /** Whether a player bought this in the store. No when the store cannot be reached. */
  async bought(uuid, cosmetic) {
    if (!this.env?.COSMETICS_DO) return false;
    try {
      const stub = this.env.COSMETICS_DO.get(this.env.COSMETICS_DO.idFromName("global"));
      const res = await stub.fetch(`https://cosmetics/store/owned?uuid=${compactUuid(uuid)}`);
      return res.ok && (await res.json())?.owned?.includes(cosmetic) === true;
    } catch {
      return false;
    }
  }

  prune(now) {
    for (const [uuid, value] of this.players) {
      if (value.viaSocket) continue;
      if (now - (value.ts || 0) > PRESENCE_FRESH_MS) this.players.delete(uuid);
    }
  }

  async fetch(request) {
    const url = new URL(request.url);
    const now = Date.now();
    const empty = () => Response.json({ players: [] }, { headers });

    // Everything below reads the roster, and after an eviction the sockets are the only
    // place the launcher half of it still exists.
    this.syncFromSockets(now);

    // Blocked accounts (see blocklist.js) never appear in the roster. The uuid on these
    // routes is self-reported, so they are dropped here, before anything reads it, rather
    // than refused where they come in.
    const blocked = await blockedUuids(this.env, now);
    if (blocked.size) {
      for (const id of [...this.players.keys()]) {
        if (blocked.has(String(id).replace(/-/g, "").toLowerCase())) this.players.delete(id);
      }
    }

    /*
      The launcher's presence connection, in place of a POST every 20 seconds.

      It arrives with no identity attached: a WebSocket handshake from Node cannot carry
      headers, and a uuid does not belong in a URL where it would end up in logs. The
      launcher sends a hello frame once the socket is open instead, and until it does the
      connection counts for nothing.
    */
    if (url.pathname === "/presence/ws") {
      if (request.headers.get("Upgrade") !== "websocket") {
        return new Response("Expected a WebSocket upgrade.", { status: 426, headers });
      }
      const offered = (request.headers.get("Sec-WebSocket-Protocol") || "").split(",").map((value) => value.trim());
      if (!offered.includes(PRESENCE_PROTOCOL)) return new Response("Not found.", { status: 404, headers });
      const pair = new WebSocketPair();
      const [client, server] = Object.values(pair);
      this.state.acceptWebSocket(server);
      return new Response(null, {
        status: 101,
        webSocket: client,
        headers: { "Sec-WebSocket-Protocol": PRESENCE_PROTOCOL }
      });
    }

    // Public count for the website. GET only, and it returns a number and
    // nothing else - no names, no uuids, no servers. Anyone can read how many
    // people are on River right now, nobody can read who.
    if (url.pathname === "/presence/count" && request.method === "GET") {
      this.prune(now);
      return Response.json({ ok: true, online: this.players.size }, { headers });
    }

        // Daily peaks, for the private dashboard. Numbers only, no identities.
        if (url.pathname === "/presence/history" && request.method === "GET") {
          this.prune(now);
          const entries = await this.state.storage.list({ prefix: "peak:" });
          const days = [];
          for (const [key, value] of entries) days.push({ day: key.slice("peak:".length), peak: value });
          days.sort((a, b) => (a.day < b.day ? 1 : -1));

          // Always all 24, so the dashboard draws a full day rather than only the hours
          // that have ever seen somebody.
          const hourEntries = await this.state.storage.list({ prefix: "hour:" });
          const hours = Array.from({ length: 24 }, (_, h) => {
            const stored = hourEntries.get(`hour:${String(h).padStart(2, "0")}`) || {};
            return { hour: h, peak: stored.peak || 0, pings: stored.pings || 0 };
          });

          /*
            Split so the socket page can show how the two halves compare: a launcher
            holding a connection open against the in-game client, which still announces
            itself over HTTP and always will - it is Java, and only alive while somebody
            is actually playing.
          */
          let sockets = 0;
          try { sockets = this.state.getWebSockets().length; } catch {}
          let viaSocket = 0;
          for (const value of this.players.values()) if (value.viaSocket) viaSocket += 1;

          return Response.json(
            {
              ok: true,
              online: this.players.size,
              sockets,
              viaSocket,
              viaAnnounce: this.players.size - viaSocket,
              days: days.slice(0, 60),
              hours
            },
            { headers }
          );
        }

    let payload;
    try {
      payload = await request.json();
    } catch {
      return empty();
    }

    // Availability announced by the launcher (in-game presence goes through the badge
    // path below). Kept separate because that path demands a server hash, which the
    // launcher has no business inventing just to say "I'm online".
    if (url.pathname === "/presence/status") {
      const uuid = String(payload?.uuid ?? "").slice(0, 48);
      if (!uuid) return empty();
      const status = STATUS_VALUES.has(payload?.status) ? payload.status : "online";
      // "invisible" is the point of appearing offline, so it is a removal, not a state
      // other clients could read back out of the roster.
      if (status === "invisible") {
        this.players.delete(uuid);
        return Response.json({ ok: true }, { headers });
      }
      const existing = this.players.get(uuid) || {};
      this.players.set(uuid, {
        ...existing,
        uuid,
        name: String(payload?.name ?? "").slice(0, 32),
        status,
        ts: now
      });
      this.prune(now);
          this.recordPeak(now);
      return Response.json({ ok: true }, { headers });
    }

    // Friends roster: name-only in, status-only out (never reveals which server).
    if (url.pathname === "/presence/roster") {
      const names = Array.isArray(payload?.names)
        ? payload.names.slice(0, 64).map((n) => String(n).toLowerCase().slice(0, 32)).filter(Boolean)
        : [];
      this.prune(now);
      if (!names.length) return empty();
      const wanted = new Set(names);
      const seen = new Set();
      const players = [];
      for (const value of this.players.values()) {
        const lname = String(value.name || "").toLowerCase();
        if (wanted.has(lname) && !seen.has(lname)) {
          seen.add(lname);
          players.push({ name: value.name, online: true, status: value.status || "online" });
        }
      }
      return Response.json({ players }, { headers });
    }

    // Badge/cape roster: everyone River-active on the same hashed server.
    const server = String(payload?.server ?? "").replace(/[^a-zA-Z0-9]/g, "").slice(0, 64);
    const uuid = String(payload?.uuid ?? "").slice(0, 48);
    if (!server || !uuid) return empty();

    const name = String(payload?.name ?? "").slice(0, 32);
    const badge = payload?.badge === true;
    const cape = String(payload?.cape ?? "").replace(/[^a-z]/g, "").slice(0, 24);
    const previous = this.players.get(uuid);
    const claimedWing = WING_COSMETICS.has(wingPair(payload?.wing)) ? payload.wing : "";
    let wing = claimedWing;
    let wingCheckedAt = now;
    if (claimedWing && !PLUS_WINGS.has(wingPair(claimedWing))) {
      wing = "";
      if (previous?.claimedWing === claimedWing && now - previous.wingCheckedAt < 60_000) {
        wing = previous.wing;
        wingCheckedAt = previous.wingCheckedAt;
      } else if (await this.bought(uuid, wingPair(claimedWing))) wing = claimedWing;
    }
    const claimedPet = [FREE_PETS, PLUS_PETS, STORE_PETS].some((pets) => pets.has(payload?.pet)) ? payload.pet : "";
    let pet = claimedPet;
    let petCheckedAt = now;
    if (STORE_PETS.has(claimedPet)) {
      pet = "";
      if (previous?.claimedPet === claimedPet && now - previous.petCheckedAt < 60_000) {
        pet = previous.pet;
        petCheckedAt = previous.petCheckedAt;
      } else if (await this.bought(uuid, claimedPet)) pet = claimedPet;
    }
    const cloth = payload?.cloth === true;
    const effects = Array.isArray(payload?.effects)
      ? payload.effects.slice(0, 16).map((e) => String(e).slice(0, 24))
      : [];

    this.players.set(uuid, { uuid, name, server, badge, cape, cloth, effects, wing, claimedWing, wingCheckedAt, pet, claimedPet, petCheckedAt, ts: now });
    this.prune(now);

    const players = [];
    for (const value of this.players.values()) {
      if (value.server !== server) continue;
      const player = { uuid: value.uuid, name: value.name, badge: value.badge === true, cape: value.cape ?? "", cloth: value.cloth === true, effects: value.effects ?? [] };
      // Longer than the minute above: the check is repeated on this player's next ping, up to 20 s later.
      if (value.wing && now - value.wingCheckedAt < 90_000) player.wing = value.wing;
      if (value.pet && now - value.petCheckedAt < 90_000) player.pet = value.pet;
      players.push(player);
    }

    /*
      Gated capes are checked here rather than trusted from the client, because this
      response is the only way one player ever learns what another is wearing. A client
      can put an unowned cape on its own screen and nothing can stop that, but claiming
      one here gets it dropped, so it stays visible to exactly that one person.

      Only the gated ids are looked up, so the free capes - which is almost everybody -
      cost nothing extra.
    */
    const gatedClaims = new Map();
    const gated = gatedCosmetics(now);
    for (const player of players) {
      if (!player.cape || !gated.has(player.cape)) continue;
      if (!gatedClaims.has(player.cape)) gatedClaims.set(player.cape, []);
      gatedClaims.get(player.cape).push(player.uuid);
    }

    if (gatedClaims.size && this.env?.COSMETICS_DO) {
      const stub = this.env.COSMETICS_DO.get(this.env.COSMETICS_DO.idFromName("global"));
      for (const [cosmetic, uuids] of gatedClaims) {
        let allowed = [];
        try {
          const res = await stub.fetch("https://cosmetics/entitled", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ cosmetic, uuids })
          });
          allowed = (await res.json())?.allowed ?? [];
        } catch {
          // If the entitlement store cannot be reached, drop the gated cape rather than
          // letting it through. Failing closed on a cosmetic costs somebody a cape for a
          // few seconds; failing open makes the gate meaningless the moment it wobbles.
          allowed = [];
        }
        const ok = new Set(allowed);
        for (const player of players) {
          if (player.cape === cosmetic && !ok.has(player.uuid)) player.cape = "";
        }
      }
    }

    // The gold River Plus badge. Decided here from the server's own records, never from
    // what a client claims, so nobody can put the gold badge on themselves for others.
    const plus = await this.plusSet(players.map((p) => p.uuid), now);
    for (const player of players) {
      player.plus = plus.has(compactUuid(player.uuid));
      if (PLUS_WINGS.has(wingPair(player.wing)) && !player.plus) delete player.wing;
      if (PLUS_PETS.has(player.pet) && !player.plus) delete player.pet;
      // Cloth capes are a Plus perk: the wish is the player's, the permission is the server's.
      player.cloth = player.plus && player.cloth;
    }

    return Response.json({ players }, { headers });
  }
}
