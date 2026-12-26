# Recurve Scorebook — Automated Build Guide

This project is a native **Kotlin + Jetpack Compose** Android application built from the attached HTML webapp (`public/assets/aistudio/Recurve_Scorebook__3__63949b01.html`), backed by **Firebase Authentication (Google Sign-In)** and **Cloud Firestore**.

## Prerequisites

- **JDK 17+** on `PATH`
- **Android SDK** with **API 37** installed and `ANDROID_SDK_ROOT` (or `ANDROID_HOME`) set
- **Gradle Wrapper** (`./gradlew` — pinned to Gradle `9.3.1` in `gradle/wrapper/gradle-wrapper.properties`)
- Existing Firebase config files (already provisioned in this workspace):
  - `app/google-services.json`
  - `app/src/main/res/values/firebase_applet_config.xml`
- For release builds: an upload keystore whose key alias is **`upload`** (matching `app/build.gradle.kts`)

> Do **not** commit upload keystores (`*.jks`) or signing passwords to Git.

## Quick Start

### Linux / macOS

```bash
chmod +x scripts/*.sh

# 1) Validate source HTML webapp & bundled Android assets only
./scripts/build-webapp-assets.sh

# 2) Build debug APK (and release APK if signing env vars are set)
./scripts/build-apks.sh

# Build debug APK only + run unit tests (and Firestore rules tests if emulator is running on 127.0.0.1:8085)
./scripts/build-apks.sh --debug --test

# Build signed release APK + Google Play App Bundle (.aab)
export KEYSTORE_PATH="$PWD/my-upload-key.jks"
export STORE_PASSWORD="<your-store-password>"
export KEY_PASSWORD="<your-key-password>"
./scripts/build-apks.sh --release --bundle
```

Optional flags:
- `--embed-in-assets` — also copies the staged HTML webapp to `app/src/main/assets/webapp/index.html` (off by default so the native APK stays small).
- `--clean` — runs `./gradlew clean` before building.

### Windows (PowerShell)

```powershell
# Debug APK only
.\scripts\build-apks.ps1 -Target debug

# Debug + unit tests
.\scripts\build-apks.ps1 -Target debug -RunTests

# Signed release APK + Play Store AAB
$env:KEYSTORE_PATH = "$PWD\my-upload-key.jks"
$env:STORE_PASSWORD = "<your-store-password>"
$env:KEY_PASSWORD = "<your-key-password>"
.\scripts\build-apks.ps1 -Target release -Bundle
```

## Creating a Release Upload Keystore

If you do not already have a release upload keystore:

```bash
keytool -genkeypair -v \
  -keystore my-upload-key.jks \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -alias upload
```

### Register Release Fingerprints for Google Sign-In

Google Sign-In via Credential Manager checks the APK signing certificate against Firebase. Print your release keystore's fingerprints:

```bash
keytool -list -v -keystore my-upload-key.jks -alias upload
```

Add both the **SHA-1** and **SHA-256** fingerprints to your Android app (`com.aistudio.recurvescorebook.mvwkpt`) in the Firebase Console, then download the updated `app/google-services.json` before building your production release APK.

## Output Artifacts

The build scripts stage outputs and checksums in `dist/`:

| Artifact | Source Path | Staged Path |
| --- | --- | --- |
| Staged Webapp HTML | `public/assets/aistudio/Recurve_Scorebook__3__63949b01.html` | `build/webapp-dist/index.html` |
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk` | `dist/RecurveScorebook-debug.apk` |
| Release APK | `app/build/outputs/apk/release/app-release.apk` | `dist/RecurveScorebook-release.apk` |
| Release AAB | `app/build/outputs/bundle/release/app-release.aab` | `dist/RecurveScorebook-release.aab` |
| Checksums | generated | `dist/SHA256SUMS.txt` |

## Testing & Firestore Security Rules

```bash
# Android JVM unit / Robolectric tests
./gradlew :app:testDebugUnitTest

# Firestore security rules tests (requires Firestore emulator on port 8085)
firebase emulators:start --only firestore --project demo-no-project
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

## CI Automation (GitHub Actions)

`.github/workflows/build-apk.yml` automatically validates assets, runs tests, and uploads the debug APK on every push/PR. Add these repository secrets to also produce signed release APK + AAB artifacts in CI:

- `RELEASE_KEYSTORE_BASE64` — base64-encoded `my-upload-key.jks`
- `STORE_PASSWORD` — keystore password
- `KEY_PASSWORD` — key password for alias `upload`

## Managing Secrets

If you later integrate third-party APIs requiring keys, configure them in the **Secrets panel in AI Studio** (never hardcode keys in source files or Gradle scripts).
