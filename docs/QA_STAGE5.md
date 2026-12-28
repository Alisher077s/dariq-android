# DariQ stage 5 — QA report

Date: 2026-12-28. The Compose tests and screenshot used only the disposable `DariQ_disposable`
AVD. The connected Samsung phone was not touched.

## Changes reviewed

- The Kazakhstan search screen now opens the external i-teka live search for current pharmacy
  offers. DariQ does not scrape or cache prices.
- Debug builds show a separate sample card with fictional pharmacies, amounts and a drawn package.
  It is excluded from the state-register results and is not shown in release UI.
- The journal has 21 localized daily tips in Kazakh, Russian and English. Each tip links to its
  supporting government or health-authority source and is marked as general information.
- The teacher walkthrough and screenshot index explain which data is live and which is fictional.

## Commands and results

| Command | Result |
| --- | --- |
| `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug` | Successful; 111 unit tests passed; debug APK built; lint reported 28 warnings and 0 errors. |
| `./gradlew :app:connectedDebugAndroidTest` | 74 tests: 73 passed, 1 failed in the existing schedule editor test `ScheduleUiTest.editingChangesTheExistingSchedule` (expected save callback once, observed zero). The changed Kazakhstan/tip UI test passed. |
| `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=kz.aiu.dariq.ui.ScheduleUiTest#editingChangesTheExistingSchedule` | The one failing schedule test passed on isolated retry. |
| `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.screenshots=true -Pandroid.testInstrumentationRunnerArguments.class=kz.aiu.dariq.ui.ScreenshotTour#tour` | Passed; the Kazakhstan demo screen was captured from the running app. |
| `./gradlew :app:assembleRelease` | Successful. Android Gradle reported that `libandroidx.graphics.path.so` could not be stripped and was packaged as-is. |
| `cd backend && go test ./... && go vet ./...` | Successful. |
| `git diff --check` | Clean. |

## Known limits

- The Android state-register search still needs `DARIQ_EGOV_API_KEY` on the Go API host.
- Retail prices and real package photographs are not bundled. Open i-teka to check a selected city;
  confirm price and stock with the pharmacy. The demo card is explicitly fictional.
- One full instrumentation run exposed a flaky failure in an unchanged schedule editor test; its
  isolated retry passed. Keep this in mind when presenting the suite as evidence.
- This QA pass did not test live third-party services or production credentials.
