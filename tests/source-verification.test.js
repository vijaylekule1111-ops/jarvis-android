import test from "node:test";
import assert from "node:assert/strict";
import { extractReadableText, fetchOriginalSources, isPublicAddress, isSafeSourceUrl } from "../api/source-verification.js";

const publicLookup = async () => [{ address: "93.184.216.34", family: 4 }];

test("only ordinary public hostname HTTP(S) source URLs are accepted", () => {
  assert.equal(isSafeSourceUrl("https://www.example.com/article"), true);
  assert.equal(isSafeSourceUrl("http://example.org"), true);
  for (const url of [
    "file:///etc/passwd", "javascript:alert(1)", "http://localhost/admin",
    "http://127.0.0.1/", "http://10.0.0.1/", "http://169.254.169.254/latest/meta-data/",
    "http://192.168.1.1/", "http://service.local/", "https://user:pass@example.com/"
  ]) assert.equal(isSafeSourceUrl(url), false, url);
});

test("private and reserved IP destinations are rejected", () => {
  for (const address of ["127.0.0.1", "10.0.0.2", "169.254.169.254", "192.168.1.1", "::1", "fc00::1", "fe80::1", "2001:db8::1"]) {
    assert.equal(isPublicAddress(address), false, address);
  }
  assert.equal(isPublicAddress("93.184.216.34"), true);
  assert.equal(isPublicAddress("2606:4700:4700::1111"), true);
});

test("hostname resolving to a private address is rejected before fetch", async () => {
  let requested = false;
  const fetchMock = async () => { requested = true; throw new Error("must not fetch"); };
  const privateLookup = async () => [{ address: "10.0.0.8", family: 4 }];
  const [result] = await fetchOriginalSources([{ title: "Internal target", url: "https://example.com/private" }], fetchMock, privateLookup);
  assert.equal(result.pageStatus, "rejected_host");
  assert.equal(requested, false);
});

test("HTML extraction removes scripts and navigation and decodes common entities", () => {
  const text = extractReadableText("<html><script>secret()</script><nav>menu</nav><article><h1>Title</h1><p>A &amp; B are here.</p></article></html>");
  assert.match(text, /Title/);
  assert.match(text, /A & B are here/);
  assert.doesNotMatch(text, /secret|menu/);
});

test("original page is marked checked only after readable HTML is fetched", async () => {
  const fetchMock = async () => new Response("<html><article><h1>Official report</h1><p>" + "Verified evidence. ".repeat(20) + "</p></article></html>", {
    status: 200, headers: { "content-type": "text/html; charset=utf-8" }
  });
  const [result] = await fetchOriginalSources([{ title: "Report", url: "https://example.com/report", excerpt: "snippet" }], fetchMock, publicLookup);
  assert.equal(result.pageStatus, "page_checked");
  assert.match(result.pageText, /Official report/);
});

test("unsafe redirect target is rejected and source remains snippet-only", async () => {
  const fetchMock = async () => new Response(null, { status: 302, headers: { location: "http://127.0.0.1/private" } });
  const [result] = await fetchOriginalSources([{ title: "Redirect", url: "https://example.com/go" }], fetchMock, publicLookup);
  assert.equal(result.pageStatus, "rejected_redirect");
  assert.equal(result.pageText, "");
});

test("failed source fetch is never upgraded to page-checked", async () => {
  const fetchMock = async () => { throw new Error("network down"); };
  const [result] = await fetchOriginalSources([{ title: "Unavailable", url: "https://example.com/a" }], fetchMock, publicLookup);
  assert.equal(result.pageStatus, "fetch_error");
});
