# DariQ UI testing

## Commands

```
./gradlew :app:testDebugUnitTest          # JVM tests, including UI logic
./gradlew :app:assembleDebug
./gradlew :app:lintDebug
./gradlew :app:connectedDebugAndroidTest  # needs a running emulator or device
```

On Windows use `gradlew.bat` or Git Bash. The tests need JDK 21+ (`JAVA_HOME` pointing to the
Android Studio JBR works).

## What is covered

### JVM tests (`app/src/test/java/kz/aiu/dariq/ui`)

| Suite | Tests | What it checks |
| --- | --- | --- |
| `medicine/MedicineUiTest` | 8 | Search states (idle, loading over old results, results, nothing found, failures keep cache), query validation, library filter and sort |
| `schedule/ScheduleFormTest` | 9 | Dosage required and length, errors next to each field, duplicate times, same-day end, one input per time, editing, store errors mapped to fields |
| `schedule/ScheduleUiTest` | 5 | Day plan by weekdays, enabled state and period, lifecycle labels, sorting, reminder problem priority |
| `history/HistoryUiTest` | 7 | Status filters, local-day (not UTC) grouping, day summary, future intakes never "missed", no percentage for an empty week, 14 pickable days |
| `sync/SyncUiTest` | 6 | Conflict comparison lists only changed fields, open-ended and disabled values, deleted side, dose logs, broken payloads |

### Compose UI tests (`app/src/androidTest/java/kz/aiu/dariq/ui`)

All data comes from `UiFixtures` (fictional). No test calls OpenFDA, RSS or the Go API: the
screens are stateless functions and the tests pass their state in.

| # | Scenario | Test |
| --- | --- | --- |
| 1 | Guest opens the journal | `JournalUiTest.guestSeesJournalArticles` |
| 2 | Category select | `JournalUiTest.categoryChipFiltersArticles` |
| 3 | Save article | `JournalUiTest.savingAnArticleChangesItsState` |
| 4 | Saved article opens | `JournalUiTest.savedArticleOpensInReader` |
| 5 | Search loading | `MedicineUiTest.searchShowsLoading` |
| 6 | Empty search message | `MedicineUiTest.emptyQueryShowsMessageAndDoesNotSearch`, `nothingFoundIsExplained` |
| 7 | Network error offers retry | `MedicineUiTest.networkErrorOffersRetry` |
| 8 | Medicine card opens | `MedicineUiTest.medicineCardOpensDetails` |
| 9 | Guest goes to sign-in | `AppNavigationUiTest.guestOpeningScheduleIsSentToSignIn` |
| 10 | Authorized user opens schedule | `ScheduleUiTest.signedInUserSeesTheirSchedule` |
| 11 | Schedule form validates | `ScheduleUiTest.editorValidatesDosage` |
| 12 | Schedule edited | `ScheduleUiTest.editingChangesTheExistingSchedule` |
| 13 | Delete requires confirmation | `ScheduleUiTest.deleteAsksForConfirmation`, `cancellingDeleteKeepsSchedule` |
| 14 | History shows real records | `HistoryUiTest.historyShowsRecordsWithStatusText` |
| 15 | Theme switch | `SettingsAndSyncUiTest.themeCanBeSwitched` |
| 16 | Language switch | `SettingsAndSyncUiTest.languageCanBeSwitched` |
| 17 | Profile error shown | `AppNavigationUiTest.failedSignInShowsAnError` |
| 18 | Sync conflict shown | `SettingsAndSyncUiTest.conflictIsShownAndCanBeResolved` |

Other UI tests: partial journal source failure, medicine details, empty schedule leading to the
library, history status filter, marking an unmarked intake, empty history, sync consent before
enabling, and confirmation before erasing cloud data.

Scenario 9 runs `MainActivity` as a guest. Scenario 17 is covered by a sign-in error on the
profile screen, not a profile save error: saving a profile needs a signed-in API session, which
the tests do not depend on. With no API running the error is "no connection", with one it is
"wrong email or password"; the test accepts either and checks that the message is shown. The
profile save error uses the same banner (`ProfileScreen`, error `NoticeBanner`).

## Results (25 Dec 2026, emulator `dariq36`, Pixel 6 profile, API 36)

| Check | Result |
| --- | --- |
| `testDebugUnitTest` | 100 tests, 0 failures |
| `assembleDebug` | passed |
| `lintDebug` | 0 errors, 28 warnings (dependency/version notices, 1 AppBundleLocaleChanges, 3 UseKtx in other owners' files) |
| `connectedDebugAndroidTest` | 64 tests, 0 failures (28 UI tests in `kz.aiu.dariq.ui`, the opt-in screenshot tour, 35 existing Room, sync, journal and profile tests) |

## Screenshots

`ScreenshotTour` renders the screens in `docs/screenshots` and is opt-in; see
`docs/screenshots/README.md`. The normal `connectedDebugAndroidTest` run does not save anything.

## Manual checks done

- Dark theme on every screen (`12_history_dark.png`, `16_settings_dark.png`).
- Font scale 2.0 (`15_large_font.png`): text wraps, nothing clipped.
- Russian app locale on the emulator (`adb shell cmd locale set-app-locales`); the English UI
  was checked for untranslated category labels in the journal and reader.

Not done: a full TalkBack walk-through on a physical device, a Kazakh visual pass on the
emulator, a run with animations off, and end-to-end runs against the Go API (no Go or Docker on
the machine used).
