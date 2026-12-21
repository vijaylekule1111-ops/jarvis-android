import { lookup } from "node:dns/promises";
import { isIP } from "node:net";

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

export function isPublicAddress(address) {
  const family = isIP(address);
  if (family === 4) {
    const parts = address.split(".").map(Number);
    const [a, b] = parts;
    if (a === 0 || a === 10 || a === 127 || a >= 224) return false;
    if (a === 100 && b >= 64 && b <= 127) return false;
    if (a === 169 && b === 254) return false;
    if (a === 172 && b >= 16 && b <= 31) return false;
    if (a === 192 && (b === 0 || b === 168)) return false;
    if (a === 198 && (b === 18 || b === 19 || b === 51)) return false;
    if (a === 203 && b === 0) return false;
    return true;
  }
  if (family === 6) {
    const value = address.toLowerCase();
    // Accept only global-unicast IPv6; reject mapped, loopback, link-local,
    // unique-local, multicast, unspecified, and documentation ranges.
    if (value.startsWith("::") || value.startsWith("::ffff:") ||
        value.startsWith("fc") || value.startsWith("fd") ||
        value.startsWith("fe8") || value.startsWith("fe9") ||
        value.startsWith("fea") || value.startsWith("feb") ||
        value.startsWith("ff") || value.startsWith("2001:db8:")) return false;
    return /^2[0-9a-f]{3}:|^3[0-9a-f]{3}:/i.test(value);
  }
  return false;
}

async function resolvesOnlyToPublicAddresses(host, lookupImpl) {
  try {
    const records = await lookupImpl(host, { all: true, verbatim: true });
    return Array.isArray(records) && records.length > 0 &&
      records.every((record) => isPublicAddress(record.address));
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

export async function fetchOriginalSources(results, fetchImpl = fetch, lookupImpl = lookup) {
  const candidates = (Array.isArray(results) ? results : []).slice(0, 5);
  return Promise.all(candidates.map(async (source) => {
    const base = { ...source, pageStatus: "snippet_only", pageText: "" };
    if (!isSafeSourceUrl(source?.url)) return { ...base, pageStatus: "rejected_url" };

    let currentUrl = source.url;
    try {
      for (let redirectCount = 0; redirectCount <= 2; redirectCount += 1) {
        if (!isSafeSourceUrl(currentUrl)) return { ...base, pageStatus: "rejected_redirect" };
        const host = new URL(currentUrl).hostname.replace(/^\\[|\\]$/g, "");
        if (!await resolvesOnlyToPublicAddresses(host, lookupImpl)) return { ...base, pageStatus: "rejected_host" };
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
