# Morphix Compatibility Checklist (Android 10 – Latest)

This document lists verified and unverified Android version and OEM combinations for **Morphix: Beyond the Notch** (`minSdk = 29`, `compileSdk = 35`, `targetSdk = 36`). Untested combinations are marked honestly as **Untested**.

---

## 1. Tested Reference Device

| Device | OS / Skin | Status | Notes |
| --- | --- | --- | --- |
| Samsung Galaxy A14 5G (`SM_A146B`) | Android 15 (API 35) · One UI | **Tested & Verified** | Primary test device across Phases 0–4: overlay, cutout alignment, `specialUse` FGS, Music, Timer/Stopwatch, Battery/Ringer/Headphones, Notifications, Calls/Navigation/Progress, Priority Engine, Privacy Mode, Custom Themes, and SPIDEY broadcast bridge. |

---

## 2. Android Version Matrix

| Android Version | API | Key Platform Behavior in Morphix | Status |
| --- | --- | --- | --- |
| **Android 10** | 29 (`minSdk`) | `TYPE_APPLICATION_OVERLAY`, `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`, legacy `Vibrator`, `NotificationListenerService`, `MediaSessionManager`. | **Untested** |
| **Android 11** | 30 (`R`) | `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, `WindowManager.currentWindowMetrics` cutout bounds, `<queries>` package visibility. | **Untested** |
| **Android 12 / 12L** | 31–32 (`S`) | `VibratorManager`, `WindowInsets.getPrivacyIndicatorBounds()` avoidance (`CutoutPositioner.avoidPrivacyIndicator`). | **Untested** |
| **Android 13** | 33 (`TIRAMISU`) | Runtime `POST_NOTIFICATIONS` permission (denial does not block island), `VibrationAttributes`, `ContextCompat.RECEIVER_EXPORTED`, sideloaded **Restricted Settings** gate for Notification Access. | **Untested** |
| **Android 14** | 34 (`UPSIDE_DOWN_CAKE`) | `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` + subtype property, `PendingIntent` background activity start mode in `SourceAppLauncher`. | **Untested** |
| **Android 15** | 35 (`VANILLA_ICE_CREAM`) | Full feature verification on Samsung `SM_A146B`. | **Tested (Samsung only)** |
| **Android 16+** | 36 (`targetSdk`) | `targetSdk = 36` configured; edge-to-edge & predictive/window insets behavior to verify on release hardware. | **Untested** |

---

## 3. OEM & Hardware Matrix

| OEM / Form Factor | Status | Expected Behavior & Manual Checklist |
| --- | --- | --- |
| **Samsung (One UI)** | **Tested (A14 5G, Android 15)** | - **System Settings & Secure Screens:** Samsung Settings and banking apps hide `TYPE_APPLICATION_OVERLAY` windows by design (Morphix does not bypass this).<br>- **Battery Optimization:** Set Morphix to *Unrestricted* if One UI puts the service to sleep.<br>- **Live Notifications / Now Bar:** System live notifications may appear in the status bar area independently of Morphix. |
| **Google Pixel / AOSP** | **Untested** | - Verify `DisplayCutout` centering on left/center punch-holes.<br>- Verify Android 13+ Restricted Settings flow when sideloading APK.<br>- Verify `avoidPrivacyIndicator` around the top-right green camera/mic dot. |
| **Xiaomi (MIUI / HyperOS)** | **Untested** | - Check MIUI/HyperOS extra permission **"Display pop-up windows while running in the background"** and **Autostart**.<br>- Check Battery Saver ("No restrictions") so the overlay service is not killed. |
| **OnePlus / OPPO / Realme (ColorOS / OxygenOS)** | **Untested** | - Check **Allow background activity** and **Auto-launch**.<br>- Verify cutout `boundingRects` for left-aligned punch-holes. |
| **Nothing OS / Motorola / Stock-like** | **Untested** | - Verify cutout alignment (center/left/notch) and landscape rotation repositioning. |
| **Foldables / Tablets / No-Cutout Devices** | **Untested** | - `CutoutPositioner` has unit-tested fallback for no-cutout displays, but physical foldable inner/outer display transitions are untested. |

---

## 4. Verification Checklist for New Devices / OS Releases

When testing on an **Untested** device or Android version, verify:
1. **Overlay permission:** Granting/revoking `SYSTEM_ALERT_WINDOW` updates Dashboard status on return.
2. **Foreground service:** Persistent notification appears (or island still runs if `POST_NOTIFICATIONS` is denied on Android 13+).
3. **Cutout & rotation:** Portrait, landscape-left, and landscape-right keep the pill aligned without clipping or covering the privacy dot.
4. **Notification Access:** If sideloaded on Android 13+, verify *App info → ⋮ → Allow restricted settings* unblocks Notification Access.
5. **App launch from island:** Tapping Music, Notification, or Live Activity opens the source app on Android 14+.
6. **Hardware/haptics:** Tap, long-press, and swipe haptics respect the in-app toggle and system reduced-motion setting.
