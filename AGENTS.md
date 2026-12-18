# Working on DroidFlow

Read ARCHITECTURE.md, ROADMAP.md and PROGRESS.md first. Update PROGRESS.md with observed results and limitations after each session. Use Kotlin and Compose for the client, keep the core independent of Android and use Flow Lab for deterministic device tests.

Build with the Gradle wrapper. Run :core:test, :app:testDebugUnitTest, assembleDebug and lintDebug for relevant changes. Test the service with a dedicated, unlocked emulator or phone. Never automate permission grants. Separate JVM, simulated Android and physical-device evidence. Do not log private text, fabricate success, commit secrets, keys or model weights, or silently expand network or device scope. Extend the policy and adversarial tests before enabling new actions. Check licensing and maintenance before adding dependencies.
