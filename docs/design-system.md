# DariQ visual system

## Direction

The journal opens with a blue–teal illustrated header. The D mark and medical cross appear in the launcher, startup window and app header. Coral is reserved for small decorative accents. Text and controls use Material color roles in both light and dark themes.

| Role | Light palette |
| --- | --- |
| Primary | #2455AC |
| Secondary | #096B78 |
| Decorative accent | #E86C60 |
| Page | #F1F5FB |
| Text | #172943 |

The dark palette uses navy surfaces and lighter blue, teal and coral foregrounds. Brand gradients are used for the journal header and primary actions. Form fields, article text and data tables retain solid surfaces.

## Motion

The system launch icon animates on Android 12 and later. A brief, skippable Compose launch overlay follows the first activity creation. It does not wait for the network. The journal illustration and footer have slow decorative motion. Navigation and button states animate, and loading indicators reflect actual requests. Decorative motion follows the device animator setting.

## References

- [Android splash screens](https://developer.android.com/develop/ui/views/launch/splash-screen)
- [Compose animation guide](https://developer.android.com/develop/ui/compose/animation/quick-guide)
- [Material motion](https://m3.material.io/styles/motion)
- [Material color roles](https://m3.material.io/styles/color/the-color-system/)
- [Compose accessibility defaults](https://developer.android.com/develop/ui/compose/accessibility/api-defaults)

Check the interface on small screens, in both themes and with TalkBack and animations disabled before release.

## Components (`app/src/main/java/kz/aiu/dariq/design/` and `ui/`)

Every screen is built from these pieces. A new screen should not draw its own buttons, empty
states or banners.

| Component | File | Use |
| --- | --- | --- |
| `DariqGlyph(glyph, tint, size)` | `design/Glyphs.kt` | Line icons drawn on Canvas (no icon dependency). Decorative by default; give the parent a description when the icon is the only label. |
| `PrimaryActionButton` / `DariqActionButton` | `design/ActionButton.kt` | One main action per screen. `loading` shows a spinner and a `stateDescription` ("Saving…"); the button keeps its width. |
| `SecondaryActionButton(destructive)` | `design/ActionButton.kt` | Outlined. `destructive = true` uses the error colour for remove/erase. |
| `EmptyState(title, message, glyph, actionLabel, onAction)` | `design/States.kt` | Nothing to show yet; always says what to do next. |
| `ErrorState(message, onRetry, title)` | `design/States.kt` | A request failed and the screen has nothing else to show. Always offers Retry. |
| `LoadingState(label)` | `design/States.kt` | First load only. Later refreshes use a thin progress bar so content stays visible. |
| `NoticeBanner(text, glyph, tone, action)` / `OfflineBanner` | `design/States.kt` | Inline status above content (cached data, partial failure, form errors). Polite live region. |
| `SectionHeader`, `ScreenTitle` | `design/Layout.kt` | Headings for TalkBack navigation by heading. |
| `DariqTopBar(title, onBack, actions)` | `design/Layout.kt` | Nested screens: details, reader, profile, settings, conflicts. |
| `ConfirmationDialog(destructive)` | `design/Layout.kt` | Delete, remove, erase cloud copy, admin save, discard edits. Cancel never changes data. |
| `Modifier.contentWidth()` | `design/Layout.kt` | Max 680 dp, centred on tablets and in landscape; short text stays start-aligned. |
| `MedicineCard`, `Badge` | `ui/medicine/MedicineCard.kt` | OpenFDA label summary with saved and schedule-count badges. |
| `ScheduleCard`, `ReminderBanner` | `ui/schedule/ScheduleScreen.kt` | One schedule with its state (active, disabled, not started, finished); reminder permission problems. |
| `DoseHistoryCard`, `DoseStatusBadge` | `ui/history/DoseHistoryCard.kt` | One intake. Each state has its own glyph and text. |
| `WeeklyStatsCard` | `ui/history/WeeklyChart.kt` | Stacked bars from `PeriodSummary`, week switching, spoken description per day. |
| `SyncStatusCard`, `ConflictScreen` | `ui/sync/` | Sync phase with consent, retry, turn off, erase; field comparison for conflicts. |
| `BookmarkButton` | `journal/BookmarkButton.kt` | Save-for-offline toggle with a state description. |
| `UiFormats` | `ui/Formats.kt` | Locale-aware time and dates (24 h in Russian and Kazakh, 12 h in English). |

## States

Each data screen has the same set of states; `docs/USER_FLOWS.md` lists them per screen.

| State | Pattern |
| --- | --- |
| Loading (first) | `LoadingState` |
| Refreshing | Thin `LinearProgressIndicator`, content stays |
| Empty | `EmptyState` with the next action |
| No match for a filter | `EmptyState` with "Reset filters" |
| Offline with cache | `NoticeBanner` (warning) + cached content |
| Error without cache | `ErrorState` with Retry |
| Saving | Button `loading`, input kept |
| Saved | Snackbar from `DariqViewModel.feedback` |

Status is never shown by colour alone: dose states, sync phases and form errors always have a
glyph **and** text. Status colours come from Material roles (`secondary` taken, `tertiary`
skipped, `error` missed/error, `primary` planned/due, `surfaceVariant` unmarked), so the dark
theme keeps contrast without extra values.

## Accessibility rules

- Touch targets are at least 48 dp; whole rows are clickable for checkboxes, radios and switches
  (`toggleable` / `selectable` with a role).
- Screen and section titles are headings.
- Cards merge their text into one TalkBack item; actions inside keep their own descriptions with
  the medicine name and time ("Mark as taken: Test medicine A, 9:00").
- Charts have a description per day and the totals are also written as text.
- Errors and status changes are polite live regions; field errors use `semantics { error() }`.
- Decorative art (journal covers, hero, footer) is hidden from TalkBack.
- Motion follows the system animator setting (`motionEnabled()`); with animations off, charts
  appear at full height and decorative loops stop.

## Content rules

- The dosage is free text copied from the specialist's prescription. The app never calculates
  or suggests a dose, and no screen generates medical advice.
- OpenFDA data is labelled as reference information from the US.
- Notifications, snackbars and logs never contain the IIN or medical data.
- Demo and test data are fictional and marked as such ("Тестовый препарат А").
