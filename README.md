# Morphix: Beyond the Notch

An open-source, adaptive, and extensible Dynamic Island alternative for Android built with Kotlin, Jetpack Compose, and Material 3.

> **Current Status:** Phases 1 and 2 complete; Phase 3 (system integrations) in progress. Battery, timer, music, notifications, calls, navigation, progress, silent mode and headphone alerts are implemented.

## Privacy & Architecture Principles

- **No root, no hidden APIs, no Accessibility Service**
- **No internet permission, analytics, tracking, or ads**
- **No continuous background polling**
- **No bypassing OS overlay protections** (Android hides overlays on banking and sensitive system screens)
- **Feature-scoped permissions:** Overlay permission (`SYSTEM_ALERT_WINDOW`) is explained before requesting; `POST_NOTIFICATIONS` is optional and denying it does not block the island
- **F-Droid compatible:** Only open-source AndroidX / Kotlin dependencies

## What Is Built (Phase 1)

- **AMOLED Black Theme** (`ui.theme`): Pure `#000000` background with consistent typography, spacing, and shape tokens
- **State Machine** (`island`): `IslandStateManager` (`Hidden`, `Idle`, `Compact`, `Expanded`, `Transitioning`) and minimal `ActivityProvider` contract
- **Overlay Window & Service** (`overlay`): `specialUse` foreground service (`MorphixOverlayService`), Compose overlay window (`IslandOverlayController`) with `OverlayLifecycleOwner`, spring expand/collapse, and `AppOpsManager` runtime revocation handling
- **Cutout Detection** (`overlay.CutoutPositioner`): Classifies `CENTER`, `LEFT`, `RIGHT`, `NOTCH`, and `NONE` cutouts across densities and portrait/landscape orientations
- **Customization & Persistence** (`settings`): X/Y offset, width, height, corner radius, pill color, and animation preset (`Snappy`, `Balanced`, `Gentle`) saved in DataStore
- **Onboarding & Dashboard** (`ui`): Welcome flow with animated preview, privacy summary, safe Skip, live in-app preview matching the real island, and permission/feature status

## Tech Stack

- **Language:** Kotlin 2.0.21
- **UI:** Jetpack Compose + Material 3 (Compose BOM `2024.12.01`)
- **Persistence:** AndroidX DataStore Preferences `1.1.1`
- **Build:** Android Gradle Plugin `8.7.3`, Gradle `8.11.1`, Kotlin DSL
- **SDK:** `minSdk = 29` (Android 10), `compileSdk = 35`, `targetSdk = 36`

## Project Structure

```text
app/src/main/java/com/morphix/app/
├── MainActivity.kt
├── island/         # IslandState, IslandStateManager, IslandActivity, ActivityProvider
├── overlay/        # MorphixOverlayService, IslandOverlayController, CutoutPositioner, OverlayLifecycleOwner
├── permissions/    # OverlayPermissionHelper & lifecycle-aware state
├── settings/       # IslandSettings, AnimationPreset, IslandSettingsRepository (DataStore)
└── ui/             # OnboardingScreen, DashboardScreen, OverlayPermissionScreen, ui.theme
```

## Building from Source

### Prerequisites

- **JDK 17**
- **Android SDK** with Platform `android-35` (and Build Tools `35.0.0` / `36.0.0`)
- **Android Studio** (Ladybug or newer) or **Gradle 8.11.1**

### Setup & Build Commands

1. Clone the repository:
   ```bash
   git clone https://github.com/Sandy-Dev-Hub/Morphix.git
   cd Morphix
   ```
2. Ensure `local.properties` points to your Android SDK (Android Studio generates this automatically):
   ```properties
   sdk.dir=/path/to/Android/Sdk
   ```
3. Run unit tests and build the debug APK:
   ```bash
   gradle testDebugUnitTest assembleDebug
   ```
   Or open the project in Android Studio and run **Run 'app'**.
4. Install the debug APK on a connected device:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
   Output APK path: `app/build/outputs/apk/debug/app-debug.apk`

## Known Limitations

- **System & Banking Screens:** On Android 12+, the OS sets `HIDE_OVERLAY_WINDOWS` on sensitive System Settings (such as Permission / App Info pages) and banking apps, temporarily hiding the overlay until you leave those screens. This is expected Android security behavior.
- **Rapid-Tap Window Shrink Artifact:** After rapid continuous tapping on the island, the final shrink of the `WindowManager` window (`352 dp -> 126 dp`) can occasionally show a 1-frame horizontal shift due to `SurfaceFlinger` / `RenderThread` buffer synchronization.
- **Gradle Wrapper:** The `gradlew` wrapper scripts are not committed yet; build with Android Studio or a local Gradle `8.11.1` installation.
- **Hidden When Idle:** The island only appears when something is happening. Turn on **Show pill when idle** to keep it on screen.
- **Third-Party Activities:** Calls, navigation and progress depend on the app posting an ongoing notification.

## License

Licensed under the [MIT License](LICENSE).
