# DariQ 💊

**Medicine Guide & Smart Reminder**

Your medicine. Your schedule. Your care.

DariQ is an Android application designed to help users find medicine information, manage medication schedules, and receive timely reminders.

## Project Goal

Build an offline-first medicine guide and medication reminder application with OpenFDA integration and cloud synchronization.

## Features

- Medicine search using OpenFDA API
- Medicine information and details
- Personal medicine library
- Medication schedules
- Multiple reminders per day
- Medication intake history
- Local offline storage
- Account profiles and administrator access
- User authentication
- Kazakh, Russian and English interface

## Tech Stack

### Android
- Kotlin
- Jetpack Compose
- Material 3
- MVVM
- Clean Architecture
- Room Database
- Retrofit
- Coroutines and Flow
- WorkManager

### Backend
- Go HTTP API
- PostgreSQL
- Opaque bearer sessions

See [backend setup and API documentation](backend/README.md). Local schedules remain on the device.

## Run and design

- [Android Studio setup](docs/android-studio.md)
- [Go API and PostgreSQL setup](backend/README.md)
- [Visual system and design references](docs/design-system.md)

Android Studio runs the Android app. Start the Go API and PostgreSQL separately to use account features.

## Team

Group 2 — Astana International University

| Member | Responsibility |
|---|---|
| Alisher Sembek | Android architecture and integration |
| Sayan | OpenFDA integration |
| Sayat | Database and medication reminders |
| Omar | UI/UX and Compose screens |

## Data Sources

- [OpenFDA Drug Label API](https://open.fda.gov/apis/drug/label/)
- [OpenFDA NDC API](https://open.fda.gov/apis/drug/ndc/)

## Disclaimer

DariQ is an educational project and is not a substitute for professional medical advice.

Medicine information is provided for reference. Users should follow the instructions of their healthcare professionals.
