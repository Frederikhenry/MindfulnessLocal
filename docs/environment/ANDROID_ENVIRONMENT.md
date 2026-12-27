# Android Environment

Repository: `<WORKSPACE_ROOT>`

## Host

- Windows: Microsoft Windows 11 Pro 64-bit, version 10.0.26200, build 26200.
- PowerShell: 5.1.26100.8894.
- Java: Temurin OpenJDK 17.0.19+10.
- Java path: `C:\Program Files\Eclipse Adoptium\jdk-17.0.19.10-hotspot\bin\java.exe`.
- `JAVA_HOME`: `C:\Program Files\Eclipse Adoptium\jdk-17.0.19.10-hotspot`.

## Android Tooling

- Android SDK: `<ANDROID_SDK>`.
- Installed platforms: `android-35`, `android-36`.
- Installed Build Tools: `34.0.0`, `35.0.0`, `36.0.0`.
- Android Studio: `AI-251.26094.121.2512.13840223`, data directory `AndroidStudio2025.1.2`.
- Global Gradle: not installed on PATH.
- Gradle wrapper: Gradle `8.13`, copied from an existing local wrapper and pinned in `gradle/wrapper/gradle-wrapper.properties`.
- ADB detected device during final validation: `<PRIMARY_DEVICE_SERIAL>`, model `<PRIMARY_ANDROID_DEVICE>`, Android `14`, SDK `34`.

## Selected Versions

- Android Gradle Plugin: `8.12.3`.
- Kotlin plugins: `2.0.21`.
- Kotlin stdlib runtime: `2.0.21`.
- kotlinx serialization JSON: `1.6.3`.
- Compose BOM: `2024.10.00`.
- Activity Compose: `1.10.1`.
- `compileSdk`: `36`.
- `targetSdk`: `36`.
- `minSdk`: `26`.
- Java language level: `17`.

## Version Decisions

- `compileSdk` and `targetSdk` use API 36 because platform `android-36` is installed locally.
- `minSdk 26` avoids adding core library desugaring for the current `java.time` contract.
- Kotlin `2.0.21` and AGP `8.12.3` were present in the local Gradle cache.
- `kotlinx-serialization-json 1.6.3` was selected instead of `1.8.1` because `1.8.1` lifted `kotlin-stdlib` to `2.1.20`, while the available Kotlin plugin was `2.0.21`.
- Compose is limited to the minimum required startup screen dependencies; no Material, navigation, Room, network, analytics, Firebase, Crashlytics, or advertising SDKs were added.

## Environment Variables

- Relevant variable found: `JAVA_HOME`.
- `ANDROID_HOME` and `ANDROID_SDK_ROOT` were not present in the captured environment.
- A local, ignored `local.properties` file points Gradle to the SDK path.

## Provisional Identity

- `projectName`: `MindfulnessLocal`.
- `applicationId`: `bo.com.fdx.mindfulnesslocal`.
- `namespace`: `bo.com.fdx.mindfulnesslocal`.

The `applicationId` is provisional and must be confirmed before public distribution.
