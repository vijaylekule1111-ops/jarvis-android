# Build 314 — Parallel Communication v2.0

Status: implementation branch created from `build-313-unified-digital-hud`. This document defines the staged implementation and acceptance gates; it does not claim runtime parallel IPC is complete.

## Preservation constraints
- Preserve the Build 313 HUD and all four assistant identities/package IDs.
- Preserve existing manual launch, voice, command, reply, and legacy inter-app paths as rollback compatibility until replacement tests pass.
- Do not merge into `main`, replace installed APKs, or deploy production as part of this work.
- Do not claim independent model reasoning: each APK must actually receive its own correlated request and return its own response for that claim to be valid.

## Observed baseline
- JARVIS currently dispatches TEAM STATUS requests using a main-thread Handler with 2.5-second spacing.
- The transport launches each target's exported MainActivity explicitly; the three requests are therefore dispatched sequentially, not as a parallel fan-out.
- Replies and acknowledgements use message IDs, but the current screenshot test does not prove independent Android process execution or concurrent dispatch.
- The existing shared-communication design doc already specifies a versioned envelope, signature-protected IPC, deduplication, correlated ACK/replies, and failure isolation.

## v2.0 staged implementation
1. **Process and transport audit** — inspect merged manifests, exported components, signature permissions, process names, package IDs, signing configuration, and current request/reply paths for all four flavors.
2. **Parallel status pilot** — implement a bounded dispatcher for the three specialists. Fan out independent requests without the 2.5-second serial delay; track one result slot per assistant and never let one failure cancel the others.
3. **Correlated delivery state** — distinguish DISPATCHED, ACKNOWLEDGED, REPLIED, TIMED_OUT, and FAILED. ACK means accepted by the receiving endpoint, not that AI work is complete.
4. **Reliability** — 5-second per-assistant deadline, at most two retries using the same message ID, receiver-side deduplication, and explicit timeout reporting. Use bounded backoff for retry and Groq 429 synthesis errors.
5. **Process verification** — use ADB on the target device to record PID/process identity for JARVIS, ULTRON, MAYA, and BIJLI while the test is running. Do not infer separate processes merely from separate application IDs.
6. **Security verification** — test wrong sender/signature, missing permission, malformed envelope, unsupported schema, expired request, replay, duplicate delivery, and missing target package.
7. **Regression and release** — build all four APK flavors, run unit/instrumentation checks, test on-device, and confirm existing HUD and ordinary assistant workflows remain intact before considering merge/release.

## Acceptance criteria
- A single TEAM STATUS action creates three independent request IDs/correlation records and dispatches all three without artificial serial delays.
- Each assistant reports its own ACK and reply; no assistant may claim another endpoint is online.
- One endpoint timing out or throwing does not erase successful replies from the other endpoints.
- Duplicate retry does not duplicate processing.
- A missing/invalid reply is shown as missing for that endpoint only.
- The dispatcher and collector are bounded; no unbounded thread creation or infinite retries.
- ADB evidence confirms whether each app is running in a separate process.
- All four APK flavors build; existing HUD, voice, direct commands, and manual launch still pass regression tests.

## Explicit limitations
- Starting multiple Android Activities in rapid succession is not proof of parallel background execution and can cause task/foreground contention. Prefer a permission-protected receiver/service transport for the status pilot where compatible with Android background-execution rules.
- Do not move AI work into a BroadcastReceiver's main-thread callback. Use a bounded executor or an appropriate lifecycle-aware component, and keep UI updates on the main thread.
- Android 10+ background activity launch restrictions must be respected. Do not depend on launching three foreground Activities to achieve parallelism.
- Device-level PID, signing-certificate, permission, and runtime behavior cannot be certified by CI alone.
