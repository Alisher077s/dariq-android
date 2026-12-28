# DariQ UI screenshots

Rendered on the `dariq36` emulator (Pixel 6 profile, API 36) with the app language set to Russian.
All data is fictional (`app/src/androidTest/java/kz/aiu/dariq/ui/UiFixtures.kt`): no real
patients, IIN, prescriptions or OpenFDA/RSS content. Journal covers are the app's own generated art.
The Kazakhstan market preview was captured separately on `DariQ_disposable` (API 37) in Kazakh;
its fictional package and prices are clearly labelled as a demo.

| File | Screen |
|------|--------|
| 01_journal.png | Journal with category chips, refresh state and saved item |
| 02_journal_reader.png | Reader with top bar, save toggle and source link |
| 03_search_results.png | Medicine search results (one item already in the library) |
| 04_search_offline.png | OpenFDA unreachable: error with retry, cached result kept |
| 05_medicine_details.png | Medicine details with library and schedule actions |
| 06_library.png | Personal library with search, sort and schedule counts |
| 07_schedule_editor_errors.png | Schedule editor after saving with an empty dosage |
| 08_schedule_day.png | Schedule by day: next dose, reminder status, sync card |
| 09_schedule_all.png | All schedules, active and disabled sections |
| 10_delete_confirmation.png | Delete confirmation for a schedule |
| 11_history.png | History with weekly chart, filters and status badges |
| 12_history_dark.png | History in the dark theme |
| 13_sync_states.png | Sync: consent before enabling; offline with pending changes |
| 14_sync_conflict.png | Conflict comparison: phone vs server values |
| 15_large_font.png | History at font scale 2.0 |
| 16_settings_dark.png | Settings (language and theme radio groups), dark theme |
| 17_kz_market_demo.png | Kazakhstan pharmacy-card preview in Kazakh; fictional offers and drawn package |

## Regenerating

```
./gradlew :app:installDebug :app:installDebugAndroidTest
adb shell cmd locale set-app-locales kz.aiu.dariq --locales ru-RU
adb shell am instrument -w -e class kz.aiu.dariq.ui.ScreenshotTour -e screenshots true \
  kz.aiu.dariq.test/androidx.test.runner.AndroidJUnitRunner
adb exec-out run-as kz.aiu.dariq cat files/screenshots/01_journal.png > docs/screenshots/01_journal.png
```

Without the `screenshots=true` argument `ScreenshotTour` returns at once (and logs that it was
skipped), so the normal `connectedDebugAndroidTest` run does not render or save anything.

To regenerate only the Kazakh preview, set the app locale to `kk-KZ`, run `ScreenshotTour` with
`screenshots=true` as above, and pull `files/screenshots/17_kz_market_demo.png` with
`adb exec-out run-as kz.aiu.dariq cat ...`. The screenshot-tour test renders this item after
selecting **Kazakhstan** in search.
