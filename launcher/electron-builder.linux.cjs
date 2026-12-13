const pkg = require("./package.json");

if (!/^(0|[1-9]\d*)(\.(0|[1-9]\d*)){2,3}$/.test(pkg.riverVersion)) {
  throw new Error("Linux releases require canonical MAJOR.MINOR.PATCH[.HOTFIX].");
}
// A hotfix adds a fourth number (0.3.4.1). The packaged app's own version has to stay
// semver, so it keeps the first three; River compares and shows riverVersion.
const appVersion = pkg.riverVersion.split(".").slice(0, 3).join(".");

module.exports = {
  ...pkg.build,
  extends: null,
  files: [...pkg.build.files, "!app/bundled/**"],
  extraMetadata: { version: appVersion },
  publish: null
};
