# Privacy Policy for Morphix

**Effective date:** December 2026

Morphix ("Beyond the Notch") is an open-source Android application designed with strict on-device privacy.

## 1. No Internet Access, Analytics, or Tracking
- Morphix **does not request the `INTERNET` permission** and cannot send data over the network.
- Morphix contains **no analytics, crash telemetry, advertising SDKs, or tracking**.

## 2. Data Processed Locally on Your Device
All data accessed by Morphix stays strictly in memory or in local Android DataStore preferences on your device:
- **Display & Geometry Settings:** Pill offset, size, corner radius, theme, accent colour, and animation preferences are stored locally in DataStore (`morphix_island_settings`).
- **Notifications & Live Activities (Optional):** If you grant Notification Listener access and enable Notifications or Live Activities, Morphix reads active notification titles, text, and icons solely to render them in the overlay island and launch the source app when tapped. Notification content is **never logged, persisted to disk, or uploaded**.
- **Media Playback (Optional):** If enabled, Morphix reads active `MediaSession` metadata (track title, artist, artwork, playback state) solely to display media controls in the island. Media metadata is **never logged or uploaded**.
- **SPIDEY Assistant Bridge (Optional):** Off by default. If enabled, Morphix listens only for local explicit broadcasts from `com.spidey.assistant` and never logs voice or assistant text.

## 3. Privacy Mode
You can enable **Privacy mode** in Morphix → **Notifications** at any time to hide notification sender names and message text in the island.

## 4. Permissions
Every permission is optional and scoped to its feature:
- **Display over other apps (`SYSTEM_ALERT_WINDOW`):** Required to draw the overlay island.
- **Post notifications (`POST_NOTIFICATIONS`):** Used only for the foreground service status notification on Android 13+; denying it does not block the island.
- **Notification access (`BIND_NOTIFICATION_LISTENER_SERVICE`):** Required only for Music controls, Notifications, and Live Activities (calls, navigation, progress).

## 5. Contact
Morphix is open source under the MIT License at <https://github.com/Sandy-Dev-Hub/Morphix>.
