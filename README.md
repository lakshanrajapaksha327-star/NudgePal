# NudgePal

**NudgePal** is a friendly, offline-first native Android screen-time habit coach built with **Kotlin**, **Jetpack Compose**, and **Material 3**. It helps people gradually reduce phone and social-media overuse through honest awareness, gentle check-ins, and self-chosen taper goals — never hard blocks, shame, or cloud tracking.

## Setup
1. Open the project in Android Studio (JDK 11+, `minSdk = 26`, `targetSdk = 37`).
2. Sync Gradle and run the `app` configuration on an Android device (API 26+).
3. To preview the 5-week taper chart quickly on a debug build, open the **Plan** tab and tap **Debug: Seed 3-week taper simulation**.
4. Run unit tests locally with:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

## Permissions (and Why Each Exists)
NudgePal has **no `INTERNET` permission** — all usage stats, limits, reminders, and reflections stay strictly on your device.

| Permission | Purpose |
| --- | --- |
| `PACKAGE_USAGE_STATS` | Reads daily per-app foreground time and pickup counts via `UsageStatsManager` / `UsageEvents`. |
| `POST_NOTIFICATIONS` | Posts gentle limit nudges, reminders, and one weekly progress summary (runtime prompt on Android 13+). |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE` | Runs the optional user-enabled `MonitorService` and `BubbleService` with transparent low-priority ongoing notifications. |
| `RECEIVE_BOOT_COMPLETED` | Reschedules enabled reminders on reboot/time/timezone changes and restarts user-enabled services. |
| `SCHEDULE_EXACT_ALARM` | Fires medication and priority reminders right on time when granted (never `USE_EXACT_ALARM`; falls back cleanly to inexact alarms with a visible badge). |
| `SYSTEM_ALERT_WINDOW` | Powers the optional **Curious Pause** overlay and **Floating Companion Bubble**. Never blocks access to any app. |
| `VIBRATE` | Supports standard notification alerts for reminders. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Used only when the user taps **Allow unrestricted battery** inside **Battery & background help** on OEM phones that kill background services. |

Package visibility uses a `<queries>` block scoped to `ACTION_MAIN` / `CATEGORY_LAUNCHER` only (no `QUERY_ALL_PACKAGES`).

## Architecture
Single-activity, single-module MVVM with manual constructor injection via `AppContainer`:

- **Presentation (`ui/`):** Jetpack Compose screens (`Onboarding`, `Home`, `Plan`, `Rhythm`, `Profile`, `AboutData`, `BatteryHelp`, `UsagePermission`, `OverlayPermission`, `CuriousPauseActivity`), reusable glass components (`NudgeBackground`, `GlassCard`, `PillButton`, `UsageGauge`, `CompanionAvatar`, `ConfettiOverlay`, `FloatingNavBar`). Respects the system **Remove animations** setting, `>= 48.dp` touch targets, and `>= 12.sp` typography.
- **Domain (`domain/`):**
  - `companion/` — `CompanionMessages` (11 categories x 3 personalities x 6+ emoji-free variants), `CompanionBrain` (time-of-day, streak, mood, recent-5 deduplication, `NudgeLog` response weighting, 3-hour Home greeting cooldown, single replacement suggestions), `GentleHelpEvaluator`.
  - `nudge/` — `NudgeGovernor` (caps, quiet hours, active-call silence, pause-for-today, 3-hour back-off after 3 consecutive dismissals, medication bypass), `NudgeEngine` (L1/L2/L3), `NudgeRuntimeState`.
  - `taper/` — `TaperPlanner` (baseline, weekly step/hold/ease rules, weekend +15%, pause taper, 5-week bars, cumulative saved time) & `WeeklyTaperWorker` (Sunday 19:00 via `WorkManager`).
  - `reminder/` — `ReminderScheduler` (`AlarmManager` exact + inexact fallback).
  - `usage/` — `UsageSessionCalculator`, `UsageRepository`, `DailyStatWorker`.
- **Data (`data/`):** Room v2 (`DailyStat`, `AppLimit`, `NudgeLog`, `Reminder`, `PauseLog` with `MIGRATION_1_2`) + DataStore Preferences (`UserPreferencesStore`) + `DataExporter` (`org.json` share sheet).
- **Platform (`service/`, `receiver/`):** `MonitorService`, `BubbleService`, `BootReceiver`, `AlarmReceiver`, `NudgeActionReceiver`.
