# DroidFlow releases

Download Android packages from [AnonAmit/DroidFlow on GitHub](https://github.com/AnonAmit/DroidFlow/releases). The v0.3.0 release is a developer preview. It has no Google Play distribution.

| File | Purpose |
| --- | --- |
| DroidFlow-0.3.0.apk | Standalone, signed release build. Includes the native runtime for ARM64 and x86-64. |
| FlowCalculator-0.3.0.apk | Optional standalone integer calculator for testing |
| FlowLab-0.3.0.apk | Optional practice app for forms, scrolling and confirmation prompts |
| DroidFlow-0.3.0-emulator-kit.zip | Debug builds of all three apps, the optional test APK and a walkthrough. Use for the automated device regression. |
| SHA256SUMS.txt | SHA-256 hashes of the three standalone APKs and the ZIP |

The standalone packages use the same dedicated preview certificate. The debug packages in the ZIP use a separate test certificate. Use one set per device. If Android rejects an update because the installed certificate differs, do not clear data or uninstall anything automatically. Use a clean virtual device. Android requires the same signing identity for normal in-place upgrades. A future production release may require a fresh installation.

## Verify a download

Download SHA256SUMS.txt with the desired file. Compare the entire hash before installing. For example, on Windows with PowerShell, run the following in the downloads directory.

```powershell
Get-FileHash .\DroidFlow-0.3.0.apk -Algorithm SHA256
Get-Content .\SHA256SUMS.txt
```

Linux users can run `sha256sum --ignore-missing -c SHA256SUMS.txt`. On macOS, use `shasum -a 256 DroidFlow-0.3.0.apk`. To check the signing identity, run the Android SDK Build Tools command below.

```sh
apksigner verify --verbose --print-certs DroidFlow-0.3.0.apk
```

The v0.3.0 standalone APK signing certificate has this SHA-256 fingerprint, with punctuation omitted.

```text
ab200e0ce23b127e297413037a1ad92b92b2e34955a055a0f85ba8bc62cc80d6
```

## Maintainer checklist

1. Keep the signing keystore and credentials outside the project. Back up the keystore securely under the owner's control. Preserve the appropriate key for upgrades. The preview certificate is distinct from a production signing identity.
2. Bump versionName and versionCode together in app, lab and calculator. Review licenses, data flows, the changelog, open issues and any Android policy changes.
3. Run the [build and tests](../README.md#build-from-source), then run `./gradlew assembleRelease` with native libraries present. Exercise the [device checks](testing.md) on a disposable phone or emulator. Record incomplete checks and use a prerelease while material acceptance tests are pending.
4. Sign each unsigned APK with Android Build Tools. Verify matching certificates, `zipalign -c -P 16 4`, native ABIs and installability. Never publish a private key or include model weights. Publish SHA-256 checksums of exactly the distributed binaries.
5. Publish an annotated version tag pointing to the source commit. Verify the downloaded assets, title, author and checksums before announcing the release.

### Optional GitHub Actions signing

For subsequent releases, protect the release environment with reviewers and configure KEYSTORE_BASE64, STORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD in GitHub environment secrets. Dispatch the Signed APKs workflow on a reviewed version tag with `gh workflow run release.yml --ref vX.Y.Z`. The job prepares a draft. Review and name its assets, add any test kit, refresh checksums and check the release text before publishing. A normal push does not run signing.

Review Google Play's AccessibilityService restrictions before considering store distribution. Evaluate F-Droid separately, including pinned dependencies, offline source availability and reproducibility.
