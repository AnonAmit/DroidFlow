# Roadmap and acceptance gates

A build or mock passing alone does not satisfy any physical interaction gate. See PROGRESS.md for evidence.

1. **Android foundation** — build and install the agent and both fixture APKs, complete service disclosure, manually launch, inspect, tap, set text and scroll in Flow Lab. Verify resulting UI, interrupt a run and test denials on a device.
2. **Remote agent** — configure a real OpenAI-compatible endpoint, authorize a session and complete a multi-step Lab task with evidence. Malformed responses, stale nodes and injection must fail safely.
3. **On-device agent** — load a compatible GGUF on ARM64, complete the same task offline, measure memory, cancel decoding, unload. Test interrupted downloads and verified activation under memory pressure.
4. **Perception** — add opt-in secure capture, offline OCR, deduplication and grounded vision. Verify an inaccessible canvas and zero capture of protected windows.
5. **Voice** — verify the implemented floating session, hands-free speech, pause and interruption on real devices. Measure speech gaps and battery drain. Add speech feedback and VAD. Evaluate whisper.cpp on real hardware.
6. **Providers** — verify capability negotiation, tool calls, streaming and role routing against provider contracts. Gate hybrid fallback separately. Verify model discovery and inference with live keys for the ten presets.
7. **Hardening** — perform independent security review, accessibility testing and battery, thermal, latency and reliability measurements across devices. Test cross-app isolation, interruption and evidence on multiple OEM builds.
8. **Distribution** — review notices and store eligibility, test signed upgrades, reproducibility and tag publishing. Direct APK first. No assumption of Google Play eligibility.
