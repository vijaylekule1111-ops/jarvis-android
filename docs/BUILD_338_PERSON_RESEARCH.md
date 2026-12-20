# Build 338 — Person Research Fallback

## Observed defect
A named-person information request was routed to Wikipedia first. If the Marathi and English Wikipedia lookup returned no article, the API immediately returned a not-found message. This prevented the configured general web-search provider from being called, even when useful official Parliament, Election Commission, government, or reputable news results could exist.

## Changes
- Treat Wikipedia as a background source rather than a mandatory gate for person research.
- If Wikipedia finds an article, pass it as secondary context; continue to general web research for corroborating evidence.
- If Wikipedia does not find an article, continue to the configured general web-search provider instead of returning early.
- When the search provider key is absent, allow the public Wikimedia lookup to serve as a free fallback for person information where available.
- Build person-search queries from a cleaned subject and add targeted searches for official Parliament/Sansad and Election Commission records.
- Preserve source metadata and append only the returned source links, publisher labels, and dates supplied by the provider.

## Accuracy and cost boundaries
- No new paid provider or mandatory subscription is introduced.
- The existing Serper integration remains optional and works only when its server-side key is configured; free public-source fallback is not unlimited general web search.
- Search snippets and source lists are not proof of every claim. The answer must distinguish official records, independent reporting, allegations, disputed claims, and unverified information.
- Dates must not be invented when provider metadata does not contain an exact publication date.
- API keys remain server-side; no secrets are added to the APK or repository.

## Validation required
1. GitHub Actions runs `node --check api/chat.js`.
2. All four Android debug and signed release variants build successfully.
3. Preview runtime test: request information about a named public figure whose Wikipedia page is not found; confirm the general search path is still attempted when the provider is configured.
4. Verify returned source links, publisher labels, and dates are preserved and no unsupported claims are presented as facts.
5. Test the no-Serper-key path and confirm the response clearly labels the Wikimedia/offline limitation.
6. Device regression test on the installed Android 16 target. CI does not prove live provider access or device runtime behavior.

## Preservation
This branch is based on Build 337's signature-protected status IPC branch. It preserves all four APK identities, existing HUDs, camera/gallery entry points, offline Qwen path, and Team Council communication work. No production deployment or merge is performed by this change.
