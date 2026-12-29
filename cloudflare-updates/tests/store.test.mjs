import assert from "node:assert/strict";
import test from "node:test";
import worker, { Cosmetics, Presence } from "../src/worker.js";
import { STORE_PRODUCTS } from "../src/store.js";
import { tebexSignature } from "../src/tebex.js";

const UUID = "0123456789abcdef0123456789abcdef";
const DASHED = "01234567-89ab-cdef-0123-456789abcdef";
const ORIGIN = "https://store.riverclient.xyz";
const SECRET = "test-webhook-secret";
const CHECKOUT_KEY = "00000000-0000-4000-8000-000000000001";
const OTHER_CHECKOUT_KEY = "00000000-0000-4000-8000-000000000002";
const checkoutUrl = (ident) => `https://pay.tebex.io/${ident}`;

function setup(t, beforeBasketCreated = async () => {}) {
  const values = new Map();
  let transactions = Promise.resolve();
  const storage = {
    get: async (key) => structuredClone(values.get(key)),
    put: async (key, value) => values.set(key, structuredClone(value)),
    delete: async (key) => values.delete(key),
    transaction(operation) {
      const result = transactions.then(() => operation(storage));
      transactions = result.catch(() => {});
      return result;
    }
  };
  const cosmetics = new Cosmetics({ storage });
  const env = {
    COSMETICS_DO: {
      idFromName: (name) => name,
      get: () => ({ fetch: (url, init) => cosmetics.fetch(new Request(url, init)) })
    },
    RIVER_STORE_CHECKOUT_ENABLED: "1",
    RIVER_STORE_SANDBOX: "1",
    TEBEX_PUBLIC_TOKEN: "test",
    TEBEX_WEBHOOK_SECRET: SECRET
  };
  const request = (path, init) => worker.fetch(new Request(`https://updates.riverclient.xyz${path}`, init), env, {});
  let basket = null;
  const baskets = new Map();
  let basketPrice = { currency: "EUR", amount: 5.99 };
  const basketData = (entry) => ({
    ident: entry.ident,
    complete: entry.status === "paid",
    currency: entry.price.currency,
    total_price: entry.price.amount,
    links: entry.status === "paid" ? { payment: "https://checkout.tebex.io/fixture" } : { checkout: checkoutUrl(entry.ident) }
  });
  t.mock.method(globalThis, "fetch", async (url, init) => {
    if (String(url) === "https://api.mojang.com/users/profiles/minecraft/RiverPlayer") {
      return Response.json({ id: UUID, name: "RiverPlayer" });
    }
    if (String(url) === "https://headless.tebex.io/api/accounts/test/baskets") {
      const ident = `test-basket-${baskets.size + 1}`;
      basket = { ...JSON.parse(init.body), ident, status: "open", price: basketPrice };
      baskets.set(ident, basket);
      await beforeBasketCreated(ident);
      return Response.json({ data: { ident } });
    }
    const lookup = /^https:\/\/headless\.tebex\.io\/api\/accounts\/test\/baskets\/([\w-]+)$/.exec(String(url));
    if (lookup) {
      const entry = baskets.get(lookup[1]);
      if (!entry || entry.status === "expired") return new Response(null, { status: 404 });
      if (entry.status === "unavailable") return new Response(null, { status: 503 });
      return Response.json({ data: basketData(entry) });
    }
    const fill = /^https:\/\/headless\.tebex\.io\/api\/baskets\/([\w-]+)\/packages$/.exec(String(url));
    assert.ok(fill, `Unexpected fetch ${url}`);
    const entry = baskets.get(fill[1]);
    assert.deepEqual(JSON.parse(init.body), { package_id: Number(entry.custom.river_package), quantity: 1, type: "single" });
    return Response.json({ data: basketData(entry) });
  });
  const checkout = (product, init = {}, checkoutKey = CHECKOUT_KEY) => request("/store/checkout", {
    method: "POST",
    headers: { Origin: ORIGIN, "CF-Connecting-IP": "192.0.2.1" },
    body: JSON.stringify({ product, packageId: STORE_PRODUCTS[product]?.packageId, playerName: "RiverPlayer", checkoutKey }),
    ...init
  });
  const webhook = async (type, subject, sign = SECRET) => {
    const body = JSON.stringify({ id: crypto.randomUUID(), type, subject });
    return request("/tebex/webhook", { method: "POST", body, headers: { "X-Signature": await tebexSignature(body, sign) } });
  };
  const owned = async (uuid = DASHED) => (await (await request(`/cosmetics/owned?uuid=${uuid}`)).json()).owned;
  const order = async (id) => (await (await request(`/store/order?id=${id}`, { headers: { Origin: ORIGIN } })).json()).status;
  const payment = (transaction) => ({
    transaction_id: transaction,
    custom: basket.custom,
    price_paid: basket.price,
    payment_method: { name: "Test Payments" },
    products: [{ id: Number(basket.custom.river_package), quantity: 1 }]
  });
  return {
    env, cosmetics, request, checkout, webhook, owned, order, payment,
    basket: () => basket,
    basketCount: () => baskets.size,
    setBasketPrice: (value) => { basketPrice = value; },
    setBasketStatus: (status) => { basket.status = status; }
  };
}

/** Gives a product a package id for one test, whatever its real one is by now. */
function setPackage(t, slug, packageId) {
  const product = STORE_PRODUCTS[slug];
  const real = product.packageId;
  product.packageId = packageId;
  t.after(() => { product.packageId = real; });
}

test("checkout, signed payment, and refund deliver each specific product without granting Plus", async (t) => {
  const flow = setup(t);
  setPackage(t, "baby-dragon", 7900001);
  setPackage(t, "red-panda", 7900002);
  for (const [slug, item] of Object.entries(STORE_PRODUCTS)) {
    if (item.retired) {
      const baskets = flow.basketCount();
      assert.equal((await flow.checkout(slug)).status, 410);
      assert.equal(flow.basketCount(), baskets);
      continue;
    }
    const totalPriceCents = item.cosmetic.startsWith("pet") ? 799 : 599;
    flow.setBasketPrice({ currency: "EUR", amount: totalPriceCents / 100 });
    const response = await flow.checkout(slug);
    assert.equal(response.headers.get("Access-Control-Allow-Origin"), ORIGIN);
    assert.deepEqual(await response.json(), {
      ok: true, playerName: "RiverPlayer", currency: "EUR", totalPriceCents, url: checkoutUrl(flow.basket().ident)
    });
    const order = flow.basket().custom.river_order;
    assert.ok(flow.basket().complete_url.endsWith(`/store/${slug}/?order=${order}`));
    assert.equal(await flow.order(order), "pending");
    const payment = flow.payment(`tbx-${item.packageId}`);
    assert.equal((await (await flow.webhook("payment.completed", payment)).json()).outcome, "delivered");
    assert.equal(await flow.order(order), "delivered");
    assert.deepEqual(await flow.owned(), [item.cosmetic]);
    assert.deepEqual(await flow.owned(UUID), [item.cosmetic]);
    assert.equal((await (await flow.webhook("payment.completed", payment)).json()).outcome, "duplicate");
    assert.equal((await flow.checkout(slug)).status, 409);
    assert.equal((await (await flow.request(`/plus/status?uuid=${UUID}`)).json()).plus, false);
    assert.equal((await (await flow.webhook("payment.refunded", { transaction_id: payment.transaction_id })).json()).outcome, "refunded");
    assert.equal(await flow.order(order), "refunded");
    assert.deepEqual(await flow.owned(), []);
  }
});

test("concurrent checkouts reserve one basket and only the originating tab can resume it", async (t) => {
  const started = Promise.withResolvers();
  const proceed = Promise.withResolvers();
  const flow = setup(t, async () => {
    started.resolve();
    await proceed.promise;
  });
  const open = flow.checkout("vampire-lord");
  try {
    await Promise.race([started.promise, open.then(() => assert.fail("Basket creation did not start"))]);
    const concurrent = await flow.checkout("vampire-lord");
    assert.equal(concurrent.status, 409);
    assert.equal((await concurrent.json()).url, undefined);
    assert.equal(flow.basketCount(), 1);
  } finally {
    proceed.resolve();
  }

  const response = await open;
  assert.equal(response.status, 200);
  const first = await response.json();
  const repeated = await flow.checkout("vampire-lord");
  assert.equal(repeated.status, 200);
  assert.deepEqual(await repeated.json(), first);

  const differentTab = await flow.checkout("vampire-lord", {}, OTHER_CHECKOUT_KEY);
  assert.equal(differentTab.status, 409);
  assert.equal((await differentTab.json()).url, undefined);
  assert.equal(flow.basketCount(), 1);
});

test("a request that lost its reservation cannot expose a late basket", async (t) => {
  t.mock.timers.enable({ apis: ["Date"] });
  const started = Promise.withResolvers();
  const proceed = Promise.withResolvers();
  const flow = setup(t, async (ident) => {
    if (ident === "test-basket-1") {
      started.resolve();
      await proceed.promise;
    }
  });
  const delayed = flow.checkout("vampire-lord");
  try {
    await Promise.race([started.promise, delayed.then(() => assert.fail("Basket creation did not start"))]);
    t.mock.timers.tick(60_001);
    const replacement = await flow.checkout("vampire-lord");
    assert.equal(replacement.status, 200);
    assert.equal((await replacement.json()).url, checkoutUrl("test-basket-2"));
  } finally {
    proceed.resolve();
  }

  const stale = await delayed;
  assert.equal(stale.status, 503);
  assert.equal((await stale.json()).url, undefined);
  const resumed = await flow.checkout("vampire-lord");
  assert.equal((await resumed.json()).url, checkoutUrl("test-basket-2"));
});

test("a reusable basket is replaced after expiry or refund and kept while payment is being processed", async (t) => {
  const flow = setup(t);
  assert.equal((await flow.checkout("vampire-lord")).status, 200);
  const original = flow.basket().ident;
  flow.setBasketStatus("unavailable");
  assert.equal((await flow.checkout("vampire-lord")).status, 502);
  assert.equal(flow.basketCount(), 1);

  flow.setBasketStatus("expired");
  const replacement = await flow.checkout("vampire-lord", {}, OTHER_CHECKOUT_KEY);
  assert.equal(replacement.status, 200);
  assert.notEqual((await replacement.json()).url, checkoutUrl(original));
  assert.equal(flow.basketCount(), 2);

  flow.setBasketStatus("paid");
  const processing = await flow.checkout("vampire-lord", {}, OTHER_CHECKOUT_KEY);
  assert.equal(processing.status, 409);
  assert.match((await processing.json()).message, /being processed/);
  assert.equal(flow.basketCount(), 2);

  const payment = flow.payment("tbx-basket-paid");
  await flow.webhook("payment.completed", payment);
  assert.equal((await flow.checkout("vampire-lord")).status, 409);
  await flow.webhook("payment.refunded", { transaction_id: payment.transaction_id });
  assert.equal((await flow.checkout("vampire-lord")).status, 200);
  assert.equal(flow.basketCount(), 3);
});

test("bad signatures, order data, prices, and unauthorized origins cannot grant or start a checkout", async (t) => {
  const flow = setup(t);
  assert.equal((await flow.checkout("vampire-lord", { headers: { Origin: "https://other.example" } })).status, 403);
  assert.equal((await flow.checkout("vampire-lord", { body: '{"product":"vampire-lord","packageId":7815389,"playerName":"RiverPlayer"}' })).status, 400);
  for (const price of [
    { currency: "USD", amount: 5.99 },
    { currency: "EUR", amount: 6.38 },
    { currency: "EUR", amount: 5.991 }
  ]) {
    flow.setBasketPrice(price);
    const response = await flow.checkout("vampire-lord");
    assert.equal(response.status, 502);
    assert.equal((await response.json()).url, undefined);
  }
  flow.setBasketPrice({ currency: "EUR", amount: 5.99 });
  await flow.checkout("vampire-lord");
  const payment = flow.payment("tbx-validation");
  assert.equal((await flow.webhook("payment.completed", payment, "wrong-secret")).status, 401);
  for (const wrong of [
    { ...payment, custom: { ...payment.custom, river_player: "a".repeat(32) } },
    { ...payment, products: [{ id: 7819952, quantity: 2 }] },
    { ...payment, custom: { uuid: UUID } }
  ]) assert.equal((await (await flow.webhook("payment.completed", wrong)).json()).outcome, "ignored");
  flow.env.RIVER_STORE_SANDBOX = "0";
  assert.equal((await (await flow.webhook("payment.completed", payment)).json()).outcome, "ignored");
  assert.deepEqual(await flow.owned(), []);
  flow.env.RIVER_STORE_CHECKOUT_ENABLED = "0";
  assert.equal((await flow.checkout("vampire-lord")).status, 503);
});

test("a signed wing payment with the wrong currency or amount rejects the order without granting it", async (t) => {
  const flow = setup(t);
  const mismatches = [
    { currency: "USD", amount: 5.99 },
    { currency: "EUR", amount: 5.98 },
    { currency: "EUR", amount: 5.991 }
  ];
  for (const [index, pricePaid] of mismatches.entries()) {
    assert.equal((await flow.checkout("vampire-lord")).status, 200);
    const order = flow.basket().custom.river_order;
    const payment = flow.payment(`tbx-price-check-${index}`);
    const event = { ...payment, price: payment.price_paid, price_paid: pricePaid };

    const result = await flow.webhook("payment.completed", event);
    assert.equal(result.status, 200);
    assert.deepEqual(await result.json(), { ok: true, outcome: "rejected" });
    assert.equal(await flow.order(order), "rejected");
    assert.deepEqual(await flow.owned(), []);

    const blocked = await flow.checkout("vampire-lord");
    assert.equal(blocked.status, 409);
    assert.match((await blocked.json()).message, /previous payment was rejected/);

    const retry = await flow.webhook("payment.completed", payment);
    assert.equal((await retry.json()).outcome, "duplicate");
    assert.equal(await flow.order(order), "rejected");
    assert.deepEqual(await flow.owned(), []);

    await flow.webhook("payment.refunded", { transaction_id: payment.transaction_id });
    assert.equal(await flow.order(order), "refunded");
  }
});

test("an isolated checkout can return to its configured preview only in sandbox mode", async (t) => {
  const flow = setup(t);
  const preview = "https://river-store-preview.pages.dev";
  const headers = { Origin: preview };
  assert.equal((await flow.checkout("vampire-lord", { headers })).status, 403);
  flow.env.RIVER_STORE_PREVIEW_ORIGIN = preview;
  const response = await flow.checkout("vampire-lord", { headers });
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("Access-Control-Allow-Origin"), preview);
  const { complete_url, cancel_url } = flow.basket();
  assert.equal(new URL(complete_url).origin, preview);
  assert.equal(cancel_url, `${preview}/store/vampire-lord/`);
  flow.env.RIVER_STORE_SANDBOX = "0";
  assert.equal((await flow.checkout("vampire-lord", { headers })).status, 403);
});

test("an earlier refund blocks a delayed delivery and reversing one charge keeps another valid grant", async (t) => {
  const flow = setup(t);
  await flow.checkout("ember-dragon");
  const first = flow.payment("tbx-first-order");
  // A separate valid quote can exist from before checkout reservations.
  const legacyId = crypto.randomUUID();
  const second = flow.payment("tbx-second-order");
  second.custom = {
    ...second.custom,
    river_order: legacyId,
    river_signature: await tebexSignature(
      `river-store-v1\n${legacyId}\n${UUID}\n${first.custom.river_package}\n${first.custom.river_mode}\n599`, SECRET
    )
  };
  await flow.webhook("payment.completed", first);
  await flow.webhook("payment.completed", second);
  await flow.webhook("payment.dispute.lost", { transaction_id: first.transaction_id });
  assert.deepEqual(await flow.owned(), ["wingemberdragon"]);
  assert.equal(await flow.order(first.custom.river_order), "refunded");
  assert.equal(await flow.order(second.custom.river_order), "delivered");
  await flow.webhook("payment.refunded", { transaction_id: second.transaction_id });
  assert.deepEqual(await flow.owned(), []);
  await flow.checkout("ember-dragon");
  const late = flow.payment("tbx-late-order");
  await flow.webhook("payment.refunded", { transaction_id: late.transaction_id });
  await flow.webhook("payment.completed", late);
  assert.equal(await flow.order(late.custom.river_order), "refunded");
  assert.deepEqual(await flow.owned(), []);
});

test("a product without a package id cannot be bought", async (t) => {
  const flow = setup(t);
  for (const slug of ["baby-dragon", "red-panda"]) {
    setPackage(t, slug, null);
    for (const init of [{}, { body: JSON.stringify({ product: slug, playerName: "RiverPlayer" }) }]) {
      const response = await flow.checkout(slug, init);
      assert.equal(response.status, 409);
      assert.deepEqual(await response.json(), { ok: false, message: "This is not on sale yet." });
    }
  }
  assert.equal(flow.basketCount(), 0);
  const id = crypto.randomUUID();
  const payment = {
    transaction_id: "tbx-no-package",
    custom: {
      river_order: id, river_player: UUID, river_package: null, river_mode: "test",
      river_signature: await tebexSignature(`river-store-v1\n${id}\n${UUID}\nnull\ntest\n799`, SECRET)
    },
    price_paid: { currency: "EUR", amount: 7.99 },
    payment_method: { name: "Test Payments" },
    products: [{ id: null, quantity: 1 }]
  };
  assert.equal((await (await flow.webhook("payment.completed", payment)).json()).outcome, "ignored");
  assert.deepEqual(await flow.owned(), []);
});

test("every product is quoted and paid at its own price", async (t) => {
  const flow = setup(t);
  setPackage(t, "baby-dragon", 7900001);
  const products = [
    { slug: "vampire-lord", packageId: 7819953, cents: 599, otherCents: 799 },
    { slug: "baby-dragon", packageId: 7900001, cents: 799, otherCents: 599 }
  ];
  for (const { slug, packageId, cents, otherCents } of products) {
    const price = { currency: "EUR", amount: cents / 100 };
    const otherPrice = { currency: "EUR", amount: otherCents / 100 };
    flow.setBasketPrice(otherPrice);
    assert.equal((await flow.checkout(slug)).status, 502);

    flow.setBasketPrice(price);
    assert.equal((await flow.checkout(slug)).status, 200);
    // Written out in full: baskets that are already open were signed with exactly this.
    const { river_order: order, river_signature: signature } = flow.basket().custom;
    assert.equal(signature, await tebexSignature(`river-store-v1\n${order}\n${UUID}\n${packageId}\ntest\n${cents}`, SECRET));

    const wrong = { ...flow.payment(`tbx-wrong-${slug}`), price_paid: otherPrice };
    assert.equal((await (await flow.webhook("payment.completed", wrong)).json()).outcome, "rejected");
    assert.deepEqual(await flow.owned(), []);
    await flow.webhook("payment.refunded", { transaction_id: wrong.transaction_id });

    assert.equal((await flow.checkout(slug)).status, 200);
    const right = flow.payment(`tbx-right-${slug}`);
    assert.equal((await (await flow.webhook("payment.completed", right)).json()).outcome, "delivered");
    assert.deepEqual(await flow.owned(), [STORE_PRODUCTS[slug].cosmetic]);
    await flow.webhook("payment.refunded", { transaction_id: right.transaction_id });
  }
});

test("presence shows a store pet only to whoever bought it, not to everyone with Plus", async (t) => {
  const flow = setup(t);
  setPackage(t, "red-panda", 7900002);
  const presence = new Presence({}, flow.env);
  const announce = async (show, roster = presence) => {
    const response = await roster.fetch(new Request("https://presence/presence", {
      method: "POST", body: JSON.stringify({ uuid: DASHED, server: "serverhash", ...show })
    }));
    return (await response.json()).players[0];
  };
  await flow.cosmetics.fetch(new Request("https://cosmetics/plus/grant", {
    method: "POST", body: JSON.stringify({ uuid: UUID, days: 1 })
  }));
  assert.equal((await announce({ pet: "petotter" })).pet, "petotter");
  assert.equal((await announce({ pet: "petpanda" })).pet, undefined);
  assert.equal((await announce({ pet: "petwhelp" })).pet, undefined);
  assert.ok(!(await flow.owned()).some((id) => id.startsWith("pet")));

  flow.setBasketPrice({ currency: "EUR", amount: 7.99 });
  await flow.checkout("red-panda");
  const paid = flow.payment("tbx-pet-paid");
  await flow.webhook("payment.completed", paid);
  assert.ok((await flow.owned()).includes("petpanda"));
  assert.equal((await announce({ pet: "petpanda" })).pet, "petpanda");
  assert.equal((await announce({ pet: "petwhelp" })).pet, undefined);
  assert.equal((await announce({ wing: "petpanda" })).wing, undefined);

  // It is asked again after a minute, so a refund takes it away.
  assert.equal((await announce({ pet: "petpanda" })).pet, "petpanda");
  await flow.webhook("payment.refunded", { transaction_id: paid.transaction_id });
  assert.equal((await announce({ pet: "petpanda" })).pet, "petpanda");
  presence.players.get(DASHED).petCheckedAt -= 61_000;
  assert.equal((await announce({ pet: "petpanda" })).pet, undefined);
});

test("presence shows the free pet for everybody and the others only with Plus", async (t) => {
  const flow = setup(t);
  const announce = async (pet, presence = new Presence({}, flow.env)) => {
    const response = await presence.fetch(new Request("https://presence/presence", {
      method: "POST", body: JSON.stringify({ uuid: DASHED, server: "serverhash", pet })
    }));
    return (await response.json()).players[0]?.pet;
  };
  assert.equal(await announce("petduckling"), "petduckling");
  assert.equal(await announce("petotter"), undefined);
  assert.equal(await announce("petdragonking"), undefined);
  assert.equal(await announce({ toString: "x" }), undefined);
  await flow.cosmetics.fetch(new Request("https://cosmetics/plus/grant", {
    method: "POST", body: JSON.stringify({ uuid: UUID, days: 1 })
  }));
  assert.equal(await announce("petotter"), "petotter");
});

test("presence only shows wings backed by a purchase or active Plus", async (t) => {
  const flow = setup(t);
  const presence = new Presence({}, flow.env);
  const announce = async (wing, roster = presence) => {
    const response = await roster.fetch(new Request("https://presence/presence", {
      method: "POST", body: JSON.stringify({ uuid: DASHED, server: "serverhash", wing })
    }));
    return (await response.json()).players[0]?.wing;
  };
  assert.equal(await announce("wingvampirelord"), undefined);
  await flow.checkout("vampire-lord");
  const paid = flow.payment("tbx-roster-paid");
  await flow.webhook("payment.completed", paid);
  await announce("");
  assert.equal(await announce("wingvampirelord"), "wingvampirelord");
  // The small version comes with the pair; the small version of another pair does not.
  assert.equal(await announce("wingvampirelordsmall"), "wingvampirelordsmall");
  assert.equal(await announce("wingemberdragonsmall"), undefined);
  assert.equal(await announce("wingaurorasmall"), undefined);
  await announce("wingvampirelord");
  await flow.webhook("payment.refunded", { transaction_id: paid.transaction_id });
  presence.players.get(DASHED).wingCheckedAt -= 61_000;
  assert.equal(await announce("wingvampirelord"), undefined);

  assert.equal(await announce("wingriverregalia"), undefined);
  await flow.cosmetics.fetch(new Request("https://cosmetics/plus/grant", {
    method: "POST", body: JSON.stringify({ uuid: UUID, days: 1 })
  }));
  assert.ok((await flow.owned()).includes("wingriverregalia"));
  const freshPresence = new Presence({}, flow.env);
  const response = await freshPresence.fetch(new Request("https://presence/presence", {
    method: "POST", body: JSON.stringify({ uuid: DASHED, server: "serverhash", wing: "wingriverregalia" })
  }));
  assert.equal((await response.json()).players[0].wing, "wingriverregalia");
  assert.equal(await announce("wingaurorasmall", freshPresence), "wingaurorasmall");
});
