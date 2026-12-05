# Home Library

An Android app to showcase and manage a home theater media collection, with plans to grow into other kinds of media and general home inventory.

## Status

Barebones scaffold: a single Jetpack Compose screen. No features yet.

## Stack

- Kotlin, Jetpack Compose, Material 3
- Android Gradle Plugin 9.5, Gradle Kotlin DSL with a version catalog (`gradle/libs.versions.toml`)
- minSdk 26, targetSdk 37, compileSdk 37.2

## Build

CI (GitHub Actions) builds the debug APK and runs unit tests on every push to `main` and on pull requests. Debug APKs are kept as workflow artifacts for 3 days.

Requires JDK 17+ and the Android SDK (API 37.2). Open the project in Android Studio, or:

```sh
./gradlew assembleDebug
```

## License

[MIT](LICENSE)
