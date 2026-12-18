# Security

Use a dedicated test profile. This code is an engineering preview with no independent security audit. Do not entrust credentials, personal communications, purchasing, money movement or irreversible operations to it. Never import an untrusted model. Native code parses GGUF in the application process. A matching header is not proof of integrity or safety. Prefer a publisher-supplied checksum from a separately trusted channel.

## Controls and residual risk

- No shell or model-controlled app launches. Each app switch must be explicitly present in the user's command. Outside a floating session, unattended changes are limited to same-signed Flow Lab. During an explicit session, routine actions can run automatically across supported apps. The policy checks target labels, resource names, supported operations and typed text. Sensitive, unknown and protected operations prompt or stop. These heuristics can miss synonyms, other languages and misleading labels. Android Settings, system UI and recognized security contexts are excluded.
- Speech has no speaker authentication or wake word. Nearby people, media playback and recognition errors can start actions. Use only in a controlled setting, watch the active ball and end the session after use. Only a tap can approve a sensitive action. Never give this preview control over sensitive apps.
- A third-party app can lie through labels. A model can follow injected content despite the prompt. Inspect the app, actual screen and effect before approving. Keep the device in sight. Stop immediately on unexpected behavior.
- Permission checks and an exact snapshot comparison precede node dispatch. The Android API cannot make observation and action atomic. A race, a misleading label or a concurrent screen update can defeat verification. The service cannot detect every secure window. No screenshot fallback exists.
- Approval and stop buttons reject obscured touches. Never approve through another overlay. Dismiss other overlays first. Stop cancels pending work and inference requests. An action already sent to Android may finish.
- The on-device worker serializes access. Memory estimates and thermal thresholds reduce risk but do not guarantee loading. Android may kill the process under memory pressure. Unfinished tasks are never resumed automatically.

## Reporting

Use the hosting repository's private vulnerability reporting feature once enabled, or contact the maintainer privately. Do not file public issues with secrets or exploitation details. Include only build information, device version, redacted steps and a reproduction using Flow Lab.
