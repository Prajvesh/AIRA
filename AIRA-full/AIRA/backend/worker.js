// AIRA backend: a tiny Cloudflare Worker that keeps your AI provider key off the phone.
//
// Required secrets (Worker > Settings > Variables and Secrets, type "Secret"):
//   ANTHROPIC_API_KEY  your Anthropic API key
//   APP_TOKEN          a long random string; the same value goes into AIRA > Settings > App token
// Optional variable:
//   MODEL              defaults to claude-sonnet-5-5

const MAX_MESSAGES = 24;
const MAX_CHARS = 4000;

function json(obj, status = 200) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8" },
  });
}

function sameToken(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

export default {
  async fetch(request, env) {
    if (request.method !== "POST") return json({ error: "POST only" }, 405);

    const auth = request.headers.get("Authorization") || "";
    if (!env.APP_TOKEN || !sameToken(auth, `Bearer ${env.APP_TOKEN}`)) {
      return json({ error: "unauthorized" }, 401);
    }
    if (!env.ANTHROPIC_API_KEY) return json({ error: "server not configured" }, 500);

    let body;
    try {
      body = await request.json();
    } catch {
      return json({ error: "bad json" }, 400);
    }

    // Keep only well-formed, alternating turns that start with the user.
    const messages = [];
    for (const m of (Array.isArray(body.messages) ? body.messages : []).slice(-MAX_MESSAGES)) {
      if (!m || (m.role !== "user" && m.role !== "assistant") || typeof m.content !== "string") continue;
      const content = m.content.slice(0, MAX_CHARS);
      if (!content.trim()) continue;
      const last = messages[messages.length - 1];
      if (last && last.role === m.role) last.content += "\n" + content;
      else messages.push({ role: m.role, content });
    }
    while (messages.length && messages[0].role !== "user") messages.shift();
    if (!messages.length || messages[messages.length - 1].role !== "user") {
      return json({ error: "no user message" }, 400);
    }

    const language = ["English", "Telugu", "Hindi"].includes(body.language) ? body.language : "English";
    const memories = (Array.isArray(body.memories) ? body.memories : [])
      .filter((x) => typeof x === "string")
      .slice(0, 50)
      .map((x) => "- " + x.slice(0, 300));

    const today = new Date().toLocaleString("en-IN", { timeZone: "Asia/Kolkata", dateStyle: "full", timeStyle: "short" });
    const system = [
      "You are AIRA, a friendly personal voice assistant on the user's Android phone.",
      `Reply in ${language}${language === "English" ? "" : ` (use ${language} script)`} unless the user clearly writes in another language.`,
      "Your replies are spoken aloud: keep them short and natural (usually 1 to 4 sentences), with no markdown, bullet points, emojis or code fences, unless the user asks for code or a long explanation.",
      "You can help with questions, general knowledge, study help, coding help, summaries and conversation.",
      "Phone actions (calling, opening apps, alarms) are handled by the app itself; never claim you performed an action yourself.",
      `Current date and time (India): ${today}.`,
      memories.length ? "Things the user asked you to remember:\n" + memories.join("\n") : "",
    ].filter(Boolean).join("\n");

    let resp;
    try {
      resp = await fetch("https://api.anthropic.com/v1/messages", {
        method: "POST",
        headers: {
          "content-type": "application/json",
          "x-api-key": env.ANTHROPIC_API_KEY,
          "anthropic-version": "2023-06-01",
        },
        body: JSON.stringify({
          model: env.MODEL || "claude-sonnet-5-5",
          max_tokens: 700,
          system,
          messages,
        }),
      });
    } catch {
      return json({ error: "upstream unreachable" }, 502);
    }

    if (!resp.ok) return json({ error: "upstream error", status: resp.status }, 502);

    const data = await resp.json();
    const reply = (data.content || [])
      .filter((b) => b.type === "text")
      .map((b) => b.text)
      .join("")
      .trim();
    return json({ reply });
  },
};
