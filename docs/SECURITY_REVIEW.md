# Security and dependency review

Checked on 24 December 2026. Versions come from Google's and Maven Central's own version lists. Known vulnerabilities come from the [OSV database](https://osv.dev). To make sure the lookup worked, JUnit 4.12 was checked too, and its known vulnerability was found.

## Summary

- **The app people install has no dependency with a known vulnerability.**
- **The tools that build it did.** Gradle 9.1.0 had 14 published advisories, two of them critical. It has since been updated to 9.9.4. One moderate advisory in the Kotlin plugin is left.
- No secrets, SQL, unsafe deserialization or path traversal were found.
- **Google Play would reject the app as it is.** Uninstall protection breaks a policy, whatever the code quality.

## Dependencies

### In the app

| Dependency | Current | Latest stable | Known vulnerabilities | Suggestion |
|---|---|---|---|---|
| `androidx.core:core-ktx` | 1.15.0 | 1.20.0 | None | Upgrade in step 3 |
| `androidx.activity:activity-compose` | 1.9.3 | 1.13.1 | None | Upgrade in step 3 |
| `androidx.compose:compose-bom` (`ui`, `ui-graphics`, `ui-tooling-preview`, `material3`) | 2025.01.01 | 2026.12.00 | None | Upgrade in step 3 |
| `androidx.compose.material:material-icons-core` | from the BOM | 1.7.8, its last version | None | No longer developed. Replace the few icons used with vector drawables. |
| `androidx.lifecycle:lifecycle-*` (3 libraries) | 2.8.7 | 2.11.1 | None | Upgrade in step 3 |
| `androidx.datastore:datastore-preferences` | 1.1.1 | 1.3.0 | None | Upgrade in step 3 |

### For tests only

| Dependency | Current | Latest stable | Known vulnerabilities | Suggestion |
|---|---|---|---|---|
| `junit:junit` | 4.13.2 | 4.13.2 | None | Keep |
| `androidx.test.ext:junit` | 1.2.1 | 1.3.0 | None | Upgrade in step 3 |
| `androidx.test.espresso:espresso-core` | 3.6.1 | 3.7.0 | None | Upgrade in step 3 |
| `org.robolectric:robolectric` (added in this pass) | 4.18.1 | 4.18.1 | None | Keep |
| `androidx.test:core-ktx` (added) | 1.6.1 | 1.7.0 | None | Matches the other test libraries |
| `kotlinx-coroutines-test` (added) | 1.8.1 | 1.11.0 | None | Must match the coroutines version the app uses |

### Build tools

| Tool | Current | Latest stable | Known vulnerabilities | Suggestion |
|---|---|---|---|---|
| Gradle | 9.9.4 (was 9.1.0) | 9.9.4 | None (was 14, two critical) | Done |
| Kotlin and its Compose plugin | 2.1.0 | 2.5.0 | 1, moderate | Upgrade in step 2 |
| Android Gradle plugin | 8.7.3 | 9.5.3 | None | Upgrade in step 2. Its lint crashes on JDK 25. |
| Kover (added) | 0.9.11 | 0.9.11 | None | Keep |

## Known vulnerabilities

| Where | Advisory | Severity | What it allows | Fixed in |
|---|---|---|---|---|
| Gradle | GRADLE-2026-0008 | Critical | Code injection through version catalog names | 9.9.1 |
| Gradle | GRADLE-2026-0014 | Critical | Code injection through Kotlin DSL plugin names | 9.9.4 |
| Gradle | CVE-2026-22816, CVE-2026-22865 | High | If a repository cannot be reached, a dependency may be taken from the next one | 9.3.0 |
| Gradle | GRADLE-2026-0003, 0004, 0005 | High | See the advisories | 9.8.1 |
| Gradle | GRADLE-2026-0006, 0007 | High | See the advisories | 9.9.1 |
| Gradle | GRADLE-2026-0009 to 0012 | High | See the advisories | 9.9.2 |
| Gradle | GRADLE-2026-0015 | High | See the advisory | 9.9.4 |
| Kotlin Gradle plugin | CVE-2026-53914 | Moderate | Unsafe deserialization from a build cache | 2.4.20-Beta1, so 2.5.0 is the first stable choice here |

**What this means here:** all of these affect the computer that builds the app. Most need a harmful build file, repository or cache. This project uses two trusted repositories, `google()` and `mavenCentral()`, and no shared build cache of its own. The risk grows once other people send pull requests, as CI runs their build files.

## Upgrade order

1. **Gradle to 9.9.4: done.** The advisories above no longer apply.
2. **Android Gradle plugin and Kotlin together.** Plugin 9.5 needs Gradle 9.6 or newer, so this comes after step 1. Version 9 is a major release and changes how Kotlin is set up, so expect to edit `app/build.gradle.kts`. `kotlinOptions` is already reported as deprecated.
3. **The AndroidX libraries**, with `compileSdk` raised as they require. Watch the Compose screens, as this is almost two years of changes.
4. **Dependabot or Renovate**, so that this list does not grow back.

## Code review

| Looked for | Result |
|---|---|
| Hardcoded secrets | None by pattern search in tracked files. No keystore, `.env` or `local.properties` was ever committed. |
| Unsafe deserialization | None. Saved text is split and parsed by hand. Two weak spots, AUDIT-24 and AUDIT-25, can crash the app but not run code. |
| SQL injection | Not possible. There is no database. |
| Path traversal | None. Both file names are fixed in the code. |
| Network | None. The app does not ask for the `INTERNET` permission, so it cannot send data itself. |
| Gradle wrapper | `gradle-wrapper.jar` matches Gradle's published checksum, and the download is checked too. |

### Access from other apps

| Component | Open to other apps | Assessment |
|---|---|---|
| `MainActivity`, `HomeActivity` | Yes, as any app or launcher must be | Safe. Another app can choose which FocusLite screen opens, from a fixed list, but cannot change anything. |
| `BootCompletedReceiver` | Yes | Safe. The system alone can send these two messages, and the receiver only starts tracking. |
| `BlockActivity`, `FocusTrackingService`, `MidnightResetReceiver` | No | Correct |
| `FocusAccessibilityService` | Android only, through a system permission | Correct |

### Ways round the app's own locks

The person using the phone is the "attacker" here. These routes are open today. Changing only the date, clearing storage and keeping an app open across midnight were fixed after the audit.

| Route | Finding |
|---|---|
| Change the phone's date and then restart it | AUDIT-08 |
| Leave accessibility off, which it is by default, and use the website, or uninstall the app | AUDIT-41 |
| Use a browser that is not on the list | AUDIT-16 |
| Turn off usage access, though the notification then says so | AUDIT-20 |
| Untick an app during a session | AUDIT-35 |
| Safe mode, `adb`, or a second user profile | Cannot be closed by a normal app |

### Privacy

Accessibility is optional and off by default, because payment apps refuse to work beside it (AUDIT-41). The accessibility service can read any screen, which is the most sensitive access Android offers. The code reads the address bar in listed browsers, and the text of settings, store, launcher and uninstall screens while an app is locked. It stores none of it. The description shown by Android says the same.

One year of daily totals is stored on the phone. Backups are off, so it does not reach a Google account.

## Google Play

Sources: [Permissions policy](https://support.google.com/googleplay/android-developer/answer/16558241?hl=en), [Accessibility API](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en), [target API level](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en).

1. **Uninstall protection is not allowed.** The accessibility API may not be used to "prevent the ability for users to disable or uninstall any app or service". The exceptions are parental control and enterprise apps, and FocusLite is neither.
2. **Forcing the home screen for 24 hours** may break the same rule about changing settings. This is an interpretation, so ask Google.
3. **A consent screen is required** before accessibility is turned on. It must be inside the app, separate from other notices, say what is read and why, and need a clear "I agree". FocusLite has this now. Have the wording checked against the policy before publishing.
4. **A declaration** in Play Console and a note in the store listing are required too.
5. **Launchers may not claim to be accessibility tools.** FocusLite does not, which is right.
6. **API 36 is required** for new apps since 31 August 2026.

Sharing the APK outside Play, as the release pipeline does, avoids these rules.

## Not covered

No device was attacked and no traffic was recorded. The libraries that these dependencies bring in themselves were not checked one by one.
