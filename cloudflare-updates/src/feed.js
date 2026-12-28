/*
  Chunk: the phone's photo feed.

  Who sees a post:
  - its author, always, with its state;
  - the author's River friends, straight away;
  - everyone else only if the author asked for that AND staff approved it.

  Moderation: text is filtered, two reports hide a post or a comment until staff look at it,
  staff can remove posts and ban accounts from posting, and only friends can comment.
*/
export const MAX_PHOTO_BYTES = 384 * 1024;
export const MAX_CAPTION = 200;
export const MAX_COMMENT = 140;
export const MAX_COMMENTS = 100;
export const KEEP_POSTS = 1000;
export const HIDE_AT = 2;
const PAGE = 10;
const MAX_LIKES = 5000;

const INDEX = "fdi";
const BANS = "fdb";
const postKey = (id) => `fd:${id}`;
const photoKey = (id) => `fdp:${id}`;

// Links, addresses and phone numbers: the usual ways to pull someone out of the game.
const CONTACT = /(https?:\/\/|\bwww\.|discord\.gg|discord(app)?\.com\/invite|\b[a-z0-9-]{2,}\.(com|net|org|gg|io|xyz|ru|tk|link|me)\b|[\w.+-]+@[\w-]+\.\w{2,}|\+\d[\d ()-]{7,}|\b\d{9,}\b)/i;

const oneLine = (value, max) => String(value || "")
  .replace(/[\u0000-\u001f\u007f\u200b-\u200f\u202a-\u202e\u2066-\u2069\ufeff§]/g, " ")
  .replace(/\s+/g, " ").trim().slice(0, max);

const toBase64 = (bytes) => {
  let text = "";
  for (let i = 0; i < bytes.length; i += 0x8000) text += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  return btoa(text);
};

const fail = (message, code = "refused") => ({ ok: false, code, message });

export class Feed {
  constructor(store, { isProfane = () => false, notify = () => {}, now = () => Date.now() } = {}) {
    this.store = store;
    this.isProfane = isProfane;
    this.notify = notify;
    this.now = now;
  }

  async handle(route, session, body) {
    switch (route) {
      case "/feed/list": return this.list(session, body);
      case "/feed/image": return this.image(session, body);
      case "/feed/post": return this.create(session, body);
      case "/feed/like": return this.like(session, body);
      case "/feed/comments": return this.comments(session, body);
      case "/feed/comment": return this.comment(session, body);
      case "/feed/delete": return this.remove(session, body);
      case "/feed/report": return this.report(session, body);
      default: return fail("Unknown feed route.", "not_found");
    }
  }

  index() { return this.store.get(INDEX, []); }
  bans() { return this.store.get(BANS, []); }
  async isBanned(uuid) { return (await this.bans()).some((entry) => entry.uuid === uuid); }

  refuseText(text) {
    if (this.isProfane(text)) return "Keep it friendly: that has a word that isn't allowed.";
    if (CONTACT.test(text)) return "Links, emails and phone numbers aren't allowed here.";
    return "";
  }

  /* What one viewer may see. Built once per request so each author is only looked up once. */
  async viewer(session) {
    const friends = new Set(await this.store.friendsOf(session.uuid));
    const banned = new Set((await this.bans()).map((entry) => entry.uuid));
    const blocked = new Map();
    const isBlocked = async (uuid) => {
      if (!blocked.has(uuid)) blocked.set(uuid, await this.store.isBlockedEitherWay(session.uuid, uuid));
      return blocked.get(uuid);
    };
    const me = session.uuid;
    const sees = async (post) => {
      if (!post) return false;
      if (post.uuid === me) return true;
      if (post.status !== "ok" || banned.has(post.uuid)) return false;
      if (post.reports.some((entry) => entry.by === me)) return false;
      if (await isBlocked(post.uuid)) return false;
      return friends.has(post.uuid) || (post.everyone && post.approved);
    };
    const comments = async (post) => {
      const shown = [];
      for (const entry of post.comments) {
        if (entry.uuid !== me) {
          if (entry.hidden || banned.has(entry.uuid)) continue;
          if (entry.reports.some((report) => report.by === me)) continue;
          if (await isBlocked(entry.uuid)) continue;
        }
        shown.push(entry);
      }
      return shown;
    };
    return { me, friends, banned, sees, comments };
  }

  async describe(post, viewer) {
    const mine = post.uuid === viewer.me;
    let state = "";
    if (mine) {
      if (post.status === "removed") state = "removed";
      else if (post.status === "hidden") state = "hidden";
      else if (post.everyone && !post.approved) state = "waiting";
    }
    return {
      id: post.id, uuid: post.uuid, name: post.name, caption: post.caption, at: post.at, w: post.w, h: post.h,
      likes: post.likes.length, liked: post.likes.includes(viewer.me),
      comments: (await viewer.comments(post)).length,
      mine, canComment: mine || viewer.friends.has(post.uuid), state
    };
  }

  async list(session, body) {
    const everyone = body.tab === "everyone";
    const before = Number(body.before) || Number.MAX_SAFE_INTEGER;
    const viewer = await this.viewer(session);
    const posts = [];
    let more = false;
    const index = await this.index();
    for (let i = index.length - 1; i >= 0; i--) {
      const entry = index[i];
      if (entry.at >= before) continue;
      if (everyone ? !entry.everyone : entry.uuid !== viewer.me && !viewer.friends.has(entry.uuid)) continue;
      const post = await this.store.get(postKey(entry.id), null);
      if (!await viewer.sees(post)) continue;
      // The everyone tab only shows what has been approved, your own waiting posts aside.
      if (everyone && !post.approved && post.uuid !== viewer.me) continue;
      if (posts.length === PAGE) { more = true; break; }
      posts.push(await this.describe(post, viewer));
    }
    return { ok: true, posts, more, banned: viewer.banned.has(viewer.me) };
  }

  async visible(session, id) {
    const post = await this.store.get(postKey(String(id || "")), null);
    const viewer = await this.viewer(session);
    return (await viewer.sees(post)) ? { post, viewer } : null;
  }

  async image(session, body) {
    const found = await this.visible(session, body.id);
    if (!found || found.post.status === "removed") return fail("This post is gone.", "gone");
    const bytes = await this.store.get(photoKey(found.post.id), null);
    return bytes ? { ok: true, data: toBase64(bytes) } : fail("This post is gone.", "gone");
  }

  async create(session, body) {
    if (await this.isBanned(session.uuid)) return fail("You can't post on Chunk any more.", "banned");
    const caption = oneLine(body.caption, MAX_CAPTION);
    const refused = this.refuseText(caption);
    if (refused) return fail(refused);
    const data = body.data;
    if (typeof data !== "string" || !data || data.length > Math.ceil(MAX_PHOTO_BYTES / 3) * 4) return fail("That photo is too large.");
    let bytes;
    try { bytes = Uint8Array.from(atob(data), (c) => c.charCodeAt(0)); } catch { return fail("Could not read that photo."); }
    if (bytes.length < 4 || bytes[0] !== 0xff || bytes[1] !== 0xd8 || bytes[2] !== 0xff) return fail("Only photos can be posted.");

    const side = (value) => Math.max(1, Math.min(2048, Math.round(Number(value)) || 1));
    const post = {
      id: crypto.randomUUID(), uuid: session.uuid, name: session.name, caption, at: this.now(), w: side(body.w), h: side(body.h),
      everyone: body.everyone === true, approved: false, status: "ok", likes: [], comments: [], reports: []
    };
    await this.store.put(photoKey(post.id), bytes);
    await this.store.put(postKey(post.id), post);
    const index = await this.index();
    index.push({ id: post.id, uuid: post.uuid, at: post.at, everyone: post.everyone });
    while (index.length > KEEP_POSTS) await this.purge(index.shift().id);
    await this.store.put(INDEX, index);
    if (post.everyone) this.notify("A Chunk photo is waiting for review.");
    return { ok: true, post: await this.describe(post, await this.viewer(session)) };
  }

  async purge(id) {
    await this.store.storage.delete(postKey(id));
    await this.store.storage.delete(photoKey(id));
  }

  async like(session, body) {
    const found = await this.visible(session, body.id);
    if (!found) return fail("This post is gone.", "gone");
    const { post } = found;
    const likes = post.likes.filter((uuid) => uuid !== session.uuid);
    if (body.on === true && likes.length < MAX_LIKES) likes.push(session.uuid);
    post.likes = likes;
    await this.store.put(postKey(post.id), post);
    return { ok: true, likes: likes.length, liked: body.on === true };
  }

  async comments(session, body) {
    const found = await this.visible(session, body.id);
    if (!found) return fail("This post is gone.", "gone");
    const { post, viewer } = found;
    return {
      ok: true,
      canComment: post.uuid === viewer.me || viewer.friends.has(post.uuid),
      comments: (await viewer.comments(post)).map((entry) => ({
        id: entry.id, uuid: entry.uuid, name: entry.name, text: entry.text, at: entry.at,
        mine: entry.uuid === viewer.me, canDelete: entry.uuid === viewer.me || post.uuid === viewer.me
      }))
    };
  }

  async comment(session, body) {
    if (await this.isBanned(session.uuid)) return fail("You can't post on Chunk any more.", "banned");
    const found = await this.visible(session, body.id);
    if (!found) return fail("This post is gone.", "gone");
    const { post, viewer } = found;
    if (post.uuid !== viewer.me && !viewer.friends.has(post.uuid)) return fail("Only their friends can comment.", "not_friends");
    const text = oneLine(body.text, MAX_COMMENT);
    if (!text) return fail("Write something first.");
    const refused = this.refuseText(text);
    if (refused) return fail(refused);
    if (post.comments.length >= MAX_COMMENTS) return fail("This post has all the comments it can hold.");
    post.comments.push({ id: crypto.randomUUID(), uuid: session.uuid, name: session.name, text, at: this.now(), hidden: false, reports: [] });
    await this.store.put(postKey(post.id), post);
    return this.comments(session, body);
  }

  async remove(session, body) {
    const post = await this.store.get(postKey(String(body.id || "")), null);
    if (!post) return { ok: true };
    if (body.comment) {
      const entry = post.comments.find((c) => c.id === body.comment);
      if (!entry) return { ok: true };
      if (entry.uuid !== session.uuid && post.uuid !== session.uuid) return fail("That isn't yours to delete.");
      // A reported comment is only hidden, so deleting it can't dodge the review.
      if (entry.reports.length && entry.uuid === session.uuid) entry.hidden = true;
      else post.comments = post.comments.filter((c) => c !== entry);
      await this.store.put(postKey(post.id), post);
      return { ok: true };
    }
    if (post.uuid !== session.uuid) return fail("That isn't yours to delete.");
    if (post.reports.length || post.status !== "ok") {
      post.status = "removed";
      await this.store.put(postKey(post.id), post);
    } else {
      await this.purge(post.id);
    }
    await this.store.put(INDEX, (await this.index()).filter((entry) => entry.id !== post.id));
    // Kept posts stay reachable for staff, but leave every feed.
    if (post.status === "removed") {
      const held = await this.store.get("fdh", []);
      held.push(post.id);
      await this.store.put("fdh", held.slice(-200));
    }
    return { ok: true };
  }

  async report(session, body) {
    const found = await this.visible(session, body.id);
    if (!found) return { ok: true };
    const { post } = found;
    const entry = body.comment ? post.comments.find((c) => c.id === body.comment) : post;
    if (!entry) return { ok: true };
    if (entry.uuid === session.uuid) return fail("That is yours; delete it instead.");
    if (!entry.reports.some((report) => report.by === session.uuid)) {
      entry.reports.push({ by: session.uuid, name: session.name, reason: oneLine(body.reason, 80), at: this.now() });
      if (entry.reports.length >= HIDE_AT) {
        if (body.comment) entry.hidden = true;
        else if (entry.status === "ok") entry.status = "hidden";
      }
      await this.store.put(postKey(post.id), post);
      this.notify("Something on Chunk was reported.");
    }
    return { ok: true, message: "Thanks. Staff will look at it." };
  }

  // ------------------------------------------------------------------ staff

  /** Everything waiting for a person: new public photos, then reports. */
  async queue() {
    const waiting = [];
    const reported = [];
    const ids = [...(await this.index()).map((entry) => entry.id), ...await this.store.get("fdh", [])];
    for (const id of ids.reverse()) {
      const post = await this.store.get(postKey(id), null);
      if (!post) continue;
      const flagged = post.comments.filter((c) => c.reports.length);
      if (post.reports.length || flagged.length) {
        reported.push({ ...this.staffView(post), comments: flagged });
      } else if (post.everyone && !post.approved && post.status === "ok") {
        waiting.push(this.staffView(post));
      }
    }
    return { ok: true, waiting, reported, banned: await this.bans() };
  }

  staffView(post) {
    return {
      id: post.id, uuid: post.uuid, name: post.name, caption: post.caption, at: post.at,
      status: post.status, everyone: post.everyone, approved: post.approved, reports: post.reports
    };
  }

  async staffImage(id) {
    const bytes = await this.store.get(photoKey(String(id || "")), null);
    return bytes ? { ok: true, data: toBase64(bytes) } : fail("Gone.", "gone");
  }

  /** approve, keep, remove, ban or unban. */
  async act({ action, id, comment, uuid }) {
    if (action === "unban") {
      await this.store.put(BANS, (await this.bans()).filter((entry) => entry.uuid !== uuid));
      return { ok: true };
    }
    const post = await this.store.get(postKey(String(id || "")), null);
    if (!post) return fail("Gone.", "gone");
    const entry = comment ? post.comments.find((c) => c.id === comment) : null;
    if (comment && !entry) return fail("Gone.", "gone");

    if (action === "approve" && !comment) {
      post.approved = true;
      post.status = "ok";
      post.reports = [];
    } else if (action === "keep") {
      if (entry) { entry.hidden = false; entry.reports = []; }
      else { if (post.status === "hidden") post.status = "ok"; post.reports = []; }
    } else if (action === "remove") {
      if (entry) post.comments = post.comments.filter((c) => c !== entry);
      else { post.status = "removed"; post.reports = []; }
    } else if (action === "ban") {
      const target = entry || post;
      const bans = await this.bans();
      if (!bans.some((ban) => ban.uuid === target.uuid)) bans.push({ uuid: target.uuid, name: target.name, at: this.now() });
      await this.store.put(BANS, bans);
      if (entry) post.comments = post.comments.filter((c) => c !== entry);
      else { post.status = "removed"; post.reports = []; }
    } else {
      return fail("Unknown action.");
    }
    await this.store.put(postKey(post.id), post);
    return { ok: true };
  }
}
