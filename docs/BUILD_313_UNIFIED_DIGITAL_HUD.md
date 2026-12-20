# Build #313 — Unified Four-Assistant Digital HUD

## Scope
- Apply one consistent dark, futuristic digital-interface language across all four APK flavors.
- Preserve distinct assistant identities and roles:
  - JARVIS: cyan Thunder Power Core / radar intelligence.
  - ULTRON: red Cyber Security Core / shield visual.
  - MAYA: orange Strategic Intelligence Core / Agni visual.
  - BIJLI: golden Execution Power Core / lightning visual.
- Add an animated, flavor-aware core showcase to the main assistant screen.
- Keep the Global Intelligence Grid, language selection, existing command flows, camera/gallery paths, and Team Council behavior.

## Implementation
- Replace the former circular Reactor hero slot with a responsive Compose core showcase.
- Use on-device Canvas drawing and Compose animation; no remote image dependency or paid image service.
- Align accent colors across the core showcase, HUD panels, matrix stream, and energy backdrop.
- Keep the four application IDs and product flavors unchanged.

## Validation
- Build all four signed APK flavors through GitHub Actions.
- Verify each flavor's core artwork and accent color on Android devices.
- Verify the existing assistant command, camera/gallery, and Team Council flows remain functional.
- CI success is a compile/package check, not a substitute for device testing.


## Full-screen presentation
- Enable Android immersive sticky-style behavior on all four flavors using WindowInsetsControllerCompat.
- Hide status and navigation bars during normal HUD use; allow transient system bars when the user swipes from an edge.
- Reapply immersive mode when the Activity regains window focus.
- Keep portrait orientation and the existing vertically scrollable command/dashboard content.
