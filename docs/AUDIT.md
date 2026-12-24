# Code audit

Audited on 24 December 2026, at commit `9772c66`. Every Kotlin file, resource, manifest and build file was read.

**No bug listed here has been fixed.** The audit pass added tests, documentation and CI, and left the app's behaviour as it was.

The evidence column says how sure each finding is:

- **Test**: a test in this repository shows the bug. It is wrapped in `knownBug("AUDIT-nn")`, which passes while the bug exists and fails once it is fixed, as a reminder to remove the wrapper.
- **Code**: follows from reading the code, but was not reproduced.
- **Checked**: confirmed with a tool or an official source, named in the text.

| Severity | Count | Meaning here |
|---|---|---|
| CRITICAL | 1 | The phone's home screen stops working |
| HIGH | 6 | A lock can be escaped or hits the wrong time or app, or a release is impossible |
| MEDIUM | 14 | Wrong in realistic use, with limited damage or a workaround |
| LOW | 19 | Rare, cosmetic, or a cost to maintainers |

## Fix these first

1. **AUDIT-01**: a full disk makes the home screen crash again and again.
2. **AUDIT-03**: an app can be locked for a whole day it was never used on, with no way out.
3. **AUDIT-02**: a block screen can cover the wrong app.
4. **AUDIT-04, 07, 08**: three easy ways round the limits.
5. **AUDIT-11**: settle this before any work aimed at Google Play. It questions a core feature.

## CRITICAL

### AUDIT-01. A storage error crashes the launcher in a loop
- **Where:** `FocusTrackingService.startPollingLoop`, `FocusAccessibilityService.scope`, `MidnightResetReceiver`, `FocusViewModel.edit`
- **Evidence:** Test (`a full or unwritable disk surfaces as an IOException`) for the exception. Code for the crash: the app has no exception handler anywhere.
- **Why:** DataStore throws `IOException` when it cannot write. Its corruption handler covers damaged files only. Nothing catches the exception, so it ends the process. The launcher, the tracker and the blocker share that process.
- **Scenario:** The phone's storage is full. Within a minute the tracker records new usage, the write fails, and the process dies. Android restarts it and the same thing happens.
- **User sees:** The home screen flashing or "FocusLite keeps stopping", on a phone whose home screen *is* FocusLite.
- **Fix:** Catch and log `IOException` inside the polling loop, once per round, and give each scope a `CoroutineExceptionHandler`. Show a "storage is full" message for changes the user makes.

## HIGH

### AUDIT-02. The block screen can cover an app the user did not open
- **Where:** `FocusAccessibilityService.onAccessibilityEvent`
- **Evidence:** Test (`leaving a blocked app at once does not bring the block screen up elsewhere`)
- **Why:** Each window event starts its own coroutine, which may wait for the app list to load. A later event can overtake it. Leaving calls `stopWatching()` at once, then the older coroutine wakes up and starts watching the app that was left. The watch loop never checks what is in front.
- **Scenario:** Open a blocked app and press Home straight away, just after installing an app or when the one-minute cache has expired.
- **User sees:** "Instagram is blocked" on top of the home screen, or on top of whatever they opened next.
- **Fix:** Put events in a queue and finish each one before starting the next. Dropping outdated events instead (`collectLatest`) would be wrong: a keyboard opening would cancel the check of the app under it. See refactoring 1 in [REFACTORING_PLAN.md](REFACTORING_PLAN.md).

### AUDIT-03. Around midnight, an app can be locked for the whole new day
- **Where:** `FocusGuard.lockAppsOverLimit`, `SettingsRepositoryImpl.lockForToday`
- **Evidence:** Code
- **Why:** Usage is read first and "today" is worked out afterwards, twice. `UsageSnapshot` does not say which day it belongs to. If midnight passes in between, yesterday's usage locks the app under the new date.
- **Scenario:** Instagram has a 30-minute limit and reaches it at 23:59:59. The usage query takes 200 ms, so the lock is stored for tomorrow.
- **User sees:** The app locked for the next 24 hours with zero minutes used. By design there is no unlock.
- **Fix:** Put the date in `UsageSnapshot` and lock for that date.

### AUDIT-04. An app left open across midnight counts as unused
- **Where:** `UsageRepositoryImpl.queryUsageOn`, `AggregateUsageUseCase`
- **Evidence:** Test (`an app left open since before midnight counts from midnight`)
- **Why:** Only events from after midnight are read. The app's "opened" event is from before, so until the app is closed there is no sign that it is in use.
- **Scenario:** Start a video at 23:50 with a 30-minute limit and keep watching until 02:00.
- **User sees:** No block at all. The two hours appear only once the app is closed. Late-night scrolling is exactly what the app is meant to stop.
- **Fix:** Start reading a few hours before midnight, and count only the part after it.

### AUDIT-07. Clearing FocusLite's storage removes every lock
- **Where:** `RemovalCheck.appBeingRemoved`, the `SETTINGS` case
- **Evidence:** Test (`clearing FocusLite's storage counts as removing its locks`) for the page text. The route through settings differs between phones and was not tried on one.
- **Why:** The check looks for "Uninstall" or "Force stop" next to FocusLite's name. The storage page has "Clear storage" instead.
- **Scenario:** Settings > Storage > Apps > FocusLite > Clear storage.
- **User sees:** All locks, limits, schedules and history gone.
- **Fix:** Also look for the phone's own words for "Clear storage" and "Clear data".

### AUDIT-08. Changing the date unlocks everything
- **Where:** `FocusSettings.isLockedOn`, `FocusSession.phaseAt`, `HomeCommitment`
- **Evidence:** Code
- **Why:** Locks, sessions and the first home day trust the phone's clock, which the user can change.
- **Scenario:** Turn off automatic time and move the date forward one day.
- **User sees:** The app opens at once. Moving the clock back afterwards leaves the lock in place again, so this can be repeated freely.
- **Fix:** Store `SystemClock.elapsedRealtime()` and the boot count with each lock, and treat a clock that jumped as unchanged.

### AUDIT-11. The app cannot be published on Google Play as it is
- **Where:** `RemovalGuard`, `app/build.gradle.kts`, the setup list in `DashboardScreen`
- **Evidence:** Checked against Google's pages, linked in [SECURITY_REVIEW.md](SECURITY_REVIEW.md)
- **Why:** There are four separate obstacles:
  1. Play forbids using the accessibility API to "prevent the ability for users to disable or uninstall any app or service". The only exceptions are parental control and enterprise apps. "Prevent uninstalling" does exactly this, and is on by default.
  2. Play requires a separate consent screen, inside the app, before accessibility is turned on. FocusLite has one line of text in a list.
  3. The application ID is `com.example.minimalphone`. Play does not accept `com.example`, and the ID cannot change after release without users losing their data.
  4. New apps must target API 36 since 31 August 2026. FocusLite targets 35.
- **Scenario:** Uploading the first release.
- **User sees:** Nothing, because the release is rejected. Repeated violations can close the developer account.
- **Fix:** Decide first whether to publish on Play. If so, remove uninstall protection from that version, add the consent screen, choose a final ID and raise the target.

## MEDIUM

### AUDIT-05. Ticking two apps quickly can lose one
- **Where:** `SettingsRepositoryImpl.toggleBlockedPackage` and `toggleAllowedPackage`. `FavouritesScreen` has the same pattern.
- **Evidence:** Test (`apps ticked at the same moment are all saved`)
- **Why:** The list is read, changed and written back in separate steps, so two changes can start from the same old list.
- **Scenario:** Tap two apps in quick succession on a slow phone.
- **User sees:** One tick disappears. That app is then not blocked.
- **Fix:** Toggle inside `dataStore.edit`, as `setAppLimit` already does.

### AUDIT-06. "Allow only" blocks the website of an allowed app
- **Where:** `FocusGuard.checkSite`
- **Evidence:** Test (`allow-only mode leaves the website of an allowed app open`)
- **Why:** instagram.com belongs to both Instagram and Instagram Lite. In this mode every app that is not ticked counts as distracting. Lite is not installed, so it cannot be ticked, and it blocks the site.
- **Scenario:** Allow Instagram, start a focus session, open instagram.com.
- **User sees:** The site blocked, with no setting that allows it. The Facebook and TikTok sites have the same problem.
- **Fix:** If any app that owns the site is installed, judge the site by the installed ones only.

### AUDIT-09. Locking an app with a very short name blocks other uninstalls
- **Where:** `RemovalCheck.appBeingRemoved`
- **Evidence:** Test (`a locked app with a one-letter name does not stop other apps being uninstalled`)
- **Why:** Names are matched as part of any text. X, formerly Twitter, matches every text with an "x" in it.
- **Scenario:** X is locked for today and the user uninstalls Netflix.
- **User sees:** The uninstall is closed with "X has used up its time today."
- **Fix:** Match whole words only.

### AUDIT-10. Time stops counting when one app has two active screens
- **Where:** `AggregateUsageUseCase`
- **Evidence:** Test (`an app stays counted when its second screen opens before the first one pauses`) for the arithmetic. Which apps send events in this order was not checked.
- **Why:** Sessions are tracked per app. Android reports them per screen, so pausing one screen ends the count for the whole app.
- **Scenario:** An app that shows two of its own screens side by side on a tablet or foldable.
- **User sees:** Too little screen time, so limits arrive late.
- **Fix:** Track open screens by class name and end the session when the last one pauses.

### AUDIT-12. A dot after the address gets round website blocks
- **Where:** `SiteRules.hostOf`
- **Evidence:** Test (`a dot after the address does not get round a block`)
- **Why:** `reddit.com.` is a valid way to write `reddit.com`, but the text does not match.
- **Scenario:** Type `reddit.com.` in Chrome.
- **User sees:** The blocked site opens.
- **Fix:** Remove a trailing dot from the host.

### AUDIT-13. A missing settings page crashes the app
- **Where:** `FocusViewModel.openSystemSettings`, `UsageStatsDataSource.openUsageAccessSettings`
- **Evidence:** Test (`a phone without a settings page does not crash the app`)
- **Why:** Android documents that these pages may not exist. `AppLauncher` handles that case, but these calls do not.
- **Scenario:** Tap "Switch home screen" on a phone whose maker removed that page.
- **User sees:** The app closes.
- **Fix:** Catch `ActivityNotFoundException`, open the main settings page instead, and say what to look for.

### AUDIT-14. Two tracking loops can overlap
- **Where:** `FocusTrackingService.startPollingLoop` and `updateSession`
- **Evidence:** Code
- **Why:** The old loop is cancelled but not waited for, and both use `wakeLock` and `lastPhase` without protection. A finished session is also removed without checking that it is still the saved one.
- **Scenario:** Start a new session at the very moment the old one ends.
- **User sees:** The new session disappears, or the "finished" notification comes twice. A wake lock taken after `onDestroy` drains the battery until it times out.
- **Fix:** Use `cancelAndJoin`, keep this state on one thread, and remove a session only if it is unchanged.

### AUDIT-15. The whole day's usage is read again every few seconds
- **Where:** `UsageRepositoryImpl.queryTodayUsage`, called from four places
- **Evidence:** Code. The battery cost was not measured.
- **Why:** Each call reads every event since midnight. The service does so every 15 seconds, the app every 15, the home screen every 30, the blocker every 1 to 30, and a listed website every 1.5.
- **Scenario:** Watch YouTube in Chrome in the evening, when the day's list is longest.
- **User sees:** Battery use that grows through the day.
- **Fix:** Share one cached reading for a few seconds, and read only new events. Stop polling while the screen is off.

### AUDIT-16. Website blocking works in nine browsers only
- **Where:** `ScreenReader.addressBars`
- **Evidence:** Code
- **Why:** Address bars are found by fixed view IDs. Any other browser, or a browser update that renames the view, is silently not checked.
- **Scenario:** Open instagram.com in Firefox Focus.
- **User sees:** The site opens although the app promises that "its website is blocked too".
- **Fix:** Say so on the limit screen when an installed browser is not supported, and log a missing address bar.

### AUDIT-17. The build tools are old and have known vulnerabilities
- **Where:** `gradle/libs.versions.toml`, `gradle-wrapper.properties`
- **Evidence:** Checked with the OSV database. Lint was run on JDK 25 and crashed, and on JDK 21 and passed.
- **Why:** Gradle 9.1.0 has 14 published advisories, two of them critical. They affect the computer that builds the app, not the phone. Android lint does not run on the JDK 25 installed here.
- **User sees:** Nothing. The developer runs `./gradlew lint` and gets the unhelpful error "25.0.4".
- **Fix:** See the upgrade order in [SECURITY_REVIEW.md](SECURITY_REVIEW.md).

### AUDIT-18. Failures leave no trace
- **Where:** The whole app has one log statement. `FocusSchedule.decode`, `DailyRecord.decode`, both corruption handlers and `loadIcon` hide errors.
- **Evidence:** Code
- **Scenario:** The settings file is damaged and gets replaced with an empty one.
- **User sees:** All limits, locks and schedules gone, with no explanation, and nothing in a bug report to explain it.
- **Fix:** Log every fallback, and tell the user when settings had to be reset.

### AUDIT-19. Android may refuse to restart the tracker
- **Where:** `FocusTrackingService.onStartCommand`
- **Evidence:** Code. Not reproduced.
- **Why:** `start()` handles a refused start. When Android itself restarts the service, `startForeground` can throw the same exception, and nothing catches it there.
- **Scenario:** Android ends the app to free memory and restarts the service while the app is in the background.
- **User sees:** "FocusLite keeps stopping", or tracking that has quietly ended.
- **Fix:** Catch the exception around `startForeground` and stop the service cleanly.

### AUDIT-20. Losing usage access turns limits off without a word
- **Where:** `FocusTrackingService.startPollingLoop`
- **Evidence:** Code
- **Why:** Without access the loop skips its work. Only the Today tab mentions it.
- **Scenario:** Android removes the permission, or the user turns it off to get round a limit.
- **User sees:** Limits that no longer work, while the notification still says "Tracking daily usage".
- **Fix:** Change the notification to "Tracking is off. Tap to fix."

### AUDIT-21. There is no way out if a lock is wrong
- **Where:** `SettingsDataSource.lockPackages`, `RemovalGuard`
- **Evidence:** Code
- **Why:** Having no unlock is a deliberate promise. But AUDIT-03 can create a wrong lock, and the same lock stops FocusLite from being removed or turned off.
- **Scenario:** A banking or transport app is given a limit and is needed urgently.
- **User sees:** No way in until midnight.
- **Fix:** Offer one slow way out, such as a 15-minute wait, limited to once a week.

## LOW

| ID | Where | Problem and scenario | Evidence |
|---|---|---|---|
| AUDIT-22 | `setDailyResetStamp`, `clearDailyResetStamp`, `lastResetDate`, `R.color.white` | Dead code. The stamp is written every midnight and never read. | Checked: search, lint |
| AUDIT-23 | `SettingsScreen` | "Premium: always block" is a free switch. Users may think they are being charged. | Code |
| AUDIT-24 | `FocusSession.phaseAt` | Divides by zero for a session of no length before its start. The screens cannot create one, but nothing rejects a damaged record. | Test |
| AUDIT-25 | `FocusSchedule.decode` | Accepts minute 1500. The Schedules screen would then crash each time it opens. | Test |
| AUDIT-26 | All screens | Most text is in the code, so the app cannot be translated. "1 apps" and "in 1 minutes" are wrong. | Checked: lint |
| AUDIT-27 | `FocusTrackingService.holdWakeLock` | The length depends on the clock. Setting the clock back a day during a session keeps the phone awake for a day. | Code |
| AUDIT-28 | `AppIcon`, `InstalledAppsDataSource` | Icons and names are cached for good, so an app update or a new phone language shows the old ones until a restart. | Code |
| AUDIT-29 | `StatsScreen` | The weekly list loads once per visit, so it lags behind the chart above it. | Code |
| AUDIT-30 | `FocusTrackingService.limitNotifiedDay` | Kept in memory only, so "Limit Reached" appears again after every restart. | Code |
| AUDIT-31 | `BlockedScreen` | Shows the default two-hour limit until settings load. "Opens again in" is an hour off when the clocks change. | Code |
| AUDIT-32 | Whole app | `"com.android.settings"` is written out seven times, and view models fetch their own dependencies, which makes them hard to test. | Checked: search |
| AUDIT-33 | Repository | Kotlin crash logs are committed. `gradlew` is not marked executable, so it fails on Linux and macOS. | Checked: git |
| AUDIT-34 | `launchApp`, `HomeViewModel.openApp` | Tapping an app that was just removed does nothing. A protected screen throws `SecurityException`, which is not caught. | Code |
| AUDIT-35 | `AppSelectionScreen`, `SchedulesScreen` | Distracting apps can be unticked in the middle of a session. This may be intended, but is a one-tap way out. | Code |
| AUDIT-36 | `HomeActivity` | Fixed to portrait, so the home screen is letterboxed on tablets. | Checked: lint |
| AUDIT-37 | `SwissClock` | Redraws every frame while seconds are shown on the home screen. | Code |
| AUDIT-38 | Manifest | Backup is off and there is no export, so a new phone means starting over. | Code |
| AUDIT-39 | `FocusAccessibilityService.instance` | If Android starts a new service before ending the old one, the old one clears the new reference and double-tap stops working. | Code |
| AUDIT-40 | `FocusViewModel`, `SettingsRepositoryImpl.observeSettings` | Several public functions leave out their return type, so a change inside can alter the public API unnoticed. | Code |

## What is already good

- The rules live in plain Kotlin classes without Android code, and had tests.
- Nothing leaves the phone. The app does not ask for internet access.
- There are no secrets in the repository, in any file name in its history, or in the build files.
- Comments explain why, not what.
