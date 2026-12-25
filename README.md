# Safe Auto Clicker

A 100% offline, open-source, ad-free Android Auto Clicker built in Kotlin using standard Android `AccessibilityService` gestures (`minSdk 24` / Android 7.0+, `targetSdk 35` / Android 15).

## Privacy & Safety Guarantees
- **Zero Internet Permission** — cannot transmit data, show ads, or download payloads.
- **No Screen Reading (`canRetrieveWindowContent="false"`)** — cannot read screen text, OTPs, passwords, or banking/UPI apps.
- **Minimum Safe Interval Floor (`50 ms`)** — prevents locking up Android UI.
- **Three Emergency Stop Options** — floating Pause button, notification **Stop** button, and optional **Volume Down** hardware stop.

> **Responsible Use Warning:** Do **not** use auto-clickers on ride-hailing apps (Rapido, Uber, Ola) or any app/game whose Terms of Service forbid automation — doing so can result in temporary or permanent account suspension.

## Features
- **Single-Target Mode** — One draggable crosshair target with configurable click interval, hold duration, and stop condition.
- **Multi-Target Sequence Mode** — Add/remove numbered Tap points and Start → End Swipe gestures with dashed connector arrows.
- **Per-Step Editor** — Tap any marker while paused to configure exact delay, hold/swipe duration, X/Y coordinates, or delete the step.
- **Automatic Click-Through While Running** — Markers switch to `FLAG_NOT_TOUCHABLE` and dim during playback so injected gestures pass cleanly to the app underneath.
- **Hide / Show Targets** — Eye toggle button on the draggable floating bar.
- **Profiles (Save / Load / Copy JSON / Import JSON / Delete)** — Saved offline locally via `SharedPreferences`.
- **Global Defaults & Safety Settings** — Default interval, hold duration, swipe duration, marker size (40–72 dp), opacity (40%–100%), and Volume Down emergency stop toggle.
- **Permission Setup Checklist** — Live status badges for Overlay, Accessibility, Notifications (Android 13+), and Battery Optimization.

## Project Structure
```text
SafeAutoClicker/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradle/wrapper/gradle-wrapper.properties
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/safeautoclicker/app/
        │   ├── SafeClickerApp.kt
        │   ├── data/ConfigRepository.kt
        │   ├── model/ClickModels.kt
        │   ├── overlay/
        │   │   ├── OverlayDialogs.kt
        │   │   ├── OverlayManager.kt
        │   │   ├── SwipeConnectorView.kt
        │   │   └── TargetMarkerView.kt
        │   ├── service/AutoClickerService.kt
        │   ├── ui/
        │   │   ├── MainActivity.kt
        │   │   └── ProfileAdapter.kt
        │   └── util/PermissionUtils.kt
        └── res/
            ├── drawable/ (vector icons & backgrounds)
            ├── layout/ (activity_main.xml, item_profile.xml)
            ├── values/ & values-night/
            └── xml/accessibility_service_config.xml
```

## How to Build & Install the APK
1. Install **Android Studio** (comes with JDK 17, Gradle, and Android SDK): https://developer.android.com/studio
2. Open this folder (`SafeAutoClicker`) in Android Studio.
3. Let Gradle sync finish (it downloads Android SDK 35 + Gradle 8.9 automatically on first run).
4. Click **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
   - Output APK: `app/build/outputs/apk/debug/app-debug.apk`
5. Install on an Android phone via USB (with USB Debugging enabled) using `adb`:
   ```powershell
   adb install -r app\build\outputs\apk\debug\app-debug.apk
   ```
   Or copy `app-debug.apk` to the phone and install it directly.

## First-Time Android Setup
1. Open **Safe Auto Clicker**.
2. Tap **Display Over Other Apps** → toggle **Allow**.
3. Tap **Accessibility Service** → find **Safe Auto Clicker** → toggle **ON**.
   - *(On Android 13+, if Android says "Restricted setting" for a sideloaded APK: go to Settings → Apps → Safe Auto Clicker → tap the 3-dot menu top-right → **Allow restricted settings**, then re-enable Accessibility.)*
4. *(Recommended)* Enable **Notifications** (for the quick Stop button) and set **Battery Optimization** to Unrestricted.
5. Tap **Enable** on Single or Multi-Target Mode.
"# SafeAutoClicker" 
