# Verification guide

Run only on an isolated test device. Use fake names. Ensure the emergency Stop control is reachable before testing.

Start with the [two-app emulator guide](emulator.md).

## Host

Run the wrapper tasks in README. JVM tests exercise policy, the typed schema, command parsing and model-independent execution. Robolectric runs Compose using native graphics with Android 16 framework classes. Tests write PNGs under app/build/screens. This does not prove system accessibility, on-device rendering or native inference. Run ./gradlew :app:connectedDebugAndroidTest on an isolated connected device for instrumentation.

## On Android

1. Install both signed APKs. Leave accessibility off, enter a command and check setup opens. Grant access manually after disclosure, return and verify the connected message.
2. Run the README examples in order. Verify actual labels, paused state, number of actions and the history outcome. Try `Tap Next page then verify Second page` and `Tap Dialog then tap Continue then verify Dialog closed`. Try an unexpected dialog during execution and confirm stale targets are rejected.
3. Use `Tap Delete` in Flow Lab. Decline and confirm the status is unchanged. Retry, approve once and check “Practice deletion confirmed”. While approval is pending, change the Lab state yourself and verify no stale action executes.
4. Start `Scroll then Scroll then Scroll`, pause and resume. Stop during inference and during approval. Confirm that no more steps occur. Switch apps or lock the device before dispatch. Disable the service mid-run and verify it requires a fresh run.
5. For a calculator exposing labeled controls, test `Tap 2 then tap Plus then tap 3 then tap Equals then verify 5`. Match actual labels. Routine keypad taps can run during a session. Verify a browser's search field using only harmless sample text. Settings and protected applications are deliberately excluded. A battery-settings navigation scenario remains deferred.
6. Configure a trusted chat endpoint and use a non-sensitive goal like “Tap Start. Finish when Started is visible.” Review its disclosure. Verify the request shape on a server you operate. Check bad key, TLS failure, timeout, invalid JSON and denial of consent. Do not include any real credential in test evidence.
7. Import a trusted GGUF, verify the checksum, switch to Local GGUF and enable airplane mode. Use the same goal. Verify inference, result, cancellation and no provider traffic. Test a wrong checksum, incompatible model and low free memory. Test the microphone on a supported offline system.

## Benchmark protocol

Record build hash, device, SDK, charge, thermal status, model, quantization, threads, context and input size. Separate a cold run from ten warm runs. Track median and p95 latency plus verified successes divided by attempts. History provides elapsed milliseconds. The core records action and verification latency. Models shows aggregate generated tokens per second including prompt setup. For first-token and tree latency use a local profiler around first Sink.receive and Perception.collect. Do not log text.

Use Android Studio Profiler or `adb shell dumpsys meminfo dev.droidflow` for memory. Compare idle baseline against the same battery test window using batterystats and thermalservice. Compare APK byte counts and inspect ABI contents with unzip. Record actual measurements only.

## Opt-in instrumented form test

On a dedicated test device, install both debug APKs and manually enable DroidFlow controls. Run the following to authorize a single test in the matching Flow Lab. It launches the practice app, taps Start, enters Ada, previews it and checks for the expected greeting. Do not run in a personal profile.

```sh
./gradlew :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e flowLab yes -e class dev.droidflow.LabDeviceTest dev.droidflow.test/androidx.test.runner.AndroidJUnitRunner
```

A normal test run without the flowLab argument skips this test. No test grants Accessibility access.

## Floating and voice acceptance

Use a fresh test profile in Device rules mode. The opt-in Lab instrumentation class now includes a second test. It starts a text-only session, routes an app command, waits for “Started”, requests a practice deletion and ends the session without approving it.

- Install Flow Lab and Flow Calculator. With voice off, type via the floating ball. Move it across both edges and rotate the device. Check that the editor closes and that the target gets focus. Verify unambiguous launcher names work, protected apps are refused and the ball stays visible across normal app switches.
- Check denied microphone and notification access. Enable both while the app is visible with an offline speech pack installed. Check the persistent notification, waveform and short captions. Say “Open Calculator and multiply five times five”. Confirm the result appears on the calculator display. Try an inaccessible keypad and check failure.
- Say “Open Flow Lab and tap Start then verify Started”. Say “Tap Delete”. Say “yes” during the gate and verify nothing happens. Say “stop”. Verify the overlay and microphone indicator disappear and no pending action runs.
- Repeat with a slow model. Check interruption by a new final utterance, pause and resume, notification Stop, screen-off and process death. Check that a changed model or endpoint requires new disclosure. Run speech-only tests offline. Never record real speech, secrets or personal content in shared reports.
