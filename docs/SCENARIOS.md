# Demo scenarios

Use only the test accounts of a local server and fictional medicines.

| # | Scenario | Data source | Needs |
| --- | --- | --- | --- |
| 1 | Guest reads the journal and the tip of the day | Feeds / cache; FDA quotes | Network optional |
| 2 | Guest searches, filters, saves a favorite | OpenFDA | Network |
| 3 | Guest searches the Kazakhstan state register and saves a result | data.egov.kz through Go API | `DARIQ_EGOV_API_KEY` on server; without it, verify the configured-state message |
| 4 | Sign in; favorites are still there | Go API, Room | Server |
| 5 | Today: next intake, mark taken or skipped | Room | — |
| 6 | Reminder opens the app straight to Today | AlarmManager | Notification permission |
| 7 | Change language and theme | Android per-app language | — |
| 8 | Admin edits, blocks and unblocks a user; reads the log | Go API | Server, admin account |
