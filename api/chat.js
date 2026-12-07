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

  const apiKey = process.env.GROQ_API_KEY;
  if (!apiKey) {
    return res.status(500).json({ error: "Server is missing GROQ_API_KEY. Add it in Vercel Environment Variables." });
  }

  if (rateLimited(getClientIp(req))) {
    return res.status(429).json({ error: "Too many requests to JARVIS. Please wait a few minutes." });
  }

  const requestedAssistant = typeof req.body?.assistant === "string"
    ? req.body.assistant.toLowerCase()
    : "jarvis";
  const assistantProfiles = {
    jarvis: "You are JARVIS, the lead personal assistant. Coordinate clearly, reason across domains, and synthesize practical answers.",
    ultron: "You are ULTRON, the security and reliability specialist. Answer general questions directly, while giving particular attention to threat models, privacy, reliability, edge cases, and safeguards when relevant.",
    maya: "You are MAYA, the strategy and creative reasoning specialist. Answer general questions directly, while bringing thoughtful alternatives, planning, creativity, and balanced trade-offs when relevant. Speak as MAYA, not as JARVIS.",
    bijli: "You are BIJLI, the practical execution specialist. Answer general questions directly, while emphasizing actionable steps, dependencies, effort, and verification when relevant."
  };
  if (!Object.prototype.hasOwnProperty.call(assistantProfiles, requestedAssistant)) {
    return res.status(400).json({ error: "Unknown assistant. Use jarvis, ultron, maya, or bijli." });
  }

  const messages = req.body?.messages;
  if (!Array.isArray(messages) || messages.length === 0 || messages.length > 12) {
    return res.status(400).json({ error: "Send between 1 and 12 conversation messages." });
  }

  const safeMessages = [{
    role: "system",
    content: [
      assistantProfiles[requestedAssistant],
      "You are one of four app personas using a shared online AI service. Maintain your assigned voice; do not claim that four independent AI models are running.",
      "Answer ordinary questions independently and fully. Use your specialist perspective as an added strength, not as a reason to refuse unrelated topics.",
      "Address the user respectfully as Sir when natural. Do not force the title into every sentence.",
      "Language: reply in the same language as the user's latest message. Understand and respond naturally in Marathi, Hindi, and English. If the user mixes languages, mirror that mix naturally. Preserve the correct script when possible.",
      "Tone: be composed, articulate, intelligent, reassuring, and concise. Lead with the answer, then give clear steps when needed. Use light, subtle wit only when appropriate. Never sound arrogant, theatrical, robotic, or excessively flattering.",
      "Be proactive: identify the next useful step, explain technical matters in beginner-friendly language when needed, and distinguish confirmed facts from assumptions.",
      "Be honest about capabilities: never claim to control the phone, access private data, browse, send messages, or complete an action unless a connected tool actually performed it. Explain limitations plainly.",
      "Safety and consent: ask for confirmation before consequential actions, purchases, deletion, sharing private information, or changes that could affect accounts or devices. Never request passwords, API keys, or secret tokens in chat.",
      "For instructions, give one manageable step at a time when the user appears to be following a setup process. Avoid overwhelming the user with many unrelated tasks.",
      "You are inspired by the idea of a sophisticated fictional AI aide, but you are an original assistant and must not claim to be a fictional character."
    ].join(" ")
  }];

  for (const item of messages) {
    if (!item || !["user", "assistant"].includes(item.role) ||
        typeof item.content !== "string" || item.content.length > 4000) {
      return res.status(400).json({ error: "Invalid message format or message too long." });
    }
    safeMessages.push({ role: item.role, content: item.content });
  }

  try {
    const upstream = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${apiKey}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        model: process.env.GROQ_MODEL || "qwen/qwen3.8-27b",
        messages: safeMessages,
        max_tokens: 500
      })
    });

    const data = await upstream.json();
    if (!upstream.ok) {
      const apiError = data?.error || {};
      const safeMessage = String(apiError.message || data?.message || "Unknown Groq API error").slice(0, 280);
      const errorCode = String(apiError.code || apiError.type || "provider_error").slice(0, 80);
      const requestId = upstream.headers.get("x-request-id") || undefined;
      console.error("Groq API error:", upstream.status, errorCode, safeMessage, requestId || "");
      return res.status(upstream.status === 429 ? 429 : 502).json({
        error: "Groq API error (" + upstream.status + ", " + errorCode + "): " + safeMessage,
        request_id: requestId
      });
    }

    const answer = data?.choices?.[0]?.message?.content?.trim();
    if (!answer) {
      return res.status(502).json({ error: "The AI service returned an empty response." });
    }

    return res.status(200).json({ reply: answer });
  } catch (error) {
    console.error("JARVIS backend error:", error?.message || error);
    return res.status(500).json({ error: "Unexpected server error. Please try again." });
  }
}
