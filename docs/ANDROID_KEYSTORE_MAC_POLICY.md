# Android Keystore MAC policy

## Scope

The first implementation adds a JARVIS-only HMAC-SHA256 utility backed by Android Keystore. It is available from the JARVIS command:

`security mac self-test`

The command creates temporary critical and non-critical test keys, computes/verifies a MAC, reports the local backing status, and deletes the temporary aliases.

## Trust policy

- Critical MAC keys are accepted only when `KeyInfo.isInsideSecureHardware` reports hardware-backed storage. If not, key creation fails closed and the generated alias is deleted.
- Non-critical MAC keys may use Android Keystore's software implementation when hardware-backed storage is unavailable. The key remains non-exportable through the Android Keystore API; this does not make a compromised OS safe.
- HMAC-SHA256 is used with signing/verification purposes and SHA-256 digest authorization.
- MAC input is limited to 1 MiB and verification uses `MessageDigest.isEqual`.
- The helper does not expose key bytes to the application.

## Important security boundaries

`KeyInfo.isInsideSecureHardware` is a local device capability indicator. It is not a cryptographically verified remote attestation statement. A future remote-attestation design must validate the Android key-attestation certificate chain and challenge against trusted roots on a trusted verifier.

Memory pinning is not a general DMA defense. This implementation does not claim to prevent DMA, a compromised kernel, a rooted device, or malicious firmware. Sensitive buffers should be minimized and cleared where practical, but managed-runtime copies and garbage collection prevent a universal zeroization guarantee.

## Next engineering steps

1. Define the threat model and trusted attestation verifier before relying on remote claims.
2. Route actual critical application MAC use through a critical alias; never silently downgrade it.
3. Classify non-critical data explicitly and audit every software-backed fallback.
4. Add device-matrix tests for API 26+, hardware-backed devices, and devices without secure hardware.
5. Add automated tests for alias lifecycle, MAC correctness, tamper detection, and fail-closed behavior.
