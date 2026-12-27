# DariQ — UI audit (Omar, Compose UI zone)

Audit date: 2026-12-25. Base: `feature/sayat-room-reminders` (PR #4, Room v2, weekday
schedules, history and the sync client). The UI work in `feature/omar-compose-ui` builds on
that branch because `main` still has the version 1 schedule model (one daily time).

Method: read every Kotlin file in `app/src/main`, the resources in all three languages, the
Room entities and DAOs, `DariqViewModel`, `ProfileViewModel`, `JournalViewModel`, the sync
repository and the Go contract in `docs/team-plan/CONTRACT.md`. Builds and checks were run
locally with Android SDK 37 and JBR 25:

| Check | Baseline result |
| --- | --- |
| `./gradlew :app:assembleDebug` | passed |
| `./gradlew :app:testDebugUnitTest` | passed |
| `./gradlew :app:lintDebug` | 0 errors, 39 warnings (7 UnusedResources, 6 UseKtx, 1 RedundantLabel, 1 AppBundleLocaleChanges, 24 dependency/version notices) |

`LocalContextConfigurationRead` and `MissingTranslation` for `app_name`, reported by the earlier
audit, are already fixed on `main` (d5b21ee, 01a6864) and on the base branch (2f64c37).

## 1. Screens

| Screen | File | Data source | Notes |
| --- | --- | --- | --- |
| Launch overlay | `design/Brand.kt` `DariqLaunchOverlay` | none | System splash on API 31+, then a skippable 0.6 s Compose overlay. No network wait. |
| Journal (guest home) | `journal/JournalScreen.kt` | `JournalViewModel.articles` (Room Flow), `sync` StateFlow | Hero, category chips, collapsible search/source/sort, featured card, paging by 12. |
| Article reader | `journal/JournalReader.kt` | same article from Room | Back, cover, source + date, bookmark, summary, link to source. |
| Medicine search | `MainActivity.kt` `SearchPage` | `DariqViewModel.search` StateFlow | Query field, OpenFDA button, notice, results. |
| Medicine details | `MainActivity.kt` inline `LazyColumn` | merged `medicines` + search results | Save/remove, schedule, six label fields. |
| My medicines | `MainActivity.kt` `MedicineList` | `DariqViewModel.saved` (Room Flow) | Plain list, no search, sort or actions. |
| Schedule | `ScheduleScreens.kt` `ScheduleTab` | `schedules`, `nextDose`, `reminderStatus`, `sync` | Functional cards by Sayat, marked for UI refinement. |
| Schedule editor | `ScheduleScreens.kt` `ScheduleDialog` | `EditorState` | AlertDialog with text fields for hour, minute and ISO dates. |
| History | `ScheduleScreens.kt` `HistoryTab` | `history`, `week` | 14 days of expected and recorded intakes, week totals. |
| Profile / auth / admin | `profile/ProfileScreen.kt` | `ProfileViewModel.state` | Login, register, overview, editor, admin list and editor. |
| Settings | `SettingsScreen.kt` | `AppPreferences` | Language and theme radio lists. |

## 2. Navigation map

```
Launch ─► Journal (tab 0) ─► Reader ─► Back ─► Journal
          Search (tab 1) ─► Medicine details ─► Back ─► Search
          Medicines (2) ┐
          Schedule (3)  ├─ guest ─► Profile (sign in) ─► after sign in: Profile overview
          History (4)   ┘
          Header: Profile, Settings (overlay routes, Back closes them)
Medicine details ─► Schedule editor (dialog) ─► save ─► stays on details
```

Routes are kept in `rememberSaveable` state inside `DariqApp` and rendered by one
`AnimatedContent`. Navigation Compose is not used; the flat route set is small and the current
approach already survives rotation, so a migration would be churn without user benefit.

## 3. Issues found

Severity: **H** blocks a real scenario, **M** visible defect, **L** polish.

### Navigation
- **H** Signing in from a guarded tab (Medicines, Schedule, History) always lands on the profile
  overview. The tab the user wanted is lost (`LaunchedEffect` sets `profileOpen = true`).
- **H** A guest who taps "Schedule" on a medicine is sent to sign in; after signing in the medicine
  and the editor are forgotten.
- **M** Medicine details are only reachable while the medicine is in Room or the last search
  result. Correct, but the details screen is an inline block in `MainActivity` with a text
  "← Назад" button instead of a top app bar.
- **M** Bottom navigation labels have no `maxLines` overflow handling for Kazakh at 200 % font.
- **L** Bottom bar icons are drawn on a `Canvas` with no semantics; the label covers TalkBack, so
  this is acceptable, but the selected state animation runs even with animations disabled.

### Search (OpenFDA)
- **M** States are one `message` string. Loading, empty, offline, rate limit and error look
  identical (grey text), with no retry action.
- **M** Query longer than the API accepts is not limited; whitespace-only input enables nothing
  but gives no hint. No IME search action.
- **M** Result cards show no active ingredients and no hint that more data is inside.

### Medicine details
- **M** Section titles and empty placeholders have the same weight as content; long warnings are
  one unbroken block. No expand/collapse for long label sections.
- **M** "Save" toggles silently; no feedback that the medicine was added to the library.

### Library
- **H** No search, sort, empty-state action, or remove action from the list.
- **M** Removing a medicine that has schedules gives no explanation of what happens to reminders.

### Schedule editor
- **H** Time is two free text fields; dates are typed as `YYYY-MM-DD`. Hard to use, error prone,
  inaccessible. Errors are shown in a list at the bottom instead of next to the field.
- **H** AlertDialog content is a `LazyColumn` inside a dialog; on small screens with the keyboard
  open the Save button can be pushed off screen.
- **M** Closing the dialog with unsaved input discards it without confirmation.
- **M** Empty dosage only disables Save; there is no message saying why.

### Schedule list
- **M** No grouping by day, no day picker, no visual separation of enabled and disabled entries.
- **M** Notification and exact-alarm warnings are plain text rows without hierarchy.
- **M** Sync card sits in the middle of the schedule list and mixes consent, status and conflicts.

### History and statistics
- **H** Statuses are distinguished only by the same primary-coloured text; no icon.
- **M** No date filter or day grouping; 14 days of entries form one long list.
- **M** Week summary shows adherence percent; the task brief asks not to show a percentage until
  the expected-events model is complete. `DoseHistory` has the expected model, so the value is
  real, but it needs a clear period label.
- **M** Profile `WeeklyActivity` counts all marks per day including skipped ones as "activity",
  and duplicates the history week summary with different numbers.

### Profile and admin
- **M** Error text is a red line at the top; it is not announced to TalkBack and has no retry.
- **M** Session expiry and offline restore are not explained on the profile screen.
- **M** Admin list has no empty state, no visible loading for "load more", and saving another
  user's profile has no confirmation.
- **L** Avatar initials are built from `take(1)`; empty names give an empty circle.

### Sync
- **H** Conflict UI shows only two buttons; the user cannot see the local and server values.
- **M** No status for "local record" vs "waiting" per entity; only counts.

### Journal
- **M** Partial source failure is reported as success: `refresh()` returns true if any feed
  worked, so a failing FDA feed is invisible. Repository change needed (`JournalRepository`).
- **M** Reader summary fallback "Краткое описание отсутствует." is not passed through `tr()`, so it
  stays Russian in English and Kazakh.
- **L** Cover images inside clickable cards have their own content description, so TalkBack
  reads "Cover image" for every card.

### Localization
- **H** Snackbar messages from `DariqViewModel.feedback` are shown raw. They are Russian keys, so
  English and Kazakh users see Russian text.
- **M** `tr("%02d:%02d · %s")` and `tr("Препарат")` have no resources.
- **M** Time is formatted with `%02d:%02d` instead of the locale's time format (12 h in English).

### Accessibility
- **M** Many touch targets are text buttons with 0 dp content padding (article bookmark).
- **M** Loading indicators have no description; errors are not live regions.
- **L** Status colours in history rely on colour only.

### Adaptivity
- **M** No maximum content width. On tablets and landscape the cards stretch to full width.
- **M** Landscape on a small phone: header + footer + navigation bar leave little room; the
  decorative footer should hide when height is compact.

### Performance
- **L** `DariqFooter` and the journal hero illustration each run an infinite transition. This
  is one transition each, not per card, and stops when animations are disabled. Acceptable.
- **L** `allMedicines = (stored + search.results).distinctBy` is recomputed on every
  recomposition of `DariqApp`; should be `remember`ed.

### Lint
- 7 template colours in `res/values/colors.xml` are unused.
- `android:label` on the activity repeats the application label.

## 4. Priorities

1. Lint and localization defects (feedback snackbar, untranslated strings).
2. Shared states (loading, empty, error, offline) and buttons in `design/`.
3. Navigation: continue the intended action after sign-in, top bars and Back.
4. Search states with retry, medicine details layout, library search/sort/remove.
5. Schedule editor with Material 3 time and date pickers and field-level errors.
6. Schedule list with day view and clear enabled/disabled states.
7. History with icons, filter by day and daily/weekly summaries.
8. Sync status screen and conflict comparison.
9. Profile/admin states, adaptivity, TalkBack, tests and documentation.

## 5. Work that depends on other members

| Item | Owner | Status |
| --- | --- | --- |
| Partial journal source failure flag | `JournalRepository` (Omar/Alisher) | proposed in this branch, small change |
| Feedback messages as resource ids instead of Russian strings | `DariqViewModel` (Sayat) | UI translates at display time, no VM change needed |
| Conflict payload fields | `SyncConflict` (Sayat/Sayan) | UI parses the JSON payload already stored in Room |
| Navigation changes in `MainActivity.kt` | Alisher | kept to routing and wiring; listed in the PR |

## 6. Results after the work

Status of every issue in section 3. "Fixed" means changed in `feature/omar-compose-ui`; the
commit subjects in `git log` name each change.

| Area | Issue | Status |
| --- | --- | --- |
| Navigation | Sign-in from a guarded tab lost the tab | Fixed: `pendingTab` resumes it |
| Navigation | Guest "Schedule" on a medicine lost the medicine and editor | Fixed: `pendingMedicineId`, `pendingEditor`, `heldMedicine` |
| Navigation | Details were an inline block with a text back button | Fixed: `MedicineDetailsScreen` with `DariqTopBar` |
| Navigation | Screen state reset on tab switch | Fixed: `SaveableStateHolder` per route |
| Navigation | Bottom labels at 200 % font | Kept: labels are short; checked at font scale 2.0 |
| Search | One grey message for every state | Fixed: `SearchUi` (idle, loading, results, empty, offline, 429, server, cached) with retry |
| Search | No length limit, no blank hint, no IME action | Fixed: 80-character limit with counter, blank hint, IME Search |
| Search | Cards without ingredients | Fixed: `MedicineCard` shows the generic name (active substance), manufacturer, saved and schedule badges; full ingredients are on the details screen |
| Details | Flat sections, no collapse | Fixed: headings, empty-section text, collapse after 420 characters |
| Details | Silent save | Fixed: labelled toggle and confirmation before removal |
| Library | No search, sort, remove, empty action | Fixed: `LibraryScreen` |
| Library | Removing with schedules unexplained | Fixed: confirmation text names the schedules |
| Editor | Free-text time and ISO dates | Fixed: Material 3 `TimePicker`, `DatePicker`, weekday chips, indefinite switch |
| Editor | Save button pushed off screen | Fixed: full-screen dialog with top-bar Save and `imePadding` |
| Editor | Unsaved input discarded | Fixed: discard confirmation |
| Editor | Errors at the bottom, empty dosage silent | Fixed: errors under each field and a summary banner |
| Editor | One time per schedule | Fixed: several times, saved in one transaction (`saveSchedules`) |
| Schedule | No day view, enabled/disabled mixed | Fixed: day strip and sections; next dose from `OccurrenceCalculator` |
| Schedule | Reminder warnings without hierarchy | Fixed: `ReminderBanner` with one action per problem |
| Schedule | Delete without confirmation in the screen | Fixed: confirmation inside `ScheduleScreen` |
| History | Status by colour only | Fixed: glyph + text badge per state |
| History | No filter or grouping | Fixed: day picker, status filters, day headers, day summary |
| History | Percentage without a period | Fixed: week label, week switching, percent only once an intake time has passed |
| History | Profile 7-day bars disagree with history | Kept for Alisher's decision; bars now have spoken descriptions |
| Profile | Error not announced, no retry | Fixed: live-region banner with retry or close |
| Profile | Admin list states and save confirmation | Fixed: loading, empty and audit-log confirmation |
| Profile | Session expiry not explained | Partly: sync card explains it and opens sign-in |
| Sync | Conflict without values | Fixed: `ConflictScreen` compares fields phone vs server |
| Sync | Status only as counts | Fixed: `SyncStatusCard` per phase with consent, retry and confirmed erase |
| Journal | Partial source failure hidden | Fixed: `JournalRefresh.failedSources` and a banner |
| Journal | Untranslated fallback text | Fixed |
| Journal | Cover read for every card | Fixed: covers are decorative |
| Localization | Raw Russian snackbars | Fixed: `translate()` at display time |
| Localization | `%02d:%02d` times | Fixed: `UiFormats` uses the locale (12 h in English) |
| Accessibility | Small targets, silent loading, live regions | Fixed: 48 dp rows, described loaders, live-region banners |
| Adaptivity | No max width, footer in short landscape | Fixed: `contentWidth()` (680 dp), footer hidden below 480 dp height |
| Lint | Template colours, redundant label | Fixed |

### Checks at the end of the work

| Check | Result |
| --- | --- |
| `./gradlew :app:assembleDebug` | passed |
| `./gradlew :app:testDebugUnitTest` | 100 tests, 0 failures (35 new UI-logic tests) |
| `./gradlew :app:lintDebug` | 0 errors, 28 warnings: 24 dependency/version notices, 1 AppBundleLocaleChanges, 3 UseKtx in `SecureSession.kt` and `Storage.kt` (other owners) |
| `./gradlew :app:connectedDebugAndroidTest` (emulator API 36) | 64 tests, 0 failures (28 new UI tests); details in `docs/UI_TESTING.md` |

Not done in this branch: a Navigation Compose migration (not needed, see section 2), the
profile 7-day widget redesign (Alisher's screen), and end-to-end runs against the Go API
(no Go or Docker on the machine used; sync UI was tested with stored conflicts).
