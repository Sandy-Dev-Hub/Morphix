# Morphix: Beyond the Notch

An open-source, adaptive, and extensible Dynamic Island alternative for Android built with Kotlin, Jetpack Compose, and Material 3.

## Preview

| Home | Studio | Activities |
| --- | --- | --- |
| ![Morphix Home](docs/screenshots/morphix-app-home.png) | ![Morphix Studio](docs/screenshots/morphix-app-studio.png) | ![Morphix Activities](docs/screenshots/morphix-app-activities.png) |

| Alerts | Settings | Dynamic Island |
| --- | --- | --- |
| ![Morphix Alerts](docs/screenshots/morphix-app-alerts.png) | ![Morphix Settings](docs/screenshots/morphix-app-settings.png) | ![Morphix Dynamic Island Showcase](docs/screenshots/morphix-island-showcase.jpg) |

## Privacy & Architecture Principles

- **No root, no hidden APIs, no Accessibility Service**
- **No internet permission, analytics, tracking, or ads**
- **No continuous background polling** (event-driven broadcasts and system callbacks only)
- **No bypassing OS overlay protections** (Android hides overlays on banking and sensitive system screens)
- **Feature-scoped permissions:** Each permission is requested only when its feature is enabled; `POST_NOTIFICATIONS` is optional and denying it does not block the island
- **F-Droid compatible:** Only open-source AndroidX / Kotlin dependencies

## Features

- **Adaptive Overlay & Cutout Engine** (`overlay`): `specialUse` foreground service (`MorphixOverlayService`), `WindowManager` (`TYPE_APPLICATION_OVERLAY`) with Compose (`OverlayLifecycleOwner`), `DisplayCutout` alignment (`CENTER`, `LEFT`, `RIGHT`, `NOTCH`, `NONE`), privacy indicator avoidance (`avoidPrivacyIndicator`), and live X/Y/width/height/corner-radius customization persisted in DataStore.
- **Spring Motion & Gestures** (`overlay`): Interruptible spring morphing, coordinated content fade/scale choreography, tap to open source app, long-press to expand/show actions, swipe down to expand / up to collapse / sideways to switch or dismiss, optional haptics, animation speed (`Slow`, `Normal`, `Fast`), and system reduced-motion support.
- **Live Activities & System Integrations** (`providers`):
  - **Music:** `MediaSessionManager` title, artist, album art, live progress, equalizer waveform, and Play/Pause/Next/Previous controls.
  - **Timer & Stopwatch:** Built-in countdown presets and stopwatch that stay accurate with the screen off.
  - **Notifications:** `NotificationListenerService` alerts with per-app filtering, tap-to-open, and dismiss.
  - **Live Notifications:** Ongoing calls (with Answer/Decline actions), navigation turn/distance updates, and download/task progress.
  - **System Alerts:** Charging/battery, ringer mode (sound/vibrate/silent), and wired/Bluetooth audio device alerts.
  - **SPIDEY Assistant (coming soon):** A voice assistant integration, still in development. See [Spidey](https://github.com/Sandy-Dev-Hub/Spidey).
- **Priority Engine & Two-Activity Switching** (`island`): Deterministic priority & conflict resolution ([PRIORITY_RULES.md](docs/PRIORITY_RULES.md)), with a secondary side bubble and sideways swipe switching.
- **Privacy Mode & Custom Themes** (`settings`, `ui.theme`): Optional Privacy Mode hiding notification sender/message text, plus **AMOLED**, **Obsidian**, and **Light Frost** themes with 6 surface-aware accent colours verified for WCAG 2.1 contrast.
- **Accessibility:** TalkBack labels, section headings, 48 dp touch targets, and font-scaling support.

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
├── island/         # IslandState, IslandStateManager, PriorityEngine, ActivityProviderRegistry
├── overlay/        # MorphixOverlayService, IslandOverlayController, MorphixIslandPill, CutoutPositioner, IslandMotion
├── permissions/    # OverlayPermissionHelper, NotificationAccessHelper, SourceAppLauncher
├── providers/      # Music, Timer/Stopwatch, Notifications, LiveNotifications, Battery, Ringer, AudioDevice, SPIDEY
├── settings/       # IslandSettings, IslandSettingsRepository (DataStore)
└── ui/             # OnboardingScreen, DashboardScreen, OverlayPermissionScreen, ui.theme
```

## Building from Source

### Prerequisites

- **JDK 17**
- **Android SDK** with Platform `android-35`
- **Android Studio** (Ladybug or newer) or command-line Gradle wrapper (`./gradlew`)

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
3. Run unit tests, lint, and build the debug APK:
   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```
4. Install the debug APK on a connected device:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
   Output APK path: `app/build/outputs/apk/debug/app-debug.apk`

## Documentation

- [Privacy Policy](PRIVACY.md)
- [Contributing Guide](CONTRIBUTING.md)
- [Changelog](CHANGELOG.md)
- [Compatibility Checklist](docs/COMPATIBILITY.md)
- [Priority Engine Rules](docs/PRIORITY_RULES.md)

## Known Limitations

- **System & Banking Screens:** On Android 12+, the OS sets `HIDE_OVERLAY_WINDOWS` on sensitive System Settings (such as Permission / App Info pages) and banking apps, temporarily hiding the overlay until you leave those screens. This is expected Android security behavior.
- **Sideloaded Notification Access (Android 13+):** Sideloaded APKs require *App info → ⋮ → Allow restricted settings* before Android allows enabling Notification Access.
- **Third-Party Live Activities:** Calls, navigation, and download progress rely on the source app posting a standard ongoing notification.
- **Untested Devices:** Physical device verification has been performed on Samsung Galaxy A14 5G (Android 15); other Android versions and OEM skins are listed as untested in [COMPATIBILITY.md](docs/COMPATIBILITY.md).

## License

Licensed under the [MIT License](LICENSE).
