# Build 339 — Sequential Assistant Startup and JARVIS Final Report

## Requested foreground order

1. JARVIS starts the sequence.
2. ULTRON opens and gives its startup line.
3. MAYA opens and gives its startup line.
4. BIJLI opens and gives its startup line.
5. JARVIS opens again as the final foreground app and speaks the consolidated startup report.

## Implementation

- Reuses the existing cross-flavor team script and sequential TTS handoff.
- Checks whether ULTRON, MAYA and BIJLI have launchable launcher activities before adding them to the sequence.
- Skips unavailable apps instead of aborting the entire sequence.
- Always appends JARVIS as the final turn.
- The final JARVIS report distinguishes launchable packages from packages that are not installed or not launchable.
- Adds this branch to the four-flavor signed/debug APK CI workflow.

## Validation boundary

A launchable package check is not proof that the app completed all initialization or that a background process remains alive. Actual device verification is still required on Android 16: install all four matching signed release APKs, launch JARVIS, and confirm the visible order and final JARVIS report. This change does not force-stop or automatically close any assistant.

## Release safety

This is a feature branch and draft PR. It does not modify `main`, merge existing PRs, or replace currently installed APKs.
