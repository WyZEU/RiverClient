const esbuild = require("esbuild");
const fs = require("node:fs");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const root = path.resolve(__dirname, "..");
const out = path.join(root, "app");

fs.rmSync(out, { recursive: true, force: true });
fs.mkdirSync(path.join(out, "renderer"), { recursive: true });
fs.cpSync(path.join(root, "src", "assets"), path.join(out, "assets"), { recursive: true });
fs.cpSync(path.join(root, "src", "config"), path.join(out, "config"), { recursive: true });
fs.cpSync(path.join(root, "src", "bundled"), path.join(out, "bundled"), { recursive: true });
const pkg = JSON.parse(fs.readFileSync(path.join(root, "package.json"), "utf8"));
const buildVersionPath = path.join(out, "config", "build-version.json");
const previousBuild = JSON.parse(fs.readFileSync(buildVersionPath, "utf8"));
// Stamp development builds too, so a version bump does not leave the update UI
// reading the old checked-in release snapshot. Preserve the legacy publisher's
// explicit version override and channel; signed releases always use riverVersion.
let buildVersion = {
  version: process.env.RIVER_PUBLISH_VERSION || pkg.riverVersion || pkg.version,
  channel: previousBuild.channel || "stable", builtAt: new Date().toISOString()
};
if (process.env.RIVER_RELEASE_BUILD === "1") {
  const release = JSON.parse(fs.readFileSync(path.join(out, "bundled", "river-build-info.json"), "utf8"));
  if (release.sourceCommit !== process.env.GITHUB_SHA || release.version !== pkg.riverVersion) {
    throw new Error("Staged runtime provenance does not match the release source/version.");
  }
  buildVersion = {
    version: release.version, channel: "stable", sourceCommit: release.sourceCommit,
    builtAt: new Date().toISOString()
  };
}
fs.writeFileSync(buildVersionPath, JSON.stringify(buildVersion, null, 2));
// PowerShell helper for the now-playing feed: a data file, not something esbuild bundles.
fs.copyFileSync(path.join(root, "src", "now-playing.ps1"), path.join(out, "now-playing.ps1"));
fs.copyFileSync(path.join(root, "src", "linux-update.js"), path.join(out, "linux-update.js"));
// Now-playing native helper: extracts media-session metadata AND album art (the .ps1
// fallback cannot get artwork). Recompile from source when csc is available so the
// binary stays in sync; otherwise ship the checked-in prebuilt exe as-is.
compileNowPlayingHelper(path.join(root, "src"), path.join(out, "np-helper.exe"));

function buildTailwind(input, outfile) {
  const cli = path.join(root, "node_modules", "@tailwindcss", "cli", "dist", "index.mjs");
  const result = spawnSync(
    process.execPath,
    [cli, "--input", input, "--output", outfile, "--minify"],
    { cwd: root, stdio: "inherit" }
  );
  if (result.status !== 0) {
    throw new Error(`Tailwind build failed with exit code ${result.status}`);
  }
}

function compileNowPlayingHelper(srcDir, outExe) {
  const strict = process.env.RIVER_RELEASE_BUILD === "1" && process.platform === "win32";
  // Backslashes are escape sequences in a JavaScript string: written singly, "\v4.0.30319"
  // became a vertical tab and every one of these paths pointed nowhere, so csc was never
  // found and a signed build always failed. Keep them raw.
  const csc = String.raw`C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe`;
  const wm = String.raw`C:\Windows\System32\WinMetadata`;
  const facBase = String.raw`C:\Program Files (x86)\Reference Assemblies\Microsoft\Framework\.NETFramework`;
  const prebuilt = path.join(srcDir, "np-helper.exe");
  if (process.platform !== "win32" || !fs.existsSync(csc)) {
    if (strict) throw new Error("Signed Windows releases require the native C# compiler.");
    if (fs.existsSync(prebuilt)) { fs.copyFileSync(prebuilt, outExe); console.log("np-helper: used prebuilt exe (no csc)"); }
    return;
  }
  let fac = "";
  try { for (const v of fs.readdirSync(facBase)) { const f = path.join(facBase, v, "Facades"); if (fs.existsSync(path.join(f, "System.Runtime.dll"))) { fac = f; break; } } } catch {}
  if (!fac) {
    if (strict) throw new Error("Missing .NET Framework reference assemblies for np-helper.");
    if (fs.existsSync(prebuilt)) fs.copyFileSync(prebuilt, outExe);
    return;
  }
  const args = ["/nologo","/target:exe","/platform:x64","/out:"+outExe,
    "/reference:"+path.join(wm,"Windows.Media.winmd"),
    "/reference:"+path.join(wm,"Windows.Storage.winmd"),
    "/reference:"+path.join(wm,"Windows.Foundation.winmd"),
    "/reference:"+path.join(fac,"System.Runtime.dll"),
    "/reference:"+path.join(fac,"System.Threading.dll"),
    "/reference:"+path.join(fac,"System.IO.dll"),
    path.join(srcDir, "np-helper.cs")];
  const r = spawnSync(csc, args, { stdio: "pipe" });
  if (r.status === 0 && fs.existsSync(outExe)) { console.log("np-helper: compiled from source"); if (!strict) fs.copyFileSync(outExe, prebuilt); }
  else if (strict) { throw new Error(`np-helper compilation failed: ${r.error?.message || ""}\n${r.stdout || ""}\n${r.stderr || ""}`); }
  else if (fs.existsSync(prebuilt)) { fs.copyFileSync(prebuilt, outExe); console.log("np-helper: compile failed, used prebuilt"); }
}


// A Blockbench export carries the model's cubes and texture; the skin viewer only reads its
// rig (groups) and animations, so that is all that goes into the bundle.
const bbmodel = {
  name: "bbmodel",
  setup(build) {
    build.onLoad({ filter: /\.bbmodel$/ }, (args) => {
      const { groups, animations } = JSON.parse(fs.readFileSync(args.path, "utf8"));
      return { contents: JSON.stringify({ groups, animations }), loader: "json" };
    });
  }
};

async function bundle() {
  await esbuild.build({
    entryPoints: [path.join(root, "src", "main.js")],
    bundle: true,
    platform: "node",
    target: "node22",
    minify: false,
    sourcemap: false,
    outfile: path.join(out, "main.js"),
    external: ["electron"]
  });

  // The main window's bridge, plus one each for the updater and log windows. Those two
  // are separate files rather than one shared bridge so each window is handed only the
  // channels it uses.
  for (const name of ["preload.js", "preload-updater.js", "preload-logs.js", "session-proxy.js"]) {
    await esbuild.build({
      entryPoints: [path.join(root, "src", name)],
      bundle: true,
      platform: "node",
      target: "node22",
      minify: false,
      sourcemap: false,
      outfile: path.join(out, name),
      external: ["electron"]
    });
  }

  await esbuild.build({
    entryPoints: [path.join(root, "src", "renderer-react", "main.jsx")],
    bundle: true,
    platform: "browser",
    target: "chrome132",
    minify: true,
    sourcemap: false,
    jsx: "automatic",
    plugins: [bbmodel],
    outfile: path.join(out, "renderer", "renderer.js")
  });

  // Standalone updater window: its own React entry, bundled like the main renderer.
  await esbuild.build({
    entryPoints: [path.join(root, "src", "renderer-react", "updater.jsx")],
    bundle: true,
    platform: "browser",
    target: "chrome132",
    minify: true,
    sourcemap: false,
    jsx: "automatic",
    external: ["electron"],
    outfile: path.join(out, "renderer", "updater.js")
  });

  // Standalone game-log window: its own React entry, bundled like the updater.
  await esbuild.build({
    entryPoints: [path.join(root, "src", "renderer-react", "logs.jsx")],
    bundle: true,
    platform: "browser",
    target: "chrome132",
    minify: true,
    sourcemap: false,
    jsx: "automatic",
    external: ["electron"],
    outfile: path.join(out, "renderer", "logs.js")
  });

  // This puts index.html on one line, so its inline <script>s must only use /* */
  // comments: a // comment would swallow the rest of the script.
  const html = fs.readFileSync(path.join(root, "src", "renderer-react", "index.html"), "utf8")
    .replace(/\s+/g, " ")
    .replace(/> </g, "><")
    .trim();
  fs.writeFileSync(path.join(out, "renderer", "index.html"), html);

  const minifyCss = (source) => source
    .replace(/\/\*[\s\S]*?\*\//g, "")
    .replace(/\s+/g, " ")
    .replace(/\s*([{}:;,>])\s*/g, "$1")
    .trim();

  // styles.css is a Tailwind v4 entry (@import "tailwindcss"), so it has to go
  // through the compiler - the old regex "minifier" would emit it verbatim and the
  // app would render with no utilities at all.
  buildTailwind(
    path.join(root, "src", "renderer-react", "styles.css"),
    path.join(out, "renderer", "styles.css")
  );

  const updaterCss = minifyCss(fs.readFileSync(path.join(root, "src", "renderer-react", "updater.css"), "utf8"));
  fs.writeFileSync(path.join(out, "renderer", "updater.css"), updaterCss);

  const logsCss = minifyCss(fs.readFileSync(path.join(root, "src", "renderer-react", "logs.css"), "utf8"));
  fs.writeFileSync(path.join(out, "renderer", "logs.css"), logsCss);

  /*
    Both of these windows are bundled locally and talk to the main process over their
    preload bridge, so nothing they need comes off the network. Saying that explicitly
    means a bug in a dependency cannot turn into a request leaving the machine.
    'unsafe-inline' is there for styles only, because React sets style attributes.
  */
  const csp = "default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
    + "img-src 'self' data:; font-src 'self'; connect-src 'none'; object-src 'none'; base-uri 'none'";
  /*
    The window paints a frame before its bundle parses and React mounts. Without this that
    frame is a blank dark rectangle. This static markup is styled inline so it is on screen
    on the first frame; each entry removes #boot right after it renders (see updater.jsx /
    logs.jsx). It is a sibling of #root, not a child, so React never sees a non-empty root.
  */
  const splash = (label) =>
    "<div id=\"boot\" role=\"status\" style=\"position:fixed;inset:0;z-index:9999;"
    + "display:flex;flex-direction:column;align-items:center;justify-content:center;gap:14px;"
    + "background:#0e1218;color:#eef0f4;font-family:'Segoe UI',Inter,system-ui,sans-serif;"
    + "-webkit-app-region:drag\">"
    + "<strong style=\"font-size:13px;font-weight:600;letter-spacing:.02em\">River Client</strong>"
    + "<span style=\"font-size:11px;color:#9297a2\">" + label + "</span>"
    + "<div style=\"width:150px;height:3px;border-radius:999px;background:#23262e;overflow:hidden\">"
    + "<div style=\"width:40%;height:100%;border-radius:inherit;background:#3b82f6;"
    + "animation:river-splash 1.15s ease-in-out infinite\"></div></div>"
    + "<style>@keyframes river-splash{0%{transform:translateX(-100%)}100%{transform:translateX(325%)}}</style>"
    + "</div>";
  const shell = (title, name, splashLabel) =>
    "<!doctype html><html lang=\"en\"><head><meta charset=\"UTF-8\" />"
    + "<meta http-equiv=\"Content-Security-Policy\" content=\"" + csp + "\" />"
    + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\" />"
    + "<title>" + title + "</title>"
    + "<link rel=\"stylesheet\" href=\"./" + name + ".css\" /></head>"
    + "<body>" + splash(splashLabel) + "<div id=\"root\"></div>"
    + "<script src=\"./" + name + ".js\"></script></body></html>";

  fs.writeFileSync(path.join(out, "renderer", "updater.html"), shell("River Client Updater", "updater", "Preparing update"));
  fs.writeFileSync(path.join(out, "renderer", "logs.html"), shell("River Client - Game log", "logs", "Loading log"));
}

bundle().catch((error) => {
  console.error(error);
  process.exit(1);
});
