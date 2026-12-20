// Leanline food photo worker (Cloudflare Workers + Workers AI).
//
// The app sends one photo; this returns what foods it can see and a rough weight for each (/analyse),
// or, for a menu photo, the dishes and any calories printed on the menu (/menu).
// It never returns calories or nutrients: Leanline looks those up in UK food data and you confirm before logging.
// Photos are not stored or logged here. The model (Llama 3.2 11B Vision) is listed by Cloudflare as zero data retention.
//
// Needs, in the Worker's settings:
//   Binding:  Workers AI, variable name AI
//   Secret:   APP_KEY  (a long random password; the same one goes into Leanline → Connections)

const MODEL = "@cf/meta/llama-3.2-11b-vision-instruct";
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

export default {
  async fetch(req, env) {
    const url = new URL(req.url);

    // Health check, so the app's "Test" button can tell you the address and key are right.
    if (url.pathname === "/ping") {
      if (!authorised(req, env)) return json({ ok: false, error: "Wrong or missing key" }, 403);
      return json({ ok: true, model: MODEL });
    }

    // One-off: Meta's licence has to be accepted once before the vision model can be used.
    if (url.pathname === "/setup" && req.method === "POST") {
      if (!authorised(req, env)) return json({ ok: false, error: "Wrong or missing key" }, 403);
      await env.AI.run(MODEL, { prompt: "agree" });
      return json({ ok: true, message: "Licence accepted. You can use photo logging now." });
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
