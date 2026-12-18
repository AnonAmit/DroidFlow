<p align="center">
  <img src="docs/screens/DroidFlow.png" width="100%" alt="DroidFlow, a local-first Android AI agent with a floating voice assistant">
</p>

# DroidFlow · Android AI agent

**DroidFlow is an open-source Android assistant that takes voice or text commands and performs tasks across supported apps.** Start a session, ask it to open Calculator, then give a follow-up command from the same floating control. Run a local GGUF model with llama.cpp, connect a cloud provider or try the built-in commands without an API key.

[**Download APK**](https://github.com/AnonAmit/DroidFlow/releases/download/v0.3.0/DroidFlow-0.3.0.apk) &nbsp; · &nbsp; [**Emulator kit**](https://github.com/AnonAmit/DroidFlow/releases/download/v0.3.0/DroidFlow-0.3.0-emulator-kit.zip) &nbsp; · &nbsp; [Release notes](https://github.com/AnonAmit/DroidFlow/releases/tag/v0.3.0) &nbsp; · &nbsp; [Setup guide](docs/emulator.md) &nbsp; · &nbsp; [Privacy](PRIVACY.md)

[![Android 10 or later](https://img.shields.io/badge/Android-10%2B-262626?logo=android&logoColor=white)](docs/emulator.md)
[![Kotlin and Jetpack Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-262626?logo=kotlin&logoColor=white)](ARCHITECTURE.md)
[![Developer preview](https://img.shields.io/badge/preview-0.3.0-c63531)](CHANGELOG.md)
[![License Apache 2.0](https://img.shields.io/badge/license-Apache%202.0-262626)](LICENSE)

> [!IMPORTANT]
> **Developer preview.** Android Accessibility can read screen content and act on your behalf. Start with a disposable test profile. Keep accounts, credentials, payments and private messages out of the session. Live device testing is still in progress. [See what has been tested](PROGRESS.md).

## Try a task across two apps

The [emulator kit](https://github.com/AnonAmit/DroidFlow/releases/download/v0.3.0/DroidFlow-0.3.0-emulator-kit.zip) includes DroidFlow, a standalone calculator and Flow Lab, a practice app. You can run this example offline without a model.

1. Install `DroidFlow.apk`, `FlowCalculator.apk` and `FlowLab.apk` from the kit on a fresh Android 10+ test device.
2. Open **Floating assistant → Set up device control → Open Accessibility**. Read the disclosure and manually enable **DroidFlow controls** if you accept it.
3. Return to **Floating assistant**. Choose **Device rules**, turn voice off and tap **Start floating ball**.
4. Tap the ball to enter each command below. Wait ten seconds between the first and second commands.

| Command | What to check |
| --- | --- |
| Open Flow Calculator | The calculator opens and the ball remains available. |
| Multiply five by five | The calculator display shows **25**. |
| Open Flow Lab and type the result into Name then tap Preview then verify Hello, 25 | Flow Lab shows **Hello, 25**. |
| Tap Delete | A review prompt appears. Choose **Stop** to end the session without approving. |

For voice, use Android 12+ with an on-device speech recognizer and an offline language pack. Enable **Hands-free voice** while DroidFlow is visible. Anyone nearby can give commands. Say “stop” or use the notification to end the session. Disable Accessibility access when you finish testing.

[Android Studio, MuMu and phone instructions](docs/emulator.md) · [Check the download signature](docs/release.md#verify-a-download)

## The floating assistant

![DroidFlow interface mockups showing the dark home screen, floating assistant setup and light home screen](docs/screens/Gallery.png)

<img src="docs/screens/Overlay.webp" width="340" alt="Animated DroidFlow overlay showing speech, calculator actions, verification and Stop">

*These mockups use rendered Android views. The overlay animation illustrates the available states. It is not a recording of a live device test.*

- **Keep a session open.** Drag the ball to either edge, tap to type, pause during a task or interrupt with a new command. The one-off practice demo dismisses its panel when it finishes.
- **Name the apps you need.** Chain up to five stages using “then open”. Only an explicitly named app can be launched. A follow-up can continue on the supported foreground screen.
- **Check results.** The planner receives fresh control labels after each action. The agent checks the active window again before acting. A verified integer from a calculation can be carried into the next app.
- **Stay in control.** Sensitive actions require review or stop. Screen lock ends the session. A model cannot approve a permission, invent a destination or run shell commands.

## Choose how to run a task

| Mode | Setup | Data flow |
| --- | --- | --- |
| Device rules | Ready on first launch | Local commands for opening apps, tapping, typing, scrolling, arithmetic and exact label checks |
| On-device AI | **Models → Download and use** or import a trusted chat GGUF | CPU inference with llama.cpp on ARM64 and x86-64. Works offline after installation |
| Cloud AI | Choose a provider, enter its key and tap **Save and use** | After consent, the provider receives the task, redacted labels and recent action results. Charges may apply |

**Local models.** DroidFlow considers total RAM, available memory, free storage and native library support. It recommends the largest fitting Q4_K_M model from Qwen3 4B Instruct 2507, Qwen2.5 1.5B Instruct and Qwen2.5 0.5B Instruct. Keep Models open while downloading. Interrupted downloads can resume. Size, GGUF header and SHA-256 are checked before activation. No weights are bundled. Smaller models can make mistakes. [Model sources](docs/research.md#local-model-selection)

**Provider presets.** OpenAI, Anthropic, Google Gemini, DeepSeek, xAI, Mistral, OpenRouter, Groq, Together AI and Hugging Face. Browse available model IDs or set a custom HTTPS OpenAI-compatible endpoint. Keys are encrypted with Android Keystore. Model listing alone cannot confirm inference access.

**Try the AI planner.** Start a new session after selecting a model and ask “Open Flow Lab and press Start, then check that Started appears.” App launches and simple navigation remain local. Custom-drawn controls, protected screens, missing accessibility labels and device policy can prevent an action. English commands and labels work best.

## Build from source

Use JDK 21, Android SDK 36, Build Tools 35.0.0 and the checked-in Gradle 8.13 wrapper. Set `ANDROID_HOME` to the SDK directory.

```sh
git clone https://github.com/AnonAmit/DroidFlow.git
cd DroidFlow
sdkmanager "platforms;android-36" "build-tools;35.0.0" "platform-tools"
./gradlew :core:test :app:testDebugUnitTest assembleDebug :app:assembleDebugAndroidTest lintDebug
```

On Windows, use `gradlew.bat`. This builds the commands and provider adapters. For **local AI**, add the native runtime on Linux before assembling the APKs.

```sh
sdkmanager "ndk;28.2.13676358" "cmake;3.22.1"
bash inference/build.sh
./gradlew assembleDebug
```

The native script verifies the pinned llama.cpp archive and compiles both 64-bit targets. Android Studio can open the repository root. The [device checklist](docs/testing.md) covers instrumentation and the opt-in cross-app test. Use a separate profile for locally built APKs if their signatures differ from the release.

## Project

| Resource | Contents |
| --- | --- |
| [Architecture](ARCHITECTURE.md) · [Research](docs/research.md) | Kotlin agent loop, accessibility service, routing and native inference |
| [Security](SECURITY.md) · [Privacy](PRIVACY.md) | Permissions, safety checks, stored data and reporting |
| [Changelog](CHANGELOG.md) · [Roadmap](ROADMAP.md) · [Test report](PROGRESS.md) | Shipped changes, open verification work and device limitations |
| [Contributing](CONTRIBUTING.md) · [Issues](https://github.com/AnonAmit/DroidFlow/issues) | Build instructions, test expectations and bug reports |

Created and maintained by [**AnonAmit**](https://github.com/AnonAmit). Licensed under [Apache 2.0](LICENSE). [Third-party notices](NOTICE.md).
