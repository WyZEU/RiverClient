/*
  Testers are the RIVER_TESTER_UUIDS secret plus config/testers.json in R2. The secret is
  write-only, so nobody could be added to it without retyping everyone already on it,
  or removed without knowing who is; the R2 list can be read and edited one person at a
  time with `npm run testers` in launcher/. The config/ prefix is never served publicly
  (isPublicDownloadKey only allows releases/).
*/
export async function testerUuids(env) {
  const normalize = (entry) => String(entry || "").trim().replace(/-/g, "").toLowerCase();
  const fromSecret = String(env.RIVER_TESTER_UUIDS || "").split(",").map(normalize);
  let fromList = [];
  try {
    const object = await env.UPDATES.get("config/testers.json");
    const payload = object ? await object.json() : null;
    fromList = (Array.isArray(payload?.testers) ? payload.testers : []).map((tester) => normalize(tester?.uuid));
  } catch {}
  return [...fromSecret, ...fromList].filter(Boolean);
}
