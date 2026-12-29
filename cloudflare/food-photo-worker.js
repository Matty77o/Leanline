// Lemy food photo worker (Cloudflare Workers + Workers AI).
//
// The app sends one photo; this returns what foods it can see and a rough weight for each (/analyse),
// or, for a menu photo, the dishes and any calories printed on the menu (/menu), or new recipe ideas (/recipes) built
// only from a list of UK food data ingredients the app sends.
// It never returns calories or nutrients: Lemy looks those up in UK food data and you confirm before logging.
// Photos are not stored or logged here. The model (Llama 3.2 11B Vision) is listed by Cloudflare as zero data retention.
//
// Needs, in the Worker's settings:
//   Binding:  Workers AI, variable name AI
//   Secret:   APP_KEY  (a long random password; the same one goes into Lemy → Me → AI photos and ideas)
//   Optional, for friend groups:  Binding: KV namespace, variable name FRIENDS
//
// Friend groups (/friends/...): a go-between so households can race each other without sharing any database login.
// Only the Worker's owner (with APP_KEY) can create a group. Friends then only need the group's id and code: each phone
// stores its own challenge numbers here, encrypted on the phone with the group code, so this Worker can't read them.
// Entries expire after 30 days without an update.

const MODEL = "@cf/meta/llama-3.2-11b-vision-instruct";
const TEXT_MODEL = "@cf/meta/llama-3.3-70b-instruct-fp8-fast"; // recipe ideas (text only)
const MAX_IMAGE_CHARS = 2_800_000; // about 2 MB of photo once base64-encoded

const PROMPT = `You are helping someone log food in the UK.
Look at the photo and list each separate food or drink you can see.
For each one give a short, plain UK name (for example "baked beans", "white toast", "fried egg", "cup of tea with milk")
and your best estimate of the weight in grams as served. Estimate drinks in millilitres as grams.
Reply with JSON only, no other text, in exactly this shape:
{"items":[{"name":"...","grams":123,"confidence":"high"}],"notes":"..."}
confidence must be "high", "medium" or "low".
Do not give calories, nutrients or health advice.
If the photo shows no food or drink, reply {"items":[],"notes":"No food found"}.`;

const MENU_PROMPT = `This is a photo of a restaurant, cafe or takeaway menu in the UK.
Read it and list the dishes you can see, exactly as written.
If the menu prints calories (kcal) next to a dish, copy that number exactly. If no calories are printed for a dish, use null.
Never estimate or invent calories.
Also give the restaurant's name if it's shown on the menu, otherwise null.
Reply with JSON only, no other text, in exactly this shape:
{"restaurant":"...","dishes":[{"name":"...","printedKcal":512}]}
List at most 40 dishes. If it isn't a menu, reply {"restaurant":null,"dishes":[]}.`;

const RECEIPT_PROMPT = `This is a photo of a UK supermarket or shop receipt.
List each food or drink product bought, as a short plain name a person would use (for example "semi-skimmed milk 2 pints",
"Hovis wholemeal bread", "bananas"), expanding shortened receipt words where you're sure, and how many were bought.
Leave out bags, discounts, totals, payment lines, deposits and anything that isn't food or drink.
Never give prices, calories or nutrients.
Reply with JSON only, no other text, in exactly this shape:
{"shop":"...","items":[{"name":"...","qty":1}]}
List at most 60 items. If it isn't a receipt, reply {"shop":null,"items":[]}.`;

function parseReceipt(text) {
  const start = text.indexOf("{"), end = text.lastIndexOf("}");
  if (start < 0 || end <= start) return { shop: null, items: [] };
  let data;
  try { data = JSON.parse(text.slice(start, end + 1)); } catch { return { shop: null, items: [] }; }
  const items = (Array.isArray(data.items) ? data.items : [])
    .filter((d) => d && typeof d.name === "string" && d.name.trim().length > 1)
    .slice(0, 60)
    .map((d) => { const q = Math.round(Number(d.qty)); return { name: d.name.trim().slice(0, 80), qty: Number.isFinite(q) && q > 0 && q < 50 ? q : 1 }; });
  return { shop: typeof data.shop === "string" ? data.shop.slice(0, 60) : null, items };
}

/**
 * Recipe ideas. The app sends the meal, cuisines, names of foods the person already has, recipe names to avoid, and a
 * fixed list of ingredients (UK food data codes). The model may only use those codes, so the app can work out the
 * nutrition itself; anything the model says about calories is ignored.
 */
function recipePrompt(b) {
  const list = b.ingredients.map((i) => `${i.code}: ${i.name}`).join("\n");
  return `You write simple, everyday home recipes for a family in the UK.
Write ${b.count} different ${b.meal} recipes. Cuisines to choose from: ${b.cuisines.join(", ")}.
${b.have.length ? `Where it makes sense, use foods they already have: ${b.have.join(", ")}.` : ""}
${b.avoid.length ? `Do not repeat these: ${b.avoid.join(", ")}.` : ""}
${b.dislike.length ? `Never include any of these (someone doesn't like them): ${b.dislike.join(", ")}.` : ""}
${b.kitchen ? `Their kitchen has only: ${b.kitchen}. Every step must use only this equipment. Give fan oven temperatures if it's a fan oven, and hob levels (not "medium heat") if the hob has levels. If there's no toaster or separate grill, say what to use instead.` : ""}
Each ${b.meal === "snack" ? "snack is for 2 people and must be very quick" : b.meal === "dinner" ? "dinner serves 4" : "recipe serves 2"}.
Main ingredients must come ONLY from this list, using the code and a sensible weight in grams for the whole recipe:
${list}
Small amounts of herbs, spices, stock cubes, garlic, sauces or water go in "extras" instead (no weights).
Use authentic dish names (with an English description in brackets if the name isn't English).
Do not give calories, nutrients or health claims.
Reply with JSON only, no other text, exactly in this shape:
{"recipes":[{"name":"...","cuisine":"...","minutes":30,"ingredients":[{"code":"...","shop":"plain shopping name","grams":200}],"extras":["..."],"steps":["..."]}]}`;
}

function parseRecipes(text, allowed, cuisines) {
  const start = text.indexOf("{");
  const end = text.lastIndexOf("}");
  if (start < 0 || end <= start) return [];
  let data;
  try { data = JSON.parse(text.slice(start, end + 1)); } catch { return []; }
  return (Array.isArray(data.recipes) ? data.recipes : []).slice(0, 8).map((r) => {
    if (!r || typeof r.name !== "string") return null;
    const ings = (Array.isArray(r.ingredients) ? r.ingredients : [])
      .filter((i) => i && allowed.has(String(i.code)) && Number(i.grams) > 0)
      .slice(0, 12)
      .map((i) => ({ code: String(i.code), shop: String(i.shop || "").slice(0, 60), grams: Math.min(Math.round(Number(i.grams)), 2000) }));
    const steps = (Array.isArray(r.steps) ? r.steps : []).filter((s) => typeof s === "string").slice(0, 10).map((s) => s.slice(0, 300));
    if (ings.length < 1 || steps.length < 1) return null;
    const cuisine = cuisines.includes(r.cuisine) ? r.cuisine : cuisines[0];
    return {
      name: r.name.trim().slice(0, 80), cuisine, minutes: Math.min(Math.max(Number(r.minutes) || 20, 1), 240), ingredients: ings,
      extras: (Array.isArray(r.extras) ? r.extras : []).filter((e) => typeof e === "string").slice(0, 8).map((e) => e.slice(0, 60)), steps,
    };
  }).filter(Boolean);
}

/*
 * Each part of this Worker is optional and works on its own:
 *   - AI photos and ideas (food photos, menus, typed lists, recipes): needs a Workers AI binding called AI.
 *   - Lemy's natural voice: also uses the AI binding. Set a variable VOICE = off to keep it switched off.
 *   - Friend groups: needs a KV namespace binding called FRIENDS. Needs no AI.
 * Set a variable AI_TOOLS = off to switch off the photo and ideas part while keeping the voice.
 * Every part needs the APP_KEY secret (your Worker password); people joining your friend group don't need it.
 */
function features(env) {
  const ai = !!(env.AI && typeof env.AI.run === "function");
  return {
    photos: ai && String(env.AI_TOOLS || "").toLowerCase() !== "off",
    voice: ai && String(env.VOICE || "").toLowerCase() !== "off",
    friends: !!env.FRIENDS,
  };
}

function notOn(part, how, plural = false) {
  return json({ ok: false, error: part + (plural ? " aren't" : " isn't") + " switched on in this Worker. " + how, feature: "off" }, 501);
}
function toolsHow(env) { return String(env.AI_TOOLS || "").toLowerCase() === "off" ? "It's turned off with AI_TOOLS = off." : AI_HOW; }
const AI_HOW = "In Cloudflare, add a Workers AI binding called AI to this Worker (Settings, then Bindings).";

function json(body, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
}

function authorised(req, env) {
  const key = req.headers.get("x-leanline-key") || "";
  return typeof env.APP_KEY === "string" && env.APP_KEY.length >= 24 && key === env.APP_KEY;
}

/** Pulls the first JSON object out of the model's reply and keeps only sensible fields. */
function parseItems(text) {
  const start = text.indexOf("{");
  const end = text.lastIndexOf("}");
  if (start < 0 || end <= start) return { items: [], notes: "Couldn't read the reply" };
  let data;
  try { data = JSON.parse(text.slice(start, end + 1)); } catch { return { items: [], notes: "Couldn't read the reply" }; }
  const items = (Array.isArray(data.items) ? data.items : [])
    .filter((i) => i && typeof i.name === "string" && i.name.trim().length > 0)
    .slice(0, 12)
    .map((i) => ({
      name: i.name.trim().slice(0, 80),
      grams: Number.isFinite(Number(i.grams)) ? Math.min(Math.max(Math.round(Number(i.grams)), 1), 3000) : null,
      confidence: ["high", "medium", "low"].includes(i.confidence) ? i.confidence : "low",
    }));
  return { items, notes: typeof data.notes === "string" ? data.notes.slice(0, 200) : "" };
}

/** Menu reply: names as written, and calories only where the menu printed them. */
function parseMenu(text) {
  const start = text.indexOf("{");
  const end = text.lastIndexOf("}");
  if (start < 0 || end <= start) return { restaurant: null, dishes: [] };
  let data;
  try { data = JSON.parse(text.slice(start, end + 1)); } catch { return { restaurant: null, dishes: [] }; }
  const dishes = (Array.isArray(data.dishes) ? data.dishes : [])
    .filter((d) => d && typeof d.name === "string" && d.name.trim().length > 0)
    .slice(0, 40)
    .map((d) => {
      const k = Number(d.printedKcal);
      return { name: d.name.trim().slice(0, 100), printedKcal: Number.isFinite(k) && k > 0 && k < 5000 ? Math.round(k) : null };
    });
  return { restaurant: typeof data.restaurant === "string" ? data.restaurant.slice(0, 80) : null, dishes };
}

async function readImage(req) {
  let body;
  try { body = await req.json(); } catch { return null; }
  const image = typeof body.image === "string" ? body.image : "";
  if (!image.startsWith("data:image/") || image.length > MAX_IMAGE_CHARS) return null;
  return image;
}

const GROUP_RE = /^[0-9a-f]{64}$/;
const MEMBER_RE = /^[a-z0-9-]{6,40}$/;
const MAX_BLOB = 65_536;
const TTL = 60 * 60 * 24 * 30;

async function friends(req, env, url) {
  if (!env.FRIENDS) return notOn("Friend groups", "In Cloudflare, create a KV namespace and add it to this Worker as a binding called FRIENDS (Settings, then Bindings).", true);
  if (req.method !== "POST") return json({ ok: false, error: "Not found" }, 404);
  let body;
  try { body = await req.json(); } catch { return json({ ok: false, error: "Bad request" }, 400); }
  const group = typeof body.group === "string" ? body.group : "";
  if (!GROUP_RE.test(group)) return json({ ok: false, error: "Bad group" }, 400);
  const marker = "group/" + group;

  if (url.pathname === "/friends/create") {
    if (!authorised(req, env)) return json({ ok: false, error: "Wrong or missing key" }, 403);
    await env.FRIENDS.put(marker, String(Date.now()));
    return json({ ok: true });
  }
  // Everything else needs a group this Worker's owner made.
  if ((await env.FRIENDS.get(marker)) === null) return json({ ok: false, error: "This friend group doesn't exist on that Worker." }, 404);

  if (url.pathname === "/friends/put") {
    const member = typeof body.member === "string" ? body.member : "";
    const data = typeof body.data === "string" ? body.data : "";
    if (!MEMBER_RE.test(member) || data.length === 0 || data.length > MAX_BLOB) return json({ ok: false, error: "Bad request" }, 400);
    await env.FRIENDS.put("m/" + group + "/" + member, data, { expirationTtl: TTL });
    return json({ ok: true });
  }
  if (url.pathname === "/friends/get") {
    const list = await env.FRIENDS.list({ prefix: "m/" + group + "/", limit: 50 });
    const out = [];
    for (const k of list.keys) { const v = await env.FRIENDS.get(k.name); if (v) out.push(v); }
    return json({ ok: true, data: out });
  }
  if (url.pathname === "/friends/leave") {
    const member = typeof body.member === "string" ? body.member : "";
    if (!MEMBER_RE.test(member)) return json({ ok: false, error: "Bad request" }, 400);
    await env.FRIENDS.delete("m/" + group + "/" + member);
    return json({ ok: true });
  }
  return json({ ok: false, error: "Not found" }, 404);
}

export default {
  async fetch(req, env) {
    const url = new URL(req.url);

    if (url.pathname.startsWith("/friends/")) return friends(req, env, url);

    // Lemy's natural voice: turns a short line into speech (MP3) with Deepgram Aura 2 on Workers AI,
    // falling back to MeloTTS if that isn't available on the account. Needs the Worker password.
    if (url.pathname === "/speak" && req.method === "POST") {
      if (!authorised(req, env)) return json({ ok: false, error: "Wrong or missing key" }, 403);
      if (!features(env).voice) return notOn("Lemy's natural voice", String(env.VOICE || "").toLowerCase() === "off" ? "It's turned off with VOICE = off." : AI_HOW);
      let body; try { body = await req.json(); } catch { return json({ ok: false, error: "Bad request" }, 400); }
      const text = typeof body.text === "string" ? body.text.trim().slice(0, 400) : "";
      if (!text) return json({ ok: false, error: "Nothing to say" }, 400);
      const speaker = /^[a-z]{3,12}$/.test(body.speaker || "") ? body.speaker : "thalia";
      try {
        const audio = await env.AI.run("@cf/deepgram/aura-2-en", { text, speaker, encoding: "mp3" });
        return new Response(audio, { headers: { "content-type": "audio/mpeg", "cache-control": "no-store" } });
      } catch (e) {
        try {
          const r = await env.AI.run("@cf/myshell-ai/melotts", { prompt: text, lang: "en" });
          const bin = Uint8Array.from(atob(r.audio), c => c.charCodeAt(0));
          return new Response(bin, { headers: { "content-type": "audio/mpeg", "cache-control": "no-store", "x-lemy-voice": "melotts" } });
        } catch (e2) { return json({ ok: false, error: "The voice is unavailable right now" }, 502); }
      }
    }

    // Health check, so the app's "Test" button can tell you the address and key are right.
    if (url.pathname === "/ping") {
      if (!authorised(req, env)) return json({ ok: false, error: "Wrong or missing key" }, 403);
      // Says which optional parts are switched on, so the app only offers what works.
      return json({ ok: true, model: MODEL, features: features(env) });
    }

    // One-off: Meta's licence has to be accepted once before the vision model can be used.
    if (url.pathname === "/setup" && req.method === "POST") {
      if (!authorised(req, env)) return json({ ok: false, error: "Wrong or missing key" }, 403);
      if (!features(env).photos) return notOn("AI photos and ideas", toolsHow(env), true);
      await env.AI.run(MODEL, { prompt: "agree" });
      return json({ ok: true, message: "Licence accepted. You can use photo logging now." });
    }

    // Everything below is the AI photos and ideas part.
    if (["/menu", "/receipt", "/parse-foods", "/recipes", "/analyse"].includes(url.pathname) && req.method === "POST") {
      if (!authorised(req, env)) return json({ ok: false, error: "Wrong or missing key" }, 403);
      if (!features(env).photos) return notOn("AI photos and ideas", toolsHow(env), true);
    }

    // Shopping receipt: names and quantities only (no prices, no nutrition). Part of AI photos and ideas.
    if (url.pathname === "/receipt" && req.method === "POST") {
      const image = await readImage(req);
      if (!image) return json({ ok: false, error: "Image missing or too large" }, 413);
      try {
        const result = await env.AI.run(MODEL, { messages: [{ role: "user", content: RECEIPT_PROMPT }], image, max_tokens: 1500, temperature: 0.1 });
        const text = typeof result?.response === "string" ? result.response : JSON.stringify(result?.response ?? "");
        return json({ ok: true, ...parseReceipt(text) });
      } catch (e) {
        return json({ ok: false, error: "The receipt reader is unavailable right now" }, 502);
      }
    }

    if (url.pathname === "/menu" && req.method === "POST") {
      if (!authorised(req, env)) return json({ ok: false, error: "Wrong or missing key" }, 403);
      const image = await readImage(req);
      if (!image) return json({ ok: false, error: "Image missing or too large" }, 413);
      try {
        const result = await env.AI.run(MODEL, { messages: [{ role: "user", content: MENU_PROMPT }], image, max_tokens: 1200, temperature: 0.1 });
        const text = typeof result?.response === "string" ? result.response : JSON.stringify(result?.response ?? "");
        return json({ ok: true, ...parseMenu(text) });
      } catch (e) {
        return json({ ok: false, error: "The menu reader is unavailable right now" }, 502);
      }
    }

    if (url.pathname === "/parse-foods" && req.method === "POST") {
      if (!authorised(req, env)) return json({ ok: false, error: "Wrong or missing key" }, 403);
      let b;
      try { b = await req.json(); } catch { return json({ ok: false, error: "Send JSON" }, 400); }
      const text = typeof b.text === "string" ? b.text.slice(0, 2000) : "";
      if (!text.trim()) return json({ ok: false, error: "Nothing to read" }, 400);
      const prompt = `Turn this list of foods someone wants to eat this week into JSON. Keep their wording for each food.
For each food give: "name", "day" (one of Mon, Tue, Wed, Thu, Fri, Sat, Sun, or null if they didn't say), "times" (how many times this week, default 1),
and "kcal" ONLY if they wrote the calories themselves (otherwise null). Never estimate calories.
Reply with JSON only: {"foods":[{"name":"...","day":null,"times":1,"kcal":null}]}
List: ${text}`;
      try {
        const result = await env.AI.run(TEXT_MODEL, { messages: [{ role: "user", content: prompt }], max_tokens: 1500, temperature: 0.1 });
        const out = typeof result?.response === "string" ? result.response : JSON.stringify(result?.response ?? "");
        const s = out.indexOf("{"), e = out.lastIndexOf("}");
        let data = {};
        try { data = JSON.parse(out.slice(s, e + 1)); } catch { data = {}; }
        const days = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];
        const foods = (Array.isArray(data.foods) ? data.foods : []).slice(0, 30).filter((f) => f && typeof f.name === "string" && f.name.trim())
          .map((f) => {
            const k = Number(f.kcal);
            // Only keep calories that actually appear in what they typed.
            const typed = Number.isFinite(k) && k > 0 && text.includes(String(Math.round(k)));
            return { name: f.name.trim().slice(0, 60), day: days.includes(f.day) ? f.day : null, times: Math.min(Math.max(Math.round(Number(f.times) || 1), 1), 7), kcal: typed ? Math.round(k) : null };
          });
        return json({ ok: true, foods });
      } catch (e) {
        return json({ ok: false, error: "Couldn't read the list right now" }, 502);
      }
    }

    if (url.pathname === "/recipes" && req.method === "POST") {
      if (!authorised(req, env)) return json({ ok: false, error: "Wrong or missing key" }, 403);
      let b;
      try { b = await req.json(); } catch { return json({ ok: false, error: "Send JSON" }, 400); }
      const strs = (a, n, len) => (Array.isArray(a) ? a : []).filter((x) => typeof x === "string").slice(0, n).map((x) => x.slice(0, len));
      const meal = ["breakfast", "lunch", "dinner", "snack"].includes(b.meal) ? b.meal : "dinner";
      const ingredients = (Array.isArray(b.ingredients) ? b.ingredients : []).filter((i) => i && typeof i.code === "string" && typeof i.name === "string")
        .slice(0, 250).map((i) => ({ code: i.code.slice(0, 10), name: i.name.slice(0, 70) }));
      const cuisines = strs(b.cuisines, 12, 30);
      if (!ingredients.length || !cuisines.length) return json({ ok: false, error: "Missing ingredients or cuisines" }, 400);
      const body = { meal, cuisines, ingredients, have: strs(b.have, 60, 50), avoid: strs(b.avoid, 40, 80), dislike: strs(b.dislike, 30, 40), kitchen: typeof b.kitchen === "string" ? b.kitchen.slice(0, 400) : "", count: Math.min(Math.max(Number(b.count) || 3, 1), 6) };
      try {
        const result = await env.AI.run(TEXT_MODEL, { messages: [{ role: "user", content: recipePrompt(body) }], max_tokens: 3500, temperature: 0.8 });
        const text = typeof result?.response === "string" ? result.response : JSON.stringify(result?.response ?? "");
        return json({ ok: true, recipes: parseRecipes(text, new Set(ingredients.map((i) => i.code)), cuisines) });
      } catch (e) {
        return json({ ok: false, error: "Recipe ideas are unavailable right now" }, 502);
      }
    }

    if (url.pathname !== "/analyse" || req.method !== "POST") return json({ ok: false, error: "Not found" }, 404);
    if (!authorised(req, env)) return json({ ok: false, error: "Wrong or missing key" }, 403);

    let body;
    try { body = await req.json(); } catch { return json({ ok: false, error: "Send JSON with an image" }, 400); }
    const image = typeof body.image === "string" ? body.image : "";
    if (!image.startsWith("data:image/") || image.length > MAX_IMAGE_CHARS) {
      return json({ ok: false, error: "Image missing or too large" }, 413);
    }

    try {
      const result = await env.AI.run(MODEL, {
        messages: [{ role: "user", content: PROMPT }],
        image,
        max_tokens: 500,
        temperature: 0.1,
      });
      const text = typeof result?.response === "string" ? result.response : JSON.stringify(result?.response ?? "");
      return json({ ok: true, ...parseItems(text) });
    } catch (e) {
      // No photo content is ever included in errors or logs.
      return json({ ok: false, error: "The food recogniser is unavailable right now" }, 502);
    }
  },
};
