# Morphix Priority Engine Rules

Morphix uses `PriorityEngine` (`com.morphix.app.island.PriorityEngine`) to decide which activity owns the main island and which ongoing activity (if any) appears in the secondary side bubble when multiple events occur at the same time.

## 1. Priority Tiers (`IslandPriority`)

| Tier | Priority | Category / Example | Behavior |
| --- | --- | --- | --- |
| Actionable | `100` | `INCOMING_CALL` | Interrupts immediately, even if another card is expanded; auto-expands once per `sessionKey`. |
| Actionable | `90` | `TIMER_FINISHED` ("Time's up") | Interrupts immediately; stays until dismissed. |
| Transient Alert | `80` | `LOW_BATTERY` (`<= 15%`) | Brief alert (`2.5 s` default), then restores previous activity. |
| Transient Alert | `75` | `SYSTEM_ALERT` (charging, ringer, headphones) | Brief alert (`2.5 s` default), then restores previous activity. |
| Transient Alert | `70` | `NOTIFICATION` (messages/alerts) | Brief alert (`2.5 s` default), then restores previous activity. |
| Ongoing Session | `50` | `ONGOING_CALL` | Persistent while active. |
| Ongoing Session | `45` | `NAVIGATION` | Persistent while active. |
| Ongoing Session | `40` | `TIMER` / `STOPWATCH` | Persistent while active. |
| Ongoing Session | `30` | `MUSIC` | Persistent while playing (expires 2 min after pause). |
| Ongoing Session | `20` | `PROGRESS` (downloads/uploads) | Persistent while active. |

## 2. Conflict & Focus Resolution Rules

Evaluated in order by `PriorityEngine.resolve(...)`:

1. **Actionable Override (`>= 90`):** An actionable event always takes primary focus, even if the user currently has another card expanded.
2. **Expanded-Card Protection:** While a card is `IslandState.Expanded`, non-actionable (`< 90`) updates from other providers do not steal focus. Once the user collapses the card (`refresh()`), normal priority re-evaluates.
3. **Transient Interruption:** When collapsed (`Compact` or `Idle`), a transient alert (`isTransient = true`) temporarily takes primary focus for `transientDurationMs` (`2,500 ms` default). If the user expands that transient alert before it expires, expiry waits until the user collapses it.
4. **User Focus Pinning:** When the user swipes or taps to switch to a specific ongoing activity (`pinnedId`), that activity retains primary focus over other ongoing sessions until it ends, the user switches again, or a transient/actionable event arrives. After a transient alert expires, focus restores to the pinned ongoing activity.
5. **Highest Priority Default:** Otherwise, the highest-priority active entry takes primary focus.
6. **Deterministic Tie-Breaking:** If two activities have the exact same `priority`, the most recently updated entry (`sequenceById` descending) wins, followed by `id` ascending.

## 3. Secondary Bubble & Dismissal Rules

- **Secondary Bubble:** `PriorityResolution.secondary` selects the highest-priority **ongoing** (`!isTransient`) activity other than `primary`. Transient alerts are never placed in the secondary bubble.
- **Session-Scoped Dismissal:** Swiping away an ongoing activity records `(id, sessionKey)` in `dismissedSessions` so it stays hidden until its `sessionKey` changes (e.g., next song or new timer) or its provider clears it.
