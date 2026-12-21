const MAX_SOURCE_BYTES = 1024 * 1024;
const MAX_SOURCE_CHARS = 7000;
const FETCH_TIMEOUT_MS = 3500;

export function isSafeSourceUrl(rawUrl) {
  try {
    const url = new URL(rawUrl);
    if (!["https:", "http:"].includes(url.protocol)) return false;
    if (url.username || url.password) return false;
    if (url.port && !["80", "443"].includes(url.port)) return false;
    const host = url.hostname.toLowerCase().replace(/^\[|\]$/g, "");
    if (!host || host === "localhost" || host.endsWith(".localhost") ||
        host.endsWith(".local") || host.endsWith(".internal") ||
        host === "metadata.google.internal" || host === "metadata") return false;
    // Reject IP literals entirely. Search results should identify public hostnames.
    if (/^[0-9.]+$/.test(host) || host.includes(":")) return false;
    if (!host.includes(".") || host.length > 253) return false;
    return true;
  } catch {
    return false;
  }
}

export function extractReadableText(html) {
  return String(html || "")
    .replace(/<!--[\s\S]*?-->/g, " ")
    .replace(/<(script|style|noscript|svg|nav|footer|header|form|iframe)[^>]*>[\s\S]*?<\/\1\s*>/gi, " ")
    .replace(/<(br|\/p|\/div|\/li|\/h[1-6]|\/article|\/section)[^>]*>/gi, "\n")
    .replace(/<[^>]+>/g, " ")
    .replace(/&nbsp;|&#160;/gi, " ")
    .replace(/&amp;/gi, "&")
    .replace(/&quot;/gi, '"')
    .replace(/&#39;|&apos;/gi, "'")
    .replace(/&lt;/gi, "<")
    .replace(/&gt;/gi, ">")
    .replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(Number(n)))
    .replace(/&#x([0-9a-f]+);/gi, (_, n) => String.fromCodePoint(parseInt(n, 16)))
    .replace(/[\t\f\v ]+/g, " ")
    .replace(/\n\s*\n+/g, "\n")
    .trim()
    .slice(0, MAX_SOURCE_CHARS);
}

async function readBoundedBody(response) {
  const declaredLength = Number(response.headers.get("content-length") || 0);
  if (declaredLength > MAX_SOURCE_BYTES) throw new Error("source_too_large");
  const text = await response.text();
  if (Buffer.byteLength(text, "utf8") > MAX_SOURCE_BYTES) throw new Error("source_too_large");
  return text;
}

export async function fetchOriginalSources(results, fetchImpl = fetch) {
  const candidates = (Array.isArray(results) ? results : []).slice(0, 5);
  return Promise.all(candidates.map(async (source) => {
    const base = { ...source, pageStatus: "snippet_only", pageText: "" };
    if (!isSafeSourceUrl(source?.url)) return { ...base, pageStatus: "rejected_url" };

    let currentUrl = source.url;
    try {
      for (let redirectCount = 0; redirectCount <= 2; redirectCount += 1) {
        if (!isSafeSourceUrl(currentUrl)) return { ...base, pageStatus: "rejected_redirect" };
        const response = await fetchImpl(currentUrl, {
          method: "GET",
          redirect: "manual",
          headers: { "User-Agent": "JARVIS-NEXUS-SourceVerifier/1.0", "Accept": "text/html,text/plain;q=0.9" },
          signal: AbortSignal.timeout(FETCH_TIMEOUT_MS)
        });
        if ([301, 302, 303, 307, 308].includes(response.status)) {
          const location = response.headers.get("location");
          if (!location || redirectCount === 2) return { ...base, pageStatus: "redirect_limit" };
          currentUrl = new URL(location, currentUrl).toString();
          continue;
        }
        if (!response.ok) return { ...base, pageStatus: "http_error" };
        const type = (response.headers.get("content-type") || "").toLowerCase();
        if (!type.includes("text/html") && !type.includes("text/plain")) {
          return { ...base, pageStatus: "unsupported_content_type" };
        }
        const body = await readBoundedBody(response);
        const pageText = type.includes("text/html") ? extractReadableText(body) : body.trim().slice(0, MAX_SOURCE_CHARS);
        if (pageText.length < 120) return { ...base, pageStatus: "insufficient_page_text" };
        return { ...base, pageStatus: "page_checked", checkedUrl: currentUrl, pageText };
      }
      return { ...base, pageStatus: "redirect_limit" };
    } catch (error) {
      const reason = error?.name === "TimeoutError" || error?.name === "AbortError" ? "timeout" : "fetch_error";
      return { ...base, pageStatus: reason };
    }
  }));
}
