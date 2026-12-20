# Build #312 — JARVIS Global Intelligence (Free-Tier-First)

## Branch and preservation
- Working branch: `build-312-global-intelligence`.
- Base: `build-311-news-quality` (the Build #311 draft line).
- Do not merge to `main`, deploy Production, or replace installed APKs as part of this planning commit.
- Preserve all four APK identities, package IDs, existing HUDs, Qwen offline path, existing OCR/camera/gallery flows, and Build #311 news-quality work.

## User-approved scope
- Image Intelligence: both live camera scan and image upload.
- Information Search: both automatic lookup and deep research.
- Cost constraint: no mandatory paid API, subscription, or paid search/vision provider. Prefer local/on-device and public open-access sources. Clearly disclose quotas, rate limits, connectivity, model-size, and hosting limits. Never claim that a third-party free tier is unlimited or permanent.

## Product behavior
1. Answer general questions across broad knowledge domains in Marathi by default, while detecting the input language.
2. For current or changing facts, retrieve evidence where available, show source title, publisher, URL, and date only when the source provides a reliable date.
3. Automatic lookup: use the lowest-cost available public knowledge source for routine factual questions; invoke deeper multi-query research only when the question is complex, time-sensitive, disputed, or explicitly requests detailed research.
4. Deep research: gather independent sources, deduplicate repeated claims, distinguish facts from inference, surface disagreements and unknowns, and provide a source list. A source list alone is not proof that every claim is verified.
5. When online sources are unavailable, clearly say so and fall back to the existing offline Qwen capability where possible. Do not invent current facts or pretend offline answers are live-verified.

## Free-first source strategy
- Wikimedia / Wikipedia and Wikidata public APIs for broad encyclopedic and entity lookups, with attribution and API etiquette.
- Public scholarly metadata/endpoints such as arXiv, Crossref, and OpenAlex for research discovery; respect each service's terms and rate limits.
- OpenStreetMap data/services for geographic context only with attribution and strict usage-policy compliance; do not use the public Nominatim endpoint as an unrestricted bulk/geocoding backend.
- Existing Serper/Brave/Tavily search integrations remain optional adapters only where already available; do not make a paid plan or paid key a hard dependency. Never silently enable billing or imply a free quota is guaranteed.
- Prefer caching, request deduplication, bounded result counts, timeouts, backoff, and provider circuit breakers to control usage and protect service availability.

## Image intelligence architecture
- Camera: retain the current Android camera entry point and add a permission-safe live preview/capture flow.
- Gallery: allow user-selected images through the existing picker flow.
- On-device first pass: ML Kit OCR for text, on-device image labeling/object detection where supported, and barcode/QR recognition where useful. These local SDK capabilities do not require a paid per-request cloud vision API.
- Visual explanation: use detected labels/OCR plus public knowledge lookup to explain likely objects, products, landmarks, plants, animals, and documents. Show confidence and ask for a clearer image when uncertain.
- Optional advanced vision: evaluate a downloadable open-weight vision-language model running locally only if Android device memory, storage, latency, model license, and thermal constraints are acceptable. Do not assume the existing Qwen text model understands images.
- Privacy: process images on-device by default; upload only after clear user action and disclose what is sent. Do not perform face identification or infer sensitive personal traits. Do not claim definitive medicine identification from packaging or images.

## Security, privacy, and reliability
- Keep all provider credentials server-side; never embed secrets in APKs, source control, logs, or prompts.
- Use request-size limits, MIME/type validation, image dimension limits, rate limits, timeouts, retries with backoff, and safe error messages.
- Avoid storing raw images by default. If caching derived results, minimize retention and provide a clear user-controlled deletion path.
- Label source freshness and distinguish publication dates from search-index ages.
- Respect provider terms, attribution, privacy policies, and rate limits.

## Delivery milestones
- #312A: repository and provider audit; define source adapter contract and free/paid boundary.
- #312B: free public-knowledge adapters, normalized source metadata, caching and failure handling.
- #312C: automatic-vs-deep-research routing and evidence synthesis.
- #312D: camera/gallery image pipeline with on-device OCR, labels, and confidence.
- #312E: connect image labels to knowledge lookup; add image explanation UI in Marathi.
- #312F: offline fallback and privacy/security hardening.
- #312G: automated tests, all-four-flavor CI, Vercel Preview checks, device tests on supported Android versions.
- Release only after the user-visible runtime tests pass. CI success alone is not proof of camera, vision, search-provider, or on-device behavior.

## Acceptance criteria
- A fresh clone builds all four APK flavors without adding a paid service dependency.
- Basic encyclopedic lookup works through a public knowledge adapter and returns source links.
- Deep research uses multiple independent sources when available and marks uncertainty/conflicts.
- If all online providers are unavailable, JARVIS says that live verification is unavailable and uses offline Qwen only as a clearly labeled fallback.
- Live camera and gallery flows both accept images and return OCR plus visual labels with confidence.
- Image-derived labels can trigger public knowledge lookup and a Marathi explanation.
- Low-confidence, ambiguous, unsupported, or unsafe image identification is clearly qualified.
- No image is uploaded without an explicit user action.
- API keys, personal images, and private device data are not committed or exposed.
- All four APKs pass CI and the release regression checklist; runtime testing is completed before merge/deployment.

## Cost statement
The target is zero mandatory third-party API spend. This does not mean unlimited free worldwide web search or unlimited cloud AI. Public APIs can impose rate limits and change policies; optional hosted AI/search services may have quotas or paid tiers. The app must remain useful offline and degrade gracefully without requiring payment.
