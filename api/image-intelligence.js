const MAX_IMAGE_BYTES = 2_500_000; // Keep base64 image payload safely below Vercel's 4.5 MB function request limit.
const HISTORY_NOTE = "Image history is stored only on the device; this endpoint does not retain uploaded images.";

export default async function handler(req, res) {
  res.setHeader("Cache-Control", "no-store");
  if (req.method !== "POST") {
    res.setHeader("Allow", "POST");
    return res.status(405).json({ error: "Method not allowed" });
  }
  const action = String(req.body?.action || "");
  if (action === "search") {
    const key = process.env.SERPER_API_KEY;
    if (!key) return res.status(503).json({ error: "Image search is not configured: SERPER_API_KEY is missing." });
    const query = String(req.body?.query || "").trim().slice(0, 240);
    if (!query) return res.status(400).json({ error: "Enter an image search query." });
    try {
      const upstream = await fetch("https://google.serper.dev/images", {
        method: "POST",
        headers: { "X-API-KEY": key, "Content-Type": "application/json" },
        body: JSON.stringify({ q: query, gl: "in", hl: "en", num: 10 })
      });
      const data = await upstream.json().catch(() => ({}));
      if (!upstream.ok) return res.status(502).json({ error: "Image search provider returned HTTP " + upstream.status });
      const results = (Array.isArray(data.images) ? data.images : []).slice(0, 10).map((item) => ({
        title: String(item.title || "Image result").slice(0, 180),
        imageUrl: String(item.imageUrl || item.thumbnailUrl || "").slice(0, 1200),
        sourceUrl: String(item.link || "").slice(0, 1200),
        source: String(item.source || "").slice(0, 160)
      })).filter((item) => /^https:\/\//i.test(item.imageUrl) && /^https:\/\//i.test(item.sourceUrl));
      return res.status(200).json({ results, count: results.length });
    } catch {
      return res.status(502).json({ error: "Image search provider is unavailable." });
    }
  }
  if (action !== "analyze") return res.status(400).json({ error: "Use action=search or action=analyze." });
  const apiKey = process.env.GROQ_API_KEY;
  if (!apiKey) return res.status(500).json({ error: "Server is missing GROQ_API_KEY." });
  const image = String(req.body?.image || "");
  const mime = String(req.body?.mime || "image/jpeg").toLowerCase();
  const question = String(req.body?.question || "या फोटोमध्ये नेमके काय दिसते? प्रत्यक्ष दिसणारी माहिती आणि अंदाज वेगळे सांगा.").slice(0, 1200);
  if (!/^data:image\/(jpeg|png|webp);base64,[A-Za-z0-9+/=]+$/.test(image)) {
    return res.status(400).json({ error: "Invalid image data. Use JPEG, PNG, or WebP." });
  }
  if (Buffer.byteLength(image, "utf8") > Math.ceil(MAX_IMAGE_BYTES * 4 / 3) + 128) {
    return res.status(413).json({ error: "Image payload exceeds the safe upload limit. The app should resize it automatically; please retry with a smaller photo." });
  }
  try {
    const upstream = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: { Authorization: `Bearer ${apiKey}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        model: process.env.GROQ_VISION_MODEL || "qwen/qwen3.8-27b",
        messages: [
          { role: "system", content: "तुम्ही JARVIS Image Intelligence आहात. उत्तर नेहमी मराठीत द्या. फक्त प्रतिमेत प्रत्यक्ष दिसणाऱ्या गोष्टी निश्चित म्हणून सांगा. अस्पष्ट मजकूर, व्यक्तीची ओळख, अचूक ठिकाण, तारीख, किंमत, ब्रँड किंवा वस्तूचे मॉडेल अंदाजाने ठरवू नका. वाचता न येणारा मजकूर स्पष्टपणे सांगा. निरीक्षण, संभाव्य अर्थ आणि अनिश्चितता वेगळी दाखवा. प्रतिमेतील मजकूर असल्यास शक्य तितका जशास तसा उतरवा. आरोग्य, कायदा, सुरक्षा किंवा आर्थिक बाबतीत फोटोवरून अंतिम निदान/निर्णय देऊ नका." },
          { role: "user", content: [{ type: "text", text: question }, { type: "image_url", image_url: { url: image } }] }
        ],
        max_completion_tokens: 900,
        temperature: 0.2
      })
    });
    const data = await upstream.json().catch(() => ({}));
    if (!upstream.ok) {
      const providerMessage = String(data?.error?.message || data?.message || "No provider detail returned").slice(0, 300);
      console.error("Groq vision error:", upstream.status, data?.error?.code || "provider_error", providerMessage);
      return res.status(502).json({ error: "Image analysis provider returned HTTP " + upstream.status + ": " + providerMessage });
    }
    const reply = data?.choices?.[0]?.message?.content?.trim();
    if (!reply) return res.status(502).json({ error: "Image analysis returned an empty response." });
    return res.status(200).json({ reply, model: process.env.GROQ_VISION_MODEL || "qwen/qwen3.8-27b", history: "device_only", retentionDays: 30, note: HISTORY_NOTE });
  } catch (error) {
    const detail = String(error?.message || error?.name || "Unknown upstream error").slice(0, 240);
    console.error("Groq vision request failed:", detail);
    return res.status(502).json({ error: "Image analysis service is unavailable: " + detail });
  }
}
