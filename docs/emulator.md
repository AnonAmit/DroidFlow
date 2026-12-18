# Test DroidFlow 0.3.0 on Android, MuMu or a phone

Use a fresh virtual device without personal accounts or messages. The debug builds share a test signing certificate. The agent uses Accessibility, which gives broad access to visible screen content. Never enable it on a device with sensitive data.

## Choose your test device

Download the [emulator kit](https://github.com/AnonAmit/DroidFlow/releases/download/v0.3.0/DroidFlow-0.3.0-emulator-kit.zip) and [checksums](https://github.com/AnonAmit/DroidFlow/releases/download/v0.3.0/SHA256SUMS.txt). [Verify the ZIP](https://github.com/AnonAmit/DroidFlow/blob/v0.3.0/docs/release.md#verify-a-download) before extracting it. The fourth APK is only needed for optional instrumentation. All four debug files in the ZIP share a test certificate. The separate release APKs use a different certificate. Keep the builds in different test profiles or devices. If Android reports a signature conflict, preserve the installed app and its data.

- **MuMu Player on Windows.** Start an existing Android 10+ instance without personal accounts. Check the instance settings or multi-instance manager for its ADB address. Use the included adb.exe or SDK platform-tools. If the instance is absent from `adb devices -l`, run `adb connect 127.0.0.1:PORT` with the displayed port. Never guess a port, scan the network or expose ADB externally. Run `adb devices -l` again. Keep emulator settings and account data private.
- **Android phone.** Use a test device or empty test profile. Connect with USB, manually enable USB debugging and accept the computer fingerprint if you trust it. Verify the target in `adb devices -l`. Disable debugging and revoke temporary debugging access when finished.
- **Android Studio.** Follow the AVD steps below. Native model support needs x86_64 or arm64-v8a. Use `adb -s SERIAL shell getprop ro.product.cpu.abilist` and `adb -s SERIAL shell getprop ro.build.version.sdk` to check compatibility. Choose API 29 or newer. Android 12+ alone does not guarantee offline speech recognition.

If more than one device is present, replace SERIAL with the exact target from the device list and use `adb -s SERIAL` instead of plain `adb` for every device command. Never install APKs on unrelated devices. On MuMu or a phone, start at step 2 below.

## Install

1. In Android Studio, open Device Manager, create a Pixel virtual device and start an Android 15 or 16 Google APIs image. Choose x86_64 for an Intel or AMD computer and arm64-v8a for Apple Silicon. Give the emulator at least 4 GB RAM and 6 GB free storage for a local model if your computer allows. The text-only Device rules test requires no model or API key.
2. Extract the emulator kit. Drag DroidFlow.apk, FlowCalculator.apk and FlowLab.apk onto the running emulator, one at a time. Alternatively, open a terminal in the extracted folder with Android SDK platform-tools on PATH and run the commands below. If multiple devices appear, select the disposable emulator with the adb -s option.
3. Launch DroidFlow. Open Floating assistant → Set up device control → Open Accessibility. Enable DroidFlow controls manually if you accept the disclosure. If the image or device policy blocks access, use a dedicated development image that permits it.
4. Return to Home → Floating assistant. For a first test, keep Device rules, switch Hands-free voice off and tap Start floating ball. No app selection is required. If the keyboard hides the field, drag the ball upward.

```sh
adb devices
adb install -r DroidFlow.apk
adb install -r FlowCalculator.apk
adb install -r FlowLab.apk
```

## Check the original bug

Tap the ball, enter each command and tap Run. The first two commands must be separate. Use the exact app names below.

1. **Open Flow Calculator**. Wait at least ten seconds. The text-only capsule shrinks to a ball at the edge. It should stay accessible.
2. **Multiply five by five**. The same calculator should show 25. No need to reopen DroidFlow.
3. **Open Flow Calculator and multiply six by seven then open Flow Lab and type the result into Name then tap Preview then verify Hello, 42**. Verify the app switch and the exact greeting. This test requires an English UI. The supplied calculator computes integers and exposes normal Android buttons. It contains no connection to the agent.
4. **Tap Delete**. Expect a review prompt. Use Stop to decline. The ball should disappear and the session should end. A spoken approval cannot authorize the step.

A generic AOSP image can lack Calculator, an on-device speech service or both. Flow Calculator is a separate app specifically for repeatable testing. It is optional if your device has another supported calculator.

## Try the AI planner

End the previous session. Open Models and choose one option.

- For cloud AI, tap a provider, enter its API key and choose Save and use. The app requests the model catalog and selects a text model. Browse models for an override. Model lists may be public, so a successful lookup alone does not validate the key, billing status or inference access. Check a real task. Only use a provider you trust and are authorized to use. Provider fees may apply.
- For local AI, use Download and use on a supported emulator. The recommendation depends on reported memory, free space and the native runtime. The largest fitting option is a heuristic. Keep Models open until the file passes its size, header and SHA-256 checks. If interrupted, return to Models and resume. A successful download does not guarantee good plans. Smaller models can struggle with multi-step instructions. To test offline use, disable networking after installation.

Check the active model, then start a fresh floating session and approve the cloud disclosure if applicable. Try **Open Flow Lab and press Start, then check that Started appears**. This wording requires the AI planner. Check the visible status. Test interruption on a longer task by tapping the ball to pause or resume, then Stop. Opening an app alone is handled locally.

## Try voice

Use Android 12+ with an installed on-device speech recognizer and an offline language pack. Enable host microphone input under the emulator’s extended controls if available. Enable Hands-free voice in Floating assistant and start the session while DroidFlow is visible. Grant microphone and notification access. Wait for the waveform. Say “Open Flow Calculator”, wait for the listening state, then say “multiply five by five”. Say “stop” to end. The mic should stay available across ordinary app switches, suspend over protected system windows and stop on lock. Anyone nearby can issue voice commands. Recognition uses short rounds and can have gaps. If the emulator lacks offline speech, use the typed test first and verify voice on a compatible Android phone.

## Optional device regression test

The fourth APK contains instrumentation only. Use a fresh test profile with Device rules active, both fixture apps installed, no open session and Accessibility manually enabled. This checks the real accessibility service without using a microphone or hosted model. It never grants a permission.

```sh
adb install -r DroidFlowTest.apk
adb shell am instrument -w -e crossApp yes -e class 'dev.droidflow.LabDeviceTest#persistentTwoAppSession' dev.droidflow.test/androidx.test.runner.AndroidJUnitRunner
```

The expected instrumentation result is one passing test. Disable DroidFlow controls in Accessibility after testing. Deleting the AVD removes its local app data. Revoke temporary API keys at the provider.
