# Build 315 — Reliable Parallel Team Council

## Changes in this build
- Natural-language commands such as "Run a live TEAM STATUS test" are routed to the deterministic status-probe path instead of being interpreted as a free-form AI discussion.
- TEAM STATUS probes and TEAM COUNCIL questions are dispatched through a bounded three-worker executor; the former 2.5-second stagger is removed.
- UUID message IDs and expected assistant package identities are registered before dispatch to avoid fast-reply races.
- Replies are accepted only when both the message ID and expected sender package match.
- A delivery ACK is displayed as delivery only; it is never counted as an AI answer.
- TEAM STATUS reports complete only after three verified replies. Otherwise it explicitly lists missing/unverified assistants.
- TEAM COUNCIL synthesis is based only on correlated specialist replies; partial results are reported as partial.

## Preservation
- Build 315 branches from the Build 314 pilot.
- No HUD composables, visual theme, package IDs, flavor IDs, or assistant roles are changed.
- The existing request/reply intent contract remains in use for compatibility.

## Validation required
1. CI must compile and package all four APK flavors.
2. On-device, run a TEAM STATUS test and verify three distinct UUID-correlated replies.
3. Run a TEAM COUNCIL question and verify three independent AI replies with matching sender package IDs.
4. Disable one assistant and verify the other two remain visible while the missing assistant is marked unavailable.
5. Confirm no "complete" state appears with fewer than three verified replies.
6. Use ADB to record each package PID while the test is active. Separate application IDs imply separate app sandboxes; verify runtime PIDs on the actual device.
7. Re-test existing HUD, voice, direct commands, and launch behavior.

## Important limitation
The current transport explicitly launches each assistant's existing MainActivity from a bounded worker pool. This provides concurrent dispatch attempts while preserving the installed intent contract, but Android scheduling and foreground-activity restrictions can affect actual start/processing order. Do not claim simultaneous model execution until on-device timestamps and PID/log evidence demonstrate overlapping processing. A dedicated signature-protected service transport remains a future hardening step if foreground launches prove unreliable.
