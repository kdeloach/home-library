# Agent instructions

## Git workflow
- Work directly on `main`. Do not create branches or pull requests.
- Commit and push to `main` (`git push origin main`); CI runs on every push to `main`.
- Commit identity: author `Kevin DeLoach <43062+kdeloach@users.noreply.github.com>`, committer `Claude <noreply@anthropic.com>` (so the session's commit signature verifies on GitHub).

## Build and verification
- CI (`.github/workflows/ci.yml`) runs `./gradlew assembleDebug testDebugUnitTest` and uploads the debug APK (3-day retention).
- Cloud sessions may be unable to reach Google's Maven/SDK hosts, so local builds can fail; push and check the CI run instead.
- Kotlin compiler warnings are errors (`allWarningsAsErrors`); fix warnings rather than suppressing them.
- Debug builds are signed with the committed `app/debug.keystore` (password `android`) so new builds install over old ones. Do not replace it, or installed copies must be uninstalled first. Never use it for release builds.

## Project conventions
- Kotlin + Jetpack Compose + Material 3; dependency versions live in `gradle/libs.versions.toml`.
- Package: `com.kdeloach.homelibrary`.
