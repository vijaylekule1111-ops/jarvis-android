# Build 186 — Power HUD and authenticated inter-assistant messaging

## Preservation baseline

This work is based on `feature/build180-preserved-upgrade`, which is the Build 180 preservation line. Keep its online/offline JARVIS path, Qwen offline engine, context ledger and Keystore utilities, voice services, assistant personas, launcher/profile icons, and falling telemetry effects.

## Assistant HUD identities

All four flavors use the same central circular radar layout with concentric rings, 60 tick marks, a rotating sweep, live degree readout, signal text, and a pulsing core.

- JARVIS — THUNDER / electric blue
- ULTRON — FLASH / crimson speed core
- MAYA — AGNI / orange fire core
- BIJLI — VAJRA / gold and violet voltage core

The existing MatrixRain and EnergyBackdrop remain in the UI; the new radar is an additional focal element, not a replacement for chat or controls.

## Direct message protocol

The JARVIS coordinator parses direct/private message requests addressed to one named specialist. The target is opened through its explicit Android component with:
- a unique message ID,
- the sender application ID,
- the reply-to package,
- the actual user question (separated from instruction text about how to report the result).

The target acknowledges receipt after its incoming activity handles the message, then runs its own flavor-specific assistant request and sends the actual response (or an error response) to the reply-to app. JARVIS displays the acknowledgement and correlated response separately. Message IDs are short-displayed in the transcript to make mismatched or missing replies visible.

## Inter-app access control

The cross-app entry point is now protected by `com.example.jarvis.permission.INTERASSISTANT`, declared by the JARVIS flavor with Android's `signature` protection level. Every flavor requests this permission. The launcher icon opens a public `LauncherActivity`, which forwards internally to the protected `MainActivity`. This keeps normal user launch working while restricting explicit assistant-to-assistant activity launches to APKs signed with the same certificate.

**Install order for this permission provider:** install/update JARVIS first, then ULTRON, MAYA, and BIJLI. All four APKs must be signed with the same signing certificate. If an existing installation does not obtain the new permission after updating, reinstall the three specialist APKs after JARVIS has been updated.

## Important architecture boundary

Team Council turns are still sequential, flavor-specific backend persona requests coordinated by JARVIS and shown in the written transcript. The direct-message path is separate Android app-to-app command/ack/reply transport. This change does not claim four separately hosted model providers or autonomous background agents.

## Acceptance tests

1. Build all four APK flavors in one CI run and verify the same signing certificate is used.
2. Install/update JARVIS first, then ULTRON, MAYA, and BIJLI.
3. Launch each icon and verify no startup crash; verify the matching icon and HUD identity.
4. Send from JARVIS: `Send a direct message to MAYA only. Ask: What is 125 × 8?`
5. Verify JARVIS shows a MAYA delivery acknowledgement and then MAYA's actual response `1000` with the same message ID.
6. Repeat JARVIS → ULTRON and JARVIS → BIJLI, then verify each specialist can return a reply to JARVIS.
7. Verify an app signed with a different certificate cannot launch the protected inter-assistant entry point.
8. Verify Build 180 online/offline mode, Qwen, wake-word, voice, context ledger, and existing device controls remain functional.
9. Verify radar animation, readable degree/signal telemetry, matrix rain, and the four distinct power palettes on-device.

CI compilation is necessary but does not replace the on-device acceptance tests above.
