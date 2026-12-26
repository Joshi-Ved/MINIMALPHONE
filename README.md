# FocusLite

FocusLite is an Android home screen that helps you use your phone less. It measures your screen time, locks apps once their time is up, and replaces a busy launcher with a clock and a few favourites.

- **Limits** for each app, and for all apps together
- **Locks** that last until midnight, with no way to undo them
- **Focus sessions** with breaks, and **schedules** such as bedtime
- **Websites** of blocked apps are blocked too, in nine browsers
- **A calm home screen** with eight clocks, up to seven favourites and a search for everything else
- **Private:** the app has no internet access, so nothing leaves your phone

> **Status:** early version, not on Google Play. Known problems are listed in [docs/AUDIT.md](docs/AUDIT.md). Please read [Locks](#locks) before you set a limit on an app you may need urgently.

**Contents:** [Architecture](#architecture) · [Setup](#setup) · [Configuration](#configuration) · [API reference](#api-reference) · [Troubleshooting](#troubleshooting) · [More documents](#more-documents)

## Architecture

```text
+- What the user sees -------------------------------------------------------+
|  HomeActivity          MainActivity                    BlockActivity       |
|  the launcher          tabs and settings               covers a blocked    |
|       |                     |                          app or website      |
|  HomeViewModel         FocusViewModel                         ^            |
+-------+---------------------+---------------------------------+------------+
        |                     |                                 | opens
+- Always running ------------+---------------------------------+------------+
|       |      FocusTrackingService             FocusAccessibilityService    |
|       |      every 15 seconds: history,       optional: websites, and      |
|       |      locks, sessions. Every second:   guarding locks               |
|       |      which app is in front                                         |
|       |            |                               |            |          |
|       +------------+------> FocusGuard <-----------+      RemovalGuard     |
|                    "may this be open right now?"          "is a lock being |
|                                 |                          removed?"       |
+---------------------------------+------------------------------------------+
                                  |
+- Rules, without Android code ---+------------------------------------------+
|  DecideBlockUseCase   AggregateUsageUseCase   SiteRules   RemovalCheck     |
|  FocusSettings   FocusSession   FocusSchedule   UsageSnapshot              |
+---------------------------------+------------------------------------------+
                                  |
+- Data --------------------------+------------------------------------------+
|  SettingsRepository   StatsRepository   UsageRepository   AppsRepository   |
|         |                   |                 |                 |          |
|   focuslite_settings  focuslite_history  UsageStatsManager  PackageManager |
|   (file on the phone) (file on the phone)     (Android)         (Android)  |
+----------------------------------------------------------------------------+
```

`AppContainer` creates the shared objects. Everything runs in one process.

**What happens when you open an app:**

1. `FrontAppWatcher`, part of `FocusTrackingService`, sees in Android's usage events that a new app is in front. It looks every second. If you turned on accessibility, `FocusAccessibilityService` notices it at once instead.
2. The watcher asks `FocusGuard`, which reads your settings and today's usage.
3. `DecideBlockUseCase` applies the rules, strictest first: app limit, focus session, schedule, daily limit, always block, pause.
4. If one applies, `BlockActivity` covers the app and says why. If not, the guard says when to check again.

**Built with** Kotlin 2.1, Jetpack Compose with Material 3, coroutines and DataStore. It runs on Android 10 (API 29) and newer.

## Setup

You need **JDK 21** and the **Android SDK** with platform 35. Android Studio includes the SDK. Lint does not run on JDK 25.

1. Get the code:

   ```bash
   git clone https://github.com/Joshi-Ved/MINIMALPHONE.git
   cd MINIMALPHONE
   ```

2. Tell Gradle where the SDK is, unless Android Studio has done so. Create `local.properties` with one line:

   ```properties
   sdk.dir=/path/to/Android/sdk
   ```

3. Build the app and install it on a connected phone or emulator:

   ```bash
   ./gradlew installDebug
   ```

   On Windows, use `gradlew.bat`. If Linux or macOS says "permission denied", run `chmod +x gradlew` once.

4. Open FocusLite. The **Today** tab lists what is left to allow:

   | Step | Needed for | Without it |
   |---|---|---|
   | Usage access | Measuring screen time and blocking apps | No limits, history or statistics |
   | Display over other apps | Opening the block screen. FocusLite never draws over an app. | A notification instead of the block screen, except for apps opened from FocusLite's home screen |
   | Notifications | Limit and session alerts | Everything else still works |
   | Home screen | The launcher | Optional |

   On Android 13 and newer, an app installed from a file may show "Restricted setting" at one of these steps. Open the app's info page, tap **⋮**, and choose **Allow restricted settings**.

   **Accessibility is optional**, under **Settings > Accessibility**. It adds website blocking, uninstall protection, double-tap to lock, and keeping FocusLite as the home screen for its first day. Leave it off if you use payment apps: see [Payment apps](#payment-apps).

### Run the checks

```bash
./gradlew testDebugUnitTest                      # unit tests
./gradlew koverHtmlReportDebug koverVerifyDebug  # coverage, must be at least 80%
./gradlew lintDebug                              # Android lint
./gradlew connectedDebugAndroidTest              # needs an emulator, and clears FocusLite's data on it
```

## Configuration

### In the app

| Setting | Where | Default | Range or meaning |
|---|---|---|---|
| Daily limit | Today tab | 2 hours | 15 minutes to 8 hours, for all apps together |
| Lock at the daily limit | Today tab | On | Blocks distracting apps once the daily limit is reached. You can raise the limit at any time. |
| App limits | Today tab, or touch and hold an app on the home screen | None | 5 minutes to 3 hours per app. The app then locks until midnight. |
| Prevent uninstalling | Settings | On, once accessibility is on | While an app is locked, stops it and FocusLite from being removed. Cannot be turned off during a lock. |
| Distracting apps | Focus tab > Choose apps | None | Tick apps to block, or switch to ticking the only ones allowed |
| Pause before opening | Focus tab | Off | A ten-second wait before a distracting app opens |
| Schedules | Focus tab | None | Name, days, start and end. May run past midnight. |
| Always block | Focus tab | Off | Keeps distracting apps blocked all the time |
| Focus session | Focus tab | Not running | Focus time, break time and number of rounds |
| Clock | Settings > Clock | Thin | Eight styles, with options for seconds, the date and 24-hour time |
| Favourite apps | Settings > Favourites, wallpaper and gestures | Suggested | Up to 7. You can also touch and hold an app on the home screen. |
| Show my wallpaper | Settings > Favourites, wallpaper and gestures | On | A plain background when off |
| Swipe left, swipe right | Settings > Favourites, wallpaper and gestures | Nothing | Opens an app |
| Double-tap to lock | Settings > Favourites, wallpaper and gestures | Off | Needs accessibility |

### Locks

An app that reaches **its own** limit locks until midnight. Nothing in FocusLite can undo this, including raising the limit. Do not set a limit on a messaging, banking, travel or health app that you may need in a hurry. Only calls, system settings, keyboards and home screens can never be blocked.

### Payment apps

Google Pay in India [pauses payments](https://support.google.com/pay/india/answer/17165523?hl=en) while an app it does not recognise has accessibility access, because scams use that access to control phones. Other payment and banking apps may do the same. FocusLite blocks apps without it, so leave it off.

If payments are refused already:

1. Turn it off under **Settings > Accessibility** in FocusLite.
2. Restart the phone. Google Pay asks for this.
3. If a payment app complains about apps displayed over others, also turn off **Settings > Cover blocked apps**. You then get a notification instead of the block screen.

FocusLite does not claim to be an accessibility tool to get past this check. It is not one, and the check protects you.

### For builds

| Name | Kind | Default | Use |
|---|---|---|---|
| `testForks` | Gradle property, `-PtestForks=2` | 1 | Test classes run side by side. Each needs about 1 GB of memory. |
| `appVersionName`, `appVersionCode` | Gradle property | `1.0`, `1` | Set by the release pipeline |
| `KEYSTORE_FILE` | Environment variable | None | Signing key. Without it, release builds are unsigned. |
| `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` | Environment variables | None | Required with `KEYSTORE_FILE` |

GitHub also needs a `staging` environment holding the signing secrets and a `production` environment with reviewers. The steps are at the top of [.github/workflows/ci.yml](.github/workflows/ci.yml).

### Permissions

| Permission | Why |
|---|---|
| `PACKAGE_USAGE_STATS` | Measures screen time and sees which app is in front |
| `SYSTEM_ALERT_WINDOW` | Opens the block screen while another app is in front |
| `BIND_ACCESSIBILITY_SERVICE` | Optional. Blocks websites and guards locks. Off by default. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Tracks all day |
| `RECEIVE_BOOT_COMPLETED` | Starts again after a restart |
| `POST_NOTIFICATIONS` | Alerts |
| `WAKE_LOCK` | Keeps the focus timer on time with the screen off |
| `SET_WALLPAPER` | Offers a plain black wallpaper |

## API reference

Every public class and function, with its parameters and return type. FocusLite is an app and not a library, so this is for people working on it. The same text is in the source as KDoc.

Functions marked `suspend` must be called from a coroutine. They move slow work off the main thread themselves, except where noted.

<details>
<summary><b>Blocking rules</b></summary>

Plain Kotlin, without Android. This is the place to change **when** something is blocked.

**Example**

```kotlin
val instagram = "com.instagram.android"
val settings = FocusSettings(appLimits = mapOf(instagram to 30))
val usage = UsageSnapshot(usageByPackage = mapOf(instagram to 31 * 60_000L))

val decideBlock = DecideBlockUseCase()
val reason: BlockReason? = decideBlock(settings, instagram, usage, LocalDateTime.now())
// BlockReason(kind = APP_LIMIT), because 31 minutes is over the limit of 30

SiteRules.hostOf("https://m.youtube.com/watch?v=1")  // "m.youtube.com"
SiteRules.packagesFor("m.youtube.com")               // setOf("com.google.android.youtube")

val events = sequenceOf(
    UsageEventRecord(UsageEventKind.FOREGROUND, instagram, timeMillis = 1_000),
    UsageEventRecord(UsageEventKind.BACKGROUND, instagram, timeMillis = 61_000),
)
val aggregateUsage = AggregateUsageUseCase()
aggregateUsage(events, startMillis = 0, endMillis = 90_000, trackedPackages = setOf(instagram))
    .minutesFor(instagram)                           // 1
```

**`domain/usecase/DecideBlockUseCase.kt`**

```kotlin
// Decides whether an app may be used right now, strictest rule first. This has no Android dependencies, so
// every rule can be unit tested. The caller must filter out essential apps (dialer, launcher, system
// settings) beforehand.
class DecideBlockUseCase

    // Returns the strictest rule that blocks [packageName] at [now], or null if it may be used.
    operator fun invoke(
        settings: FocusSettings,
        packageName: String,
        usage: UsageSnapshot,
        now: LocalDateTime,
        needsPause: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): BlockReason?

    // Whether [packageName] has a daily limit of its own and has reached it.
    fun hasUsedUpLimit(settings: FocusSettings, packageName: String, usage: UsageSnapshot): Boolean
```

**`domain/usecase/AggregateUsageUseCase.kt`**

```kotlin
// The system events that matter for screen time.
enum class UsageEventKind { FOREGROUND, BACKGROUND, UNLOCK, SCREEN_OFF, SHUTDOWN }

// One system event. [packageName] only matters for the first two kinds.
data class UsageEventRecord(val kind: UsageEventKind, val packageName: String, val timeMillis: Long)

// Turns the raw system event stream for a time window into per-app totals.
class AggregateUsageUseCase

    // Adds up [events], which must be oldest first and may begin before [startMillis], though only time after
    // it counts. An app still open at the end counts until [endMillis].
    operator fun invoke(
        events: Sequence<UsageEventRecord>,
        startMillis: Long,
        endMillis: Long,
        trackedPackages: Set<String>,
    ): UsageSnapshot
```

**`domain/usecase/SiteRules.kt`**

```kotlin
// Knows which websites are just another way into an app, so both can be blocked together.
object SiteRules

    // Whether blocking [packageName] also blocks a website.
    fun hasWebsite(packageName: String): Boolean

    // The apps whose website [host] is. The closest match wins, so YouTube Music is not YouTube.
    fun packagesFor(host: String): Set<String>

    // The host in an address bar's text, or null if it holds something else, such as a search.
    fun hostOf(address: String): String?
```

**`domain/usecase/RemovalCheck.kt`**

```kotlin
// Recognises system screens that would get rid of a lock before midnight: uninstalling an app, and
// force-stopping FocusLite, clearing its storage or turning off its accessibility service.
class RemovalCheck(
    ownLabel: String,
    ownServiceDescription: String,
    uninstallWord: String,
    forceStopWord: String,
    clearStorageWord: String,
)

    // The kind of system app a screen belongs to, which decides how strictly its text is matched.
    enum class Source { INSTALLER, SETTINGS, OTHER }

    // Returns the label of the app being removed, or null if the screen is harmless. [lockedLabels] are the
    // apps locked today. They may be viewed in settings, but not uninstalled.
    fun appBeingRemoved(
        source: Source,
        screenName: String,
        texts: List<String>,
        lockedLabels: Set<String>,
    ): String?
```

**`domain/usecase/HomeCommitment.kt`**

```kotlin
// Once chosen, FocusLite stays the home screen for a full day. After that, switching is free.
object HomeCommitment

    // [since] is when FocusLite became the home screen, or null if it is not.
    fun isActive(since: Long?, now: Long): Boolean

    // When the first day that began at [since] is over.
    fun endsAt(since: Long): Long
```

**`domain/usecase/AppSearch.kt`**

```kotlin
// Finds apps by name for the launcher's search bar.
object AppSearch

    // Best match first: the exact name, then names starting with the query, then any other match.
    fun matches(apps: List<InstalledApp>, query: String): List<InstalledApp>

    // The app that [query] clearly means, or null while that is uncertain. A trailing space after part of a
    // name, as in "what ", means more words are coming, so it is not an app name.
    fun appToOpen(apps: List<InstalledApp>, query: String): InstalledApp?
```

**`domain/usecase/Streaks.kt`**

```kotlin
// Finished days in a row under the limit. Going over today ends the streak immediately.
fun currentStreak(history: List<DailyRecord>, today: LocalDate): Int

// The longest run of finished days under the limit, on any dates before [today].
fun bestStreak(history: List<DailyRecord>, today: LocalDate): Int
```

</details>

<details>
<summary><b>Models</b></summary>

Immutable data. Those that are saved can turn themselves into a line of text and back.

**Example**

```kotlin
val bedtime = FocusSchedule(
    id = "1", name = "Bedtime", startMinute = 22 * 60, endMinute = 7 * 60, days = setOf(DayOfWeek.FRIDAY),
)
bedtime.isActiveAt(LocalDateTime.of(2027, 1, 2, 6, 59))  // true: Saturday morning belongs to Friday night
FocusSchedule.decode(bedtime.encode()) == bedtime        // true

val session = FocusSession(startedAtMillis = 0L, focusMinutes = 25, breakMinutes = 5, rounds = 4)
session.phaseAt(26 * 60_000L).kind                       // PhaseKind.BREAK
```

**`domain/model/FocusSettings.kt`**

```kotlin
// Everything the user has chosen, plus today's locks and any running session.
data class FocusSettings(
    val dailyLimitMinutes: Int = 120,
    val lockModeEnabled: Boolean = true,
    val premiumEnabled: Boolean = false,
    val blockMode: AppBlockMode = AppBlockMode.BLOCK_SELECTED,
    val blockedPackages: Set<String> = emptySet(),
    val allowedPackages: Set<String> = emptySet(),
    val lastResetDate: String = "",
    val appLimits: Map<String, Int> = emptyMap(),
    val lockedDay: String = "",
    val lockedPackages: Set<String> = emptySet(),
    val heldLocks: Map<String, Long> = emptyMap(),
    val protectLocks: Boolean = true,
    val pauseEnabled: Boolean = false,
    val schedules: List<FocusSchedule> = emptyList(),
    val focusSession: FocusSession? = null,
    val home: HomeSettings = HomeSettings(),
    val homeSinceMillis: Long? = null,
    val homeHeldUntil: Long? = null,
)

    // Whether any rule could block an app. If not, there is no need to watch which one is open.
    val canBlock: Boolean

    // Whether any app counts as distracting, so that sessions, schedules and the pause have something to block.
    val hasDistractingApps: Boolean

    // Whether any app is locked on [day], a date such as "2026-01-31".
    fun hasLocksOn(day: String): Boolean

    // Whether [packageName] is locked on [day], a date such as "2026-01-31".
    fun isLockedOn(day: String, packageName: String): Boolean

    // When FocusLite may be replaced as the home screen, or null if that is allowed at [nowMillis].
    fun homeKeptUntil(nowMillis: Long = System.currentTimeMillis()): Long?

    // Apps that the daily limit, focus sessions, schedules and the breathing pause apply to.
    fun isDistracting(packageName: String): Boolean
```

**`domain/model/HomeSettings.kt`**

```kotlin
// The clocks to choose from. The names are saved, so renaming one resets it for existing users.
enum class ClockStyle(val label: String, val description: String) {
    DIGITAL_THIN, DIGITAL_STACKED, DIGITAL_MONO, ANALOG_HANDS, ANALOG_TICKS, ANALOG_SWISS, FLIP, DOT_MATRIX
}

// How the home screen looks and what its gestures do.
data class HomeSettings(
    val clockStyle: ClockStyle = ClockStyle.DIGITAL_THIN,
    val use24Hour: Boolean = true,
    val showSeconds: Boolean = false,
    val showDate: Boolean = true,
    val favourites: List<String>? = null,
    val swipeLeftPackage: String? = null,
    val swipeRightPackage: String? = null,
    val doubleTapToLock: Boolean = false,
    val showWallpaper: Boolean = true,
)

    // Adds [packageName] to the favourites, or removes it if it is one. Starts from [suggested] if the user has
    // not chosen any, and drops apps missing from [installed], which would use up places invisibly.
    fun withFavouriteToggled(packageName: String, suggested: List<String>, installed: Set<String>): HomeSettings
```

**`domain/model/AppBlockMode.kt`**

```kotlin
// Whether the ticked apps are the distracting ones, or the only ones that are not.
enum class AppBlockMode { BLOCK_SELECTED, ALLOW_ONLY_WHITELIST }
```

**`domain/model/BlockReason.kt`**

```kotlin
// The rule that blocked an app. [DecideBlockUseCase] documents which one wins.
enum class BlockKind { APP_LIMIT, FOCUS_SESSION, SCHEDULE, DAILY_LIMIT, BLOCK_LIST, PAUSE, REMOVAL }

// Why an app may not be opened right now, or for [BlockKind.REMOVAL], not be removed. [scheduleName] is
// only set for [BlockKind.SCHEDULE].
data class BlockReason(val kind: BlockKind, val scheduleName: String = "")
```

**`domain/model/FocusSession.kt`**

```kotlin
// A Pomodoro-style session. Only the start time and the plan are stored; the current phase is worked out
// from the clock, so it survives the app being killed or the phone restarting.
data class FocusSession(
    val startedAtMillis: Long,
    val focusMinutes: Int,
    val breakMinutes: Int,
    val rounds: Int,
)

    // The phase at [nowMillis]. A time before the start counts as the start.
    fun phaseAt(nowMillis: Long): SessionPhase

// What a session is doing: blocking, resting, or finished.
enum class PhaseKind { FOCUS, BREAK, DONE }

// One stretch of a session. [round] counts from 1.
data class SessionPhase(val kind: PhaseKind, val round: Int, val remainingMillis: Long, val totalMillis: Long)
```

**`domain/model/FocusSchedule.kt`**

```kotlin
// A weekly blocking window. When [endMinute] is before [startMinute] it runs past midnight.
data class FocusSchedule(
    val id: String,
    val name: String,
    val startMinute: Int,
    val endMinute: Int,
    val days: Set<DayOfWeek>,
    val enabled: Boolean = true,
)

    // Whether this schedule blocks at [now]. The start minute is included and the end minute is not.
    fun isActiveAt(now: LocalDateTime): Boolean

    // One line of text for storage. [decode] reads it back.
    fun encode(): String

    // Reads a line written by [encode], or returns null if it is damaged.
    fun decode(text: String): FocusSchedule?
```

**`domain/model/UsageSnapshot.kt`**

```kotlin
// Screen time on [day]. Whatever is decided from it, such as a lock, belongs to that day too.
data class UsageSnapshot(
    val totalForegroundMillis: Long = 0L,
    val usageByPackage: Map<String, Long> = emptyMap(),
    val unlockCount: Int = 0,
    val day: LocalDate = LocalDate.now(),
)

    // Whole minutes spent in [packageName], rounded down. Zero for an app that was not used.
    fun minutesFor(packageName: String): Int
```

**`domain/model/FrontScreen.kt`**

```kotlin
// The screen the user is looking at: its app, and the class of the screen itself.
data class FrontScreen(val packageName: String, val screenName: String)
```

**`domain/model/DailyRecord.kt`**

```kotlin
// One day of history. [limitMinutes] is null for days before FocusLite was tracking.
data class DailyRecord(val date: LocalDate, val minutes: Int, val unlocks: Int, val limitMinutes: Int?)

    // One line of text for storage. [decode] reads it back.
    fun encode(): String

    // Reads a line written by [encode], or returns null if it is damaged.
    fun decode(text: String): DailyRecord?
```

**`domain/model/InstalledApp.kt`**

```kotlin
// An app as the user knows it: its package and the name under its icon.
data class InstalledApp(val packageName: String, val label: String)
```

</details>

<details>
<summary><b>Repositories</b></summary>

What the rest of the app uses to read and change data. Get them from `context.appContainer`.

**Example**

```kotlin
val settings = context.appContainer.settingsRepository
settings.setAppLimit("com.instagram.android", minutes = 30)
settings.setAppLimit("com.instagram.android", minutes = null)   // removes it, unless the app is locked
settings.updateHome { it.copy(clockStyle = ClockStyle.FLIP) }
val current: FocusSettings = settings.observeSettings().first()

val usage = context.appContainer.usageRepository
if (usage.hasUsageAccessPermission()) {
    val today: UsageSnapshot = usage.queryTodayUsage()
    context.appContainer.statsRepository.record(today, current.dailyLimitMinutes)
}
val apps: List<InstalledApp> = context.appContainer.appsRepository.getBlockableApps()
```

**`AppContainer.kt`**

```kotlin
// Builds and holds the objects the whole app shares. Each one is created on first use.
class AppContainer(context: Context)
```

**`domain/repository/SettingsRepository.kt`**

```kotlin
// Everything the user has chosen. Changes are saved before the call returns, and throw an IOException if that
// fails.
interface SettingsRepository

    // The current settings, and again after each change.
    fun observeSettings(): Flow<FocusSettings>

    // Sets the limit for all apps together. Values below 1 become 1.
    suspend fun updateDailyLimit(minutes: Int): Unit

    // Turns blocking distracting apps at the daily limit on or off.
    suspend fun setLockModeEnabled(enabled: Boolean): Unit

    // Turns "always block distracting apps" on or off.
    suspend fun setPremiumEnabled(enabled: Boolean): Unit

    // Chooses whether the ticked apps are the blocked ones or the only allowed ones.
    suspend fun setBlockMode(mode: AppBlockMode): Unit

    // Adds the app to the blocked list, or removes it if it is there.
    suspend fun toggleBlockedPackage(packageName: String): Unit

    // Adds the app to the allowed list, or removes it if it is there.
    suspend fun toggleAllowedPackage(packageName: String): Unit

    // Forgets the day saved by [setDailyResetStamp].
    suspend fun clearDailyResetStamp(): Unit

    // Saves the day the midnight alarm last ran. Nothing reads this yet.
    suspend fun setDailyResetStamp(dateStamp: String): Unit

    // Null removes the limit. Does nothing if the app is already locked today.
    suspend fun setAppLimit(packageName: String, minutes: Int?): Unit

    // Locks apps until [day] ends, or not at all if it is over. There is deliberately no matching unlock.
    suspend fun lockOn(day: LocalDate, packages: Set<String>): Unit

    // Does nothing when turning it off while an app is locked.
    suspend fun setProtectLocks(enabled: Boolean): Unit

    // Saves when FocusLite became the home screen, or null if it is not.
    suspend fun setHomeSince(millis: Long?): Unit

    // Turns the breathing pause before distracting apps on or off.
    suspend fun setPauseEnabled(enabled: Boolean): Unit

    // Adds [schedule], or replaces the one with the same id.
    suspend fun saveSchedule(schedule: FocusSchedule): Unit

    // Removes the schedule with this [id], if there is one.
    suspend fun deleteSchedule(id: String): Unit

    // Saves the running session, or ends it when [session] is null.
    suspend fun setFocusSession(session: FocusSession?): Unit

    // Changes the home settings in one step, so changes made at the same moment are not lost.
    suspend fun updateHome(transform: (HomeSettings) -> HomeSettings): Unit
```

**`domain/repository/UsageRepository.kt`**

```kotlin
// Screen time, as measured by Android.
interface UsageRepository

    // Whether the user has granted usage access in Android's settings.
    fun hasUsageAccessPermission(): Boolean

    // Opens Android's usage access page.
    fun openUsageAccessSettings(): Unit

    // Empty when usage access has not been granted.
    suspend fun queryTodayUsage(): UsageSnapshot

    // Android only keeps the detailed events behind this for about a week.
    suspend fun queryUsageOn(date: LocalDate): UsageSnapshot

    // The screen in front now, or null if there is none. Reads events from [sinceMillis] on; [previous] is what
    // was in front then, and is returned if nothing has changed.
    suspend fun screenInFront(sinceMillis: Long, previous: FrontScreen?): FrontScreen?
```

**`domain/repository/StatsRepository.kt`**

```kotlin
// The history of daily totals, kept for a year.
interface StatsRepository

    // Oldest first.
    fun observeHistory(): Flow<List<DailyRecord>>

    // Stores today's totals, and fills in recent days the first time it runs each day.
    suspend fun record(today: UsageSnapshot, limitMinutes: Int): Unit

    // Foreground time per package over the last seven days, today included.
    suspend fun queryWeekByPackage(): Map<String, Long>
```

**`domain/repository/AppsRepository.kt`**

```kotlin
// The apps on the phone, and which of them FocusLite may block.
interface AppsRepository

    // Every app with a launcher icon, updated as apps are installed and removed.
    fun observeLaunchableApps(): Flow<List<InstalledApp>>

    // Every app with a launcher icon except FocusLite, sorted by name.
    suspend fun getLaunchableApps(): List<InstalledApp>

    // Launchable apps without essentials such as the dialer, which may never be blocked.
    suspend fun getBlockableApps(): List<InstalledApp>

    // Whether [packageName] is one of [getBlockableApps].
    suspend fun isBlockable(packageName: String): Boolean

    // Whether [packageName] is a launcher, FocusLite included.
    suspend fun isHomeApp(packageName: String): Boolean

    // Whether [screenName], a class name, is the home screen of a launcher other than FocusLite.
    suspend fun isOtherHomeScreen(packageName: String, screenName: String): Boolean

    // The dialer, or the screen shown during a call.
    suspend fun isCallApp(packageName: String): Boolean

    // Null if the phone has no browser, or asks each time which one to use.
    suspend fun defaultBrowser(): String?

    // Phone, messages, camera and browser, where the phone has them.
    suspend fun suggestFavourites(): List<String>
```

**`data/repository/SettingsRepositoryImpl.kt`**

```kotlin
// [SettingsRepository] on top of DataStore. Raises limits below one minute to one minute.
class SettingsRepositoryImpl(settingsDataSource: SettingsDataSource) : SettingsRepository
```

**`data/repository/UsageRepositoryImpl.kt`**

```kotlin
// [UsageRepository] on top of Android's usage events, counting only apps with a launcher icon.
class UsageRepositoryImpl(
    usageStatsDataSource: UsageStatsDataSource,
    installedAppsDataSource: InstalledAppsDataSource,
) : UsageRepository
```

**`data/repository/StatsRepositoryImpl.kt`**

```kotlin
// [StatsRepository] on top of the history file, filling gaps from Android's own usage events.
class StatsRepositoryImpl(
    historyDataSource: HistoryDataSource,
    usageRepository: UsageRepository,
) : StatsRepository
```

**`data/repository/AppsRepositoryImpl.kt`**

```kotlin
// [AppsRepository] on top of Android's package manager.
class AppsRepositoryImpl(installedAppsDataSource: InstalledAppsDataSource) : AppsRepository
```

</details>

<details>
<summary><b>Data sources</b></summary>

The only classes that touch files and Android's usage and package services. Use the repositories instead, except in tests. DataStore allows one `SettingsDataSource` and one `HistoryDataSource` per process.

**Example**

```kotlin
val settings: SettingsRepository = SettingsRepositoryImpl(SettingsDataSource(context))
val apps = InstalledAppsDataSource(context)
val usage: UsageRepository = UsageRepositoryImpl(UsageStatsDataSource(context), apps)
val browser: String? = apps.defaultBrowser()
```

**`data/datasource/SettingsDataSource.kt`**

```kotlin
// Every setting, kept in one DataStore file on the phone. Writes throw an IOException if the disk is full.
class SettingsDataSource(context: Context)

    // The current settings, and again after each change. Missing or unreadable values become their defaults.
    fun observeSettings(): Flow<FocusSettings>

    // Sets or (with null) removes an app's daily limit. An app already locked on [today] is left alone: the
    // lock has no way out until midnight, and this is where that rule is enforced.
    suspend fun setAppLimit(packageName: String, minutes: Int?, today: String): Unit

    // Locks [packages] until [day] ends. Does nothing if it is over, so a late check cannot lock the next day.
    suspend fun lockPackages(packages: Set<String>, day: LocalDate): Unit

    // Cannot be turned off while an app is locked, as that would be a way out of the lock.
    suspend fun setProtectLocks(enabled: Boolean, today: String): Unit

    // Saves when FocusLite became the home screen, or null if it is not.
    suspend fun setHomeSince(millis: Long?): Unit

    // Turns the breathing pause before distracting apps on or off.
    suspend fun setPauseEnabled(enabled: Boolean): Unit

    // Adds [schedule], or replaces the one with the same id.
    suspend fun saveSchedule(schedule: FocusSchedule): Unit

    // Removes the schedule with this [id], if there is one.
    suspend fun deleteSchedule(id: String): Unit

    // Saves the running session, or removes it when [session] is null.
    suspend fun setFocusSession(session: FocusSession?): Unit

    // Changes the home settings in one step, so changes made at the same moment are not lost.
    suspend fun updateHome(transform: (HomeSettings) -> HomeSettings): Unit

    // Saves the daily limit for all apps together, in minutes.
    suspend fun updateDailyLimit(minutes: Int): Unit

    // Turns blocking at the daily limit on or off.
    suspend fun setLockModeEnabled(enabled: Boolean): Unit

    // Turns "always block distracting apps" on or off.
    suspend fun setPremiumEnabled(enabled: Boolean): Unit

    // Chooses whether the ticked apps are the blocked ones or the only allowed ones.
    suspend fun setBlockMode(mode: AppBlockMode): Unit

    // Adds an app to the list used by [AppBlockMode.BLOCK_SELECTED], or removes it if it is there.
    suspend fun toggleBlockedPackage(packageName: String): Unit

    // Adds an app to the list used by [AppBlockMode.ALLOW_ONLY_WHITELIST], or removes it if it is there.
    suspend fun toggleAllowedPackage(packageName: String): Unit

    // Saves the day the midnight alarm last ran. Nothing reads this yet.
    suspend fun setDailyResetStamp(dateStamp: String): Unit

    // Forgets the day saved by [setDailyResetStamp].
    suspend fun clearDailyResetStamp(): Unit
```

**`data/datasource/HistoryDataSource.kt`**

```kotlin
// Daily totals, kept because Android itself forgets detailed usage after about a week.
class HistoryDataSource(context: Context)

    // All saved days, oldest first, again after every save. Entries that cannot be read are left out.
    fun observe(): Flow<List<DailyRecord>>

    // Replaces the whole history with [records], keeping only the latest [MAX_DAYS].
    suspend fun save(records: List<DailyRecord>): Unit
```

**`data/datasource/InstalledAppsDataSource.kt`**

```kotlin
// Reads installed apps from Android, and notices when apps are installed, updated or removed.
class InstalledAppsDataSource(context: Context)

    // Cached: this is read several times a minute, and loading every label is slow.
    suspend fun getLaunchableApps(): List<InstalledApp>

    // Packages that may never be blocked. Cached for a minute, or until an app changes.
    suspend fun getEssentialPackages(): EssentialPackages

    // Phone, messages, camera and browser, where the phone has them.
    suspend fun suggestFavourites(): List<String>

    // The browser that opens web links, or null if there is none or the phone asks each time.
    suspend fun defaultBrowser(): String?

// Apps that must never be blocked, or the phone could not make calls or be used at all.
class EssentialPackages(
    val homeApps: Set<String>,
    val otherHomeScreens: Set<Pair<String, String>>,
    val callApps: Set<String>,
    val all: Set<String>,
)
```

**`data/datasource/UsageStatsDataSource.kt`**

```kotlin
// Reads screen time from Android's usage events.
class UsageStatsDataSource(context: Context)

    // Whether the user has granted usage access in Android's settings.
    fun hasUsageAccessPermission(): Boolean

    // Opens Android's usage access page.
    fun openUsageAccessSettings(): Unit

    // Totals for [trackedPackages] between two times. Also reads the hours before, to find apps that were
    // already open at the start. Slow for a full day, so call it off the main thread.
    fun queryUsageEvents(startMillis: Long, endMillis: Long, trackedPackages: Set<String>): UsageSnapshot

    // The screen in front after the events since [sinceMillis], when [previous] was in front before them.
    fun screenInFront(sinceMillis: Long, previous: FrontScreen?): FrontScreen?
```

</details>

<details>
<summary><b>Services and guards</b></summary>

Background work, and the classes that answer questions for it.

**Example**

```kotlin
val guard = context.appContainer.focusGuard
val verdict = guard.check("com.instagram.android", isOpening = true)
if (verdict.block != null) {
    context.startActivity(BlockActivity.intent(context, "com.instagram.android", verdict.block))
}
guard.checkSite("instagram.com/reels")?.reason   // why the website is blocked, or null

FocusTrackingService.start(context)              // safe to call at any time
FocusAccessibilityService.isEnabled(context)     // false until the user turns it on
```

**`service/FocusGuard.kt`**

```kotlin
// The single place that answers "may this app be open right now?".
class FocusGuard(
    settingsRepository: SettingsRepository,
    usageRepository: UsageRepository,
    appsRepository: AppsRepository,
    pausePasses: PausePasses,
)

    // [recheckAfterMillis] is null when the app can never be blocked.
    data class Verdict(val block: BlockReason?, val recheckAfterMillis: Long?)

    // [isOpening] is false when re-checking an app that has been open for a while.
    suspend fun check(packageName: String, isOpening: Boolean): Verdict

    // A blocked website: the app it belongs to, the address that was open, and the rule that blocked it.
    data class SiteBlock(val packageName: String, val host: String, val reason: BlockReason)

    // Blocks an app's website whenever the app is blocked, even if it has been uninstalled.
    suspend fun checkSite(address: String): SiteBlock?

    // Records the lock, so it holds until midnight even if the limit is changed later. It belongs to the day the
    // usage was measured on, which may have just ended. If saving fails, the next check tries again, and until
    // then the usage itself still blocks the app.
    suspend fun lockAppsOverLimit(settings: FocusSettings, usage: UsageSnapshot): Unit
```

**`service/FocusTrackingService.kt`**

```kotlin
// Runs all day: records screen time, locks apps over their limit and announces focus session phases.
class FocusTrackingService : Service()

    // Starts the service, or makes a running one check again now. Safe to call at any time.
    fun start(context: Context): Unit
```

**`service/FrontAppWatcher.kt`**

```kotlin
// Blocks apps without accessibility access, by asking Android every second which app is in front. This is the
// normal way: Google Pay refuses to pay while an app it does not recognise has accessibility access. It steps
// aside while [FocusAccessibilityService] runs, which notices apps at once.
class FrontAppWatcher(
    context: Context,
    settingsRepository: SettingsRepository,
    usageRepository: UsageRepository,
    focusGuard: FocusGuard,
    onCouldNotCover: (packageName: String, blockScreen: Intent) -> Unit,
)

    // Watches until cancelled.
    suspend fun run(): Unit

    // Looks once, and returns how long to wait before looking again.
    suspend fun check(): Long
```

**`service/FocusAccessibilityService.kt`**

```kotlin
// Optional. Blocks apps the moment they open, blocks websites, and guards locks and the first home day. Without
// it, [FrontAppWatcher] blocks apps.
class FocusAccessibilityService : AccessibilityService()

    // Whether Android has started this service.
    fun isRunning(): Boolean

    // Gives up accessibility access. Only the user can turn it on again, in Android's settings.
    fun turnOff(): Unit

    // Turns the screen off. Returns false if the accessibility service is not running.
    fun lockScreen(): Boolean

    // Whether the user has turned this service on in Android's accessibility settings.
    fun isEnabled(context: Context): Boolean
```

**`service/RemovalGuard.kt`**

```kotlin
// While an app is locked for the day, spots attempts to remove it or FocusLite.
class RemovalGuard(context: Context, settingsRepository: SettingsRepository, appsRepository: AppsRepository)

    // System screens worth watching for as long as they are open.
    fun isWatched(packageName: String): Boolean

    // Whether there is anything to guard: an app is locked today and the user has not turned this off.
    suspend fun isOn(): Boolean

    // Returns the package that [root] is about to remove or switch off, or null.
    suspend fun packageBeingRemoved(root: AccessibilityNodeInfo, screenName: String): String?
```

**`service/HomeKeeper.kt`**

```kotlin
// Tracks when FocusLite became the home screen, so it can stay for its first full day.
class HomeKeeper(context: Context, settingsRepository: SettingsRepository)

    // Whether FocusLite is the phone's chosen home screen right now.
    fun isDefaultHome(): Boolean

    // Returns true if FocusLite has just become the home screen, which starts its first day.
    suspend fun beginIfNew(): Boolean

    // After the first day, forgets a home screen that was switched away, so a new choice counts afresh.
    suspend fun forgetIfLeft(): Unit

    // True if another home screen was picked before the first day was over.
    suspend fun leftEarly(): Boolean
```

**`service/PausePasses.kt`**

```kotlin
// Remembers which apps the user chose to open after the breathing pause. A pass lasts while the app is in
// use and for a few minutes after, so quickly switching apps does not pause again.
class PausePasses(now: () -> Long = System::currentTimeMillis)

    // Lets [packageName] open without a pause from now on, until its pass lapses.
    fun grant(packageName: String): Unit

    // Whether [packageName] may open without a pause.
    fun isValid(packageName: String): Boolean

    // Extends a pass that is still valid.
    fun touch(packageName: String): Unit
```

**`service/ScreenReader.kt`**

```kotlin
// The only code that reads what is on screen. It keeps nothing and sends nothing anywhere.
object ScreenReader

    // Whether the address bar of [packageName] can be read. Other browsers get round website blocks.
    fun isBrowser(packageName: String): Boolean

    // The address being shown, or null if it is hidden or still being typed.
    fun address(browser: String, root: AccessibilityNodeInfo?): String?

    // All visible text under [root], from the top level down, looking at no more than [MAX_NODES] views.
    fun texts(root: AccessibilityNodeInfo): List<String>
```

**`service/BootCompletedReceiver.kt`**

```kotlin
// Starts tracking again after a restart, and after an app update, which stops everything.
class BootCompletedReceiver : BroadcastReceiver()
```

**`service/MidnightResetReceiver.kt`**

```kotlin
// Runs just after midnight, and starts tracking again in case it had stopped.
class MidnightResetReceiver : BroadcastReceiver()
```

</details>

<details>
<summary><b>View models and app entry points</b></summary>

State and actions for the screens. Functions that change a setting return at once and save in the background.

**Example**

```kotlin
val viewModel = FocusViewModel(context.applicationContext as Application)
viewModel.open(Screen.APP_LIMITS)
viewModel.setAppLimit("com.instagram.android", minutes = 30)
viewModel.startSession(focusMinutes = 25, breakMinutes = 5, rounds = 4)
viewModel.refresh()
val usedToday: Int? = viewModel.uiState.value.usage?.totalForegroundMinutes

context.startActivity(MainActivity.intent(context, Screen.SCHEDULES))
```

**`viewmodel/FocusViewModel.kt`**

```kotlin
// Every screen in the app. The first four are the tabs, so their position matters.
enum class Screen {
    TODAY, FOCUS, STATS, SETTINGS, SET_LIMIT, APP_LIMITS, BLOCK_LIST, SCHEDULES, HOME_SETUP, HOME_SWITCH,
    CLOCK, FAVOURITES, SWIPE_LEFT, SWIPE_RIGHT
}

// State and actions of the app's own screens, including which one is open.
class FocusViewModel(application: Application) : AndroidViewModel(application)

    // Tabs replace whatever is open; other screens open on top and come back here.
    fun open(screen: Screen): Unit

    // Closes the current screen. The last tab goes back to Today.
    fun back(): Unit

    // Called repeatedly while the app is on screen.
    suspend fun refresh(): Unit

    // Adds up the last seven days per app. Reads seven days of events, so it only runs when needed.
    suspend fun loadWeek(): Unit

    // Opens Android's usage access page.
    fun openUsageAccessSettings(): Unit

    // Opens Android's "Display over other apps" page, which also decides whether the block screen may open.
    fun openCoverAppsSettings(): Unit

    // Gives up accessibility access, so that payment apps work. Blocking apps goes on without it.
    fun turnOffAccessibility(): Unit

    // Opens Android's accessibility page.
    fun openAccessibilitySettings(): Unit

    // Opens Android's notification page for FocusLite.
    fun openNotificationSettings(): Unit

    // Opens Android's page for choosing the home screen.
    fun openHomeAppSettings(): Unit

    // Lets the user pick a wallpaper with any app that offers them.
    fun chooseWallpaper(): Unit

    // Makes the home wallpaper black, and says whether that worked.
    fun usePlainWallpaper(): Unit

    // Saves the daily limit and closes the screen it was set on.
    fun saveDailyLimit(minutes: Int): Unit

    // Turns blocking distracting apps at the daily limit on or off.
    fun setLockModeEnabled(enabled: Boolean): Unit

    // Turns "always block distracting apps" on or off.
    fun setPremiumEnabled(enabled: Boolean): Unit

    // Turns uninstall protection on or off. It stays on while an app is locked.
    fun setProtectLocks(enabled: Boolean): Unit

    // Turns the breathing pause before distracting apps on or off.
    fun setPauseEnabled(enabled: Boolean): Unit

    // Chooses whether the ticked apps are the blocked ones or the only allowed ones.
    fun setBlockMode(mode: AppBlockMode): Unit

    // Ticks or unticks an app in the list of the current block mode.
    fun toggleListedPackage(packageName: String): Unit

    // Sets an app's daily limit, or removes it when [minutes] is null.
    fun setAppLimit(packageName: String, minutes: Int?): Unit

    // Adds [schedule], or replaces the one with the same id.
    fun saveSchedule(schedule: FocusSchedule): Unit

    // Removes the schedule with this [id].
    fun deleteSchedule(id: String): Unit

    // Starts a focus session now, with a break between rounds.
    fun startSession(focusMinutes: Int, breakMinutes: Int, rounds: Int): Unit

    // Ends the running focus session early.
    fun endSession(): Unit

    // Changes the home settings in one step.
    fun updateHome(transform: (HomeSettings) -> HomeSettings): Unit
```

**`ui/state/AppUiState.kt`**

```kotlin
// Which of the phone's own settings FocusLite still needs.
data class SetupStatus(
    val usageAccess: Boolean = true,
    val coverApps: Boolean = true,
    val accessibility: Boolean = true,
    val notifications: Boolean = true,
    val defaultHome: Boolean = true,
)

// Everything the app's own screens draw.
data class AppUiState(
    val screen: Screen = Screen.TODAY,
    val settings: FocusSettings = FocusSettings(),
    val apps: List<InstalledApp> = emptyList(),
    val blockableApps: List<InstalledApp> = emptyList(),
    val suggestedFavourites: List<String> = emptyList(),
    val setup: SetupStatus = SetupStatus(),
    val usage: UsageSnapshot? = null,
    val history: List<DailyRecord> = emptyList(),
    val weekByPackage: Map<String, Long>? = null,
)

    // Whether [packageName] may get a limit, or a different one: not an essential app, and not locked now.
    fun canLimit(packageName: String): Boolean

    // The name of an app, or its package name if it is no longer installed.
    fun labelOf(packageName: String): String
```

**`ui/home/HomeViewModel.kt`**

```kotlin
// What the home screen can say about today's screen time.
sealed interface HomeUsage

    // Not read yet.
    data object Loading : HomeUsage

    // The user has not granted usage access.
    data object NoAccess : HomeUsage

    // Screen time today, in whole [minutes], and [byApp] in minutes per package.
    data class Ready(val minutes: Int, val byApp: Map<String, Int> = emptyMap()) : HomeUsage

// Everything the home screen draws. [favourites] holds installed apps only.
data class HomeUiState(
    val settings: FocusSettings,
    val apps: List<InstalledApp>,
    val favourites: List<InstalledApp>,
    val usage: HomeUsage,
    val blockable: Set<String> = emptySet(),
    val accessibility: Boolean = false,
)

    // Whether [packageName] is locked for today.
    fun isLocked(packageName: String): Boolean

// State and actions of the home screen.
class HomeViewModel(application: Application) : AndroidViewModel(application)

    // Reads today's screen time again.
    suspend fun refreshUsage(): Unit

    // Applies the blocking rules first, so they work here even without the accessibility service.
    fun openApp(packageName: String): Unit

    // Adds an app to the favourites, or removes it.
    fun toggleFavourite(packageName: String): Unit

    // Sets an app's daily limit, or removes it when [minutes] is null. Locks the app now if it is over already.
    fun setAppLimit(packageName: String, minutes: Int?): Unit

    // Opens Android's page about an app, where it can be uninstalled.
    fun openAppInfo(packageName: String): Unit

    // Searches Google for [query] in the default browser, unless that browser is blocked right now.
    fun searchWeb(query: String): Unit

    // Returns false if the accessibility service, which does the locking, is off.
    fun lockPhone(): Boolean
```

**`FocusLiteApplication.kt`**

```kotlin
// The application object. It owns the one [AppContainer].
class FocusLiteApplication : Application()
```

**`MainActivity.kt`**

```kotlin
// The app itself: hosts [AppNavigation], and opens the screen named in the intent, if any.
class MainActivity : ComponentActivity()

    // Returns an intent that opens the app on [screen], from any context.
    fun intent(context: Context, screen: Screen): Intent
```

**`ui/home/HomeActivity.kt`**

```kotlin
// The phone's home screen, once the user picks FocusLite as the default launcher.
class HomeActivity : ComponentActivity()
```

**`ui/block/BlockActivity.kt`**

```kotlin
// Covers a blocked app. Every way out leads to the home screen, never back to the app.
class BlockActivity : ComponentActivity()

    // Returns an intent that covers a blocked website open in [browser].
    fun siteIntent(context: Context, site: FocusGuard.SiteBlock, browser: String): Intent

    // Returns an intent that covers [packageName] and shows [reason].
    fun intent(context: Context, packageName: String, reason: BlockReason): Intent
```

</details>

<details>
<summary><b>Screens</b></summary>

Compose functions. Most take plain state and callbacks, so they can be tested without a view model.

**Example**

```kotlin
FocusLiteTheme {
    SetLimitScreen(currentLimitMinutes = 120, onSave = { minutes -> println(minutes) }, onBack = {})
}
```

**`ui/AppNavigation.kt`**

```kotlin
// Shows the current screen with the tab bar, and refreshes the data while the app is open.
@Composable fun AppNavigation(viewModel: FocusViewModel): Unit
```

**`ui/DashboardScreen.kt`**

```kotlin
// The Today tab: what is left to set up, today's screen time, the limits and the most used apps.
@Composable fun DashboardScreen(state: AppUiState, viewModel: FocusViewModel): Unit

// "1 day" or "3 days".
fun formatDays(days: Int): String

// A number with a label under it.
@Composable fun StatTile(label: String, value: String, modifier: Modifier = Modifier): Unit

// An app with its time, and a bar showing that time next to the most-used app. [onClick] opens its limit.
@Composable fun UsageBarRow(
    packageName: String,
    label: String,
    minutes: Int,
    fraction: Float,
    locked: Boolean = false,
    onClick: (() -> Unit)? = null,
): Unit
```

**`ui/FocusScreen.kt`**

```kotlin
// The Focus tab: plans a session or shows the running one, and sets which apps distract and when they are
// blocked.
@Composable fun FocusScreen(
    state: AppUiState,
    onStart: (focusMinutes: Int, breakMinutes: Int, rounds: Int) -> Unit,
    onEnd: () -> Unit,
    onOpen: (Screen) -> Unit,
    onPauseChange: (Boolean) -> Unit,
    onAlwaysBlockChange: (Boolean) -> Unit,
): Unit

// A few words on which apps count as distracting, for use beside a setting.
fun distractingSummary(settings: FocusSettings): String
```

**`ui/StatsScreen.kt`**

```kotlin
// The Stats tab: the last seven days, streaks and the most used apps. Calls [onLoadWeek] once a day.
@Composable fun StatsScreen(
    state: AppUiState,
    onLoadWeek: suspend () -> Unit,
    onSetLimit: (String, Int?) -> Unit,
    onOpenUsageAccess: () -> Unit,
): Unit
```

**`ui/AccessibilityConsent.kt`**

```kotlin
// Returns what to do when the user taps "Accessibility". While it is off, this first says what the access is
// for and what it costs, and opens Android's page only if the user agrees. While it is on, it offers to turn it
// off.
@Composable fun rememberAccessibilityRequest(
    isOn: Boolean,
    onOpenSettings: () -> Unit,
    onTurnOff: () -> Unit,
): () -> Unit
```

**`ui/SettingsScreen.kt`**

```kotlin
// The Settings tab: the home screen, protection of locks, and permissions.
@Composable fun SettingsScreen(state: AppUiState, viewModel: FocusViewModel): Unit
```

**`ui/SetLimitScreen.kt`**

```kotlin
// Sets the daily limit for all apps together.
@Composable fun SetLimitScreen(currentLimitMinutes: Int, onSave: (Int) -> Unit, onBack: () -> Unit): Unit

// Picks a number of minutes from [step] to [max] in jumps of [step], by dragging or with the two buttons.
@Composable fun MinuteSlider(
    minutes: Int,
    onChange: (Int) -> Unit,
    step: Int,
    max: Int,
    label: String,
    modifier: Modifier = Modifier,
): Unit
```

**`ui/AppLimitsScreen.kt`**

```kotlin
// Sets a daily limit per app. [onSetLimit] gets null minutes when a limit is removed.
@Composable fun AppLimitsScreen(state: AppUiState, onSetLimit: (String, Int?) -> Unit, onBack: () -> Unit): Unit
```

**`ui/LimitDialog.kt`**

```kotlin
// Returns a function that opens [LimitDialog] for an app. [onSetLimit] gets null minutes when a limit is
// removed.
@Composable fun rememberLimitEditor(state: AppUiState, onSetLimit: (String, Int?) -> Unit): (String) -> Unit

// Sets, changes or removes one app's daily limit. Without [accessibility], websites and uninstalling cannot be
// blocked, so nothing is promised about them.
@Composable fun LimitDialog(
    app: InstalledApp,
    currentLimit: Int?,
    usedToday: Int,
    accessibility: Boolean,
    protectLocks: Boolean,
    onSave: (Int?) -> Unit,
    onDismiss: () -> Unit,
): Unit
```

**`ui/AppSelectionScreen.kt`**

```kotlin
// Chooses the distracting apps, as a list to block or a list to allow.
@Composable fun AppSelectionScreen(
    apps: List<InstalledApp>,
    settings: FocusSettings,
    onTogglePackage: (String) -> Unit,
    onModeChanged: (AppBlockMode) -> Unit,
    onBack: () -> Unit,
): Unit
```

**`ui/SchedulesScreen.kt`**

```kotlin
// Lists, adds, edits and deletes the weekly blocking times.
@Composable fun SchedulesScreen(
    settings: FocusSettings,
    onSave: (FocusSchedule) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
): Unit
```

**`ui/HomeSetupScreens.kt`**

```kotlin
// Settings for the home screen: layout, background and gestures.
@Composable fun HomeSetupScreen(state: AppUiState, viewModel: FocusViewModel): Unit

// Switches between FocusLite's home screen and the phone's own.
@Composable fun HomeSwitchScreen(state: AppUiState, onOpenHomeSettings: () -> Unit, onBack: () -> Unit): Unit

// Swipes through the clocks, each showing the real time, and sets clock options.
@Composable fun ClockPickerScreen(
    home: HomeSettings,
    onUpdate: ((HomeSettings) -> HomeSettings) -> Unit,
    onBack: () -> Unit,
): Unit

// Chooses up to [HomeSettings.MAX_FAVOURITES] apps for the home screen.
@Composable fun FavouritesScreen(
    state: AppUiState,
    onUpdate: ((HomeSettings) -> HomeSettings) -> Unit,
    onBack: () -> Unit,
): Unit

// Chooses the app a swipe opens. [onSelect] gets null for "Nothing".
@Composable fun SwipeAppScreen(
    title: String,
    apps: List<InstalledApp>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onBack: () -> Unit,
): Unit
```

**`ui/home/HomeScreen.kt`**

```kotlin
// What can be done with an app on the home screen, each by package name.
class AppActions(
    val open: (String) -> Unit,
    val toggleFavourite: (String) -> Unit,
    val setLimit: (String, Int?) -> Unit,
    val showInfo: (String) -> Unit,
)

// The launcher: clock, time left today, favourites, gestures and the searchable list of all apps.
@Composable fun HomeScreen(
    state: HomeUiState,
    appListOpen: Boolean,
    onAppListOpenChange: (Boolean) -> Unit,
    actions: AppActions,
    onSearchWeb: (String) -> Unit,
    onLockPhone: () -> Unit,
    onOpenScreen: (Screen) -> Unit,
): Unit
```

**`ui/home/HomeBackground.kt`**

```kotlin
// Puts the home screen on the phone's wallpaper, or on a plain background. On the wallpaper it fades in
// each time it opens. The phone shows the same wallpaper while the user swipes home, so the picture stays
// put and only the clock and apps appear.
@Composable fun HomeBackground(onWallpaper: Boolean, visible: Boolean, content: @Composable () -> Unit): Unit
```

**`ui/block/BlockScreens.kt`**

```kotlin
// Says why an app, or the website [host], is blocked. [onNewTab] adds a way out for browsers.
@Composable fun BlockedScreen(
    appName: String,
    packageName: String,
    reason: BlockReason,
    settings: FocusSettings,
    onLeave: () -> Unit,
    host: String? = null,
    onNewTab: (() -> Unit)? = null,
): Unit

// Asks for ten seconds of patience before [onOpen] can be chosen.
@Composable fun PauseScreen(appName: String, onOpen: () -> Unit, onLeave: () -> Unit): Unit
```

</details>

<details>
<summary><b>Building blocks and clocks</b></summary>

Shared parts of the screens.

**Example**

```kotlin
var pause by remember { mutableStateOf(false) }
FocusLiteTheme {
    Section(title = "Distracting apps") {
        SwitchRow("Pause before opening", checked = pause, onCheckedChange = { pause = it })
        LinkRow("Schedules", onClick = {}, value = "2 on")
    }
    Clock(ClockStyle.FLIP, use24Hour = true, showSeconds = false)
}
```

**`ui/theme/Theme.kt`**

```kotlin
// FocusLite's black, white and grey look. [clearStatusBar] lets the wallpaper show behind the status bar.
@Composable fun FocusLiteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    clearStatusBar: Boolean = false,
    content: @Composable () -> Unit,
): Unit
```

**`ui/components/Components.kt`**

```kotlin
// A screen opened from another one: back arrow, title, then [content].
@Composable fun SubScreen(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
): Unit

// A titled group of rows.
@Composable fun Section(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
): Unit

// A row that opens something, with an optional second line and a current [value] at the end.
@Composable fun LinkRow(
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    value: String? = null,
): Unit

// A row that turns something on or off. The whole row can be tapped.
@Composable fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
): Unit

// One of a few options to pick from. The chosen one is filled, so it stands out without any colour.
@Composable fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit): Unit

// Shown instead of a list when a search finds nothing.
@Composable fun NoMatches(query: String): Unit

// A search box with a clear button. [onSearch] runs when the keyboard's search key is pressed.
@Composable fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search apps",
    onSearch: (() -> Unit)? = null,
): Unit
```

**`ui/components/AppIcon.kt`**

```kotlin
// An app's icon in grey, loaded in the background. Stays empty if the app is not installed.
@Composable fun AppIcon(packageName: String, modifier: Modifier = Modifier): Unit

// Icon, name and an optional second line. The caller adds any click handling to [modifier].
@Composable fun AppRow(
    packageName: String,
    label: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable () -> Unit = {},
): Unit
```

**`ui/components/ProgressRing.kt`**

```kotlin
// A thin ring filled clockwise to [progress] (0 to 1), sweeping in when it first appears.
@Composable fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    diameter: Dp = 248.dp,
    content: @Composable BoxScope.() -> Unit,
): Unit
```

**`ui/components/TabScreen.kt`**

```kotlin
// One of the four main screens: a large title over scrolling content.
@Composable fun TabScreen(title: String, content: @Composable ColumnScope.() -> Unit): Unit
```

**`ui/clock/Clock.kt`**

```kotlin
// Draws the current time in any [style]. The clock picker previews use this same function.
@Composable fun Clock(
    style: ClockStyle,
    use24Hour: Boolean,
    showSeconds: Boolean,
    modifier: Modifier = Modifier,
): Unit
```

**`ui/clock/ClockTime.kt`**

```kotlin
// The current time, refreshed on each new minute or second, and only while on screen.
@Composable fun rememberCurrentTime(everySecond: Boolean): LocalDateTime

// The time as text to draw. [period] is AM or PM, and null for 24-hour time.
data class ClockText(val hour: String, val minute: String, val second: String, val period: String?)

// Splits [time] into the parts a digital clock draws.
fun clockTextOf(time: LocalTime, use24Hour: Boolean): ClockText
```

**`ui/clock/DigitalClocks.kt`**

```kotlin
// A digital clock in large, light digits on one line.
@Composable fun ThinClock(text: ClockText, showSeconds: Boolean): Unit

// A digital clock in evenly spaced digits on one line.
@Composable fun MonoClock(text: ClockText, showSeconds: Boolean): Unit

// A digital clock with bold hours above light minutes.
@Composable fun StackedClock(text: ClockText, showSeconds: Boolean): Unit

// A digital clock drawn as a grid of lit and unlit dots, using [DotFont].
@Composable fun DotMatrixClock(text: ClockText, showSeconds: Boolean): Unit
```

**`ui/clock/AnalogClocks.kt`**

```kotlin
// An analog clock with nothing but its hands.
@Composable fun HandsClock(time: LocalTime, showSeconds: Boolean): Unit

// An analog clock with minute marks and slim hands.
@Composable fun TicksClock(time: LocalTime, showSeconds: Boolean): Unit

// An analog station clock. Its second hand sweeps, redrawing every frame while it is visible.
@Composable fun SwissClock(time: LocalTime, showSeconds: Boolean): Unit
```

**`ui/clock/FlipClock.kt`**

```kotlin
// A digital clock on split cards that turn over as digits change.
@Composable fun FlipClock(text: ClockText, showSeconds: Boolean): Unit
```

**`ui/clock/DotFont.kt`**

```kotlin
// A 5x7 dot font for the digits, plus a one-column colon. '#' is a lit dot.
object DotFont

    // Rows of lit and unlit dots for [text], with one empty column between characters.
    fun render(text: String): List<List<Boolean>>
```

</details>

<details>
<summary><b>Utilities</b></summary>

Dates, times and opening other apps.

**Example**

```kotlin
formatMinutes(125)                                 // "2h 5m"
formatCountdown(1_499_001)                         // "25:00"
formatMinuteOfDay(570, use24Hour = false)          // "9:30 AM"
todayStamp()                                       // "2026-12-24"

val opened: Boolean = context.launchApp("com.android.settings")
context.searchGoogle("weather", browser = null)    // null uses the default browser
```

**`util/TimeUtils.kt`**

```kotlin
// Today's date as text, such as "2026-01-31". Locks are stored under this.
fun todayStamp(zoneId: ZoneId = ZoneId.systemDefault()): String

// When [date] begins, in milliseconds. Correct on days when the clocks change.
fun startOfDayMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long

// When tomorrow begins, in milliseconds.
fun nextMidnightMillis(zoneId: ZoneId = ZoneId.systemDefault()): Long

// "45m", "2h" or "2h 5m".
fun formatMinutes(totalMinutes: Int): String

// "24:59", rounded up so a fresh timer shows its full length and never sits on 00:00.
fun formatCountdown(millis: Long): String

// "today at 21:05", "tomorrow at 09:40" or, further away, "Friday at 09:40".
fun formatDayAndTime(millis: Long, use24Hour: Boolean, zoneId: ZoneId = ZoneId.systemDefault()): String

// A time of day such as "09:30" or "9:30 AM". [minuteOfDay] must be from 0 to 1439.
fun formatMinuteOfDay(minuteOfDay: Int, use24Hour: Boolean): String
```

**`util/StorageErrors.kt`**

```kotlin
// Runs [save] and returns whether it worked. A full disk must not end the process, which is also the phone's
// home screen. [what] completes the sentence "Could not ..." in the log.
suspend fun trySaving(what: String, save: suspend () -> Unit): Boolean

// Saves something the user just changed, and tells them if that failed.
suspend fun Context.saveOrWarn(save: suspend () -> Unit): Unit

// Keeps trying to read, instead of ending the process with the error.
fun <T> Flow<T>.retryReading(): Flow<T>
```

**`util/AppLauncher.kt`**

```kotlin
// Opens an app like its launcher icon would. Returns false if it is gone or disabled.
fun Context.launchApp(packageName: String): Boolean

// Searches Google in [browser], or in whichever app handles web links if that is null.
fun Context.searchGoogle(query: String, browser: String?): Boolean

// Opens [url] in [browser], or in the default app if that is null. Returns false if nothing can open it.
fun Context.openWebPage(url: String, browser: String?): Boolean

// Opens a page of Android's settings, or the main settings with a hint if this phone does not have that page.
fun Context.openSettingsPage(page: Intent): Unit

// Shows the phone's home screen, whichever launcher that is.
fun Context.goHome(): Unit
```

**`util/PlainWallpaper.kt`**

```kotlin
// Makes the home wallpaper plain black, like FocusLite's background. With swipe navigation, the phone's
// own launcher runs the swipe home and shows the wallpaper until FocusLite opens, so any picture there
// appears as a flash. The lock screen is left alone. Returns false if refused.
fun Context.setPlainWallpaper(): Boolean
```

</details>

## Troubleshooting

| Problem | Try this |
|---|---|
| Screen time stays at zero | Allow usage access from the Today tab. Usage before that day may be incomplete. |
| Google Pay or another payment app refuses to pay | Turn off accessibility for FocusLite and restart the phone. See [Payment apps](#payment-apps). |
| Apps are not blocked | Check **Usage access** and **Cover blocked apps** under **Settings** in FocusLite. Then check that the app is ticked under **Focus > Choose apps**, or has a limit. |
| "Restricted setting" when allowing something | Open FocusLite's info page, tap **⋮**, then **Allow restricted settings**. |
| Tracking or blocking stops after a while | The phone is closing the app to save power. Set FocusLite's battery use to **Unrestricted**. |
| A website still opens | Website blocking needs accessibility access. Only Chrome, Chrome Beta, Samsung Internet, Firefox, Edge, Brave, Vivaldi, Opera and DuckDuckGo are supported, and only for well-known apps. |
| An app is locked and I need it | It opens at midnight. There is no other way, as explained under [Locks](#locks). |
| My old home screen flashes up when I swipe home | Use **Settings > Favourites, wallpaper and gestures > Use a plain black wallpaper**. |
| I cannot switch back to another home screen | FocusLite stays for the first 24 hours after you choose it. |
| Lint fails with only "25.0.4" | You are on JDK 25. Set `JAVA_HOME` to JDK 21. |
| "SDK location not found" | Create `local.properties`, as shown in [Setup](#setup). |
| The Gradle daemon disappears during tests | The computer ran out of memory. Close other programs and leave out `-PtestForks`. |
| A test says "seems to be fixed" | You fixed a known bug. Remove its `knownBug` wrapper and keep the check. |

## More documents

- [CONTRIBUTING.md](CONTRIBUTING.md): code style, tests, commits and pull requests
- [docs/AUDIT.md](docs/AUDIT.md): 40 known problems, by severity
- [docs/REFACTORING_PLAN.md](docs/REFACTORING_PLAN.md): the five most useful structural changes
- [docs/SECURITY_REVIEW.md](docs/SECURITY_REVIEW.md): dependencies, vulnerabilities and Google Play rules
- [docs/FEATURE_SPECS.md](docs/FEATURE_SPECS.md): three proposed features

## License

No license has been chosen yet, so all rights are reserved by the author.
