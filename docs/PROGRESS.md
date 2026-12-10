# Morphix Progress

## Project Setup
- Package: `com.morphix.app`
- Module: single `:app` module (Kotlin, Jetpack Compose, Material 3, Kotlin DSL)
- SDK: `minSdk = 29`, `compileSdk = 35`, `targetSdk = 36`
- Target test device: Samsung `SM_A146B` (Galaxy A14 5G), Android 15 (API 35)

## Completed Steps
- **Step 0: Overlay prototype** (verified visible and tappable — 8 logged taps on Samsung SM_A146B, Android 15)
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
- **Step 1.3: Overlay permission screen**
  - Added `OverlayPermissionHelper` and `rememberOverlayPermissionState()` (refreshes on `ON_RESUME`).
  - Added `OverlayPermissionScreen` with clear privacy/purpose explanation, live Granted/Not granted status, Settings link, and Continue/Manage actions.
  - Wired `MainActivity` and `Step0Screen` to navigate cleanly to `OverlayPermissionScreen`.
- **Step 1.4: `specialUse` foreground service**
  - Declared `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, and `MorphixOverlayService` (`foregroundServiceType="specialUse"` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`) in `AndroidManifest.xml`.
  - Implemented `MorphixOverlayService` with low-importance notification channel, ongoing notification + Stop action, idempotent start (no duplicate island), and clean stop/destroy removal.
  - Updated `Step0Screen` to start/stop the service from the visible app and explain/request `POST_NOTIFICATIONS` on Android 13+ without ever blocking the island if denied.
- **Step 1.5: Compose island in overlay window**
  - Added `OverlayLifecycleOwner` implementing `LifecycleOwner`, `SavedStateRegistryOwner`, and `ViewModelStoreOwner`.
  - Replaced `OverlayPrototypeManager` with `IslandOverlayController` using `ComposeView` sized strictly to the island (`126x34dp`) so surrounding touches pass through to underlying apps.
  - Wired `MorphixOverlayService` and `Step0Screen` to `IslandOverlayController` and `IslandStateManager`.
- **Step 1.6: Tap to expand and collapse with spring animation**
  - Updated `IslandOverlayController` to toggle `Compact <-> Expanded` on tap using Compose `spring(DampingRatioMediumBouncy, StiffnessMediumLow)` for width, height, and corner radius.
  - Enlarges the `WindowManager` window before expanding (with overshoot margin `352x168dp`) and shrinks it back to `126x34dp` only after the collapse animation settles (`windowAnimations = 0`).
  - Added `IslandOverlayToggleTest` verifying 20 rapid toggles remain consistent.
  - Verified on Samsung `SM_A146B` (Android 15): smooth expand/collapse and 20 rapid taps without crash; minor 1-frame horizontal shift can occasionally appear on final window shrink due to `WindowManager` `updateViewLayout` buffer sync.
- **Step 1.7: `DisplayCutout` detection & orientation handling**
  - Added `CutoutPositioner` classifying `CENTER`, `LEFT`, `RIGHT`, `NOTCH`, and `NONE` cutouts, handling display density, landscape side-cutout ignoring, and expanded-window edge clamping.
  - Wired `IslandOverlayController` to read `DisplayCutout` (`WindowMetrics` on API 30+, `defaultDisplay.cutout` on API 29) and refresh coordinates on `ComponentCallbacks.onConfigurationChanged`.
  - Added `CutoutPositionerTest` covering all 5 cutout types, density scaling, and landscape orientation.
- **Step 1.8: Live customization & DataStore persistence**
  - Added `androidx.datastore:datastore-preferences:1.1.1`.
  - Created `IslandSettings` (X/Y offset, width, height, corner radius, pill color, clamping, and `DEFAULT`) and `IslandSettingsRepository` backed by DataStore.
  - Wired `IslandOverlayController`, `MorphixOverlayService`, and `Step0Screen` sliders + Reset button so changes apply live and persist across restarts; added `withFrameNanos` + 32 ms settle guard before window shrink.
  - Added `IslandSettingsTest`.
- **Step 1.9: Dashboard**
  - Added `AnimationPreset` (`SNAPPY`, `BALANCED`, `GENTLE`) to `IslandSettings` / `IslandSettingsRepository` and wired it to `IslandOverlayController.springSpecFor()`.
  - Extracted shared `MorphixIslandPill` composable so the Dashboard's **Live Preview** matches the real overlay island and spring physics.
  - Replaced `Step0Screen` with `DashboardScreen`: branding, interactive live preview, enable switch, permission status, customization & camera alignment, animation settings, feature status (`"Coming later"` labels), Settings/diagnostics, and About.
- **Step 1.10: Onboarding**
  - Persisted `hasCompletedOnboarding` in `IslandSettingsRepository` (preserved on geometry reset; added Replay Onboarding option in Dashboard).
  - Built `OnboardingScreen` with welcome header, auto-animating/interactive `MorphixIslandPill` preview, privacy explanation, live overlay permission setup, **Continue & Start Island**, and safe **Skip for now**.
  - Wired `MainActivity` to show `OnboardingScreen` on fresh install until completed/skipped.
- **Step 1.11: Permission revocation, rotation, process death, and cleanup**
  - Added `AppOpsManager.OnOpChangedListener` for `OPSTR_SYSTEM_ALERT_WINDOW` in `MorphixOverlayService` so revoking overlay permission stops the overlay and service immediately.
  - Persisted `isIslandEnabled` in `IslandSettingsRepository` so `START_STICKY` restarts after process death respect the user's on/off state and permission status.
  - Refreshed `POST_NOTIFICATIONS` and overlay status on `ON_RESUME` in `DashboardScreen`, and hardened `IslandOverlayController` `addView` / `updateViewLayout` / `remove` cleanup guards.
- **Step 1.12: Phase 1 documentation, license, debug APK & wrap-up**
  - Added `LICENSE` (MIT) and developer-ready `README.md` with build steps, architecture, privacy guarantees, and known limitations.
  - Built final Phase 1 debug APK (`app/build/outputs/apk/debug/app-debug.apk`) and ran full unit test suite.
- **Step 2.1: Reusable motion settings & interruptible morphing**
  - Created `IslandMotionConfig`, `IslandGeometry`, `interpolateIslandGeometry`, and `rememberIslandMorphProgress` (`Animatable` single-progress driver preserving velocity on interruption).
  - Persisted `motionStiffness` and `motionDamping` in `IslandSettings` / `IslandSettingsRepository` with preset sync (`Snappy`, `Balanced`, `Gentle`) and live sliders in `DashboardScreen`.
  - Wired `IslandOverlayController`, `DashboardScreen` preview, and `OnboardingScreen` preview to the shared morph engine.
  - Added `IslandMotionTest`.
- **Step 2.2: Shape-coordinated content fade & scale**
  - Added `IslandContentChoreography` / `calculateContentChoreography()` in `IslandMotion.kt` with a clean handoff gap (`0.35..0.38`) so compact and expanded content never overlap or clip mid-morph.
  - Replaced `AnimatedContent` in `MorphixIslandPill` with `morphProgress`-driven `graphicsLayer` alpha/scale inside `clipToBounds()`.
  - Added choreography unit tests to `IslandMotionTest`.
- **Step 2.3: Long press for expanded actions**
  - Replaced `.clickable` with `detectTapGestures(onTap, onLongPress)` in `MorphixIslandPill` so long-pressing never triggers a tap.
  - Added `expandWithActions()` and **Quick Actions** row (`Open App`, `Collapse`, `Stop`) in `IslandOverlayController`, plus `longPressCount` diagnostics and Live Preview long-press support in `DashboardScreen`.
  - Added `longPressExpandsWithActionsWithoutIncrementingTapCount` test to `IslandOverlayToggleTest`.
- **Step 2.4: Swipe to dismiss or switch activity**
  - Created `IslandGestureRules` (`evaluateSwipe`, `resolveActivityIndex`) for swipe-down expand, swipe-up collapse/dismiss, and horizontal swipe dismiss/activity switching.
  - Added spring-back drag feedback and swipe handling to `MorphixIslandPill`, `IslandOverlayController`, and `DashboardScreen` diagnostics/preview.
  - Added `IslandGestureRulesTest`.

## Decisions
- Package name set to `com.morphix.app` for the new project.
- Using `compileSdk = 35` (installed on build machine; `android-37.0` is present as a preview/new dir name not matched by AGP 8.7.3) with `targetSdk = 36` and `minSdk = 29`.

## Open Problems / Gates
- **WindowManager Shrink Frame Artifact**: Minor 1-frame left-shift can occur after rapid continuous tapping when shrinking the overlay window (`352 dp -> 126 dp`) due to `SurfaceFlinger` / `RenderThread` buffer sync.
- **System Settings Overlay Hiding**: Android 12–15 hides `TYPE_APPLICATION_OVERLAY` windows on sensitive Settings screens (`HIDE_OVERLAY_WINDOWS`); expected OS security behavior.
- **Gradle Wrapper**: `gradlew` / `gradle-wrapper.jar` not yet committed; build via Android Studio or local Gradle `8.11.1`.
- **Phase 2 In Progress**: Step 2.1 complete; continuing Phase 2 (Animation engine and gestures).
