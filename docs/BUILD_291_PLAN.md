# Build #291 — Advanced JARVIS Suite

## Working branch
`build-291-advanced-suite` (branched from `hud-advanced-interface`). The default branch is not modified.

## Release rule
Build #291 is one coordinated release containing the approved feature set. Do not publish APKs until all four product flavors build successfully and the regression checklist is reviewed. A successful CI build proves compilation and packaging, not runtime behavior on the user's Vivo device.

## Existing baseline confirmed in source
- Four Android product flavors: JARVIS, ULTRON, MAYA, BIJLI.
- Online Groq backend with optional Serper web/news search.
- Qwen offline engine in JARVIS.
- Android intent-based assistant messaging and Team Council paths.
- Speech recognition, TextToSpeech, wake-word service and notification listener service.
- Contacts permission and contact-related code paths.
- Gallery/camera text extraction using ML Kit OCR.
- Current-location permission and coordinate-based nearby-search prompt.
- Dark navy HUD and floating assistant controls.

## Build #291 feature tracks
1. Live web search and news: robust intent detection for English, Hindi and Marathi; clear unavailable-search behavior; source URLs and dates; never fabricate current facts.
2. Image intelligence: distinguish OCR from visual understanding; add an image-capable backend path only where the provider/model supports it; preserve Gallery and Camera flows; show uncertainty when OCR is poor.
3. Image capture and OCR: retain existing scan controls; improve extraction feedback and prevent corrupted OCR from being treated as verified fact.
4. Nearby location: permission-aware current-location retrieval, clear stale/last-known labeling, and search results with source links; never imply continuous tracking.
5. Team Council: preserve real cross-app request/reply correlation; show delivery acknowledgements separately from actual answers; handle timeouts and partial replies.
6. Marathi voice: improve Marathi/Hindi/English language selection and speech input/output; never claim background listening unless the foreground service is active.
7. Contacts, calendar and reminders: add permission-gated access and explicit confirmation before creating or changing events/reminders; do not upload private contacts or calendar contents unnecessarily.
8. ULTRON Security Center: provide local permission/service diagnostics and actionable security guidance; do not claim root access, malware detection, or deep device scanning without a real implementation.
9. Offline AI and memory: preserve Qwen offline mode; make local memory transparent, user-controlled and separate from cloud requests.
10. JARVIS Command Center: preserve existing HUD identity/colors and add a clear status surface for online/offline mode, permissions, location, voice, and team connectivity.

## Regression checklist
- All four flavors compile, sign and produce installable APKs.
- Existing package IDs and signing identity remain unchanged.
- Main HUD remains dark navy with assistant-specific accents.
- Marathi responses remain concise, numbered and free of Markdown artifacts.
- Online backend and unavailable-search disclosure work.
- Gallery OCR and camera OCR still launch and return text.
- Location permission denial is handled safely; no false location claim.
- Contacts remain permission-gated.
- Team Council counts only correlated actual replies; ACK is not an answer.
- Wake-word and notification services remain permission-gated.
- Offline Qwen selection and loading behavior remain intact.
- No credentials, API keys, contact data, or location history are committed.

## Known constraints to validate
- The current image scan path is OCR, not full scene/object understanding.
- Nearby location currently prepares a search prompt; it is not yet a verified map/Places results interface.
- Search availability depends on Vercel environment configuration and the Serper account's working key/quota.
- Calendar/reminder capabilities require explicit runtime permissions and careful confirmation UX.
- Android/OEM background-service restrictions may affect wake-word reliability.

## Current first-pass maintenance change
Removed duplicate ACCESS_COARSE_LOCATION and ACCESS_FINE_LOCATION declarations from the manifest. No permission was removed; each remains declared once.
