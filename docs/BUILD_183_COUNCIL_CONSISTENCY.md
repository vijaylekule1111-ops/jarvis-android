# Build 183: Intelligent Council Consistency

## Problem addressed

Build 182 retained separate command paths for Team Council, team debate, and team discussion. The legacy `team discuss` path generated a fixed four-person transcript without applying intelligent participant selection or recording the selection and turns in the Context Ledger. This could make a displayed transcript disagree with the ledger.

## Changes

- Route Team Council, team debate, team discussion, and automatic team coordination through the same topic-based intelligent council selector.
- Remove the legacy fixed-four-person discussion generator.
- Assign a unique Council ID to each session and include it in start, selection, turn, decision, completion, and failure ledger records.
- Record every successfully generated assistant contribution as `council.turn`; record the final synthesis separately as `council.decision`.
- Before recording `council.completed`, compare the actual transcript participants with the selected participant list. If they differ, record `council.failed` and do not mark the session complete.
- Record empty responses and backend failures as `council.failed` so interrupted sessions are not mistaken for successful completions.

## Required Android 10 acceptance tests

Run each prompt as a separate session through each relevant entry path:

1. `Review the Android app security` → JARVIS + ULTRON.
2. `Create a roadmap for next month` → JARVIS + MAYA.
3. `Build and test the APK` → JARVIS + BIJLI.
4. `What is the capital of France?` → JARVIS only; no council session.
5. `Plan and implement secure authentication` → JARVIS + ULTRON + MAYA + BIJLI.
6. Repeat test 5 using the explicit `team discuss ...` command form; it must use the same selector.
7. Repeat test 5 using the `team debate ...` command form; it must use the same selector.

For every council session, verify that the same Council ID appears in all events for that single run, and that IDs are not reused. Verify that the same Council ID appears in the start, selection, each actual turn, decision, and completion records. The selected participant set, actual turn participant set, and completion participant set must match exactly. An interrupted session must end in `council.failed`, not `council.completed`.

## Scope boundary

Council contributions remain sequential backend persona requests coordinated by JARVIS. This build does not claim that each APK independently generates its own contribution and does not implement the separate protected APK-to-APK IPC protocol. CI compilation and artifact generation are necessary but not a substitute for device acceptance testing.
