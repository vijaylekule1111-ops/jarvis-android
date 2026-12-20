# Build 337 — Signature-Protected Broadcast Status IPC

## Scope
Replace Activity-launch-based transport for live TEAM STATUS probes with a lightweight explicit Android broadcast round-trip. Existing command, voice, and Team Council Activity paths remain unchanged.

## Implementation
- Adds `TeamStatusIpcReceiver` to the shared source set so all four product flavors package the same receiver.
- Registers the receiver in the merged manifest as exported but protected by the signature-level `com.example.jarvis.permission.INTERASSISTANT` permission.
- JARVIS sends each specialist a distinct UUID-correlated explicit broadcast in parallel.
- ULTRON, MAYA, and BIJLI respond with their own flavor identity, message ID, processing timestamp, and process ID.
- JARVIS receives replies through a dynamically registered receiver protected by the same signature permission.
- JARVIS accepts a reply only when its message ID is pending and the sender package matches the expected package for that assistant.
- No specialist Activity is launched for a status probe; this avoids relying on Android background Activity launch behavior.
- Existing five-second timeout remains the partial-response boundary. Missing endpoints are reported as missing/unverified, not successful.

## Security
- Explicit component targeting for requests and package-scoped replies.
- Signature-level permission gates both request and reply paths.
- Correlation ID and expected sender package are validated before a reply is passed into the existing status collector.
- Probe payload is limited to a status request; it is not interpreted as code or a shell command.

## Validation required
1. CI compiles and packages JARVIS, ULTRON, MAYA, and BIJLI debug/release flavors.
2. On-device test returns three distinct UUID-correlated replies.
3. Replies identify the expected package and include per-process PID evidence.
4. With one assistant unavailable, the other replies remain visible and the result is marked partial.
5. An app without the trusted signing certificate cannot send a valid probe or spoof a reply.
6. Existing Team Council, HUD, voice, and direct-command flows pass regression tests.

## Limitations
CI cannot prove Android runtime delivery, installed APK signing-certificate parity, or actual process execution on the target phone. Those require an on-device test with all four signed APKs installed.
