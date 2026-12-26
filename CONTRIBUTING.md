# Contributing

## Getting started

Follow [Setup](README.md#setup), then run the checks once before changing anything:

```bash
./gradlew testDebugUnitTest lintDebug
```

Use **JDK 21**. Android lint in this version of the build tools crashes on JDK 25, with only "25.0.4" as its message.

## Code style

- Follow the [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html). The project is set to the `official` style, so Android Studio's formatter does most of it.
- Keep lines to 120 characters.
- Give every public class and function a KDoc comment that says what a caller needs to know. Inside functions, explain **why**, not what.
- Write names out: `packageName`, not `pkg`. Put the unit in the name: `delayMillis`, `limitMinutes`.
- Give public functions an explicit return type.
- Prefer `val` and immutable data classes. Change settings in one step, never by reading, editing and writing back.
- Log caught exceptions unless they are expected. Never swallow `CancellationException`.
- Put text that users see in `strings.xml`. Much of the older text is still in the code (AUDIT-26). Please do not add more.

### Where code belongs

| Folder | Holds | May use |
|---|---|---|
| `domain/` | Rules and models. No Android classes, so it is quick to test. | Nothing else |
| `data/` | Storage and Android's own data | `domain` |
| `service/` | Background work and blocking | `domain`, and `data` through `AppContainer` |
| `viewmodel/`, `ui/` | Screens and their state | `domain`, `service` |

A new rule about **when** something is blocked goes in `DecideBlockUseCase`. New objects that are shared go in `AppContainer`.

### Take special care with

- **Locks.** A lock has no way out until midnight. A mistake here can shut someone out of an app they need. Every change needs a test.
- **Midnight and time zones.** Work out the date once and pass it along.
- **The home screen.** The launcher, tracker and blocker share one process, so a crash in any of them takes away the phone's home screen.

## Tests

- Unit tests are in `app/src/test`, and use JUnit 4. Those that need Android use Robolectric. Tests that need a real system are in `app/src/androidTest`.
- Name a test after the behaviour and the result: `` `a locked app keeps its limit until the lock ends` ``. Names in `androidTest` need underscores, because Android 10 does not accept spaces.
- Use the fakes in `Fakes.kt` instead of a mocking library.
- Wait with `eventually { }`, never with a fixed `sleep`.
- At least 80% of lines must be covered, or CI fails.

```bash
./gradlew testDebugUnitTest -PtestForks=2          # faster, needs about 2 GB of free memory
./gradlew testDebugUnitTest --tests '*FocusGuard*' # one class
./gradlew koverHtmlReportDebug koverVerifyDebug    # coverage, in app/build/reports/kover
./gradlew connectedDebugAndroidTest                # needs an emulator; clears FocusLite's data on it
```

### Known bugs

Some tests are wrapped in `knownBug("AUDIT-10") { ... }`. They describe the **right** behaviour for a bug listed in [docs/AUDIT.md](docs/AUDIT.md). When you fix one, its test fails with "seems to be fixed". Remove the wrapper, keep the check, and update the audit.

## Commits

- Write the subject as an instruction, in up to 72 characters: `Keep locks when the date is changed`.
- Use the body to say why, if it is not obvious.
- Make one change per commit. Keep reformatting separate.
- Name the finding when you fix one: `Fix lost ticks in the app list (AUDIT-05)`.
- Never commit keystores, passwords or `local.properties`.

## Pull requests

Work on a branch named after the change, such as `fix/midnight-lock`.

- [ ] The change does one thing, and the description says why
- [ ] New behaviour has tests, and a fixed bug has a test that failed before
- [ ] `./gradlew testDebugUnitTest koverVerifyDebug lintDebug` passes
- [ ] Tried on a phone or emulator if it touches blocking, locks, the home screen or permissions
- [ ] New public functions have KDoc, and the README is updated if behaviour or settings changed
- [ ] Saved data from the previous version still loads
- [ ] Screenshots for visible changes, in light and dark
- [ ] No new permission or dependency without a reason in the description

## Releases

Pushing a tag such as `v1.2.0` builds a signed app and publishes it as a pre-release. Once someone approves it, the same file becomes the full release. The one-time setup is described at the top of [.github/workflows/ci.yml](.github/workflows/ci.yml).
