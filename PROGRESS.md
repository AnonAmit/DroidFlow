# Engineering log

## Public developer preview · v0.3.0

Prepared the Android release variants, a separate debug emulator kit, UI mockups, setup instructions for MuMu and USB devices, signing guidance and a release checklist. Gradle built all three release variants and both debug test targets. The host checks below remain the evidence for this preview. The next acceptance step is to run the device regression with Accessibility enabled manually.

The initial hosted build stopped in SDK setup because Android no longer distributes the legacy tools package. The workflows now request platform-tools and install the exact project SDK packages separately.

## 0.3.0 · One session across apps

This is a developer preview. See [the emulator test](docs/emulator.md) for exact installation steps, example commands and expected results. [Research notes](docs/research.md) describe how the documented Skydive interaction and the independent Stardive example informed this Android implementation.

### What changed

- **Session lifecycle.** Home and the floating assistant now start or reuse a session. An ordinary launch leaves the draggable ball available. Hands-free voice runs as an opt-in microphone foreground service, re-arms on final speech and suspends over protected system windows. The one-off practice demo still expires. Removed the app picker and its stored selection.
- **App switching.** A user can name multiple launchable apps or continue in the current one. The router checks up to five stages before launching anything. It checks package identity during execution and stops on unexpected switches. Only a verified integer from a supported calculation can be substituted into a subsequent user command. A new utterance interrupts the current task. Stop, lock and service destruction end the session.
- **Planning and evidence.** An active AI receives updated observations and recent action outcomes. An explicit terminal label can end the task as soon as it newly appears. A different label cannot satisfy that check. The arithmetic guard constrains proposed taps to keys for the user's expression, checks the display and rejects false completion. Fixed Device rules and simple navigation remain available offline. A sensitive operation still requires immediate review.
- **Models.** Added ten API-key presets, model list discovery, manual override, Chat Completions, Anthropic Messages and Gemini generateContent adapters. A local recommendation compares total and available memory, native support and disk with three pinned GGUF options. Download and use supports cancellation, resume, full size and SHA-256 checks and replacement after verification. Weights are separate from the build.

### Files and verification

- Core changes cover Agent.kt, Speech.kt, Protocol.kt, CoreTest.kt and ItineraryTest.kt.
- Android changes cover ControlService, FloatingPanel, HandsFreeSpeech, MainActivity, Home, Assistant, Screens, Store, Providers and new Catalog, LocalCatalog and ModelPicker files. Tests include AppTest, PanelTest, ModelTest and LabDeviceTest.
- Added the standalone calculator module, versioned all three Android packages and updated Gradle settings, release workflow, documentation and UI captures. No remote repository was required. The source archive contains the project and native build script without a model, API key or signing key.

| Check | Observed result |
| --- | --- |
| Build | Gradle 8.13 built the app, practice apps and instrumentation APK for testing. API 29 minimum and target SDK 36 for the client and practice apps. Android lint returned zero errors, 24 warnings in the client and no issues in either fixture. Warnings cover library updates, touch accessibility, platform guidance and localization. |
| Integrity | All four debug APKs passed signature verification with a matching test certificate, ZIP integrity and 16 KiB zip alignment checks. Both ARM64 and x86-64 native libraries expose the JNI bridge and use 16 KiB ELF segment alignment. |
| JVM agent tests | 26 passed. Includes app name resolution, protected destinations, prompt references, wrong final labels, cancellation, stale observations and arithmetic evidence. |
| Android 16 Robolectric | 10 passed. Covers UI setup, provider selection, request formats, catalog ranking, device memory and disk checks, resumable ranges, corrupt downloads and overlay behavior. Advancing the clock by 10 seconds left the session panel attached in both text and voice modes. The one-off panel dismissed. This is a simulated window, without a live microphone. |
| Model files | Confirmed the GGUF header for all three pinned files. Downloaded Qwen2.5 0.5B Q4_K_M in full on Linux. The 491,400,032-byte file matched SHA-256 74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db. |
| Linux model smoke test | Executed the Kotlin agent and project JNI bridge linked against a Linux llama.cpp build with the real 0.5B model and synthetic screen transitions. The agent verified Started and 25. The model returned the digit key again for multiplication. The independent arithmetic guard selected the correct operator. The result includes that safeguard. These two cases cannot establish general model quality or Android performance. |
| Cloud adapters | Fixture tests exercised provider requests, parsing and failure conditions. No paid or authenticated inference calls were performed. |

### Limitations and next milestone

There is no attached Android device, emulator binary, system image or KVM facility in this workspace. Real accessibility control, actual microphone continuity, app launch restrictions, model download and inference inside Android, and live provider calls still need verification. No claim of universal app support or full MVP acceptance. Accessibility depends on visible labeled controls. English labels work best. Speech pauses between recognition rounds. Protected windows, device policy, heat, low memory and provider limits can interrupt tasks. The recommendation is a capacity estimate instead of a benchmark. The smallest model often copies examples and may generate poor plans. Do not use this preview on sensitive screens.

Next, run the opt-in two-app regression on an isolated emulator, then test speech and local inference on ARM64. Check interruption and emergency Stop. Repeat a multi-step practice task with an authorized provider and compare latency and reliability against the local model.

## 0.2.0 · Floating assistant

This is a developer preview. Implementation and host checks are separate from real-device acceptance. No Android device appeared in adb and this environment has no KVM device. No usable GGUF or cloud credentials were provided. The microphone, accessibility window, calculator key presses, real third-party apps and provider inference remain unverified on Android. The project has not met all MVP criteria or established speed or feature parity with the linked iPhone demo.

### Implemented in this revision

- Added a per-session app picker and microphone choice. A draggable ball expands into a text editor and can be moved to either edge. During work it shows a short label, an animated dot sphere, a mode indicator and Stop. Tap the ball to pause or resume. When listening it shows a waveform. The interface uses the existing monochrome and red design.
- Added an optional microphone foreground service with an ongoing Stop notification. The Android 12+ on-device recognizer uses repeated short rounds, partial captions, final-command dispatch, interruption, local pause, resume and stop commands. Typing works without voice setup. The screen-off receiver ends the session.
- A user-named approved app can launch without the previous run dialog. A follow-up may address the current approved package. The model still gets only one app per task. Navigation, scrolling, certain explicitly requested controls and literal text entry into blank fields can run automatically. Sensitive, ambiguous or protected changes need a tap or stop. Remote consent is limited to the session's selected apps, endpoint and model.
- Added a local arithmetic path for calculators exposing compatible accessibility labels, plus local Home and Back requests with a screen-change check. The calculator must expose the computed result on the display. A keypad button alone cannot satisfy this check.
- Code changes span Assistant.kt, FloatingPanel.kt, HandsFreeSpeech.kt, ControlService.kt, Perception.kt, MainActivity.kt, Home.kt, Screens.kt and AndroidManifest.xml in app, plus Speech.kt, Protocol.kt and Agent.kt in core. Updated both module versions, Lab backup settings, AppTest, LabDeviceTest, PanelTest, SpeechTest, screenshots and project documentation.

### Reproduce and verify

Run the wrapper commands in README.md using JDK 21 and the documented SDK. Follow docs/testing.md to verify real device behavior. The packaged native binaries were built from the same pinned llama.cpp source as the previous preview. No model weights are bundled. The Motion preview plays sample view states rendered in the Robolectric panel test. It cannot control a device.

| Check | Observed result |
| --- | --- |
| Gradle and Android artifacts | DroidFlow 0.2.0, Flow Lab 0.2.0 and instrumentation APK assembled with the verified Gradle 8.13 wrapper, minimum API 29 and target API 36 |
| Core JVM | 20 passed including routing, policy, cancellation and display evidence. No failures or skips |
| Android 16 Robolectric | 4 passed including session scope, Stop, 144 capsule frames and Home, Assistant, Light, Models and Setup captures. No failures or skips |
| Lint | Zero errors. The client has 24 warnings including dependency versions, touch accessibility checks, Compose conventions, storage guidance and translation resources. Flow Lab has no reported issues. |
| APK integrity | Both app APKs passed signature, matching debug certificate, archive and 16 KiB zip alignment checks. Confirmed ARM64 and x86-64 JNI symbols and ELF alignment. DroidFlow 39,654,346 bytes and Flow Lab 2,474,535 bytes |

### Limitations and next milestone

The app does not use a wake word or identify who is speaking. Anyone nearby can trigger an action in voice mode. Repeated speech rounds can have gaps. Availability, energy use, notification behavior and background app launches vary with device configuration. An app changing its screen, hiding a control, presenting unlabeled icons or displaying protected fields can prevent automation. English labels and instructions are the best supported. App labels and activity names are not a reliable security boundary. Use an isolated test profile. AI requests require a compatible user-provided model or service. No screenshot vision, arbitrary cross-app plans or offline Whisper runtime are included.

The next milestone is the hardware gate for the Android foundation, including the opt-in floating session and emergency stop tests. Follow with a real provider task and an offline GGUF run on ARM64. Verify the calculator display, speech latency and follow-up behavior on real devices before making reliability claims.

## 0.1.0 · Earlier build record

- Inspected an empty workspace. No Android SDK, Gradle, attached Android device or KVM initially present.
- Reviewed service restrictions and selected the Android 36 toolchain. Created the architecture and acceptance gates.
- In progress — milestone 1 build, real accessibility actions, Flow Lab and safety tests.

## Foundation and agent implementation

- Created Gradle modules app, core and lab plus the native inference build. Bootstrapped the SDK, NDK, JDK 21 and Gradle in the build workspace. Verified Gradle distribution and wrapper checksums.
- Implemented Android accessibility traversal, package selection, manual actions, state checks, redaction, bounded step orchestration, approvals, pause and cancellation. Added a dedicated test target with a form, navigation, dynamic labels, a dialog and a scrollable list.
- Built Compose Home, Models, Flows, History, Settings and setup. Added a dark default, light, system and dynamic themes, a procedural sphere, voice input where Android supplies an offline recognizer, local history controls and workflow JSON import/export.
- Implemented an opt-in HTTPS chat-completions planner and a JNI CPU planner with single-model GGUF import, optional SHA-256 matching, per-token callbacks, cancellation and unloading. Screen data is never routed to a different planner automatically.
- Added CI build, analysis, instrumentation and signed draft release definitions. They have not run on GitHub. Reviewed architecture and platform constraints in docs/research.md.
- First host UI navigation test exposed a layout removal exception when leaving Home. Separated the entire page subtree with a Compose key. Added device-transfer exclusions and revalidation of the target label and bounds.

## Limits and next gates

No device appeared in adb devices and /dev/kvm is absent. No installation, service grant, real screen mutation, speech, Android Keystore, thermal or on-device model result is certified. No provider credentials or compatible model weights were supplied. No cloud request was sent. No measured mobile benchmark or success rate is claimed. Follow docs/testing.md on an isolated device before trusting any real run.

The next acceptance gate is milestone 1 on a device, starting with the opt-in form test and emergency stop. Follow with a real endpoint contract and offline GGUF task. Building the integrations alone does not pass milestones 2 or 3. The full MVP remains unverified.

The initial 0.1.0 preview restricts each run to one app, uses semantic node actions only and checks UI changes or exact labels. It has no coordinate gestures, advanced visual perception, OCR, screenshot capture, cross-app planning, cloud token streaming, automatic model downloads, provider discovery, whisper.cpp, spoken replies or always-available bubble. History stores summaries only. Model compatibility, small-screen layouts, OEM behavior and distribution compliance need more testing.

## Local validation record for 0.1.0

| Check | Observed result |
| --- | --- |
| Gradle compilation and debug packaging | DroidFlow 0.1.0 and Flow Lab 0.1.0 built, minimum API 29 and target API 36 |
| Android instrumentation | Test APK compiled and packaged, device execution pending |
| Core JVM suite | 16 passed, 0 failed, 0 skipped |
| Robolectric API 36 | 2 passed, 0 failed, 0 skipped. Dark and light Home, setup and Models screen captures reviewed. Navigation retest passed after the layout fix |
| NDK r28c and CMake 3.22.1 | llama.cpp v1.2.0 linked for arm64-v8a and x86_64. Both libraries are in the final debug package. Confirmed generate, cancel and unload JNI symbols and 16 KiB ELF segment alignment |
| Artifact checks | Both APKs passed apksigner verification, their debug certificates match and zipalign -c -P 16 4 passed. Both archives passed integrity checks |
| APK bytes | DroidFlow 39,854,658, Flow Lab 2,482,332 |

The Models capture uses a Linux-hosted test environment that cannot load the Android native libraries. The displayed unavailable state is expected in that environment. The APK has no bundled weights. Native compilation uses deprecated but available llama.cpp decode helpers. Migrate to llama_process when moving the pinned library forward. The Gradle packaging step reported that it left native libraries unchanged. The native script already invokes llvm-strip.

Android lint completed with zero errors. The client has 21 warnings and Flow Lab has one. Follow-up work includes dependency refreshes, Compose conventions, older Android backup metadata in the fixture, API-level warnings, string resources and storage guidance. Inspect the full local reports after running lintDebug.
