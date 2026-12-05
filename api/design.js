const WINDOW_MS = 10 * 60 * 1000;
const MAX_REQUESTS = 4;
const ipRequests = new Map();

function getClientIp(req) {
  const forwarded = req.headers["x-forwarded-for"];
  return (Array.isArray(forwarded) ? forwarded[0] : forwarded?.split(",")[0] || "unknown").trim();
}

function rateLimited(ip) {
  const now = Date.now();
  const recent = (ipRequests.get(ip) || []).filter((time) => now - time < WINDOW_MS);
  if (recent.length >= MAX_REQUESTS) {
    ipRequests.set(ip, recent);
    return true;
  }
  recent.push(now);
  ipRequests.set(ip, recent);
  return false;
}

export default async function handler(req, res) {
  res.setHeader("Cache-Control", "no-store");

  if (req.method !== "POST") {
    res.setHeader("Allow", "POST");
    return res.status(405).json({ error: "Method not allowed" });
  }

  const apiKey = process.env.OPENAI_API_KEY;
  if (!apiKey) {
    return res.status(503).json({
      error: "Visual Design Studio is not configured yet. Add OPENAI_API_KEY to the Vercel project environment variables."
    });
  }

  if (rateLimited(getClientIp(req))) {
    return res.status(429).json({ error: "Design limit reached. Please wait a few minutes before creating another image." });
  }

  const prompt = req.body?.prompt;
  if (typeof prompt !== "string" || !prompt.trim() || prompt.length > 3000) {
    return res.status(400).json({ error: "Send a design prompt between 1 and 3000 characters." });
  }

  const safePrompt = [
    "Create a clear, polished visual design based on the user's request.",
    "For diagrams, use a readable layout, clear labels, arrows where appropriate, and strong visual hierarchy.",
    "For home, room, building, and product designs, create a coherent concept visualization with a useful viewpoint and realistic proportions.",
    "For 3D requests, create a detailed 3D-style rendered concept image, not an editable CAD model.",
    "For floor plans, show a legible conceptual top-down layout; do not invent exact measurements when none were supplied.",
    "Avoid gibberish text. Use only short labels when text is needed.",
    "This is a visual concept, not a certified architectural, engineering, or construction drawing.",
    "User request: " + prompt.trim()
  ].join("\n\n");

  try {
    const upstream = await fetch("https://api.openai.com/v1/images/generations", {
      method: "POST",
      headers: {
        "Authorization": "Bearer " + apiKey,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        model: process.env.OPENAI_IMAGE_MODEL || "gpt-image-2.5-sunburst",
        prompt: safePrompt,
        size: "1024x1024",
        quality: "medium",
        output_format: "jpeg",
        n: 1
      })
    });

    const data = await upstream.json();
    if (!upstream.ok) {
      const apiError = data?.error || {};
      const message = String(apiError.message || "Image provider request failed").slice(0, 260);
      const code = String(apiError.code || apiError.type || "provider_error").slice(0, 80);
      console.error("Image API error:", upstream.status, code, message,
        upstream.headers.get("x-request-id") || "");
      return res.status(upstream.status === 429 ? 429 : 502).json({
        error: "Image generation failed (" + code + "): " + message
      });
    }

    const image = data?.data?.[0]?.b64_json;
    if (typeof image !== "string" || !image.length) {
      return res.status(502).json({ error: "The image service returned no image data." });
    }

    return res.status(200).json({ image_base64: image, mime_type: "image/jpeg" });
  } catch (error) {
    console.error("Visual Design backend error:", error?.message || error);
    return res.status(502).json({ error: "Could not reach the image service. Please try again." });
  }
}
