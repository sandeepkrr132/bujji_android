# Bujji Android — Project Handoff (2026-12-06)

## Goal
Offline-first Telugu/English voice assistant for Android, especially accessible to elderly and visually impaired users. Voice-triggered contact calling and meaningful spoken SMS summaries. Avoid paid APIs where possible.

## Repositories
- Android: https://github.com/sandeepkrr132/bujji_android
- Web prototype: https://github.com/sandeepkrr132/bujji_v1

## Current baseline
- Alpha 9 Inbuilt APK installed and Mini AI diagnostics showed Command model loaded, SMS model loaded, Offline Mini AI ready.
- Earlier Alpha 8 variants had different signing certificates. Preserve Alpha 9 installation; do not uninstall before verifying update signing compatibility.
- Contact calling worked in prior tests. SMS reading/understanding was inadequate.
- Screenshots showed SMS search returning 362 messages from last 30 days instead of correctly filtering unread, reading raw sender IDs, and failing to summarize simple personal texts.

## SMS examples that failed on phone
- "2 min i will call u" -> "రెండు నిమిషాల్లో ఫోన్ చేస్తానని చెప్పారు."
- "Can't talk now. Text me." -> "ఇప్పుడు మాట్లాడలేరు. మెసేజ్ పంపమన్నారు."
- "Sorry can't talk now, in a meeting. Please drop me message I'll call you back" -> preserve meeting, request to text, promise to call back.

## Sender ID handling
Suffixes -P promotional, -S service, -T transactional, -G government; these are routing hints, not enough to infer message content. Example mappings:
- CP-YASODA-S -> యశోద హాస్పిటల్
- JX-HDFCBK-S -> హెచ్‌డీఎఫ్‌సీ బ్యాంకు
- AX-CBSSBI-T -> స్టేట్ బ్యాంక్ ఆఫ్ ఇండియా
- AX-ACTFBN-S -> ఏసీటీ ఇంటర్నెట్
- AX-ITDCPC-G -> ఆదాయపు పన్ను విభాగం
Text mapping has been tested; actual Android TTS pronunciation remains unverified.

## Model and test history (reported in previous chat; independently recheck CI artifacts)
- IndicTrans2 English→Telugu offline translation, quantized bundle reported around 309–318 MB.
- Initial 50 messages: 50 translations produced, but quality not universally correct; numeric preservation 25/28. Mixed Tenglish and bank balance had errors.
- Hybrid pipeline: normalization → language routing → IndicTrans2 translation or protected banking summary → validation (amount, date, negation, debit/credit) → Telugu speech. OTP protection, promotion filtering and sender mapping.
- 66-message hybrid test: 55 translated, 3 fallback/uncertain.
- 84-message round: 16/18 new targeted cases passed; debit/credit reversal remained serious issue.
- 96-message round: reported 30/30 targeted checks passed, 5 promotions filtered, 6 uncertain messages blocked.
- CI references:
  - https://github.com/sandeepkrr132/bujji_android/actions/runs/47668820173
  - https://github.com/sandeepkrr132/bujji_android/actions/runs/47669609057
  - https://github.com/sandeepkrr132/bujji_android/actions/runs/47671149321
  - https://github.com/sandeepkrr132/bujji_android/actions/runs/47671824522

## Critical current state
The 96-case test was on a development/test workflow, NOT verified Android-device inference. Android ONNX Runtime integration and model packaging were started but completion is NOT confirmed. No new signed APK or real-device performance/voice validation confirmed. Do not describe new APK as ready.

## Next steps
1. Inspect current Android repo branch, changes, CI workflow and model artifacts; locate unfinished ONNX translation port.
2. Implement tokenizer/encoder/decoder inference and package assets appropriately, respecting Android RAM, storage and APK size.
3. Integrate hybrid routing, unread-only SMS filter, reliable sender naming, and TTS-friendly Telugu.
4. Add regression tests for debit vs credit, negation, amount preservation, mixed Tenglish, unknown sender IDs, OTP and sensitive data.
5. Build signed APK using matching Alpha 9 certificate; verify signature, install/update compatibility and on-device CPU/memory/latency before sharing.
6. Test one command at a time with user; do not request personal SMS without redaction.

## User preferences
Telugu/Tenglish conversational responses; test one item at a time. Prefer offline functionality, no paid AI API, simple accessible voice UX. Do not claim success without actual logs.

## Why this file exists
Previous ChatGPT conversation became read-only. This is a durable handoff for a future chat: "Read docs/BUJJI_PROJECT_HANDOFF.md and continue Android integration from Alpha 9."
