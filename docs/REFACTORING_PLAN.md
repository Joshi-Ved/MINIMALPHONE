# Refactoring plan

Five structural changes, chosen because each removes the *cause* of several findings in [AUDIT.md](AUDIT.md). They are listed in the order I would do them.

| | Change | Fixes | Effort | Risk |
|---|---|---|---|---|
| 1 | Store settings through one `update` function | 05, part of 18 | M | Medium: saved data |
| 2 | One dated, shared reading of screen time | 03, 04, 10, 15 | M | Medium: every limit depends on it |
| 3 | One tracking loop that survives errors | 01 in the tracker, 14, 19, 27 | S | Low |
| 4 | Window events handled in order | 02, 39, 01 for window events | S | Medium: needs trying on phones |
| 5 | View models that receive what they need | 13, 01 on the screens, part of 32 | M | Low |

**None of these refactorings has been applied to the app.** AUDIT-01, 02, 03, 04, 07 and 08 have since been fixed with smaller, direct changes, so the "Fixes" column shows what each refactoring would also have solved. The code below starts from commit `9772c66`: before applying it, carry over `trySaving`, `heldLocks`, `homeHeldUntil` and the consent screen. It was built and tested in a separate copy, with all five changes together:

- In the full run, 174 of 175 tests passed. The other compared against a reading without a date, and passes after a one-line change to the test.
- The tests that pin AUDIT-02, 04, 05, 10 and 13 passed without their `knownBug` wrapper, and so did a new test for AUDIT-03. For AUDIT-10 the test had to name the two screens, as the new model needs.
- It was not tried on a phone.

On its own, the plan leaves AUDIT-01 open in places these changes do not touch: `MidnightResetReceiver`, `HomeViewModel`, `HomeActivity`, and the watchers' own coroutines.

---

## 1. Store settings through one `update` function

### Problem
Each setting is written out in five places: the `SettingsRepository` interface, `SettingsRepositoryImpl`, `SettingsDataSource`, its key, and the reading code. The test fake is a sixth. Adding one switch means editing all of them.

The rules are in the wrong layer too. "A locked app keeps its limit" is a rule of the app, but it is in the storage class, so the fake has to repeat it and can drift away from it.

Because every function chooses how it writes, some choose badly. The toggles read first and write later, and lose changes made in between (AUDIT-05).

### Target
```text
now:    interface with 18 functions -> implementation with 18 -> data source with 18
after:  SettingsRepository.update { settings -> newSettings }  -> data source writes what changed
        rules are functions of FocusSettings: withAppLimit, withLocks, withProtectLocks
```
The named functions stay in the interface as one-line defaults, so **no caller changes**. An implementation, or a fake, has only two functions left to write.

### Files
| File | Change |
|---|---|
| `data/datasource/SettingsDataSource.kt` | 17 writing functions become `update` |
| `domain/repository/SettingsRepository.kt` | Adds `update` and `lockOn`, and gives the rest default bodies |
| `data/repository/SettingsRepositoryImpl.kt` | Shrinks to two functions |
| `domain/model/FocusSettings.kt` | Gains the lock rules |
| `Fakes.kt`, `SettingsRepositoryTest.kt` | The fake shrinks. One test uses `update`. |

<details>
<summary><b><code>data/datasource/SettingsDataSource.kt</code> after the change</b></summary>

```kotlin
/** Every setting, kept in one DataStore file on the phone. Writes throw an IOException if the disk is full. */
class SettingsDataSource(private val context: Context) {

    private val dataStore = PreferenceDataStoreFactory.create(
        // A damaged file would otherwise crash the app, and so the home screen, at every start.
        corruptionHandler = ReplaceFileCorruptionHandler { damage ->
            Log.e(TAG, "Settings were damaged and have been reset", damage)
            emptyPreferences()
        },
    ) {
        context.preferencesDataStoreFile("focuslite_settings")
    }

    private object Keys {
        val DAILY_LIMIT_MINUTES = intPreferencesKey("daily_limit_minutes")
        val LOCK_MODE_ENABLED = booleanPreferencesKey("lock_mode_enabled")
        val PREMIUM_ENABLED = booleanPreferencesKey("premium_enabled")
        val BLOCK_MODE = stringPreferencesKey("block_mode")
        val BLOCKED_PACKAGES = stringSetPreferencesKey("blocked_packages")
        val ALLOWED_PACKAGES = stringSetPreferencesKey("allowed_packages")
        val LAST_RESET_DATE = stringPreferencesKey("last_reset_date")

        val APP_LIMITS = stringSetPreferencesKey("app_limits")
        val LOCKED_DAY = stringPreferencesKey("locked_day")
        val LOCKED_PACKAGES = stringSetPreferencesKey("locked_packages")
        val PROTECT_LOCKS = booleanPreferencesKey("protect_locks")
        val HOME_SINCE = longPreferencesKey("home_since")
        val PAUSE_ENABLED = booleanPreferencesKey("pause_enabled")
        val SCHEDULES = stringSetPreferencesKey("schedules")

        val SESSION_STARTED_AT = longPreferencesKey("session_started_at")
        val SESSION_FOCUS_MINUTES = intPreferencesKey("session_focus_minutes")
        val SESSION_BREAK_MINUTES = intPreferencesKey("session_break_minutes")
        val SESSION_ROUNDS = intPreferencesKey("session_rounds")

        val CLOCK_STYLE = stringPreferencesKey("clock_style")
        val CLOCK_24_HOUR = booleanPreferencesKey("clock_24_hour")
        val CLOCK_SECONDS = booleanPreferencesKey("clock_seconds")
        val CLOCK_DATE = booleanPreferencesKey("clock_date")
        val FAVOURITES = stringPreferencesKey("favourites")
        val SWIPE_LEFT = stringPreferencesKey("swipe_left_package")
        val SWIPE_RIGHT = stringPreferencesKey("swipe_right_package")
        val DOUBLE_TAP_LOCK = booleanPreferencesKey("double_tap_lock")
        val SHOW_WALLPAPER = booleanPreferencesKey("show_wallpaper")
    }

    /** The current settings, and again after each change. Missing or unreadable values become their defaults. */
    fun observeSettings(): Flow<FocusSettings> = dataStore.data.map(::read)

    private fun read(preferences: Preferences) = FocusSettings(
        dailyLimitMinutes = (preferences[Keys.DAILY_LIMIT_MINUTES] ?: 120).coerceAtLeast(1),
        lockModeEnabled = preferences[Keys.LOCK_MODE_ENABLED] ?: true,
        premiumEnabled = preferences[Keys.PREMIUM_ENABLED] ?: false,
        blockMode = runCatching {
            AppBlockMode.valueOf(preferences[Keys.BLOCK_MODE] ?: AppBlockMode.BLOCK_SELECTED.name)
        }.getOrDefault(AppBlockMode.BLOCK_SELECTED),
        blockedPackages = preferences[Keys.BLOCKED_PACKAGES] ?: emptySet(),
        allowedPackages = preferences[Keys.ALLOWED_PACKAGES] ?: emptySet(),
        lastResetDate = preferences[Keys.LAST_RESET_DATE] ?: "",
        appLimits = readAppLimits(preferences),
        lockedDay = preferences[Keys.LOCKED_DAY] ?: "",
        lockedPackages = preferences[Keys.LOCKED_PACKAGES] ?: emptySet(),
        protectLocks = preferences[Keys.PROTECT_LOCKS] ?: true,
        homeSinceMillis = preferences[Keys.HOME_SINCE],
        pauseEnabled = preferences[Keys.PAUSE_ENABLED] ?: false,
        schedules = readSchedules(preferences),
        focusSession = readSession(preferences),
        home = readHome(preferences),
    )

    private fun readAppLimits(preferences: Preferences): Map<String, Int> =
        preferences[Keys.APP_LIMITS].orEmpty().mapNotNull { entry ->
            val minutes = entry.substringAfter('=', "").toIntOrNull() ?: return@mapNotNull null
            entry.substringBefore('=') to minutes
        }.toMap()

    private fun readSchedules(preferences: Preferences): List<FocusSchedule> =
        preferences[Keys.SCHEDULES].orEmpty()
            .mapNotNull { text ->
                FocusSchedule.decode(text).also { if (it == null) Log.w(TAG, "Skipped a damaged schedule") }
            }
            .sortedWith(compareBy({ it.startMinute }, { it.id }))

    private fun readSession(preferences: Preferences): FocusSession? {
        return FocusSession(
            startedAtMillis = preferences[Keys.SESSION_STARTED_AT] ?: return null,
            focusMinutes = preferences[Keys.SESSION_FOCUS_MINUTES] ?: return null,
            breakMinutes = preferences[Keys.SESSION_BREAK_MINUTES] ?: return null,
            rounds = preferences[Keys.SESSION_ROUNDS] ?: return null,
        )
    }

    private fun readHome(preferences: Preferences) = HomeSettings(
        clockStyle = ClockStyle.entries.firstOrNull { it.name == preferences[Keys.CLOCK_STYLE] }
            ?: ClockStyle.DIGITAL_THIN,
        use24Hour = preferences[Keys.CLOCK_24_HOUR] ?: DateFormat.is24HourFormat(context),
        showSeconds = preferences[Keys.CLOCK_SECONDS] ?: false,
        showDate = preferences[Keys.CLOCK_DATE] ?: true,
        favourites = preferences[Keys.FAVOURITES]?.split(",")?.filter(String::isNotEmpty),
        swipeLeftPackage = preferences[Keys.SWIPE_LEFT],
        swipeRightPackage = preferences[Keys.SWIPE_RIGHT],
        doubleTapToLock = preferences[Keys.DOUBLE_TAP_LOCK] ?: false,
        showWallpaper = preferences[Keys.SHOW_WALLPAPER] ?: true,
    )

    /** Applies [transform] in one transaction, and writes only the parts it changed. */
    suspend fun update(transform: (FocusSettings) -> FocusSettings) {
        dataStore.edit { preferences ->
            val before = read(preferences)
            val after = transform(before)
            preferences.writeRules(before, after)
            preferences.writeLocks(before, after)
            if (after.focusSession != before.focusSession) preferences.writeSession(after.focusSession)
            // Until the user changes something here, the 24-hour setting follows the phone.
            if (after.home != before.home) preferences.writeHome(after.home)
        }
    }

    private fun MutablePreferences.writeRules(before: FocusSettings, after: FocusSettings) {
        if (after.dailyLimitMinutes != before.dailyLimitMinutes) set(Keys.DAILY_LIMIT_MINUTES, after.dailyLimitMinutes)
        if (after.lockModeEnabled != before.lockModeEnabled) set(Keys.LOCK_MODE_ENABLED, after.lockModeEnabled)
        if (after.premiumEnabled != before.premiumEnabled) set(Keys.PREMIUM_ENABLED, after.premiumEnabled)
        if (after.pauseEnabled != before.pauseEnabled) set(Keys.PAUSE_ENABLED, after.pauseEnabled)
        if (after.blockMode != before.blockMode) set(Keys.BLOCK_MODE, after.blockMode.name)
        if (after.blockedPackages != before.blockedPackages) set(Keys.BLOCKED_PACKAGES, after.blockedPackages)
        if (after.allowedPackages != before.allowedPackages) set(Keys.ALLOWED_PACKAGES, after.allowedPackages)
        if (after.lastResetDate != before.lastResetDate) set(Keys.LAST_RESET_DATE, after.lastResetDate)
        if (after.schedules != before.schedules) set(Keys.SCHEDULES, after.schedules.map { it.encode() }.toSet())
    }

    private fun MutablePreferences.writeLocks(before: FocusSettings, after: FocusSettings) {
        if (after.appLimits != before.appLimits) {
            set(Keys.APP_LIMITS, after.appLimits.map { (name, minutes) -> "$name=$minutes" }.toSet())
        }
        if (after.lockedDay != before.lockedDay) set(Keys.LOCKED_DAY, after.lockedDay)
        if (after.lockedPackages != before.lockedPackages) set(Keys.LOCKED_PACKAGES, after.lockedPackages)
        if (after.protectLocks != before.protectLocks) set(Keys.PROTECT_LOCKS, after.protectLocks)
        if (after.homeSinceMillis != before.homeSinceMillis) put(Keys.HOME_SINCE, after.homeSinceMillis)
    }

    private fun MutablePreferences.writeSession(session: FocusSession?) {
        put(Keys.SESSION_STARTED_AT, session?.startedAtMillis)
        put(Keys.SESSION_FOCUS_MINUTES, session?.focusMinutes)
        put(Keys.SESSION_BREAK_MINUTES, session?.breakMinutes)
        put(Keys.SESSION_ROUNDS, session?.rounds)
    }

    private fun MutablePreferences.writeHome(home: HomeSettings) {
        set(Keys.CLOCK_STYLE, home.clockStyle.name)
        set(Keys.CLOCK_24_HOUR, home.use24Hour)
        set(Keys.CLOCK_SECONDS, home.showSeconds)
        set(Keys.CLOCK_DATE, home.showDate)
        set(Keys.DOUBLE_TAP_LOCK, home.doubleTapToLock)
        set(Keys.SHOW_WALLPAPER, home.showWallpaper)
        put(Keys.FAVOURITES, home.favourites?.joinToString(","))
        put(Keys.SWIPE_LEFT, home.swipeLeftPackage)
        put(Keys.SWIPE_RIGHT, home.swipeRightPackage)
    }

    private fun <T> MutablePreferences.put(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else set(key, value)
    }

    private companion object {
        const val TAG = "SettingsDataSource"
    }
}
```

</details>

The interface then reads like this:

```kotlin
suspend fun update(transform: (FocusSettings) -> FocusSettings)

suspend fun toggleBlockedPackage(packageName: String) =
    update { it.copy(blockedPackages = it.blockedPackages.toggled(packageName)) }
suspend fun setAppLimit(packageName: String, minutes: Int?) =
    update { it.withAppLimit(packageName, minutes?.coerceAtLeast(1), todayStamp()) }
```

### Trade-offs
- **Gain:** a lost update is no longer possible, because there is only one way to write. The lock rules can be tested without Android. A new setting means editing three files instead of five.
- **Loss:** each write reads all settings first. That is a few hundred bytes already in memory.
- **Risk:** a mistake could lose saved settings. The keys and formats stay the same, and only changed groups are written. Before release, load a settings file from the current version and compare. The 24-hour setting must keep following the phone until the user changes something on the home screen, which is why `home` is written separately.

---

## 2. One dated, shared reading of screen time

### Problem
`UsageSnapshot` does not know its day. Code that uses it asks for "today" again, and around midnight gets a different answer. That can lock an app for a full day it was never used on (AUDIT-03).

Each of the four callers reads all events since midnight, as often as every second or two (AUDIT-15). An app opened before midnight has no event in that window, so it looks unused (AUDIT-04). And the running totals are kept per app, although Android reports each screen (AUDIT-10).

### Target
```text
UsageTally            running totals. Events go in, and a snapshot comes out at any time.
UsageRepositoryImpl   keeps today's tally and adds only new events. Starts six hours before midnight.
UsageSnapshot.day     every decision, such as a lock, uses the day the time was measured on.
```

### Files
| File | Change |
|---|---|
| `domain/usecase/AggregateUsageUseCase.kt` | Adds `UsageTally`, which counts per screen. The use case becomes a thin wrapper. |
| `data/repository/UsageRepositoryImpl.kt` | Keeps the tally between calls |
| `data/datasource/UsageStatsDataSource.kt` | Returns events, including the screen's name and "stopped" |
| `domain/model/UsageSnapshot.kt` | Adds `day` |
| `service/FocusGuard.kt` | Locks for `usage.day` |
| `DeviceDataTest.kt`, `AggregateUsageUseCaseTest.kt`, `FocusGuardTest.kt` | Dates and screen names |

<details>
<summary><b><code>domain/usecase/AggregateUsageUseCase.kt</code> after the change</b></summary>

```kotlin
/** The system events that matter for screen time. */
enum class UsageEventKind { FOREGROUND, BACKGROUND, STOPPED, UNLOCK, SHUTDOWN }

/** One system event. [packageName] and [screen], the activity's class, only matter for the first three kinds. */
data class UsageEventRecord(
    val kind: UsageEventKind,
    val packageName: String,
    val timeMillis: Long,
    val screen: String = "",
)

/** Running totals since [startMillis]. Events go in oldest first, and may begin before the start. */
class UsageTally private constructor(
    private val startMillis: Long,
    private val totals: MutableMap<String, Long>,
    private val seen: MutableSet<String>,
    private val openSince: MutableMap<String, Long>,
    private val openScreens: MutableMap<String, Set<String>>,
    private var unlocks: Int,
) {
    constructor(startMillis: Long) : this(startMillis, mutableMapOf(), mutableSetOf(), mutableMapOf(), mutableMapOf(), 0)

    /** Independent of this one, for adding events that may still be followed by late ones. */
    fun copy() = UsageTally(
        startMillis, totals.toMutableMap(), seen.toMutableSet(), openSince.toMutableMap(), openScreens.toMutableMap(), unlocks,
    )

    fun add(event: UsageEventRecord) {
        val name = event.packageName
        when (event.kind) {
            UsageEventKind.UNLOCK -> if (event.timeMillis >= startMillis) unlocks++

            UsageEventKind.SHUTDOWN -> openSince.keys.toList().forEach { close(it, event.timeMillis) }

            UsageEventKind.FOREGROUND -> {
                seen += name
                openSince.putIfAbsent(name, event.timeMillis)
                openScreens[name] = openScreens[name].orEmpty() + event.screen
            }

            UsageEventKind.BACKGROUND, UsageEventKind.STOPPED -> {
                // An app whose first event is "background" was open all along.
                if (event.kind == UsageEventKind.BACKGROUND && name !in seen) openSince[name] = startMillis
                seen += name
                openScreens[name] = openScreens[name].orEmpty() - event.screen
                if (openScreens[name].isNullOrEmpty()) close(name, event.timeMillis)
            }
        }
    }

    /** Totals for [trackedPackages], counting apps still open until [nowMillis]. */
    fun snapshot(day: LocalDate, nowMillis: Long, trackedPackages: Set<String>): UsageSnapshot {
        val counted = copy()
        openSince.keys.forEach { counted.close(it, nowMillis) }
        val usage = counted.totals.filterKeys { it in trackedPackages }
        return UsageSnapshot(usage.values.sum(), usage, unlocks, day)
    }

    private fun close(name: String, endedAt: Long) {
        openScreens.remove(name)
        val startedAt = openSince.remove(name)?.coerceAtLeast(startMillis) ?: return
        if (endedAt >= startMillis) totals.merge(name, (endedAt - startedAt).coerceAtLeast(0L), Long::plus)
    }
}

/** Turns the raw system event stream for a time window into per-app totals. */
class AggregateUsageUseCase {
    operator fun invoke(
        events: Sequence<UsageEventRecord>,
        startMillis: Long,
        endMillis: Long,
        trackedPackages: Set<String>,
        day: LocalDate = LocalDate.EPOCH,
    ): UsageSnapshot = UsageTally(startMillis).apply { events.forEach(::add) }.snapshot(day, endMillis, trackedPackages)
}
```

</details>

<details>
<summary><b><code>data/repository/UsageRepositoryImpl.kt</code> after the change</b></summary>

```kotlin
/** Reads the whole day once, and after that only what is new. All callers share the same running total. */
class UsageRepositoryImpl(
    private val usageStatsDataSource: UsageStatsDataSource,
    private val installedAppsDataSource: InstalledAppsDataSource,
) : UsageRepository {

    /** Today's events up to [readUntil], which is slightly in the past. */
    private class Reading(val day: LocalDate, val tally: UsageTally, val readUntil: Long)

    private val lock = Mutex()
    private var reading: Reading? = null

    override fun hasUsageAccessPermission(): Boolean = usageStatsDataSource.hasUsageAccessPermission()

    override fun openUsageAccessSettings() = usageStatsDataSource.openUsageAccessSettings()

    override suspend fun queryTodayUsage(): UsageSnapshot = withContext(Dispatchers.IO) {
        lock.withLock {
            val day = LocalDate.now()
            if (!hasUsageAccessPermission()) {
                reading = null
                return@withLock UsageSnapshot(day = day)
            }
            val now = System.currentTimeMillis()
            val settled = now - SETTLE_MILLIS
            // Start over on a new day, and if the clock was moved back.
            val last = reading?.takeIf { it.day == day && it.readUntil <= settled }
                ?: Reading(day, UsageTally(startOfDayMillis(day)), startOfDayMillis(day) - LOOK_BACK_MILLIS)

            usageStatsDataSource.readEvents(last.readUntil, settled).forEach(last.tally::add)
            reading = Reading(day, last.tally, settled)

            // Android can report an event a moment late, so the newest ones are read again next time.
            val current = last.tally.copy()
            usageStatsDataSource.readEvents(settled, now).forEach(current::add)
            current.snapshot(day, now, trackedPackages())
        }
    }

    override suspend fun queryUsageOn(date: LocalDate): UsageSnapshot = withContext(Dispatchers.IO) {
        if (!hasUsageAccessPermission()) return@withContext UsageSnapshot(day = date)
        val start = startOfDayMillis(date)
        val end = minOf(startOfDayMillis(date.plusDays(1)), System.currentTimeMillis())
        val tally = UsageTally(start)
        usageStatsDataSource.readEvents(start - LOOK_BACK_MILLIS, end).forEach(tally::add)
        tally.snapshot(date, end, trackedPackages())
    }

    private suspend fun trackedPackages(): Set<String> =
        installedAppsDataSource.getLaunchableApps().map { it.packageName }.toSet()

    private companion object {
        /** Finds apps opened before midnight and still in use. */
        const val LOOK_BACK_MILLIS = 6 * 3_600_000L
        const val SETTLE_MILLIS = 2_000L
    }
}
```

</details>

### Trade-offs
- **Gain:** correct around midnight, and after the first reading only seconds of events are read instead of hours. The battery gain was not measured.
- **Loss:** the repository now has state to look after. It starts over on a new day, when the clock moves back, and when access is removed.
- **Risk:** if Android never reports that a screen closed, as after some crashes, its app keeps counting until the next restart or midnight. Today the next pause of any screen of that app ends the count. Compare the totals with Digital Wellbeing for a week before release.

---

## 3. One tracking loop that survives errors

### Problem
`FocusTrackingService` does five jobs in one class: polling, limits, sessions, the wake lock and notifications. An error in any of them ends them all, and the whole process with it, including the home screen (AUDIT-01).

Each `start()` cancels the running loop and starts another without waiting for the first to stop. For a moment both use the same variables (AUDIT-14).

### Target
```text
FocusTrackingService    one loop for its whole life. start() only wakes it up early.
  attempt("...") { }    each job fails alone and is logged
SessionTimer            phases and the wake lock, used by that loop only
TrackingNotifications   channels and notifications
```

### Files
| File | Change |
|---|---|
| `service/FocusTrackingService.kt` | Keeps only the loop |
| `service/SessionTimer.kt` | New |
| `service/TrackingNotifications.kt` | New |

<details>
<summary><b><code>service/FocusTrackingService.kt</code> after the change</b></summary>

```kotlin
/** Runs all day: records screen time, locks apps over their limit and announces focus session phases. */
class FocusTrackingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val notifications by lazy { TrackingNotifications(this) }
    private val sessionTimer by lazy { SessionTimer(this, appContainer.settingsRepository, ::announce) }

    /** Asks the one loop to run again now, instead of starting a second loop next to it. */
    private val checkNow = Channel<Unit>(Channel.CONFLATED)
    private var limitNotifiedDay: LocalDate? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            try {
                while (true) {
                    val wait = runRound()
                    withTimeoutOrNull(wait) { checkNow.receive() }
                }
            } finally {
                sessionTimer.stop()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(TrackingNotifications.TRACKING_ID, notifications.tracking())
        } catch (e: IllegalStateException) {
            // Android 12+ can refuse this when it restarts the service itself. Opening FocusLite starts it again.
            Log.w(TAG, "Could not run in the foreground", e)
            stopSelf()
            return START_NOT_STICKY
        }
        scheduleMidnightCheck()
        checkNow.trySend(Unit)
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** Does each job on its own, so that one failing does not stop the others. Returns the time to wait. */
    private suspend fun runRound(): Long {
        attempt("record usage") { checkUsage() }
        attempt("check the home screen") { appContainer.homeKeeper.forgetIfLeft() }
        val phaseEndsIn = attempt("update the session") { sessionTimer.update(System.currentTimeMillis()) }
        return minOf(POLL_INTERVAL_MILLIS, phaseEndsIn ?: POLL_INTERVAL_MILLIS)
    }

    /** A full disk must not end the process, which is also the phone's home screen. */
    private suspend fun <T> attempt(what: String, job: suspend () -> T): T? = try {
        job()
    } catch (e: IOException) {
        Log.e(TAG, "Could not $what", e)
        null
    }

    private suspend fun checkUsage() {
        if (!appContainer.usageRepository.hasUsageAccessPermission()) return
        val settings = appContainer.settingsRepository.observeSettings().first()
        val usage = appContainer.usageRepository.queryTodayUsage()
        // Locks first: they matter more than statistics if the disk is nearly full.
        appContainer.focusGuard.lockAppsOverLimit(settings, usage)

        val overLimit = usage.totalForegroundMinutes >= settings.dailyLimitMinutes
        if (overLimit && settings.lockModeEnabled && limitNotifiedDay != usage.day) {
            limitNotifiedDay = usage.day
            notifications.alert(
                TrackingNotifications.LIMIT_ID,
                getString(R.string.limit_reached_title),
                getString(R.string.limit_reached_subtitle),
            )
        }
        appContainer.statsRepository.record(usage, settings.dailyLimitMinutes)
    }

    private fun announce(session: FocusSession, phase: SessionPhase) {
        val (title, text) = when (phase.kind) {
            PhaseKind.DONE -> getString(R.string.session_done_title) to getString(R.string.session_done_text)
            PhaseKind.BREAK -> getString(R.string.session_break_title) to
                getString(R.string.session_break_text, session.breakMinutes)
            PhaseKind.FOCUS -> {
                if (phase.round == 1) return
                getString(R.string.session_focus_title) to
                    getString(R.string.session_focus_text, phase.round, session.rounds)
            }
        }
        notifications.alert(TrackingNotifications.SESSION_ID, title, text)
    }

    private fun scheduleMidnightCheck() {
        val check = PendingIntent.getBroadcast(
            this,
            MIDNIGHT_REQUEST_CODE,
            Intent(this, MidnightResetReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMidnightMillis(), check)
    }

    companion object {
        private const val TAG = "FocusTrackingService"
        private const val MIDNIGHT_REQUEST_CODE = 1003
        private const val POLL_INTERVAL_MILLIS = 15_000L

        /** Starts the service, or makes a running one check again now. Safe to call at any time. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, FocusTrackingService::class.java))
            } catch (e: IllegalStateException) {
                // Android 12+ refuses this from the background. The service starts again the next
                // time any FocusLite screen is opened.
                Log.w(TAG, "Could not start in the background", e)
            }
        }
    }
}
```

</details>

<details>
<summary><b><code>service/SessionTimer.kt</code> after the change</b></summary>

```kotlin
/** Follows one focus session and reports each new phase. Use it from one coroutine only. */
class SessionTimer(
    context: Context,
    private val settingsRepository: SettingsRepository,
    private val onNewPhase: (FocusSession, SessionPhase) -> Unit,
) {
    private val wakeLock = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FocusLite:session")
        .apply { setReferenceCounted(false) }
    private var last: Triple<Long, PhaseKind, Int>? = null

    /** Returns the time left in the current phase, or null when no session is running. */
    suspend fun update(nowMillis: Long): Long? {
        val session = settingsRepository.observeSettings().first().focusSession
        if (session == null) {
            stop()
            return null
        }
        val phase = session.phaseAt(nowMillis)
        val key = Triple(session.startedAtMillis, phase.kind, phase.round)
        if (phase.kind == PhaseKind.DONE) {
            // Only this session: the user may have started another one in the meantime.
            settingsRepository.update { if (it.focusSession == session) it.copy(focusSession = null) else it }
            stop()
            onNewPhase(session, phase)
            return null
        }
        if (last != null && last != key) onNewPhase(session, phase)
        last = key
        // Without this the phone sleeps with its screen off, and the timer would finish late. Renewed for
        // each phase, so a clock that was moved can hold it for one phase at most.
        wakeLock.acquire(minOf(phase.remainingMillis, MAX_PHASE_MILLIS) + MARGIN_MILLIS)
        return phase.remainingMillis
    }

    /** Lets the phone sleep again. */
    fun stop() {
        last = null
        if (wakeLock.isHeld) wakeLock.release()
    }

    private companion object {
        const val MARGIN_MILLIS = 60_000L
        const val MAX_PHASE_MILLIS = 3 * 3_600_000L
    }
}
```

</details>

### Trade-offs
- **Gain:** a full disk costs some statistics instead of the home screen. Two loops can no longer exist. Moving the clock can keep the phone awake for one phase, and three hours at most.
- **Loss:** three files instead of one. Only `IOException` is caught, on purpose, so that real mistakes still show up.
- **Risk:** low. Check on a phone that phase changes arrive on time with the screen off.

---

## 4. Window events handled in order

### Problem
`FocusAccessibilityService` starts a separate coroutine for each window event. A slow one can finish after a newer one, and then block an app the user has already left (AUDIT-02). The class also mixes three jobs that share private variables, so none of them can be tested alone.

### Target
```text
window event -> queue -> handle(screen), one at a time
                            |- AppWatcher       re-checks the open app and website
                            |- RemovalWatcher   watches settings and uninstall screens
```
`collectLatest` looks simpler, but would be a new bug: a keyboard opening would cancel the check of the app under it, and that app would stay open.

### Files
| File | Change |
|---|---|
| `service/FocusAccessibilityService.kt` | Queue and routing only |
| `service/AppWatcher.kt` | New. Takes over `watch` and `watchAddress` unchanged. |
| `service/RemovalWatcher.kt` | New. Takes over `watchForRemoval` and `closePage` unchanged. |

<details>
<summary><b><code>service/FocusAccessibilityService.kt</code> after the change</b></summary>

```kotlin
/** Turns window events into an ordered list of opened screens, and hands each to the right watcher. */
class FocusAccessibilityService : AccessibilityService() {

    private data class OpenedScreen(val packageName: String, val name: String)

    // Everything here runs on the main thread. The repositories move slow work off it.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // A queue rather than collectLatest: a keyboard opening must not cancel the check of the app under it.
    private val openedScreens = Channel<OpenedScreen>(Channel.UNLIMITED)
    private val appWatcher by lazy { AppWatcher(this, scope, appContainer.focusGuard) }
    private val removalWatcher by lazy { RemovalWatcher(this, scope, appContainer.removalGuard) }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            for (screen in openedScreens) {
                try {
                    handle(screen)
                } catch (e: IOException) {
                    // A full disk must not end the process, which is also the phone's home screen.
                    Log.e(TAG, "Could not handle ${screen.packageName}", e)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // No event arrives for a screen that was already open, as after an update.
        scope.launch {
            val open = rootInActiveWindow?.packageName?.toString() ?: return@launch
            val isOtherLauncher = open != packageName && open != SETTINGS_PACKAGE &&
                appContainer.appsRepository.isHomeApp(open)
            if (isOtherLauncher && appContainer.homeKeeper.isDefaultHome()) returnToFocusLite(explain = false)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        openedScreens.trySend(OpenedScreen(packageName, event.className?.toString().orEmpty()))
    }

    /** Finishes before the next screen is looked at, so the last screen opened always wins. */
    private suspend fun handle(screen: OpenedScreen) {
        val opened = screen.packageName
        if (opened == packageName) {
            appWatcher.stop()
            removalWatcher.stop()
            return
        }

        val apps = appContainer.appsRepository
        if (apps.isOtherHomeScreen(opened, screen.name)) {
            val leftEarly = appContainer.homeKeeper.leftEarly()
            // If FocusLite closes, as it does during an update, Android falls back to the phone's
            // own home screen and stays there, even though FocusLite is still the chosen one.
            if (leftEarly || appContainer.homeKeeper.isDefaultHome()) {
                returnToFocusLite(explain = leftEarly)
                return
            }
        }

        val isHome = apps.isHomeApp(opened)
        val isLaunchable = apps.getLaunchableApps().any { it.packageName == opened }

        if (appContainer.removalGuard.isWatched(opened) || isHome) {
            removalWatcher.watch(screen.name, untilLeft = !isHome || opened == SETTINGS_PACKAGE)
        } else if (isLaunchable) {
            removalWatcher.stop()
        }

        when {
            appWatcher.isWatching(opened) -> Unit
            apps.isBlockable(opened) -> appWatcher.watch(opened)
            // Keyboards, the notification shade and system pop-ups appear on top of the app
            // being used, so only stop watching when the user really went somewhere else.
            // A call counts as going elsewhere, so a lock never appears over it.
            isHome || isLaunchable || apps.isCallApp(opened) -> appWatcher.stop()
        }
    }

    private fun returnToFocusLite(explain: Boolean) {
        startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        if (explain) Toast.makeText(this, R.string.home_kept, Toast.LENGTH_LONG).show()
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        // Android may already have connected a newer service.
        if (instance === this) instance = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FocusAccessibility"
        private const val SETTINGS_PACKAGE = "com.android.settings"
        private var instance: FocusAccessibilityService? = null

        /** Turns the screen off. Returns false if the accessibility service is not running. */
        fun lockScreen(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false

        /** Whether the user has turned this service on in Android's accessibility settings. */
        fun isEnabled(context: Context): Boolean {
            val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
            return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { it.resolveInfo.serviceInfo.packageName == context.packageName }
        }
    }
}
```

</details>

### Trade-offs
- **Gain:** the last screen opened always wins, and each watcher can be tested by itself.
- **Loss:** one slow event delays the next. The slow part is loading the app list, which is cached after the first time.
- **Risk:** this class works around the habits of many phones. Moving code can change timing. Try calls, keyboards, the notification shade and split screen on at least one Samsung, one Pixel and one Xiaomi phone.

---

## 5. View models that receive what they need

### Problem
`FocusViewModel` takes the `Application` and fetches everything from it. It also opens settings pages, shows messages, changes the wallpaper and starts a service. Its tests therefore need a simulated Android and real files.

The Android calls are spread out, so they handle errors differently: opening an app copes with a missing page, but opening settings crashes (AUDIT-13). A failed save is not handled anywhere (AUDIT-01).

### Target
```text
FocusViewModel(repositories, guard, phone: PhoneSetup, clock: Clock)
PhoneSetup          interface: setup status, settings pages, wallpaper, messages
AndroidPhoneSetup   the only class that makes these Android calls. A missing page opens the main settings page.
```

### Files
| File | Change |
|---|---|
| `viewmodel/FocusViewModel.kt` | Constructor parameters, a factory, and one place that reports failed saves |
| `util/PhoneSetup.kt` | New. The interface and the real version. |
| `AppContainer.kt` | Creates `phoneSetup` and `clock` |
| `MainActivity.kt` | `by viewModels { FocusViewModel.factory(appContainer) }` |
| `ViewModelsTest.kt`, `ScreensTest.kt` | Create the view model through the factory |
| `ui/home/HomeViewModel.kt` | Next, in the same way. Not part of the tested copy. |

<details>
<summary><b><code>viewmodel/FocusViewModel.kt</code> after the change</b></summary>

```kotlin
/** Every screen in the app. The first four are the tabs, so their position matters. */
enum class Screen {
    // Tabs
    TODAY,
    FOCUS,
    STATS,
    SETTINGS,

    // Opened from a tab
    SET_LIMIT,
    APP_LIMITS,
    BLOCK_LIST,
    SCHEDULES,
    HOME_SETUP,
    HOME_SWITCH,
    CLOCK,
    FAVOURITES,
    SWIPE_LEFT,
    SWIPE_RIGHT;

    val isTab: Boolean get() = ordinal <= SETTINGS.ordinal
}

/** State and actions of the app's own screens, including which one is open. */
class FocusViewModel(
    private val settingsRepository: SettingsRepository,
    private val usageRepository: UsageRepository,
    private val appsRepository: AppsRepository,
    private val statsRepository: StatsRepository,
    private val focusGuard: FocusGuard,
    private val phone: PhoneSetup,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val backStack = ArrayDeque(listOf(Screen.TODAY))

    init {
        viewModelScope.launch {
            settingsRepository.observeSettings().collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            appsRepository.observeLaunchableApps().collect { apps ->
                val blockable = appsRepository.getBlockableApps()
                _uiState.update { it.copy(apps = apps, blockableApps = blockable) }
            }
        }
        viewModelScope.launch {
            statsRepository.observeHistory().collect { history ->
                _uiState.update { it.copy(history = history) }
            }
        }
        viewModelScope.launch {
            val suggested = appsRepository.suggestFavourites()
            _uiState.update { it.copy(suggestedFavourites = suggested) }
        }
        phone.startTracking()
    }

    /** Tabs replace whatever is open; other screens open on top and come back here. */
    fun open(screen: Screen) {
        if (screen.isTab) backStack.clear()
        if (backStack.lastOrNull() != screen) backStack.addLast(screen)
        showTopScreen()
    }

    /** Closes the current screen. The last tab goes back to Today. */
    fun back() {
        if (backStack.size > 1) backStack.removeLast() else backStack[0] = Screen.TODAY
        showTopScreen()
    }

    private fun showTopScreen() = _uiState.update { it.copy(screen = backStack.last()) }

    /** Called repeatedly while the app is on screen. */
    suspend fun refresh() {
        val setup = phone.status(usageRepository.hasUsageAccessPermission())
        _uiState.update { it.copy(setup = setup) }
        if (!setup.usageAccess) return

        val settings = settingsRepository.observeSettings().first()
        val usage = usageRepository.queryTodayUsage()
        focusGuard.lockAppsOverLimit(settings, usage)
        statsRepository.record(usage, settings.dailyLimitMinutes)
        _uiState.update { it.copy(usage = usage) }
    }

    /** Adds up the last seven days per app. Reads seven days of events, so it only runs when needed. */
    suspend fun loadWeek() {
        val week = statsRepository.queryWeekByPackage()
        _uiState.update { it.copy(weekByPackage = week) }
    }

    /** Opens Android's usage access page. */
    fun openUsageAccessSettings() = phone.openUsageAccessSettings()

    /** Opens Android's accessibility page. */
    fun openAccessibilitySettings() = phone.openAccessibilitySettings()

    /** Opens Android's notification page for FocusLite. */
    fun openNotificationSettings() = phone.openNotificationSettings()

    /** Opens Android's page for choosing the home screen. */
    fun openHomeAppSettings() = phone.openHomeAppSettings()

    /** Lets the user pick a wallpaper with any app that offers them. */
    fun chooseWallpaper() = phone.chooseWallpaper()

    /** Makes the home wallpaper black, and says whether that worked. */
    fun usePlainWallpaper() = edit {
        val done = withContext(Dispatchers.IO) { phone.setPlainWallpaper() }
        phone.showMessage(if (done) "Wallpaper changed" else "Your phone didn't allow changing the wallpaper")
    }

    private fun edit(change: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                change()
            } catch (e: IOException) {
                Log.e("FocusViewModel", "Could not save a change", e)
                phone.showMessage("Not saved. Your phone's storage may be full.")
            }
        }
    }

    /** Saves the daily limit and closes the screen it was set on. */
    fun saveDailyLimit(minutes: Int) {
        edit { settingsRepository.updateDailyLimit(minutes) }
        back()
    }

    /** Turns blocking distracting apps at the daily limit on or off. */
    fun setLockModeEnabled(enabled: Boolean) = edit { settingsRepository.setLockModeEnabled(enabled) }

    /** Turns "always block distracting apps" on or off. */
    fun setPremiumEnabled(enabled: Boolean) = edit { settingsRepository.setPremiumEnabled(enabled) }

    /** Turns uninstall protection on or off. It stays on while an app is locked. */
    fun setProtectLocks(enabled: Boolean) = edit { settingsRepository.setProtectLocks(enabled) }

    /** Turns the breathing pause before distracting apps on or off. */
    fun setPauseEnabled(enabled: Boolean) = edit { settingsRepository.setPauseEnabled(enabled) }

    /** Chooses whether the ticked apps are the blocked ones or the only allowed ones. */
    fun setBlockMode(mode: AppBlockMode) = edit { settingsRepository.setBlockMode(mode) }

    /** Ticks or unticks an app in the list of the current block mode. */
    fun toggleListedPackage(packageName: String) = edit {
        when (settingsRepository.observeSettings().first().blockMode) {
            AppBlockMode.BLOCK_SELECTED -> settingsRepository.toggleBlockedPackage(packageName)
            AppBlockMode.ALLOW_ONLY_WHITELIST -> settingsRepository.toggleAllowedPackage(packageName)
        }
    }

    /** Sets an app's daily limit, or removes it when [minutes] is null. */
    fun setAppLimit(packageName: String, minutes: Int?) = edit {
        settingsRepository.setAppLimit(packageName, minutes)
        // Shows the lock straight away if today's use is already over the new limit.
        refresh()
    }

    /** Adds [schedule], or replaces the one with the same id. */
    fun saveSchedule(schedule: FocusSchedule) = edit { settingsRepository.saveSchedule(schedule) }

    /** Removes the schedule with this [id]. */
    fun deleteSchedule(id: String) = edit { settingsRepository.deleteSchedule(id) }

    /** Starts a focus session now, with a break between rounds. */
    fun startSession(focusMinutes: Int, breakMinutes: Int, rounds: Int) = edit {
        settingsRepository.setFocusSession(
            FocusSession(clock.millis(), focusMinutes, breakMinutes, rounds),
        )
        // Makes the service pick up the new timer now instead of at its next poll.
        phone.startTracking()
    }

    /** Ends the running focus session early. */
    fun endSession() = edit {
        settingsRepository.setFocusSession(null)
        phone.startTracking()
    }

    /** Changes the home settings in one step. */
    fun updateHome(transform: (HomeSettings) -> HomeSettings) = edit { settingsRepository.updateHome(transform) }

    companion object {
        /** Builds the view model from the app's shared objects. */
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                FocusViewModel(
                    container.settingsRepository,
                    container.usageRepository,
                    container.appsRepository,
                    container.statsRepository,
                    container.focusGuard,
                    container.phoneSetup,
                    container.clock,
                )
            }
        }
    }
}
```

</details>

### Trade-offs
- **Gain:** tests can use fakes and choose the time. All calls to Android pages handle errors in the same way.
- **Loss:** seven constructor parameters and a factory. A library such as Hilt would write the factory, but is a lot of machinery for one module.
- **Risk:** low, as mistakes show up when compiling.

**What it prepares:** today 17 files read the clock directly. Once `Clock` is passed around, a clock that ignores date changes by the user can be put in one place, which is what AUDIT-08 needs.

---

## Order and rollout

1. Merge the tests from this audit first. They are the safety net.
2. Make one pull request per change, in the order above. Changes 2 and 3 use `update` and `lockOn` from change 1.
3. In each one, remove the `knownBug` wrappers whose tests now report "seems to be fixed".
4. Use the app yourself for a week between changes 2 and 4. Both affect when apps get blocked.
