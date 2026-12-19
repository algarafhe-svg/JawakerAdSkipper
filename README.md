# Jawaker Ad Skipper

Android/Kotlin app for capturing screen templates and detecting ad close/skip buttons with OpenCV, then tapping through an Accessibility Service.

## Build

The GitHub Actions workflow builds a debug APK with JDK 17 and Android SDK and publishes it as an artifact.

**Project source archive required:** upload the original `JawakerAdSkipper.zip` to the repository root. The archive should contain the `JawakerAdSkipper/` project folder with `gradlew`, `settings.gradle.kts`, and the `app/` directory.

After the archive is committed, open **Actions → Build Android APK**. When the run succeeds, download the `JawakerAdSkipper-debug-apk` artifact. The APK path inside the build is:

`app/build/outputs/apk/debug/app-debug.apk`

## Requirements

- JDK 17
- Android SDK platform 34
- Gradle wrapper (included in the source archive)
