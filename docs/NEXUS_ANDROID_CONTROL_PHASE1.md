# NEXUS Android Control — Phase 1

## Scope
This change adds a JARVIS-only Android Accessibility Service foundation while preserving the existing four-flavor APK architecture and Elemental HUD branch.

## Implemented
- Explicit user-enabled Accessibility Service registered only in the JARVIS flavor.
- System navigation actions: Back, Home, Recents, Notifications, Quick Settings.
- Gesture dispatch primitives for normalized screen coordinates (0–1000): tap and swipe.
- Runtime enabled-state check and a helper to open Android Accessibility settings.
- Accessibility configuration explicitly disables window-content retrieval.
- No accessibility event text, screen contents, OTPs, passwords, or notification content are read or transmitted by this service.

## Android setup
1. Install the JARVIS APK.
2. Open Android Settings → Accessibility → Downloaded/Installed apps → JARVIS.
3. Review the disclosure and enable the service manually.
4. Return to JARVIS. The service is available only while Android reports it enabled.

## Safety and acceptance gates
- The service is not silently enabled; Android requires user action.
- Do not execute arbitrary taps on inferred coordinates. A future command router must show a confirmation for coordinate-based tap/swipe actions and must provide an immediate stop control.
- Navigation actions may be triggered only from an explicit user voice/text command.
- Keep notification access separate; NotificationReaderService remains governed by Android's Notification Access setting.
- Verify on Android 13–16, especially gesture dispatch under edge-to-edge navigation and Vivo battery restrictions.

## Next implementation steps
1. Wire JARVIS voice intent parsing to the navigation methods and show service-enabled status in the existing HUD without changing its layout.
2. Add confirmation UI and emergency stop for tap/swipe commands.
3. Add explicit package allow-list app-launch intents and test common apps.
4. Add sound-effect controls and per-assistant speaking animation only after real TTS state is available.
5. Run all four flavor CI builds and signed APK device tests.
