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
| Kazakhstan register | Not connected | `data/catalog/MedicineCatalog` is the adapter interface; see below |
| Journal | Ministry of Health of Kazakhstan and FDA feeds, cached; bundled seed | Source and publication date |
| Safety tips | Four quotes from one FDA page (`assets/safety_tips.json`) | Original, DariQ translation, link, page date, check date |
| Medicine pictures | DariQ's own capsule drawing | "Not a photo of the package" |

### Kazakhstan register (checked 2026-12-28)

No documented public NDDA API was found. data.egov.kz lists a quarterly register dataset that needs
a personal API key and acceptance of its terms; its columns could not be confirmed without one. The
app therefore fetches nothing, scrapes nothing and shows no prices. To connect it: register on
data.egov.kz, read the terms, keep the key on the Go backend, cache there, and implement
`MedicineCatalog`. Regulated maximum prices are published as annexes to Ministry of Health orders;
they are ceilings, not pharmacy prices.
