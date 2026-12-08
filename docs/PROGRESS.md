# Morphix Progress

## Project Setup
- Package: `com.morphix.app`
- Module: single `:app` module (Kotlin, Jetpack Compose, Material 3, Kotlin DSL)
- SDK: `minSdk = 29`, `compileSdk = 35`, `targetSdk = 36`
- Target test device: Samsung `SM_A146B` (Galaxy A14 5G), Android 15 (API 35)

## Completed Steps
- **Step 0: Overlay prototype** (verified visible on Samsung SM_A146B; added Black/White pill toggle for dark mode)
  - Created Gradle Kotlin DSL project with `:app` module.
  - Implemented `OverlayPrototypeManager` using `WindowManager` (`TYPE_APPLICATION_OVERLAY`, `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` on API 30+ / `SHORT_EDGES` on API 29) to draw a 126x34dp pill at top-center (`y = 8dp`) and log taps (`MorphixStep0` tag + in-app counter).
  - Implemented `MainActivity` with overlay permission check/request, Show Pill, Remove Pill, Black/White toggle, and live tap counter.
- **Step 1.1: Packages & AMOLED black theme**
  - Organized packages: `ui`, `overlay`, `island`, `settings`, `permissions` under `com.morphix.app`.
  - Created AMOLED black Material 3 theme (`MorphixColors`, `MorphixTypography`, `MorphixShapes`, `MorphixSpacing`, `MorphixTheme`) and wired `MainActivity` + `Step0Screen` to it.
- **Step 1.2: StateFlow state manager & minimal `ActivityProvider` interface**
  - Added `IslandActivity` + `ActivityCategory` (music, battery, notification, bluetooth, timer, navigation, assistant, extension) and minimal `ActivityProvider` interface (no implementations yet).
  - Implemented `IslandState` (`Hidden`, `Idle`, `Compact`, `Expanded`, `Transitioning`) and `IslandStateManager` with `StateFlow<IslandState>` and validated transition rules.
  - Added `IslandStateManagerTest` covering allowed and blocked transitions.

## Decisions
- Package name set to `com.morphix.app` for the new project.
- Using `compileSdk = 35` (installed on build machine; `android-37.0` is present as a preview/new dir name not matched by AGP 8.7.3) with `targetSdk = 36` and `minSdk = 29`.

## Open Problems / Gates
- **Step 0 Gate**: Waiting for user to test the black pill on their Samsung phone (home screen, inside another app, landscape) and report whether taps inside the status bar area arrive.
