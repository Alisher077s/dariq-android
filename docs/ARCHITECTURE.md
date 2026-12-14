# DariQ — System Architecture

## 1. Overview

DariQ is an offline-first Android application for medicine information,
medication scheduling and reminders.

The project follows Clean Architecture and MVVM principles.

## 2. Architecture Layers

### Presentation Layer
- Jetpack Compose
- Material 3
- ViewModel
- StateFlow
- Navigation Compose

Responsible for displaying UI and handling user interactions.

### Domain Layer
- Domain Models
- Repository Interfaces
- Use Cases

Contains the main business logic and does not depend on Android UI.

### Data Layer
- Room Database
- Retrofit
- OkHttp
- Repository Implementations
- Data Mappers

Responsible for local and remote data operations.

## 3. Data Sources

### Room Database
Stores:
- Medicines
- Medication schedules
- Dose history
- Search history

Room is the primary local data source.

### OpenFDA API
Provides external medicine information.

Endpoints:
- Drug Label API
- National Drug Code API

API documentation:
https://open.fda.gov/

### Backend API
Planned backend:
- Python
- FastAPI
- PostgreSQL
- JWT Authentication

Responsible for user accounts and cloud synchronization.

## 4. Offline-First Strategy

1. The application reads locally stored data from Room.
2. The user can access saved medicines without internet.
3. Remote data is requested through Retrofit.
4. Successful responses are saved in Room.
5. The UI observes database changes through Flow.

## 5. Notifications

- AlarmManager — scheduled medication reminders.
- BroadcastReceiver — receives alarm events.
- NotificationManager — displays notifications.
- WorkManager — background synchronization and recovery tasks.

The application must handle notification permissions and device restarts.

## 6. Main Data Flow

User Interface
    ↓
ViewModel
    ↓
Use Case
    ↓
Repository
    ↓
Room Database / OpenFDA API / Backend API

## 7. Technology Stack

| Component | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose |
| Architecture | Clean Architecture + MVVM |
| Local Database | Room |
| Network | Retrofit + OkHttp |
| Async Operations | Coroutines + Flow |
| Dependency Injection | Hilt |
| Navigation | Navigation Compose |
| Background Tasks | WorkManager |
| Precise Reminders | AlarmManager |
| External Data | OpenFDA |
| Backend | FastAPI |
| Cloud Database | PostgreSQL |

## 8. Security and Reliability

- Store sensitive authentication data securely.
- Use HTTPS for network communication.
- Validate user input.
- Handle network errors and timeouts.
- Keep medication data available offline.
- Do not provide autonomous medical recommendations.

## 9. Important Medical Disclaimer

DariQ is an educational software project.
It does not replace doctors, pharmacists or professional medical advice.
Users must follow prescriptions and instructions from qualified healthcare professionals.
