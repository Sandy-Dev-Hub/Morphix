# Contributing to Morphix

Thank you for your interest in contributing to **Morphix: Beyond the Notch**!

## Hard Rules (Non-Negotiable)

All contributions must preserve Morphix's core principles:
1. **No root, no hidden APIs, no `AccessibilityService`.**
2. **No `INTERNET` permission, analytics, tracking, or ads.**
3. **No continuous background polling** — use broadcasts, callbacks, or Flow-driven events only.
4. **No bypassing OS overlay protections** on banking or secure system screens.
5. **Open-source dependencies only** (F-Droid compatible).
6. **Never log or upload** notification, media, or assistant content.

## Development Setup

1. Install **JDK 17** and **Android SDK** (Platform `android-35`).
2. Clone the repo and open in Android Studio, or build from the command line:
   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```

## Pull Request Checklist

- [ ] Code builds cleanly with `./gradlew assembleDebug`
- [ ] All unit tests pass with `./gradlew testDebugUnitTest`
- [ ] Lint passes with `./gradlew lintDebug`
- [ ] New pure-Kotlin logic (filters, priority rules, mappers, contrast) includes JUnit tests
- [ ] No new proprietary dependencies or restricted permissions added
- [ ] Existing comments/docstrings unrelated to your change are preserved
- [ ] Update [CHANGELOG.md](CHANGELOG.md) if adding a user-visible feature or fix
