/*
  The game is started with a fake access token and pointed at this proxy on 127.0.0.1. The
  proxy swaps the real token in on the way to Mojang, so a mod that reads the token out of
  the game gets nothing it can use elsewhere.

  It runs as its own process (not inside the launcher) so closing the launcher does not cut
  the session of a running game. It exits when the game does. The real token arrives on
  stdin, never on the command line or in the environment, which other processes can read.

  Only the calls the game itself makes are forwarded. Changing the skin, cape or name is
  not one of them, so the fake token cannot be used for that either.
*/
const http = require("http");
const https = require("https");
const crypto = require("crypto");

const UPSTREAMS = {
  session: "https://sessionserver.mojang.com",
  services: "https://api.minecraftservices.com",
  profiles: "https://api.mojang.com",
  discovery: "https://discovery.minecraftservices.com"
};

const ALLOWED = {
  session: [/^\/session\/minecraft\/(join|hasJoined|profile\/[0-9a-fA-F-]+)$/],
  services: [
    /^\/publickeys$/,
    /^\/player\/(attributes|certificates|report)$/,
    /^\/privacy\/blocklist$/,
    /^\/(friends|presence|events)$/,
    /^\/minecraft\/profile\/lookup\//
  ],
  profiles: [/^\/profiles\/minecraft$/, /^\/users\/profiles\/minecraft\/[^/]+$/, /^\/minecraft\/profile\/lookup\//],
  discovery: [/^\/minecraft\/client$/]
};

// Shaped like the real thing (three base64url parts) in case something tries to decode it.
function createFakeToken() {
  const part = (value) => Buffer.from(JSON.stringify(value)).toString("base64url");
  const exp = Math.floor(Date.now() / 1000) + 24 * 60 * 60;
  return `${part({ alg: "HS256" })}.${part({ river: "placeholder", exp })}.${crypto.randomBytes(32).toString("base64url")}`;
}

// The discovery document lists full addresses; point the ones that take the token back here.
function rewriteDiscovery(text, base) {
  return ["session", "services", "profiles"].reduce(
    (out, name) => out.split(`${UPSTREAMS[name]}/`).join(`${base}/${name}/`),
    text
  );
}

function startSessionProxy({ realToken, fakeToken, upstreams = UPSTREAMS }) {
  const secret = crypto.randomBytes(16).toString("hex");
  let base = "";

  const server = http.createServer((request, response) => {
    const url = new URL(request.url, "http://127.0.0.1");
    const [, key, name, ...rest] = url.pathname.split("/");
    const path = `/${rest.join("/")}`;
    if (key !== secret || !Object.hasOwn(ALLOWED, name) || !ALLOWED[name].some((rule) => rule.test(path))) {
      response.writeHead(404).end();
      return;
    }

    const chunks = [];
    let size = 0;
    request.on("data", (chunk) => {
      size += chunk.length;
      if (size > 4 * 1024 * 1024) request.destroy();
      else chunks.push(chunk);
    });
    request.on("end", () => {
      // latin1 keeps every byte as it was; the token itself is plain ASCII.
      const body = Buffer.from(Buffer.concat(chunks).toString("latin1").split(fakeToken).join(realToken), "latin1");
      const target = new URL(`${upstreams[name]}${path}${url.search}`);
      const headers = { ...request.headers, host: target.host };
      delete headers.connection;
      delete headers["transfer-encoding"];
      if (headers.authorization) headers.authorization = headers.authorization.split(fakeToken).join(realToken);
      if (body.length || headers["content-length"]) headers["content-length"] = String(body.length);
      if (name === "discovery") delete headers["accept-encoding"];

      const client = target.protocol === "http:" ? http : https;
      const forward = client.request(target, { method: request.method, headers }, (answer) => {
        if (name !== "discovery" || answer.statusCode !== 200) {
          response.writeHead(answer.statusCode, answer.headers);
          answer.pipe(response);
          return;
        }
        const parts = [];
        answer.on("data", (chunk) => parts.push(chunk));
        answer.on("end", () => {
          const text = rewriteDiscovery(Buffer.concat(parts).toString("utf8"), base);
          const out = { ...answer.headers, "content-length": String(Buffer.byteLength(text)) };
          delete out["transfer-encoding"];
          response.writeHead(200, out).end(text);
        });
      });
      forward.setTimeout(30000, () => forward.destroy(new Error("timeout")));
      // Nothing is logged here: an error object can carry the request headers.
      forward.on("error", () => { if (!response.headersSent) response.writeHead(502); response.end(); });
      forward.end(body);
    });
  });

  return new Promise((resolve, reject) => {
    server.once("error", reject);
    server.listen(0, "127.0.0.1", () => {
      base = `http://127.0.0.1:${server.address().port}/${secret}`;
      resolve({ base, server });
    });
  });
}

// Every property each login library generation reads. Ones a version does not know are ignored.
function sessionProxyJvmArgs(base) {
  return [
    `-Dminecraft.api.session.host=${base}/session`,
    `-Dminecraft.api.services.host=${base}/services`,
    `-Dminecraft.api.profiles.host=${base}/profiles`,
    `-Dminecraft.api.discovery.host=${base}/discovery/minecraft/client`
  ];
}

module.exports = { startSessionProxy, sessionProxyJvmArgs, createFakeToken, rewriteDiscovery };

/* ---- helper process: line 1 in = {realToken, fakeToken}, line 2 = {pid}; line 1 out = {base} ---- */
if (process.argv.includes("--river-session-proxy")) {
  let buffer = "";
  let started = false;
  let giveUp = setTimeout(() => process.exit(1), 10 * 60 * 1000);
  process.stdin.on("data", (chunk) => {
    buffer += chunk;
    let end;
    while ((end = buffer.indexOf("\n")) >= 0) {
      const message = JSON.parse(buffer.slice(0, end));
      buffer = buffer.slice(end + 1);
      if (!started) {
        started = true;
        startSessionProxy(message).then(({ base }) => process.stdout.write(`${JSON.stringify({ base })}\n`));
      } else if (message.pid) {
        clearTimeout(giveUp);
        setInterval(() => {
          try { process.kill(message.pid, 0); } catch { process.exit(0); }
        }, 5000);
      }
    }
  });
}
