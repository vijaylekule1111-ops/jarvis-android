# Build 182: Council Routing and Assistant Identity

## Corrections in this branch

- Security/cybersecurity, threat, risk, privacy, authentication, permission, and related Hindi/Marathi requests now trigger JARVIS's automatic council route. Explicit mention of ULTRON also triggers it.
- ULTRON selection recognizes its name and security-specialist topics, in addition to the existing architecture/reliability signals.
- JARVIS records a `council.selection` ledger event before generating turns. This records the selected participants separately from the later transcript, allowing routing to be diagnosed without inferring selection from a completion entry.
- Backend project identity facts are placed before persona instructions. The backend explicitly distinguishes the installed ULTRON APK from the unrelated fictional Marvel character when the user is discussing this Android project.
- A narrow response safeguard corrects a JARVIS answer that denies ULTRON's existence in a clearly identified four-assistant Android-project context. It does not override explicit questions about Marvel.

## Preserved behavior and implementation boundaries

- JARVIS remains coordinator; ULTRON handles cybersecurity, architecture, reliability and risk; MAYA handles strategy and planning; BIJLI handles execution and testing.
- Intelligent participation remains selective; specialists are chosen based on the current request.
- Multilingual response policy and Android language-tag detection from Build 181 are retained.
- The Context Ledger's append-only/HMAC/Keystore implementation is unchanged.
- Council contributions remain sequential backend persona requests orchestrated by JARVIS. This branch does not claim that every APK independently generates its own council contribution, and it does not implement the separate secure APK-to-APK IPC protocol.

## Device acceptance tests

Run each prompt separately in JARVIS and inspect the newest `council.selection` and `council.completed` entries:

1. `Review the Android app security` → JARVIS + ULTRON.
2. `Discuss cybersecurity threats and security risks in our four-assistant Android system. ULTRON should participate.` → JARVIS + ULTRON.
3. `Create a roadmap for next month` → JARVIS + MAYA.
4. `Build and test the APK` → JARVIS + BIJLI.
5. `Plan and implement secure authentication` → JARVIS + ULTRON + MAYA + BIJLI.
6. `What is the capital of France?` → JARVIS alone.
7. Ask JARVIS to explain the four installed app package names and responsibilities → it must not deny ULTRON's project identity.

Repeat the language checks from Build 181 in separate sessions. Verify generated language and device TTS independently.

## Validation gate

CI compilation is necessary but not sufficient. Verify all four APK artifacts, inspect ledger participant-selection records, and run the device tests on Android 10 before treating Build 182 as accepted. Do not uninstall Build 181 until the new artifacts are installed and the ledger is safely backed up.
