# Morphix v1.0.0 — Release & Store Submission Checklists

This document lists the manual actions **only you (the developer/publisher)** can perform to publish **Morphix: Beyond the Notch** on Google Play and F-Droid.

---

## 1. Google Play & Android Developer Verification

- [ ] **Create / sign in to Google Play Console** (<https://play.google.com/console>).
- [ ] **Complete Developer Identity Verification:**
  - Personal account: government-issued photo ID, legal name, address, phone number, and email verification.
  - Organization account (if applicable): DUNS number, organization documents, and authorized representative ID.
- [ ] **Android Developer Verification / Key Registration:**
  - Enroll in **Play App Signing** when creating the app in Play Console (recommended: upload your `.aab` signed with your local upload/release key, and back up `C:\Users\cvbha\.morphix-release\morphix-release.jks` + `keystore.properties` in a secure offline location — **never commit them**).
  - Record your release SHA-256 certificate fingerprint (`keytool -list -v -keystore ...`) for future verification.

---

## 2. Google Play Closed Testing (Personal Accounts)

If your Play Console personal account was created **after November 13, 2023**, Google requires closed testing before you can apply for Production access:

- [ ] Upload `app/build/outputs/bundle/release/app-release.aab` to the **Closed testing** track (Internal or Open testing does *not* count).
- [ ] Recruit **at least 12 testers** (recommend **15–20** for a safety buffer) and ensure they opt in via the closed testing link.
- [ ] Keep **12+ testers opted in continuously for 14 consecutive days** — ask them to install, open Morphix, grant Overlay permission, and actively test the island during those 14 days.
- [ ] After 14 consecutive days, complete the **Apply for Production** questionnaire in Play Console (testing feedback, recruitment summary, and fixes made).

---

## 3. `FOREGROUND_SERVICE_SPECIAL_USE` Declaration (Google Play)

Morphix uses `FOREGROUND_SERVICE_SPECIAL_USE` for `MorphixOverlayService` because drawing an interactive `TYPE_APPLICATION_OVERLAY` pill around the camera cutout does not fit any standard foreground service type (`mediaPlayback`, `location`, `dataSync`, etc.).

In **Play Console → Policy → App content → Foreground service permissions**, submit:

- [ ] **Service type:** `specialUse`
- [ ] **Manifest subtype (already in `AndroidManifest.xml`):**
  > *"Displays an interactive status and activity overlay near the front camera cutout."*
- [ ] **Functional description (copy/adapt):**
  > *"Morphix displays a user-enabled, persistent interactive Dynamic Island overlay (`TYPE_APPLICATION_OVERLAY`) near the front camera cutout to show active music playback, built-in timers, charging/headphone alerts, and optional user-authorized notifications/live activities while using other apps."*
- [ ] **User impact if deferred or interrupted:**
  > *"If the foreground service is deferred or stopped by the system, the interactive overlay disappears while the user is in other apps, breaking live timer visibility, media controls, and active call/navigation status."*
- [ ] **Demo video link (required):**
  - Record a 20–40 second screen recording on your phone showing:
    1. Opening Morphix → granting Overlay permission → turning **Morphix Service** ON.
    2. The persistent foreground service notification in the shade + the live pill over the home screen / another app.
  - Upload as an **Unlisted** YouTube video (or public/accessible link) and paste the URL into the Play Console form.

---

## 4. Google Play Data Safety Form

In **Play Console → Policy → App content → Data safety**:

- [ ] **Does your app collect or share any of the required user data types?** → **No**
  - Morphix does **not** request `INTERNET`, has **no** analytics, crash telemetry, or ad SDKs, and never transmits any data off the device.
  - Notification, media, and optional SPIDEY broadcast data are processed strictly in memory on-device and are never logged or stored.
  - Settings (geometry, theme, accent, toggles) are stored locally in Android DataStore preferences.
- [ ] **Privacy Policy URL:** Link to the raw/hosted `PRIVACY.md` in your GitHub repository:
  `https://github.com/Sandy-Dev-Hub/Morphix/blob/main/PRIVACY.md`
- [ ] **App Access / Permissions:** Note that `SYSTEM_ALERT_WINDOW` and optional `BIND_NOTIFICATION_LISTENER_SERVICE` are user-granted at runtime with in-app explanations.

---

## 5. F-Droid Submission Checklist

Morphix is already structured for F-Droid (`MIT` license, open-source AndroidX/Kotlin dependencies only, `dependenciesInfo` disabled in `app/build.gradle.kts`):

- [ ] **Tag the release** on GitHub (e.g., `git tag v1.0.0 && git push origin v1.0.0`) after all tests and lint pass.
- [ ] **Add Fastlane metadata** in your repo under `fastlane/metadata/android/en-US/`:
  - `title.txt` (`Morphix`)
  - `short_description.txt` (≤ 80 chars)
  - `full_description.txt`
  - `images/icon.png` (512×512 PNG — you can copy `docs/screenshots/morphix-logo.png`)
  - `images/phoneScreenshots/` (copy `docs/screenshots/morphix-app-*.png`)
- [ ] **Fork `fdroiddata`** on GitLab (<https://gitlab.com/fdroid/fdroiddata>) and create `metadata/com.morphix.app.yml` (LF line endings) pointing to your GitHub repo and `v1.0.0` tag.
- [ ] **Verify locally (optional, Linux/WSL):** Run `fdroid lint com.morphix.app` and `fdroid build com.morphix.app` to confirm a clean build.
- [ ] **Open a Merge Request** titled `New app: Morphix` on `fdroiddata` and respond to any F-Droid maintainer review comments.
