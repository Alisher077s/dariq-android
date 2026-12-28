# DariQ visual system

## Direction

Emerald is the brand base. A teal → blue → indigo gradient with two soft glows marks only the large
accent blocks (next intake, search header, medicine picture, profile header). Coral marks important
statuses. Ordinary cards are solid. The DariQ mark and its blue–teal tile are unchanged.

| Role | Light | Dark |
| --- | --- | --- |
| Page / card | `#F3F8F7` / `#FFFFFF` | `#071311` / `#10201D` |
| Primary | `#00695C` | `#55DCC4` |
| Info (reference data) | `#2455AC` | `#9DBBF5` |
| Error / warning | `#B03A31` / `#9C4A2C` | `#FF9F92` / `#FFB59B` |
| Hero gradient | `#00796B → #1B5FB8 → #4338CA` | `#0B5D52 → #14427F → #2E2774` |

Tokens are in `ui/theme/Theme.kt` and `ui/theme/Tokens.kt`; contrast is covered by `ThemeContrastTest`.

## Motion

| What | Where | Duration |
| --- | --- | --- |
| Launch mark and glow (skipped when a reminder opens the app) | `design/Brand.kt` | 600 ms |
| Tab indicator | `design/NavBar.kt` | spring |
| Card → medicine details (shared bounds) | `design/Shared.kt` | about 300 ms |
| Favorite heart | `design/HeartButton.kt` | 340 ms |
| Intake mark and progress ring | `ui/today/TodayScreen.kt` | 300–500 ms |
| Skeleton shimmer, only while loading | `design/Skeleton.kt` | 1.2 s cycle |
| Empty and error blocks | `design/States.kt` | 300 ms |

With system animations off (`motionEnabled()`): no shimmer, no shared transition, no slide or spring.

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
