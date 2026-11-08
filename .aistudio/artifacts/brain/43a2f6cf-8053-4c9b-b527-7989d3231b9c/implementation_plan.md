# Automatic Day Rollover on Morning App Resume

## Title & Summary
Ensure that when users wake up in the morning and unlock their phone after starting "Night Sleep", the app automatically transitions to the current calendar day ("Today") so they can stop the timer and begin their daily routine without lingering on yesterday's page.

---

## User Review & Critical Decisions

> [!IMPORTANT]
> **Confirmed Workflow Decisions:**
> - **Morning App Resume:** When unlocking the device or bringing the app to the foreground, the app will automatically detect if a new calendar day has arrived and switch the active date view to Today.
> - **Preserve Existing Sleep Tracking Logic:** The underlying session storage and duration logging remain unchanged as confirmed by the user.
> - **Continuous Active Timer:** The active session banner remains visible at the top of the Today screen so the user can immediately tap "Wake Up" / stop the timer on the current day.

---

## 1. Overview & Core Concept
- **What It Does**: Whenever the user unlocks their device in the morning, resumes the app from the background, or is active when midnight passes, the app automatically syncs the displayed date to the actual current date (`Today`) if they were tracking on the previous active date.
- **Target Audience / Persona**: Devotees and practitioners tracking daily sadhana and night sleep who start their sleep timer before bed and wake up early the next morning.
- **Key Value**: Frictionless morning wake-up experience. The user unlocks their phone, sees today's fresh sadhana checklist and today's schedule immediately, and stops the sleep timer right from the top of today's screen.

---

## 2. User Experience & Visual Design
- **Night Flow**:
  1. User opens the app at night on Day 1.
  2. Taps "Start Night Sleep".
  3. Locks phone or lets screen turn off.
- **Morning Flow**:
  1. User unlocks phone on Day 2 morning.
  2. The app detects the `ON_RESUME` lifecycle event and notices the calendar date has shifted from Day 1 to Day 2.
  3. The app smoothly refreshes the view to Day 2 (`Today`), displaying today's date header (e.g., "Wed, Nov 6, 2026") and fresh empty checklist items.
  4. At the top of the screen, the persistent **Active Sleep Session Banner** displays the ongoing timer ("🛌 Night Sleep • 7h 25m running") with the prominent stop button.
  5. The user taps "Wake Up" to close the timer directly on Today's page.
  6. If the user intentionally navigated to an older historical date in the past (e.g. 5 days ago to check past records), the app preserves manual historical browsing unless they were on the most recent tracking day.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Lifecycle Resume Hook vs. Periodic Polling**
  - *Chosen Approach*: Implement Android `LifecycleEventEffect(Lifecycle.Event.ON_RESUME)` in the UI layer combined with a midnight boundary check in the 1-second background ticker.
  - *Why*: Unlocking the phone triggers an immediate `ON_RESUME` event, providing instant zero-latency date updates without waiting for an arbitrary polling interval or wasting battery while the device is sleeping.
  - *Alternatives Considered*: Checking only inside the 1-second coroutine loop. While running in background, coroutine loops may be suspended by Android Doze mode, causing a momentary delay when waking up. Combining both guarantees an instantaneous update on screen unlock.

- **Decision 2: Preserving Manual Historical Browsing**
  - *Chosen Approach*: Track whether the user was following the "current tracking flow" (i.e. was on Today/yesterday during sleep). If so, auto-advance to Today on the new day. If the user had explicitly navigated back to view an old archive (e.g. 1 week ago), do not forcefully yank them away unless they tap "Today".
  - *Why*: Respects user intent during historical review while making the daily sleep-wake cycle completely automatic.

---

## 4. Technical Architecture & Data Strategy

```
┌────────────────────────────────────────────────────────┐
│                   Android Lifecycle                    │
│             (Phone Unlock / ON_RESUME)                 │
└───────────────────────────┬────────────────────────────┘
                            │
                            ▼
┌────────────────────────────────────────────────────────┐
│               LifecycleEventEffect                     │
│         MainActivity / DailyTrackerScreen              │
│       calls viewModel.onAppResumedOrMidnight()         │
└───────────────────────────┬────────────────────────────┘
                            │
                            ▼
┌────────────────────────────────────────────────────────┐
│              DailyTrackerViewModel                     │
│  - Compares current calendar date vs _selectedDateKey  │
│  - If date rolled over & user was on previous day,    │
│    advances _selectedDateKey -> Today's dateKey       │
│  - Re-evaluates daily summaries & active sessions     │
└───────────────────────────┬────────────────────────────┘
                            │
                            ▼
┌────────────────────────────────────────────────────────┐
│                   Compose UI                           │
│  - Header updates to Today's date                      │
│  - ActiveSessionBanner displays running Night Sleep   │
│  - User taps "Wake Up" directly on Today's screen      │
└────────────────────────────────────────────────────────┘
```

- **Interactive State Transitions**:
  - `onAppResumedOrMidnight()` checks `SimpleDateFormat("yyyy-MM-dd")` against `_selectedDateKey.value`.
  - If `todayStr != _selectedDateKey.value` and the active session is running (or user was on the preceding day), update `_selectedDateKey.value = todayStr`.
  - Active session banner remains bound to the ongoing session ID regardless of screen date, allowing one-tap wake-up anywhere.
