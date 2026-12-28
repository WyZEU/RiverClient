/* The staff page for Chunk. It holds no data of its own: every request carries the moderator key. */
export function feedPage(nonce) {
  return `<!doctype html>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex">
<title>Chunk review</title>
<style nonce="${nonce}">
body{margin:0;background:#0d0e11;color:#f3f4f6;font:14px/1.5 system-ui,sans-serif}
main{max-width:640px;margin:0 auto;padding:16px}
h1{font-size:18px}h2{font-size:14px;margin-top:32px;color:#a1a1aa}
article{border:1px solid #27272a;padding:12px;margin:12px 0}
img{max-width:100%;display:block;margin:8px 0}
button,input{font:inherit;background:#18181b;color:inherit;border:1px solid #3f3f46;padding:8px 12px;margin:4px 8px 0 0}
button{cursor:pointer}
p{margin:4px 0;overflow-wrap:anywhere}
.quiet{color:#a1a1aa}
</style>
<main>
<h1>Chunk review</h1>
<form id="login"><input id="key" type="password" placeholder="Moderator key" autocomplete="off"><button>Open</button></form>
<p id="status" class="quiet"></p>
<div id="list"></div>
</main>
<script nonce="${nonce}">
const list = document.getElementById("list");
const status = document.getElementById("status");
let key = sessionStorage.getItem("chunkKey") || "";
const el = (tag, text, cls) => { const node = document.createElement(tag); if (text) node.textContent = text; if (cls) node.className = cls; return node; };
async function call(path, body) {
  const response = await fetch("/admin/feed/" + path, {
    method: body ? "POST" : "GET",
    headers: { Authorization: "Bearer " + key },
    body: body ? JSON.stringify(body) : undefined
  });
  if (!response.ok) throw new Error(response.status === 401 ? "Wrong key." : "Server said " + response.status);
  return response.json();
}
function button(label, action) {
  const node = el("button", label);
  node.onclick = async () => {
    node.disabled = true;
    try { await call("act", action); await load(); } catch (error) { status.textContent = error.message; node.disabled = false; }
  };
  return node;
}
function card(post, waiting) {
  const box = el("article");
  box.append(el("p", post.name + "  " + new Date(post.at).toLocaleString(), "quiet"), el("p", post.caption));
  const show = el("button", "Show photo");
  show.onclick = async () => {
    const reply = await call("image/" + post.id);
    if (!reply.ok) { show.textContent = "Photo is gone"; return; }
    const img = el("img");
    img.src = "data:image/jpeg;base64," + reply.data;
    show.replaceWith(img);
  };
  box.append(show);
  for (const report of post.reports || []) box.append(el("p", "Reported by " + report.name + ": " + report.reason, "quiet"));
  const row = el("div");
  row.append(button(waiting ? "Approve" : "Keep", { id: post.id, action: waiting ? "approve" : "keep" }));
  row.append(button("Remove", { id: post.id, action: "remove" }), button("Ban from posting", { id: post.id, action: "ban" }));
  box.append(row);
  for (const comment of post.comments || []) {
    const inner = el("article");
    inner.append(el("p", comment.name + ": " + comment.text));
    for (const report of comment.reports) inner.append(el("p", "Reported by " + report.name + ": " + report.reason, "quiet"));
    inner.append(button("Keep", { id: post.id, comment: comment.id, action: "keep" }),
      button("Remove", { id: post.id, comment: comment.id, action: "remove" }),
      button("Ban from posting", { id: post.id, comment: comment.id, action: "ban" }));
    box.append(inner);
  }
  return box;
}
async function load() {
  status.textContent = "Loading";
  const data = await call("queue");
  list.replaceChildren();
  list.append(el("h2", "Reported (" + data.reported.length + ")"), ...data.reported.map((post) => card(post, false)));
  list.append(el("h2", "Waiting to be public (" + data.waiting.length + ")"), ...data.waiting.map((post) => card(post, true)));
  list.append(el("h2", "Banned from posting (" + data.banned.length + ")"));
  for (const ban of data.banned) {
    const row = el("p", ban.name + " ");
    row.append(button("Unban", { action: "unban", uuid: ban.uuid }));
    list.append(row);
  }
  status.textContent = "";
}
document.getElementById("login").onsubmit = (event) => {
  event.preventDefault();
  key = document.getElementById("key").value.trim();
  sessionStorage.setItem("chunkKey", key);
  load().catch((error) => { status.textContent = error.message; });
};
if (key) load().catch((error) => { status.textContent = error.message; });
</script>`;
}
