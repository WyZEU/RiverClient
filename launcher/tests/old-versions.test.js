const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const vm = require("node:vm");
const { oldLoggingArgs, DROP_LOOKUPS, NO_LOOKUPS } = require("../src/old-logging.js");

const source = fs.readFileSync(path.join(__dirname, "../src/main.js"), "utf8");
function extract(name) {
  const start = source.search(new RegExp(`^(?:async )?function ${name}\\(`, "m"));
  assert.ok(start >= 0, name);
  return source.slice(start, source.indexOf("\n}", start) + 2);
}

test("merging a loader profile keeps the LWJGL this system uses when a later entry is for another one", () => {
  const context = vm.createContext({ isLibraryAllowed: (library) => !library.otherSystem });
  vm.runInContext(extract("mergeLibraries"), context);
  const merged = context.mergeLibraries(
    [{ name: "org.lwjgl.lwjgl:lwjgl:2.9.4" }, { name: "org.lwjgl.lwjgl:lwjgl:2.9.2", otherSystem: true }],
    [{ name: "net.fabricmc:fabric-loader:0.20.1" }]
  );
  assert.deepEqual(Array.from(merged, (library) => library.name), ["org.lwjgl.lwjgl:lwjgl:2.9.4", "net.fabricmc:fabric-loader:0.20.1"]);
});

test("old versions get the log4j protection their release needs, fixed ones get nothing", (t) => {
  const directory = fs.mkdtempSync(path.join(os.tmpdir(), "river-log-"));
  t.after(() => fs.rmSync(directory, { recursive: true, force: true }));
  const version = (id, releaseTime) => ({ releaseTime, logging: { client: { file: { id } } } });
  const config = (args) => fs.readFileSync(args[0].replace("-Dlog4j.configurationFile=", ""), "utf8");
  assert.equal(config(oldLoggingArgs(version("client-1.7.xml", "2015-12-03T09:24:39+00:00"), directory)), DROP_LOOKUPS);
  assert.equal(config(oldLoggingArgs(version("client-1.12.xml", "2021-01-14T16:05:32+00:00"), directory)), NO_LOOKUPS);
  assert.deepEqual(oldLoggingArgs(version("client-1.12.xml", "2023-06-12T13:25:51+00:00"), directory), []);
  assert.deepEqual(oldLoggingArgs({ releaseTime: "2015-12-03T09:24:39+00:00" }, directory), []);
});
