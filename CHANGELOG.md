# Changelog

All notable changes to **Morphix: Beyond the Notch** are documented in this file.

## [1.0.0] - 2026-12-12

### Added
- **Foundation & Overlay Engine:** `specialUse` foreground service, Compose `WindowManager` overlay with `OverlayLifecycleOwner`, `DisplayCutout` positioning (`CENTER`, `LEFT`, `RIGHT`, `NOTCH`, `NONE`), privacy indicator avoidance, onboarding, and live Dashboard preview.
- **Animation & Gestures:** Interruptible spring morphing, synchronized content fade/scale choreography, tap, long-press, directional swipes, haptics toggle, animation speed presets, and reduced-motion support.
- **System Integrations:**
  - Battery & charging state alerts
  - Built-in timer & stopwatch (accurate with screen off)
  - Music controls via `MediaSessionManager` with live progress & equalizer waveform
  - Notifications via `NotificationListenerService` with per-app filtering & tap-to-open
  - Live activities (incoming/ongoing calls, navigation, download/task progress)
  - Ringer mode & audio device (headphone) alerts
- **Distinctive Features:**
  - `PriorityEngine` with documented conflict/expiry/restore rules
  - Two-activity side bubble and sideways swipe switching
  - **Privacy mode** to hide notification sender and message text
  - Custom island themes (`AMOLED`, `Obsidian`, `Light Frost`) and 6 surface-aware accent colours verified for WCAG 2.1 contrast
  - **SPIDEY** assistant shown as coming soon; its broadcast bridge is not active in this build
- **Release Readiness:** GitHub Actions CI (`testDebugUnitTest`, `lintDebug`, `assembleDebug`), memory/animation optimizations, compatibility checklist, and TalkBack accessibility pass.
