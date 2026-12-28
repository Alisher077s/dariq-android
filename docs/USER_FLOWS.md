# DariQ user flows (Compose UI)

Routes live in `DariqApp` (`MainActivity.kt`): five tabs plus nested screens (medicine details,
profile, settings) and full-screen dialogs (schedule editor, conflict comparison). Each route
keeps its own saved state (`SaveableStateHolder`), so switching tabs and rotating the screen keep
scroll position, filters and typed text. Passwords are the exception: they are kept only in
memory.

## Navigation

- Guest: Journal · Search · Favorites · Sign in.
- Signed in: Today · Search · Mine · Schedule · Journal. History opens from Today; profile and settings from the header.
- The medicine details screen hides the bottom bar.

## 1. Guest reads the journal

Journal (tab 0) → category chip or "Search and filters" → article → reader → Save (offline) → Back.

| State | What the user sees |
| --- | --- |
| First start offline | Seeded articles from `journal_seed.json` |
| Refreshing | Thin progress bar, articles stay |
| One source failed | Banner naming the source; other sources updated |
| All sources failed, cache present | Offline banner with Retry |
| All failed, no cache | Error state with Retry |
| "Saved" with nothing saved | Empty state explaining offline saving |
| Filter with no match | Empty state with "Reset filters" |

## 2. Find a medicine

Search (tab 1) → type (max 80 characters, IME Search) → results → details.

| State | What the user sees |
| --- | --- |
| Before searching | Hint: OpenFDA labels are in English, type in Latin letters |
| Blank query submitted | Field error "Enter a brand or generic name." |
| Loading | Spinner in the button and a described loading block |
| Nothing found | Empty state with advice |
| Offline / 429 / server error | Error state with Retry; cached results stay listed |

Details show the OpenFDA label in sections (long ones collapsed), a reference-data notice, Save to
library and Add schedule.

## 3. Guest favorites and actions that need an account

A guest saves favorites on the phone; after sign-in they move to the account. Scheduling still asks to sign in first.

### Continuing after sign-in

Guest taps Medicines, Schedule or History, or "Add schedule" on a medicine → Profile (sign in) →
after sign-in the app returns to that tab, or to that medicine with the editor open. The medicine
is held in memory even if it came from a search result that is not stored.

## 4. Library

Medicines (tab 2): search inside the library, sort by name, recently added or with schedules,
remove with confirmation. The confirmation says whether linked schedules keep reminding.

## 5. Create, edit, delete a schedule

Details → Add schedule → editor (full screen):

1. Dosage: free text from the specialist's prescription (required, up to 200 characters).
2. Times: Material 3 time picker; several times per day allowed, duplicates refused.
3. Days: weekday chips, "Every day", "Weekdays".
4. Period: start date, end date or "Indefinite".
5. Enabled (when editing).

Save validates locally, shows errors under each field and a summary banner, and keeps the input
if Room or validation fails. Several times are saved in one transaction as separate schedules.
Closing with changes asks before discarding. A snackbar confirms the save.

Schedule (tab 3): day view with the next intake (from `OccurrenceCalculator`), reminder status,
sync card; "All schedules" lists active and disabled ones. Delete asks first; history is kept.

## 6. Mark an intake and review history

Notification or History (tab 4) → Taken / Skipped on an intake that is due or unmarked. Future
intakes are shown as planned and cannot be marked. Filters: day (today and 13 days back) and
status (all, taken, skipped, without a mark, planned). The day summary and the weekly chart come
from the same `DoseHistory.summarize`. Week arrows go back up to 52 weeks; the percentage appears
only once at least one intake time has passed.

## 7. Cloud sync and conflicts

Schedule tab → sync card:

| Phase | Card | Action |
| --- | --- | --- |
| Local only | Off, data on this device | Consent checkbox → Turn on |
| Pending | Count of changes waiting | Sync now |
| Offline | Changes saved on the phone | Sync now |
| Synced | Last sync time | Sync now |
| Conflict | Number of records to decide | Compare versions → keep phone or server version per record |
| Session expired | Data on the phone kept | Sign in again |
| Error / rejected | Failure or rejected count | Sync now |

Turn off keeps both copies; "Turn off and delete cloud data" asks for confirmation first.

## 8. Profile and admin

Sign in / register with inline email and password hints → overview (next intake, 7-day bars) →
edit profile (consent for IIN and medical data) → administrator-only user list (loading, empty,
load more) → inspect or edit permitted profile fields, or block/unblock a non-admin account →
read the append-only activity log. The API enforces role checks and writes the administrative
actions to PostgreSQL; see [backend audit](BACKEND_AUDIT.md). Admin account creation is a
separate one-shot command described in [backend setup](../backend/README.md).

## 9. Settings

Language (system, Қазақша, Русский, English) and theme (system, light, dark) as radio groups.
The change applies at once and survives restart.
