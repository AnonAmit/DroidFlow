# DroidFlow architecture

DroidFlow runs on Android 10 or later. The application owns a single, foreground, user-started session. There is no companion server. No task restarts at boot. Android binds the service only after the user enables it.

## Trust boundaries

- The Compose app owns user intent, model selection and consent. The router resolves the user's app names locally and binds each stage to one package. The planner cannot grant new scope. Launch uses a resolved launcher intent, never a URI from a model.
- The Kotlin core owns immutable observations, typed steps, bounded orchestration, validation and evidence. It has no Android dependency. Planners can propose one action at a time. An observation is untrusted data, including any instructions it contains.
- Android control owns node handles. Read the active application window only while a task is running, filter hidden and sensitive nodes, cap traversal, map actionable nodes to short references and discard handles promptly. Recheck the package, lock state, window and content immediately before dispatch. Stop on security boundaries. Observe changes after a dispatch. Android accepting an action alone is insufficient evidence.
- The user sees a live control surface across the target app. Pausing suspends dispatch and observation. In-flight model work may return, then the service checks the screen again before acting. Cancellation revokes authority for subsequent actions. A dispatched Android action cannot be undone. Human approval is single-use and bound to a specific proposed operation and observation. Outside a session the only unattended target for changes is signed Flow Lab. A user-started floating session authorizes routine actions in supported apps. Fail closed on uncertain or prohibited operations.
- Private device storage contains settings and minimal run summaries. Do not record raw trees, prompts, keys, typed values or model internals in logs. Only explicitly saved workflows may retain commands. Credentials use Android Keystore. Disable Android backup.
- Offline command parsing is deterministic. AI is a separate opt-in planner. Local GGUF inference uses CPU via JNI. Remote inference uses a user-configured HTTPS endpoint, explicit session consent and minimized observations. No automatic fallback. Keep model files outside version control and APKs.

## Module map

| Area | Responsibility |
| --- | --- |
| core | Domain model, policy, planner protocol, offline commands, session loop and JVM tests |
| app | Compose screens, application-owned dependencies, service, controls, device adapters, persistence, providers |
| lab | Independent Android target with deterministic native views, forms, navigation, scrolling and dialogs |
| calculator | Standalone calculator fixture with labeled integer keys and a display |
| inference | Versioned native build and narrow JNI interface for local models |

Start small with constructor injection. New perception, voice and model adapters must preserve the same safety boundary. OCR and vision need separate capture consent and sensitive-window exclusion. No screenshots are required for accessibility actions. No unrestricted shell, arbitrary intents, root or background polling.

## Floating sessions

The user starts a session bound to the planner and provider identity. The router preflights up to five explicit stages from the command. It can continue on a supported foreground app. It never uses model output or screen labels to add an app. Launcher discovery stays local. Commands like Home and Back require a checked foreground screen. A new final command cancels and joins the previous task before proceeding.

Each stage launches or checks the foreground package, observes fresh controls and chooses the current planner. The agent allows up to 24 loop iterations and three minutes per floating stage. A new stage starts only after the previous one reports completion. AI planners receive the current objective, up to 26 redacted labels and recent verification metadata. A requested terminal label must actually appear. For supported integer arithmetic the user supplies the expression. The model proposes taps and the local checker constrains the next key and verifies the display. Only a verified integer can replace “the result” in a subsequent user command. No screen string becomes executable input.

ControlService attaches a TYPE_ACCESSIBILITY_OVERLAY. It remains non-focusable except while entering text. The editor relinquishes focus before observation. The capsule is movable, reports the active mode and exposes emergency Stop. The display sleeps between updates except for animated states. Screen-off, service destruction and explicit Stop end the session. Interruptions cancel active tasks. A temporary protected system window hides the ball and suspends recognition. Returning to an eligible window restores the session. The one-off practice demo alone expires its panel.

HandsFreeSpeech is a non-exported microphone foreground service started from a visible activity. It requires on-device speech support and a visible notification. Recognition runs in short rounds with bounded retries for transient errors. Partial transcripts update captions. Only Stop executes on partial speech. Final utterances cannot authorize a pending confirmation. The voice service never restarts automatically after process death.

## Interaction design

Use grayscale surfaces, a programmable dot matrix, clear text labels, round controls and a limited signal red. Support dark and light themes and large touch targets. Avoid showing chain-of-thought. Display observable outcomes and distinguish unverified operations from success.

## Platform constraints

Android package visibility limits discovery. A custom-drawn view may expose no usable nodes. Device policy, Play restrictions, OEM behavior, restricted settings, background activity limits and secure windows can prevent operation. iOS does not expose equivalent general control. See docs/research.md for sources and distribution constraints.
