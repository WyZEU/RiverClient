// YouTube for the in-game module, Shorts and normal videos. Minecraft cannot show a web page,
// so the launcher runs one in a window that is never shown and sends the picture of the video
// to the game over a local socket. The game sends back keys, clicks, searches and the wheel.
const fs = require("fs");
const net = require("net");
const path = require("path");
const crypto = require("crypto");

const PARTITION = "persist:river-shorts";
const HOME = "https://www.youtube.com/shorts";
// The window's size for Shorts, and for everything else: a normal video, search results. The
// second one is shown from under YouTube's header, in the shape of a video.
const TALL = [360, 640];
const WIDE = [640, 560];
const HEADER = 56;
const FPS = 30;

// What is not part of the video and its controls: the overflow menu, Remix, the sound disc,
// search suggestions and carousels. Comments are sized to sit inside the video.
const CSS = `
ytd-shorts-player-controls button-view-model,
yt-shorts-suggested-action-view-model,
yt-reel-carousel-view-model,
pivot-button-view-model,
reel-action-bar-view-model button-view-model:has(button[aria-label^="Remix"]) { display: none !important; }
yt-shorts-video-title-view-model { max-height: 20px !important; overflow: hidden !important; }
ytd-reel-video-renderer, ytd-player, .html5-video-player { border-radius: 0 !important; }
/* Pause and volume stay up: there is no mouse resting on the video to bring them back. */
.player-controls { opacity: 1 !important; }
html { scrollbar-width: none !important; }
::-webkit-scrollbar { display: none !important; }
#anchored-panel > * { width: 100% !important; min-width: 0 !important; }
`;

/*
  Run in the page four times a second: keeps the game's volume, holds the video while the
  panel is not on screen and, for Shorts, reports where on the page the picture sits. Pausing
  is otherwise left to the page, so its own pause button works. The play listener sets the
  volume as each new video starts, so none of them gets a loud first moment.
*/
const pageScript = (visible, volume) => `(() => {
  window.__riverVolume = ${volume};
  if (!window.__riverHooked) {
    window.__riverHooked = true;
    addEventListener("play", (e) => { e.target.volume = window.__riverVolume; }, true);
  }
  // A notice, a survey or the share box sits over the video and can be bigger than it.
  if ([...document.querySelectorAll('tp-yt-paper-dialog, [aria-modal="true"]')]
    .some((d) => d.getBoundingClientRect().width && d.checkVisibility({ visibilityProperty: true }))) return "dialog";
  const shorts = location.pathname.startsWith("/shorts");
  // A normal video plays in the watch player. Shorts stack several, so it is the middle one.
  let video = shorts ? null : document.querySelector("#movie_player video");
  let best = Infinity;
  if (shorts) for (const v of document.querySelectorAll("video")) {
    const r = v.getBoundingClientRect();
    if (!r.width) continue;
    const off = Math.abs(r.top + r.height / 2 - innerHeight / 2);
    if (off < best) { best = off; video = v; }
  }
  if (!video) return null;
  window.__riverVideo = video;
  video.volume = window.__riverVolume;
  if (!${visible}) {
    if (!video.paused) { video.pause(); window.__riverHeld = video; }
  } else if (window.__riverHeld) {
    if (window.__riverHeld === video) video.play().catch(() => {});
    window.__riverHeld = null;
  }
  if (!shorts) return null;
  // The picture is the player's whole 9:16 frame. A square or wide video fills only part of
  // it, and the buttons sit on the frame, not on the video.
  const player = (video.closest(".html5-video-player") || video).getBoundingClientRect();
  const r = { top: player.top, height: player.height, width: Math.round(player.height * 9 / 16) };
  r.left = Math.round(player.left + (player.width - r.width) / 2);
  // Comments, fitted to that frame: YouTube lays them out wider than this small page.
  const panel = document.getElementById("anchored-panel");
  if (panel) {
    for (const [key, value] of [["left", r.left + "px"], ["right", "auto"], ["width", r.width + "px"], ["min-width", "0"], ["transform", "none"]]) {
      panel.style.setProperty(key, value, "important");
    }
  }
  return [r.left, r.top, r.width, r.height, innerWidth, innerHeight];
})()`;

// Sent to the game in place of a picture, as a frame zero wide.
const OFFLINE = 1;
const NEEDS_SIGN_IN = 2;

let server = null;
let infoFile = "";
let token = "";
let socket = null;
let win = null;
let signInWindow = null;
let timer = null;
let crop = null;
let target = HOME;
let visible = true;
let volume = 1;

function partitionSession() {
  return require("electron").session.fromPartition(PARTITION);
}

/** The launcher's own navigation rules are for its local pages, not for this window. */
function owns(contents) {
  return contents.session === partitionSession();
}

function isGoogle(url) {
  try {
    const host = new URL(url).hostname;
    return /(^|\.)(youtube\.com|google\.com)$/.test(host) || /(^|\.)google\.[a-z.]{2,6}$/.test(host);
  } catch {
    return false;
  }
}

function send(width, height, body) {
  if (!socket || socket.destroyed) return;
  const head = Buffer.alloc(8);
  head.writeInt32BE(width, 0);
  head.writeInt32BE(height, 4);
  socket.write(head);
  if (body) socket.write(body);
}

function paint(image) {
  // The game is behind: drop this frame rather than queue it.
  if (!socket || socket.writableLength > 1_500_000) return;
  let out = image;
  if (crop) {
    const k = image.getSize().width / crop[4];
    out = image.crop({ x: Math.round(crop[0] * k), y: Math.round(crop[1] * k), width: Math.round(crop[2] * k), height: Math.round(crop[3] * k) });
  }
  const { width, height } = out.getSize();
  const pixels = out.toBitmap();
  if (width > 0 && height > 0 && pixels.length === width * height * 4) send(width, height, pixels);
}

async function openWindow() {
  if (win) return;
  const { BrowserWindow } = require("electron");
  const ses = partitionSession();
  ses.setPermissionRequestHandler((_contents, permission, done) => done(permission === "clipboard-sanitized-write"));
  // SOCS=CAI is "reject all" on YouTube's cookie prompt. PREF keeps the labels in English,
  // which the rules above match on.
  const cookie = { url: HOME, domain: ".youtube.com", secure: true };
  if (!(await ses.cookies.get({ name: "SOCS" })).length) await ses.cookies.set({ ...cookie, name: "SOCS", value: "CAI" });
  if (!(await ses.cookies.get({ name: "PREF" })).length) await ses.cookies.set({ ...cookie, name: "PREF", value: "hl=en" });
  if (win || !socket) return;

  crop = null;
  win = new BrowserWindow({
    show: false, width: TALL[0], height: TALL[1], useContentSize: true, skipTaskbar: true,
    webPreferences: { offscreen: true, partition: PARTITION, sandbox: true, contextIsolation: true, nodeIntegration: false, backgroundThrottling: false }
  });
  const contents = win.webContents;
  contents.setFrameRate(FPS);
  contents.setWindowOpenHandler(() => ({ action: "deny" }));
  contents.on("will-navigate", (event, url) => {
    // A sign-in page cannot be typed into from the game, so the video stays and the game
    // says where to sign in instead.
    const signIn = /^https:\/\/(accounts\.google\.|www\.youtube\.com\/signin)/.test(url);
    if (signIn) send(0, NEEDS_SIGN_IN);
    if (signIn || !isGoogle(url)) event.preventDefault();
  });
  contents.on("paint", (_event, _dirty, image) => paint(image));
  contents.on("dom-ready", () => contents.insertCSS(CSS).catch(() => {}));
  contents.on("did-fail-load", (_event, code, _description, _url, isMainFrame) => {
    // -3 is a load replaced by another one, which YouTube's own redirects do.
    if (!isMainFrame || code === -3) return;
    send(0, OFFLINE);
    setTimeout(() => win?.webContents.loadURL(target).catch(() => {}), 5000);
  });
  win.on("closed", () => { win = null; });
  contents.loadURL(target).catch(() => {});

  // A script sent to a loading page waits for it, so only one is ever waiting.
  let asking = false;
  timer = setInterval(async () => {
    if (!win || asking) return;
    asking = true;
    try {
      const url = contents.getURL();
      if (!url.startsWith("https://www.youtube.com/")) {
        crop = null;
        return;
      }
      const tall = fit(url);
      const rect = await contents.executeJavaScript(pageScript(visible, volume));
      if (!win) return;
      const [width, height] = win.getContentSize();
      // With a box open on the page, all of the page, so it can be read and its buttons pressed.
      if (rect === "dialog") show([0, 0, width, height, width, height]);
      else if (!tall) show(videoView(width, height));
      // Only a video that is wholly on the page: mid-scroll the last place is kept, so the
      // picture shows the scroll instead of jumping about.
      else if (rect && rect[1] >= 0 && rect[1] + rect[3] <= rect[5] && rect[0] >= 0 && rect[0] + rect[2] <= rect[4]) show(rect);
    } catch {} finally {
      asking = false;
    }
  }, 250);
}

function closeWindow() {
  if (timer) clearInterval(timer);
  timer = null;
  if (win && !win.isDestroyed()) win.destroy();
  win = null;
}

/**
 * A real window on Google's own sign-in page, opened only when the player asks for it. The
 * account stays in this window's private store, which the launcher never reads.
 */
function signIn() {
  if (signInWindow) return signInWindow.focus();
  const { BrowserWindow } = require("electron");
  signInWindow = new BrowserWindow({
    width: 480, height: 720, title: "Sign in to YouTube", autoHideMenuBar: true,
    webPreferences: { partition: PARTITION, sandbox: true, contextIsolation: true, nodeIntegration: false }
  });
  const contents = signInWindow.webContents;
  contents.setWindowOpenHandler(() => ({ action: "deny" }));
  contents.on("will-navigate", (event, url) => { if (!isGoogle(url)) event.preventDefault(); });
  contents.on("did-navigate", (_event, url) => {
    if (url.startsWith("https://www.youtube.com/")) signInWindow?.close();
  });
  signInWindow.on("closed", () => {
    signInWindow = null;
    win?.webContents.loadURL(target).catch(() => {});
  });
  signInWindow.loadURL("https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fwww.youtube.com%2F").catch(() => {});
}

/**
 * Where the game's search box goes: a YouTube link opens that page, anything else is searched
 * for. Nothing outside youtube.com is ever opened.
 */
function address(text) {
  const typed = String(text || "").trim();
  if (!typed) return null;
  if (/^(https?:\/\/)?((www|m|music)\.)?(youtube\.com|youtu\.be)\//i.test(typed)) {
    try {
      const url = new URL(/^https?:/i.test(typed) ? typed : "https://" + typed);
      if (url.hostname === "youtu.be") {
        const time = url.searchParams.get("t");
        return "https://www.youtube.com/watch?v=" + encodeURIComponent(url.pathname.slice(1)) + (time ? "&t=" + encodeURIComponent(time) : "");
      }
      return "https://www.youtube.com" + url.pathname + url.search;
    } catch {}
  }
  return "https://www.youtube.com/results?search_query=" + encodeURIComponent(typed);
}

/** The view of a video or results page: under YouTube's header, in the shape of a video. */
const videoView = (width, height) => [0, HEADER, width, Math.round(width * 9 / 16), width, height];

/** Sends the game this part of the page from now on. */
function show(view) {
  if (crop && view.every((value, i) => Math.abs(value - crop[i]) <= 0.5)) return;
  crop = view;
  win.webContents.invalidate();
}

/**
 * Sizes the window for the page. Anything but Shorts gets its view before the page has loaded,
 * so the game never sees YouTube's header and the rest of the page meanwhile. True for Shorts,
 * whose view is wherever the page says the video is.
 */
function fit(url) {
  const tall = url.startsWith(HOME);
  const [width, height] = tall ? TALL : WIDE;
  if (win.getContentSize()[0] !== width) {
    win.setContentSize(width, height);
    crop = null;
  }
  if (!tall && !crop) show(videoView(width, height));
  return tall;
}

function go(url) {
  target = url;
  crop = null;
  fit(url);
  win.webContents.loadURL(url).catch(() => {});
}

function key(code) {
  win.webContents.sendInputEvent({ type: "keyDown", keyCode: code });
  win.webContents.sendInputEvent({ type: "keyUp", keyCode: code });
}

/** A point in the game's picture, as fractions of its size, to a point on the page. */
function pagePoint(fx, fy) {
  const [left, top, width, height] = crop || [0, 0, ...win.getContentSize()];
  const clamp = (v) => Math.min(1, Math.max(0, Number(v) || 0));
  return { x: Math.round(left + clamp(fx) * width), y: Math.round(top + clamp(fy) * height) };
}

function command(line) {
  const [name, a, b, c] = line.split(" ");
  if (name === "show" || name === "hide") {
    visible = name === "show";
    if (visible) win?.webContents.invalidate();
    return;
  }
  if (name === "volume") {
    volume = Math.min(100, Math.max(0, Number(a) || 0)) / 100;
    return;
  }
  if (name === "signin") return void signIn();
  if (!win) return;
  const contents = win.webContents;
  const tall = contents.getURL().startsWith(HOME);
  if (name === "next") {
    if (tall) key("Down");
    else contents.executeJavaScript('document.querySelector("#movie_player .ytp-next-button")?.click()', true).catch(() => {});
  } else if (name === "prev") {
    // Back through the videos and searches that led here.
    if (tall) key("Up");
    else if (contents.navigationHistory.canGoBack()) contents.navigationHistory.goBack();
  } else if (name === "pause") {
    contents.executeJavaScript("{ const v = window.__riverVideo; if (v) v.paused ? v.play() : v.pause(); }", true).catch(() => {});
  } else if (name === "shorts") go(HOME);
  else if (name === "open") {
    const url = address(line.slice(name.length + 1));
    if (url) go(url);
  } else if (name === "move") contents.sendInputEvent({ type: "mouseMove", ...pagePoint(a, b) });
  else if (name === "click") {
    const point = pagePoint(a, b);
    win.webContents.sendInputEvent({ type: "mouseMove", ...point });
    win.webContents.sendInputEvent({ type: "mouseDown", ...point, button: "left", clickCount: 1 });
    win.webContents.sendInputEvent({ type: "mouseUp", ...point, button: "left", clickCount: 1 });
  } else if (name === "wheel") {
    win.webContents.sendInputEvent({ type: "mouseWheel", ...pagePoint(a, b), deltaX: 0, deltaY: Math.sign(Number(c) || 0) * 120, canScroll: true });
  }
}

function connected(incoming) {
  let authed = false;
  let buffered = "";
  incoming.on("error", () => {});
  incoming.on("data", (chunk) => {
    buffered += chunk.toString("utf8");
    if (buffered.length > 4096) return incoming.destroy();
    let end;
    while ((end = buffered.indexOf("\n")) >= 0) {
      const line = buffered.slice(0, end).trim();
      buffered = buffered.slice(end + 1);
      if (authed) command(line);
      else if (line === token) {
        authed = true;
        socket?.destroy();
        socket = incoming;
        visible = true;
        openWindow().catch(() => {});
        win?.webContents.invalidate();
      } else return incoming.destroy();
    }
  });
  incoming.on("close", () => {
    if (socket !== incoming) return;
    socket = null;
    closeWindow();
  });
}

/** Listens for the game. Nothing is loaded from YouTube until the module asks. */
function start(bridgeDir) {
  stop();
  token = crypto.randomBytes(24).toString("hex");
  infoFile = path.join(bridgeDir, "shorts.json");
  server = net.createServer(connected);
  server.on("error", () => {});
  server.listen(0, "127.0.0.1", () => {
    try {
      fs.mkdirSync(bridgeDir, { recursive: true });
      fs.writeFileSync(infoFile, JSON.stringify({ port: server.address().port, token }), { mode: 0o600 });
    } catch {}
  });
}

function stop() {
  socket?.destroy();
  socket = null;
  server?.close();
  server = null;
  target = HOME;
  closeWindow();
  signInWindow?.destroy();
  signInWindow = null;
  if (infoFile) {
    try { fs.rmSync(infoFile, { force: true }); } catch {}
    infoFile = "";
  }
}

module.exports = { start, stop, owns };
