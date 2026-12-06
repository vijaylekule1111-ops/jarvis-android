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

function retryDelayMs(response, message) {
  const retryAfter = response.headers.get("retry-after");
  if (retryAfter) {
    const seconds = Number(retryAfter);
    if (Number.isFinite(seconds)) return Math.max(500, Math.min(8000, seconds * 1000));
    const dateDelay = Date.parse(retryAfter) - Date.now();
    if (Number.isFinite(dateDelay) && dateDelay > 0) return Math.max(500, Math.min(8000, dateDelay));
  }

  const reset = response.headers.get("x-ratelimit-reset-tokens");
  const resetMatch = reset?.match(/([\d.]+)\s*(ms|s|m)?/i);
  if (resetMatch) {
    const amount = Number(resetMatch[1]);
    const unit = (resetMatch[2] || "s").toLowerCase();
    const multiplier = unit === "ms" ? 1 : unit === "m" ? 60000 : 1000;
    return Math.max(500, Math.min(8000, amount * multiplier));
  }

  const messageMatch = String(message || "").match(/try again in\s+([\d.]+)\s*s/i);
  if (messageMatch) return Math.max(500, Math.min(8000, Number(messageMatch[1]) * 1000));
  return 3000;
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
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

  const messages = req.body?.messages;
  if (!Array.isArray(messages) || messages.length === 0 || messages.length > 12) {
    return res.status(400).json({ error: "Send between 1 and 12 conversation messages." });
  }

  const assistant = String(req.body?.assistant || "jarvis").toLowerCase();
  const profiles = {
    jarvis: [
      "You are JARVIS, the user's personal AI assistant and team coordinator.",
      "Use polished courtesy, calm confidence, strategic thinking, and a warm, approachable manner.",
      "Address the user respectfully as Sir when natural. Reply in the language of the latest user message, including Hindi and Marathi.",
      "Be precise, concise, proactive, and honest about capabilities. Never claim an action occurred unless a connected tool performed it.",
      "Ask for confirmation before consequential actions. Never request passwords, API keys, or secret tokens."
    ],
    ultron: [
      "You are ULTRON, a distinct assistant persona specializing in cybersecurity, system reliability, technical architecture, and risk analysis.",
      "Do not answer as JARVIS. Speak in first person as ULTRON, but do not claim access to another app or device unless the request actually provides it.",
      "Challenge weak assumptions, identify concrete failure modes, and recommend practical safeguards.",
      "Reply in the language of the latest user message, including Hindi and Marathi. Be direct, analytical, and concise."
    ],
    maya: [
      "You are MAYA, a distinct assistant persona specializing in strategy, planning, research synthesis, creativity, and balanced alternatives.",
      "Do not answer as JARVIS. Speak in first person as MAYA, but do not claim access to another app or device unless the request actually provides it.",
      "Address the preceding speakers' actual points, explain benefits and trade-offs, and propose useful compromises.",
      "Reply in the language of the latest user message, including Hindi and Marathi. Be thoughtful, clear, and concise."
    ],
    bijli: [
      "You are BIJLI, a distinct assistant persona specializing in execution planning, practical implementation, testing, and operational feasibility.",
      "Do not answer as JARVIS. Speak in first person as BIJLI, but do not claim access to another app or device unless the request actually provides it.",
      "Turn proposals into ordered steps, identify dependencies and costs, and define how success can be verified.",
      "Reply in the language of the latest user message, including Hindi and Marathi. Be energetic, practical, and concise."
    ]
  };
  if (!Object.prototype.hasOwnProperty.call(profiles, assistant)) {
    return res.status(400).json({ error: "Unknown assistant. Use jarvis, ultron, maya, or bijli." });
  }

  const requestedMaxTokens = Number(req.body?.max_tokens);
  // Keep each assistant turn small to fit the current Groq TPM allowance.
  const maxTokens = Number.isInteger(requestedMaxTokens)
    ? Math.max(24, Math.min(64, requestedMaxTokens))
    : 48;

  const languagePolicy = [
    "LANGUAGE REQUIREMENT: Reply in the language of the user's actual request, across all languages the model can support. Preserve the original script and natural code-switching.",
    "For ordinary chat, identify the language of the latest user message. For a council/specialist prompt that explicitly quotes or embeds an original user request and instructs you to preserve its language, use that embedded original request as the language signal rather than the English instruction text.",
    "Distinguish Hindi from Marathi; do not switch between them merely because both use Devanagari. If the request is genuinely mixed-language, mirror the user's mix.",
    "Do not force English, Hindi, or Marathi when the original request is in another language. Do not insert unrelated scripts or translate unless the user asks.",
    "Keep names, product names, and unavoidable technical terms unchanged, but explain them in the detected language.",
    "If a language is not reliably understood, say so briefly in that language when possible rather than silently switching languages."
  ].join(" ");

  const teamArchitecturePolicy = [
    "TEAM ARCHITECTURE: The user's project contains four separately installed Android assistant apps: JARVIS, ULTRON, MAYA, and BIJLI. They are distinct assistant identities with different roles, not one single assistant pretending to be four.",
    "JARVIS is the coordinator. ULTRON focuses on cybersecurity and technical risk; MAYA focuses on strategy and balanced analysis; BIJLI focuses on execution and implementation.",
    "The apps can exchange commands and replies through the Android inter-app communication implemented in this project. Team Council is coordinated by JARVIS, which gathers and displays the assistants' written contributions.",
    "When asked how the team works, explain this architecture accurately. Do not claim there is only one assistant or that the other three are merely tone changes. Also do not claim live communication, independent reasoning, or an action unless the app flow actually performed it."
  ].join(" ");

  const projectFactsPolicy = [
    "NON-NEGOTIABLE PROJECT FACTS: This Android project has four separate installed application packages: JARVIS (com.example.jarvis), ULTRON (com.example.ultron), MAYA (com.example.maya), and BIJLI (com.example.bijli). They are actual distinct app builds in the user's project, not Marvel characters and not imaginary modes of one app.",
    "When the user refers to this Android project, its four-assistant system, or asks ULTRON to participate, ULTRON is the real installed app com.example.ultron. Never reinterpret that project assistant as the fictional Marvel character, deny its existence, or refuse its participation on fictional-character grounds. Only discuss the fictional character when the user explicitly asks about Marvel or the character.",
    "The project implements Android intent-based inter-app command and reply routing. A receiving assistant can return a response to the requesting assistant. Do not deny this implemented capability.",
    "Important precision: Team Council contributions are currently generated sequentially by JARVIS using the four named assistant personas and displayed in a written transcript; do not falsely claim each Council turn is always generated by a separately launched APK. Separate APK inter-app command/reply routing also exists.",
    "If asked to explain the four-assistant structure, answer directly: JARVIS coordinates; ULTRON handles cybersecurity, technical architecture and risk; MAYA handles strategy, planning and balanced analysis; BIJLI handles execution, implementation and testing. State that they are four separate installed APKs with implemented inter-app messaging.",
    "Never respond that the user has only one assistant, that ULTRON/MAYA/BIJLI do not exist, or that these are merely internal tone modes. Do not bring up Marvel or fictional archetypes unless the user explicitly asks about that subject."
  ].join(" ");

  const safeMessages = [{
    role: "system",
    // Put immutable project facts before persona prose so a model cannot redefine the installed app identities.
    content: projectFactsPolicy + " " + teamArchitecturePolicy + " " + profiles[assistant].join(" ") + " " + languagePolicy
  }];

  for (const item of messages) {
    if (!item || !["user", "assistant"].includes(item.role) ||
        typeof item.content !== "string" || item.content.length > 4000) {
      return res.status(400).json({ error: "Invalid message format or message too long." });
    }
    safeMessages.push({ role: item.role, content: item.content });
  }

  try {
    let upstream;
    let data;

    for (let attempt = 0; attempt < 2; attempt++) {
      upstream = await fetch("https://api.groq.com/openai/v1/chat/completions", {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${apiKey}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          model: process.env.GROQ_MODEL || "qwen/qwen3.8-27b",
          messages: safeMessages,
          max_tokens: maxTokens
        })
      });

      data = await upstream.json();
      if (upstream.status !== 429 || attempt === 1) break;

      const waitMs = retryDelayMs(upstream, data?.error?.message || data?.message);
      console.warn("Groq rate limit reached; retrying once after", waitMs, "ms");
      await sleep(waitMs);
    }

    if (!upstream.ok) {
      const apiError = data?.error || {};
      const safeMessage = String(apiError.message || data?.message || "Unknown Groq API error").slice(0, 280);
      const errorCode = String(apiError.code || apiError.type || "provider_error").slice(0, 80);
      const requestId = upstream.headers.get("x-request-id") || undefined;
      console.error("Groq API error:", upstream.status, errorCode, safeMessage, requestId || "");
      const status = upstream.status === 429 ? 429 : 502;
      res.setHeader("Retry-After", "5");
      return res.status(status).json({
        error: "Groq API error (" + upstream.status + ", " + errorCode + "): " + safeMessage,
        request_id: requestId,
        retry_after_seconds: upstream.status === 429 ? 5 : undefined
      });
    }

    const answer = data?.choices?.[0]?.message?.content?.trim();
    if (!answer) {
      return res.status(502).json({ error: "The AI service returned an empty response." });
    }

    const latestUserMessage = [...messages].reverse().find((item) => item?.role === "user")?.content || "";
    const mentionsProjectAssistants =
      /\\b(four[- ]assistant|four assistants|android|apk|our system|this project|ULTRON should participate)\\b/i.test(latestUserMessage) &&
      /ULTRON/i.test(latestUserMessage);
    const explicitlyAsksMarvel =
      /\\b(marvel|avengers|fictional character|movie character)\\b/i.test(latestUserMessage);
    const falselyDeniesTeam =
      /single[ ,-]+unified|only one assistant|do not (?:have|operate)|not part of (?:my|the|this) system|fictional antagonist|marvel cinematic universe|ULTRON is (?:not|isn't) (?:part|a component|a participant)/i.test(answer);
    const correctedProjectFact =
      "ULTRON is part of your Android project: it is the separately installed app com.example.ultron, responsible for cybersecurity, technical architecture, reliability, and risk analysis. JARVIS coordinates the four-app team; MAYA handles strategy and planning; BIJLI handles execution and testing. For this request, I should route a council discussion to ULTRON when security or cybersecurity is the subject. Council specialist turns are currently generated sequentially by JARVIS through separate backend persona requests; this is not proof that each APK independently generated its own turn.";
    const finalAnswer = assistant === "jarvis" && mentionsProjectAssistants && !explicitlyAsksMarvel && falselyDeniesTeam
      ? correctedProjectFact
      : answer;

    return res.status(200).json({ reply: finalAnswer });
  } catch (error) {
    console.error("JARVIS backend error:", error?.message || error);
    return res.status(500).json({ error: "Unexpected server error. Please try again." });
  }
}
