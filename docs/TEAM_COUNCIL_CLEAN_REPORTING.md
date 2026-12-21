# Team Council — ordered execution and clean reporting

## Required user-visible cycle

1. User opens JARVIS and submits one task.
2. JARVIS creates a unique task/correlation ID and dispatches ULTRON.
3. ULTRON opens, processes the task in its own assistant profile, and returns its actual response plus the same correlation ID to JARVIS.
4. Only after ULTRON's response or an explicit timeout/failure is recorded, JARVIS dispatches MAYA.
5. Only after MAYA's response or an explicit timeout/failure is recorded, JARVIS dispatches BIJLI.
6. Only after BIJLI's response or an explicit timeout/failure is recorded, JARVIS returns to the foreground and creates one consolidated final report.
7. The final report is displayed in JARVIS. No further automatic app launch occurs until the user starts another task.

## Required reporting contract

- Preserve each received assistant reply as an immutable raw transcript entry.
- Keep the raw response separate from the cleaned display summary; never overwrite the original.
- Remove only repeated filler, duplicate sentences, and formatting noise. Do not remove caveats, risks, disagreements, facts, or execution evidence.
- Distinguish verified facts, assistant analysis, assumptions, recommendations, and missing evidence.
- Attribute each point to the assistant that actually supplied it.
- Never invent citations, source dates, test results, completion claims, or consensus.
- Use COMPLETE only when BIJLI supplied evidence that the requested action was completed and any required verification passed. Otherwise use PARTIAL, BLOCKED, or NOT VERIFIED.
- If an assistant is not installed, cannot be launched, returns an empty reply, or times out, record that exact status and continue the remaining stages. The final report must disclose missing contributions.

## Final report layout

- Task ID and original user request
- Overall status
- ULTRON — security and technical risk findings, or explicit unavailable status
- MAYA — strategy, alternatives, and trade-offs, or explicit unavailable status
- BIJLI — execution steps and observed test evidence, or explicit unavailable status
- Verified facts and source/date details, when available
- Assumptions and unresolved risks
- Next action

## Reliability and lifecycle requirements

- Use one active task at a time; reject or queue a second task rather than mixing transcripts.
- Carry the same task ID through every dispatch, acknowledgement, reply, and final report.
- Treat acknowledgements as delivery receipts, never as completed work.
- Use bounded per-stage timeouts and idempotent duplicate-reply handling.
- Persist task state before launching another APK so Android process recreation does not lose the workflow.
- On resume, continue from the first unfinished stage; do not restart completed stages.
- Return to JARVIS after the final BIJLI reply or after all remaining stages have been marked failed/timed out.
- Keep existing manual direct-message commands and current APK launcher behavior as compatibility paths.

## Current implementation boundary

The repository currently contains direct inter-app command/reply routing and a Team Council flow. The reporting-integrity prompt policy is added alongside this specification. This document defines the acceptance target; it does not claim that the ordered, response-gated runtime state machine, persistent recovery, or a newly built APK has already been implemented or tested.
