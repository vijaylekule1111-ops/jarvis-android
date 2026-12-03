const WINDOW_MS = 10 * 60 * 1000;
const MAX_REQUESTS = 20;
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
    return res.status(500).json({ error: "Server is missing OPENAI_API_KEY." });
  }

  if (rateLimited(getClientIp(req))) {
    return res.status(429).json({ error: "Too many requests. Please wait a few minutes." });
  }

  const messages = req.body?.messages;
  if (!Array.isArray(messages) || messages.length === 0 || messages.length > 12) {
    return res.status(400).json({ error: "Send between 1 and 12 conversation messages." });
  }

  const safeMessages = [];
  for (const item of messages) {
    if (!item || !["user", "assistant"].includes(item.role) ||
        typeof item.content !== "string" || item.content.length > 4000) {
      return res.status(400).json({ error: "Invalid message format or message too long." });
    }
    safeMessages.push({ role: item.role, content: item.content });
  }

  try {
    const upstream = await fetch("https://api.openai.com/v1/responses", {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${apiKey}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        model: process.env.OPENAI_MODEL || "gpt-6.2-sol",
        instructions: "You are JARVIS, a helpful, precise personal AI assistant. Reply in the same language as the user's latest message (Marathi, Hindi, or English). Use natural, clear language. Do not claim to control the phone or perform actions you have not actually performed. Ask for confirmation before any consequential action.",
        input: safeMessages,
        max_output_tokens: 500
      })
    });

    const data = await upstream.json();
    if (!upstream.ok) {
      const apiError = data?.error || {};
      const safeMessage = String(apiError.message || "Unknown OpenAI API error").slice(0, 280);
      const errorCode = String(apiError.code || apiError.type || "api_error").slice(0, 80);
      const requestId = upstream.headers.get("x-request-id") || undefined;
      console.error("OpenAI API error:", upstream.status, errorCode, safeMessage, requestId || "");
      return res.status(upstream.status === 429 ? 429 : 502).json({
        error: "OpenAI API error (" + upstream.status + ", " + errorCode + "): " + safeMessage,
        request_id: requestId
      });
    }

    const answer = (data.output || [])
      .flatMap((item) => item.content || [])
      .filter((part) => part.type === "output_text")
      .map((part) => part.text)
      .join("\n")
      .trim();

    if (!answer) {
      return res.status(502).json({ error: "The AI service returned an empty response." });
    }

    return res.status(200).json({ reply: answer });
  } catch (error) {
    console.error("JARVIS backend error:", error?.message || error);
    return res.status(500).json({ error: "Unexpected server error. Please try again." });
  }
}
