# DariQ — architecture

DariQ is an offline-first Android app (Kotlin, Jetpack Compose) with a Go API and PostgreSQL.
It is a study project for reference information and reminders, not medical advice.

## Android

| Area | Where | Notes |
| --- | --- | --- |
| Navigation and app state | `MainActivity.kt` | One `AnimatedContent` over a small route string; no Navigation Compose |
| ViewModels | `DariqViewModel`, `profile/ProfileViewModel`, `journal/JournalViewModel` | State as `StateFlow` |
| Screens | `ui/today`, `ui/medicine`, `ui/schedule`, `ui/history`, `ui/sync`, `journal`, `profile` | Screens take state and callbacks, so UI tests need no server |
| Design system | `design/`, `ui/theme` | See [design-system.md](design-system.md) |
| Local data | `data/` (Room v3), `data/LocalStore` | One database per account plus a guest database |
| Sync | `sync/` | Outbox in the same transaction as each change; explicit consent |
| Reminders | `reminders/` | AlarmManager, restored after reboot and time changes; WorkManager for background sync and journal updates |

Guest favorites live in `dariq_guest.db`. On sign-in `LocalStore.adoptFavorites` writes them to the
account database and removes them from the guest one.

Room migrations: 1→2 (UUIDs, favorites, sync tables), 2→3 (`labelDate`, `route`, `fetchedAt` on
medicines). Exported schemas are in `app/schemas`.

## Backend

`backend/` is `net/http` over PostgreSQL: accounts, opaque sessions, encrypted profiles, consented
sync, and administration. Migrations are append-only (`backend/migrations`, currently 7).
Administrator rights are checked on every request by the server; hiding a button is not the control.
See [backend/README.md](../backend/README.md) and `backend/openapi.yaml`.

## Data sources

| Data | Source | Shown with |
| --- | --- | --- |
| Medicine labels | OpenFDA drug label API (USA) | "OpenFDA, USA", label `effective_time` or the date received |
| Kazakhstan register | data.egov.kz API v4 through Go proxy, requires `DARIQ_EGOV_API_KEY` | Source is stored on the Room record; official register link remains available |
| Journal | Ministry of Health of Kazakhstan and FDA feeds, cached; bundled seed | Source and publication date |
| Safety tips | Four quotes from one FDA page (`assets/safety_tips.json`) | Original, DariQ translation, link, page date, check date |
| Medicine pictures | DariQ's own capsule drawing | "Not a photo of the package" |

### Kazakhstan register

The official NDDA site provides the current registration check. The data.egov.kz dataset is the
searchable integration source and documents API v4, mapping/version discovery, paging and fuzzy
search. The Go service discovers the latest dataset version, returns at most 20 matching records,
and keeps its developer key in `DARIQ_EGOV_API_KEY`. The Android APK never contains this key. If
the variable is absent, the app explains that the source is not configured. Search data is not
cached by the server; matching reference records are cached in the owner's Room database.

The integration displays registration fields only. It does not claim a record is currently active
when the source does not provide a status, and it does not show pharmacy prices. A registered
maximum price is not the same as a live pharmacy offer.
