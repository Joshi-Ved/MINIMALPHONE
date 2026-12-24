# Feature specifications

Three proposals, in the order I would build them. Each one closes a gap found in [AUDIT.md](AUDIT.md).

| | Feature | Why now | Size |
|---|---|---|---|
| 1 | Slow unlock | A wrong lock has no way out at all | M, about 3 to 4 days |
| 2 | Shared limits | Limits on single apps are easy to dodge by switching apps | L, about 5 to 7 days |
| 3 | Backup and restore | A new phone, or a damaged file, loses everything | M, about 3 to 4 days |

The estimates are for one developer who knows the code, tests included. They assume that refactorings 2 and 4 in [REFACTORING_PLAN.md](REFACTORING_PLAN.md) are done.

---

## 1. Slow unlock

### Problem
A lock lasts until midnight and cannot be undone, and FocusLite cannot be removed meanwhile. That is the point of the app, but it also traps people whose need is real: a banking app, a train ticket, or a lock caused by a bug (AUDIT-03). The only ways out today are tricks that remove all protection, and people who learn a trick keep using it.

### User story
> As someone who has locked an app, I want a way to open it that is slow and rare, so that I am safe in a real emergency but not tempted by it in a weak moment.

**Accepted when:**
- A locked app offers "I really need this app" on its block screen.
- The app opens 15 minutes after asking, for 10 minutes, and then locks again.
- It can be used once in seven days, and the screen says when it is next available.
- The user can cancel while waiting, and cancelling does not use it up.
- Restarting the phone or changing the time does not shorten the wait.

### Technical design

**Data model**, in `domain/model/UnlockRequest.kt`:

```kotlin
/** One request to open a locked app. Times are from a clock that the user cannot change. */
data class UnlockRequest(
    val packageName: String,
    val bootCount: Int,
    val requestedAtElapsed: Long,
    val waitedBeforeRestartMillis: Long = 0L,
)

data class FocusSettings(
    // ... existing fields
    val unlockRequest: UnlockRequest? = null,
    /** The day the last unlock was used, or null. */
    val lastUnlockDay: LocalDate? = null,
)
```

`elapsedRealtime` starts again at zero after a restart. The boot count reveals a restart, and the wait already served is saved once a minute, so a restart costs the user at most one minute.

**API**

```kotlin
sealed interface UnlockState {
    data object Available : UnlockState
    data class Waiting(val remainingMillis: Long) : UnlockState
    data class Open(val remainingMillis: Long) : UnlockState
    data class UsedUp(val availableOn: LocalDate) : UnlockState
}

class SlowUnlock(settings: SettingsRepository, clock: ElapsedClock) {
    suspend fun stateOf(packageName: String): UnlockState
    suspend fun request(packageName: String): UnlockState
    suspend fun cancel()
}
```

**New and changed parts**

| File | Change |
|---|---|
| `domain/usecase/SlowUnlock.kt` | New. All the rules, without Android code. |
| `util/ElapsedClock.kt` | New. Boot count and elapsed time, with a fake for tests. |
| `domain/usecase/DecideBlockUseCase.kt` | Skips the app's own limit while its unlock is open. All other rules still apply. |
| `service/FocusGuard.kt` | Checks again when the ten minutes end. |
| `service/FocusTrackingService.kt` | Saves the waiting time and sends "Instagram is open for 10 minutes". |
| `ui/block/BlockScreens.kt` | The button, the countdown and Cancel. |

### Implementation steps
1. Add the model and its storage, with a test that it survives saving and loading.
2. Write `SlowUnlock` test-first.
3. Let `DecideBlockUseCase` accept an open unlock.
4. Add the block screen states.
5. Add the notification and the saving of the waiting time.
6. Try it on a phone, with a restart in the middle.

### Test plan
- **Unit:** 14:59 is still waiting and 15:00 is open. Open ends after exactly 10 minutes. A second request within seven days is refused. Cancelling keeps it available. A restart keeps the time served. Moving the date changes nothing.
- **Rules:** an open unlock does not lift a focus session, a schedule or the daily limit.
- **Screen:** each of the four states shows the right text and button.
- **Device:** request, restart, wait, open, and lock again.

### Complexity: M
The rules are small. The risk is in time handling across restarts, which needs a real phone.

**Open question:** are 15 minutes, 10 minutes and once a week right? They are guesses. Try them with a few users before fixing them.

---

## 2. Shared limits for a group of apps

### Problem
Each limit covers one app. With 30 minutes each for Instagram, TikTok and YouTube, a user can still spend 90 minutes scrolling. When one app locks, the next one is a tap away. The limit for all apps together is too blunt, because it also counts maps, messages and music.

### User story
> As someone who switches between social apps, I want one limit for all of them together, so that moving to the next app does not give me more time.

**Accepted when:**
- The user can create a group with a name, a limit and at least two apps.
- Time in any app of the group counts towards the group. Two apps on screen at once both count.
- When the time is used up, all apps in the group lock until midnight, and so do their websites.
- An app can be in one group at most, and may also have its own limit. The one reached first counts.
- A group with a locked app cannot be edited until midnight.

### Technical design

**Data model**, in `domain/model/AppGroup.kt`:

```kotlin
data class AppGroup(
    val id: String,
    val name: String,
    val packages: Set<String>,
    val limitMinutes: Int,
)
```

Groups are saved as one line of text each under a new `app_groups` key, in the same way as schedules. Older versions ignore the key, so nothing needs converting. Locks stay in `lockedPackages`. A group that runs out simply adds all of its apps, so uninstall protection and website blocking work without changes.

**API**

```kotlin
// FocusSettings
fun groupOf(packageName: String): AppGroup?
fun withGroup(group: AppGroup, today: String): FocusSettings
fun withoutGroup(id: String, today: String): FocusSettings

// UsageSnapshot
fun minutesFor(packages: Set<String>): Int

// domain/usecase/LimitCheck.kt: the one place that knows both kinds of limit
fun packagesToLock(settings: FocusSettings, usage: UsageSnapshot): Set<String>
fun millisLeft(settings: FocusSettings, usage: UsageSnapshot, packageName: String): Long?
```

**New and changed parts**

| File | Change |
|---|---|
| `domain/usecase/LimitCheck.kt` | New. Takes the limit rules out of `DecideBlockUseCase` and `FocusGuard`, and adds groups. |
| `service/FocusGuard.kt` | Uses `packagesToLock` and `millisLeft`. |
| `domain/model/BlockReason.kt` | Adds `GROUP_LIMIT`, with the group's name. |
| `data/datasource/SettingsDataSource.kt` | Reads and writes groups. |
| `ui/AppGroupsScreen.kt` | New. The list, and an editor with a name, apps and a time. |
| `ui/AppLimitsScreen.kt`, `ui/block/BlockScreens.kt` | Show the group, and "Social has used its 45 minutes". |

### Implementation steps
1. Move today's limit rules into `LimitCheck` without changing them. All tests must still pass.
2. Add `AppGroup`, its storage and the rule that locked groups cannot be edited.
3. Add groups to `LimitCheck`.
4. Add the block reason and its text.
5. Build the group screen and link it from Settings.
6. Show time left per group on the Today tab.

### Test plan
- **Unit:** 20 + 25 minutes reaches a limit of 45. Seconds are added before rounding, so 3 × 59 seconds counts as 2 minutes. An uninstalled app in a group does no harm. The app's own limit and the group's limit each win when reached first.
- **Storage:** names with `|` and line breaks survive. A damaged group is skipped and logged.
- **Locks:** a locked group cannot be edited, deleted or emptied. Adding an app to a group that has run out locks it, after a warning.
- **Integration:** with fake usage, opening any app of a used-up group shows the block screen.
- **Screen:** saving needs a name and two apps, and an app in another group cannot be picked.

### Complexity: L
The new screen is the largest part. The riskiest is step 1, because it touches the rule that decides every block.

---

## 3. Backup and restore

### Problem
Android's backup is switched off for privacy, so a new phone starts empty. Damaged settings are replaced by empty ones without a word (AUDIT-18). Someone with a careful setup loses it all, along with up to a year of history.

### User story
> As someone who is changing phones, I want to save my setup and history to a file and load it on the new one, so that I do not have to start again.

**Accepted when:**
- Settings offers "Save a backup" and "Restore a backup", using Android's own file picker.
- The file holds limits, schedules, lists, home settings and history.
- Before restoring, the app shows what the file contains, and the user confirms.
- **Restoring cannot weaken a lock.** While an app is locked, restoring is switched off, with the reason shown.
- A damaged file, or one from a newer version, changes nothing and gives a clear message.

### Technical design

**Data model**: JSON with a version number, so that a person can read it and later versions can still load it.

```json
{
  "format": "focuslite-backup",
  "version": 1,
  "createdOn": "2026-12-24",
  "settings": {
    "dailyLimitMinutes": 120,
    "appLimits": { "com.instagram.android": 30 },
    "schedules": [
      { "name": "Bedtime", "start": "22:00", "end": "07:00", "days": ["MONDAY"], "enabled": true }
    ]
  },
  "history": [ { "date": "2026-12-23", "minutes": 95, "unlocks": 41, "limit": 120 } ]
}
```

Locks, a running session and the first home day are left out on purpose. They belong to one phone and one day.

**API**

```kotlin
class BackupCodec {
    fun encode(settings: FocusSettings, history: List<DailyRecord>, createdOn: LocalDate): String
    fun decode(text: String): BackupResult
}

sealed interface BackupResult {
    data class Valid(val settings: FocusSettings, val history: List<DailyRecord>) : BackupResult
    data object Damaged : BackupResult
    data class TooNew(val version: Int) : BackupResult
}

class BackupRepository(/* settings, stats, codec, contentResolver */) {
    suspend fun save(target: Uri)
    suspend fun read(source: Uri): BackupResult
    /** Returns false, changing nothing, while an app is locked. */
    suspend fun restore(backup: BackupResult.Valid): Boolean
}
```

It uses `org.json`, which is part of Android, so there is no new dependency. The file picker gives access to one file only, so there is no new permission either.

**New and changed parts**

| File | Change |
|---|---|
| `domain/usecase/BackupCodec.kt` | New. The format and all validation. |
| `data/repository/BackupRepository.kt` | New. Reads and writes the file. |
| `domain/repository/StatsRepository.kt` | Adds a way to merge history. For a day in both, the larger total stays. |
| `ui/BackupScreen.kt`, `ui/SettingsScreen.kt` | New screen with a preview, and a link to it. |

### Implementation steps
1. Write `BackupCodec` test-first, with a saved example file for version 1.
2. Add history merging.
3. Add `BackupRepository` with the lock check inside the same settings update.
4. Build the screen with a preview and confirmation.
5. Point to it when settings had to be reset after damage.

### Test plan
- **Unit:** encode then decode gives the same result. Fields that are missing get defaults, and unknown fields are ignored. Limits of 0, minute 1500 and impossible dates are refused. A file over 1 MB is refused before it is read.
- **Locks:** restoring while an app is locked changes nothing, even if the lock starts between the preview and the confirmation.
- **Integration:** save on one empty install and restore on another through a real `ContentResolver`.
- **Compatibility:** the version 1 example file must load in every later version.
- **Device:** save to Drive and to local storage, and cancel the picker.

### Complexity: M
The code is simple. The care goes into not opening a way round locks and into treating the file as untrusted.

**Privacy:** the file lists the user's apps and habits in plain text, and the screen must say so before saving. Encryption with a password can follow if people ask for it.
