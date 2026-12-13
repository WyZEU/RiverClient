const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");
const { partners } = require("../src/config/partners.json");
const source = fs.readFileSync(path.join(__dirname, "../src/main.js"), "utf8");
const helpers = source.slice(source.indexOf("function resolvePartnerUrl("), source.indexOf("/*\n  Status lookups", source.indexOf("async function fetchPartnerServers(")));
function feed(fetch) {
  return vm.runInNewContext(helpers + "\nfetchPartnerServers()", {
    fs, path, __dirname: path.join(__dirname, "../src"), URL, AbortSignal, fetch,
    partnerSiteBaseUrl: "https://riverclient.xyz/", partnerDataUrl: "https://example.invalid",
    app: { getAppPath: () => "", getVersion: () => "test" }
  });
}

test("a missing or stale feed still pins only Nostalgia SMP", async () => {
  for (const fetch of [
    async () => { throw Error("offline"); },
    async () => ({ ok: true, json: () => [{ ip: "other.example", name: "Other" }] })
  ]) {
    const rows = await feed(fetch);
    assert.equal(rows.length, 1);
    assert.equal(rows[0].name, "Nostalgia SMP");
    assert.equal(rows[0].ip, "nostalgiasmp.net");
  }
});

test("partner metadata and player counts survive saved address aliases", async () => {
  const { serverRows } = await import("../src/renderer-react/lib/server-rows.mjs");
  const live = await feed(async () => ({ ok: true, json: () => ({
    partners: [{ ip: "NOSTALGIASMP.NET:25565", name: "Alias", icon: "/icon.png" }]
  }) }));
  const saved = [{ ip: " Nostalgiasmp.net.:25565 " }, { ip: "other.example", online: true }];
  const { servers } = serverRows(partners, [{ ...live[0], online: true, players: { online: 7, max: 30 } }], saved);
  assert.equal(servers.length, 2);
  assert.equal(servers[0].name, "Nostalgia SMP");
  assert.equal(servers[0].icon, "https://riverclient.xyz/icon.png");
  assert.equal(servers[0].players.online, 7);
  assert.equal(servers[1], saved[1]);
});

test("pending and offline partner stays above saved servers", async () => {
  const { serverRows } = await import("../src/renderer-react/lib/server-rows.mjs");
  const other = { ip: "other.example", statusKnown: true, online: false };
  for (const live of [[], [{ ...partners[0], statusKnown: true, online: false }]]) {
    const rows = serverRows(partners, live, [other]);
    assert.equal(rows.reachableServers[0].partner, true);
    assert.equal(rows.reachableServers[0].statusKnown, Boolean(live.length));
    assert.deepEqual(rows.offlineServers, [other]);
  }
});
