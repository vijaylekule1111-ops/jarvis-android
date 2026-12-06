# Intelligent Participation — Development Requirements

Status: accepted architecture requirement for the next development build. This document records the target behavior; it does not claim the runtime feature is already implemented.

## User-selected operating mode

**Intelligent participation:** JARVIS receives every user question, classifies the work, and invites only the relevant specialist APKs. JARVIS remains the coordinator and produces the final response. A specialist that is not relevant is not invoked.

## Assistant identities

| Assistant | Android application ID | Primary responsibility |
|---|---|---|
| JARVIS | `com.example.jarvis` | Coordinator, question classification, routing, final synthesis |
| ULTRON | `com.example.ultron` | Cybersecurity, technical architecture, reliability, risk |
| MAYA | `com.example.maya` | Strategy, planning, research synthesis, alternatives |
| BIJLI | `com.example.bijli` | Execution planning, implementation, testing, operational feasibility |

These are four separately installed Android app flavors. They are not four independent model providers. The apps currently use the shared Vercel/Groq service with assistant-specific role prompts.

## Required question flow

1. JARVIS receives the original question and detects its language.
2. A bounded classifier selects zero or more specialists from the allowlist `ULTRON`, `MAYA`, `BIJLI`, with a short relevance reason for each. JARVIS is always the coordinator and final synthesizer.
3. JARVIS validates the classifier output against the allowlist. Unknown names, malformed output, duplicate names, or an unavailable classifier must not trigger arbitrary dispatch. Safe fallback: JARVIS answers alone and reports that no specialist was dispatched.
4. JARVIS sends the question to selected APKs using explicit, package-targeted Android IPC. Do not substitute simulated persona turns for APK dispatch.
5. Specialists process the question using their own app flavor and role profile. Each receives the original question plus prior accepted contributions, but only the context needed for the task.
6. Dispatch is sequential in the selected order. Each response must be correlated to its request/session ID. A later specialist can address earlier contributions.
7. JARVIS records actual delivery, acknowledgement, response, timeout, or failure. It must never invent a missing assistant's contribution.
8. JARVIS synthesizes a final answer that distinguishes consensus, disagreement, assumptions, and next actions.

## Relevance policy

- Security, privacy, authentication, threat, integrity, or abuse questions: invite ULTRON.
- Strategy, prioritization, research synthesis, trade-offs, or planning questions: invite MAYA.
- Build, implementation, debugging, deployment, validation, or operational execution questions: invite BIJLI.
- Cross-domain questions may invite multiple specialists.
- General questions that do not materially benefit from specialist input may be answered by JARVIS alone.
- The classifier must explain selection internally in structured data; user-facing output should briefly state which specialists were invited and why.

## IPC and reliability requirements

- Use explicit component/package targeting and a versioned message envelope.
- Include `sessionId`, `messageId`, `correlationId`, sender and recipient package, schema version, issue/expiry times, message type, and bounded payload.
- Validate caller identity/signature and use signature-level permissions on exported receivers before accepting commands.
- Reject malformed, expired, unauthorized, replayed, or duplicate messages.
- Return a correlated acknowledgement and then a correlated result. A launch attempt alone is not proof of delivery.
- Apply bounded timeouts and retries; deduplicate by message ID.
- Preserve the current working intent path during migration, with a clear rollback path.
- Do not share JARVIS's app-private Keystore key or claim the local context ledger is a distributed ledger.
- Keep Groq/Vercel secrets server-side.

## Conversation and model honesty

- Each specialist response must be produced by a request made for that specialist after its APK receives the routed question.
- The four apps may use the same underlying Groq model/provider with different system profiles. Do not describe them as four independent AI models unless that is actually implemented.
- A backend-generated persona transcript is not equivalent to four APKs communicating. UI/TTS handoffs alone do not prove that an APK generated a response.
- If an assistant is not installed, does not acknowledge, times out, or fails, report that fact and continue only with available contributions.
- Never claim an action, delivery, or consensus that was not observed.

## Acceptance tests for the next build

1. A general factual question is answered by JARVIS alone; no specialist APK is launched.
2. A security question invites ULTRON and does not invite MAYA/BIJLI unless the classifier identifies a concrete cross-domain need.
3. A strategy question invites MAYA; an implementation/testing question invites BIJLI.
4. A mixed security-and-implementation question invites both relevant specialists sequentially.
5. Each selected APK receives the same session ID and returns a correlated acknowledgement/result.
6. Later specialists receive prior contributions and can explicitly agree, disagree, or refine them.
7. An unselected APK receives no command.
8. Missing app, rejected permission, malformed response, timeout, duplicate delivery, and replay are handled without fabricated responses.
9. JARVIS's final synthesis clearly identifies participants and unavailable assistants.
10. Test on the target Android 10 device with all four APKs installed; verify package IDs and signing-certificate compatibility.

## Current implementation gap

The repository currently has basic explicit-intent command/reply routing and a JARVIS-led council that issues sequential backend calls using assistant-specific role prompts. The current council is not yet a relevance classifier plus real APK-to-APK specialist dispatch. The next implementation must close this gap before claiming Intelligent Participation is operational.
