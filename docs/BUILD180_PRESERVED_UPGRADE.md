# Build 180 Preserved Upgrade

## Baseline
This upgrade starts from the successful Build #180 source commit:
`f398d6a65695427e2dd3f58ae02a8d33df80494b` on `feature/shared-assistant-communication`.

The upgrade is additive. Do not replace this baseline with the newer hybrid branch wholesale because that branch does not contain all Build #180 capabilities.

## Preserve from Build 180
- Four Android application flavors and package IDs: JARVIS (`com.example.jarvis`), ULTRON (`com.example.ultron`), MAYA (`com.example.maya`), and BIJLI (`com.example.bijli`).
- JARVIS online mode using the Vercel/Groq endpoint and the on-device Qwen offline engine.
- Shared context ledger and Keystore-backed HMAC security utilities.
- Existing wake-word, voice, notification, and Android assistant service integrations.
- Existing direct inter-app command/reply routing and sequential team council flows.
- Existing assistant-specific interfaces, language selection, speech, startup audio, and generated-design functionality.

## Additions in this upgrade
- Each flavor receives its own robotic launcher/profile icon.
- The same assistant-specific profile icon is shown near the assistant title in the app interface.
- A low-contrast animated matrix layer displays falling numbers and short telemetry strings behind the interface.
- Existing flavor-specific colors and reactor graphics remain in place.

## Team communication requirements
- JARVIS coordinates multi-assistant work.
- All four assistants can answer direct user questions.
- Participation is intelligent: only relevant specialists should join a task.
- Local app-to-app messaging must remain separate from online AI inference.
- Do not claim a peer, backend, or device action succeeded without an acknowledgement or verified result.

## Validation required before distribution
- Build all four APK flavors from the same commit.
- Run available unit tests.
- Verify launcher icons and startup on an Android device.
- Verify JARVIS online and offline modes.
- Test inter-app request/reply paths, including MAYA and BIJLI hand-offs.
- Verify that existing installations can be updated with the produced APK signing certificate.
