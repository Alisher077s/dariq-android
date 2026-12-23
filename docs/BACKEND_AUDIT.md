# Аудит backend и синхронизации DariQ (зона Саяна)

Дата аудита: 2026-12-23
Базовый коммит: `b6de355` (`origin/main`)
Ветка разработки: `feature/sayan-backend-sync`

## 1. Фактическая карта существующих маршрутов Go API (`SYAN001`)

Все реализованные маршруты до начала изменений находятся в `backend/internal/profile/http.go` и `backend/cmd/api/main.go`:

| Метод | Маршрут | Доступ | Назначение |
| --- | --- | --- | --- |
| `GET` | `/healthz` | Публичный | Проверка живости процесса (`{"status":"ok"}`) |
| `GET` | `/readyz` | Публичный | Проверка доступности БД и наличия `schema_migrations.version=1` |
| `POST` | `/api/v1/auth/register` | Публичный (rate limit 10/5m) | Создание аккаунта (`role = "user"`), выдача непрозрачного токена сессии |
| `POST` | `/api/v1/auth/login` | Публичный (rate limit 20/5m) | Проверка пароля Argon2id (с dummy-хэшем при отсутствии email), выдача токена |
| `POST` | `/api/v1/auth/logout` | Bearer-сессия | Удаление хэша сессии из `sessions` |
| `GET` | `/api/v1/users/me` | Bearer-сессия (владелец) | Получение расшифрованного профиля и `version` |
| `PUT` | `/api/v1/users/me` | Bearer-сессия (владелец) | Обновление профиля с optimistic locking по `version` и записью в `audit_events` |
| `GET` | `/api/v1/admin/users?offset=0` | Bearer-сессия (`admin`) | Список пользователей (50 на страницу), запись `users.list.admin` в `audit_events` |
| `GET` | `/api/v1/admin/users/{id}` | Bearer-сессия (`admin`) | Чтение профиля пользователя, запись `profile.read.admin` в `audit_events` |
| `PUT` | `/api/v1/admin/users/{id}` | Bearer-сессия (`admin`) | Обновление профиля без права менять `shareHealth`, запись `profile.update.admin` |

## 2. Модель сессий (`SYAN003`)

- Тип токена: случайные 32 байта, закодированные `base64.RawURLEncoding` (43 символа).
- Хранение на сервере: таблица `sessions`, сохраняется только `SHA-256(token)`.
- Срок жизни: 12 часов с момента `register`/`login`.
- Отзыв: `POST /api/v1/auth/logout` удаляет строку из `sessions`; повторный запрос получает `401`.
- Очистка: `PurgeExpiredSessions` запускается при старте сервера и далее каждый час.
- Хранение на Android: `SecureSession.kt` (AES/GCM в Android Keystore).
- Ограничение: refresh-токены пока не используются; смена контракта авторизации требует согласования с Алишером.

## 3. Карта таблиц и ownership (текущая -> целевая) (`SYAN002`)

| Таблица | Миграция | Владелец (owner) | Статус до изменений |
| --- | --- | --- | --- |
| `users` | `001_initial.sql` | Сам пользователь (`id`) | Реализовано |
| `sessions` | `001_initial.sql` | `user_id` -> `users(id)` ON DELETE CASCADE | Реализовано |
| `audit_events` | `001_initial.sql` | `actor_id` / `subject_id` -> `users(id)` | Реализовано |
| `user_sync_state` | `002_sync_consent_and_metadata.sql` | `user_id` -> `users(id)` | Запланировано |
| `personal_medicines` | `003_medicines_and_favorites.sql` | `user_id` -> `users(id)` | Запланировано |
| `favorites` | `003_medicines_and_favorites.sql` | `user_id` + composite FK `(user_id, medicine_id)` | Запланировано |
| `schedules` | `004_schedules_and_dose_logs.sql` | `user_id` + composite FK `(user_id, medicine_id)` | Запланировано |
| `dose_logs` | `004_schedules_and_dose_logs.sql` | `user_id` + composite FK `(user_id, schedule_id)` без CASCADE | Запланировано |
| `sync_operations` | `005_sync_operations_and_changes.sql` | `user_id` (`PRIMARY KEY (user_id, operation_id)`) | Запланировано |
| `sync_changes` | `005_sync_operations_and_changes.sql` | `user_id` (`PRIMARY KEY (user_id, seq)`) | Запланировано |

## 4. Обнаруженные проблемы и причины

1. **Отсутствуют таблицы и REST API для лекарств, избранного, расписаний, отметок и синхронизации.**
   - *Причина:* В репозитории реализован только профиль (`backend/internal/profile`).
   - *Исправление:* Новые миграции `002`–`005` (без правки `001_initial.sql`) и пакеты `internal/medicine`, `internal/favorite`, `internal/schedule`, `internal/doselog`, `internal/sync`, `internal/migrate`.
2. **Нет отдельного согласия на облачную синхронизацию медицинских записей.**
   - *Причина:* `profile.ShareHealth` регулирует только хранение ИИН/препаратов/диагнозов и доступ администратора.
   - *Исправление:* Таблица `user_sync_state` и эндпоинты `GET/PUT /api/v1/sync/consent`, `DELETE /api/v1/sync/data`. Без явного согласия `sync` и облачные CRUD-записи отклоняются с `403`.
3. **В `cmd/migrate/main.go` зашита только версия миграции 1.**
   - *Причина:* Применялся один файл `001_initial.sql`.
   - *Исправление:* Общий пакет `internal/migrate` с таблицей версий, `pg_advisory_xact_lock`, транзакционным откатом и проверкой актуальной версии в `/readyz`.
4. **Не настроены ограничения пула соединений PostgreSQL в `config.Database`.**
   - *Причина:* Используется `pgxpool.New(ctx, url)` с настройками по умолчанию.
   - *Исправление:* `pgxpool.ParseConfig` с явными `MaxConns`, `MinConns`, `MaxConnLifetime`, `MaxConnIdleTime`, `HealthCheckPeriod` и редактированием ошибок.
5. **Утечка старых записей/блокировка в `rate limiter` только при проверке `allowed` и отсутствие лимита на тяжёлые sync-операции.**
   - *Причина:* Ограничитель использовался только для `register`/`login`.
   - *Исправление:* Выделить переиспользуемый ограничитель для sync-операций и сохранить безопасную очистку просроченных ключей.
6. **Ограничения Android-клиента (зона Саята / Алишера / Омара — не менять без согласования):**
   - `Storage.kt`: `schedules` поддерживают только ежедневный повтор (нет `weekdays`, `startDate`, `endDate`, `zoneId`).
   - `Storage.kt`: `dose_logs` имеют `onDelete = ForeignKey.CASCADE` от `schedules` — при удалении расписания теряется история.
   - `OpenFda.kt`: `OnConflictStrategy.IGNORE` не обновляет существующие записи кэша OpenFDA.
   - `ProfileViewModel.kt`: при старте без сети `restoreDeferred = true`, локальный снимок профиля не восстанавливается.
   - `ProfileScreen.kt`: использование `LocalContext.current.resources.configuration.locales[0]` может вызывать замечания Lint.
   - `Reminders.kt`: `WorkManager` не гарантирует точную минуту в Doze; статусы передаются строками `"Принято"` / `"Пропущено"`.
7. **Устаревшее описание backend в `docs/ARCHITECTURE.md`.**
   - *Причина:* Остались упоминания Python/FastAPI/JWT вместо Go/PostgreSQL/непрозрачных сессий.
   - *Исправление:* Обновить документацию после реализации backend.
8. **Отсутствуют GitHub Actions workflows.**
   - *Исправление:* Добавить `.github/workflows/go.yml` (gofmt, vet, unit, race, PostgreSQL service + migrations) и `.github/workflows/android.yml` (unit tests, assembleDebug, lintDebug, артефакты).

## 5. Порядок исправления

1. `internal/migrate` + миграции `002`–`005` + улучшения `internal/config` и `internal/metrics`.
2. `internal/syncdata` / `internal/crypto` (версионированное AES-256-GCM шифрование payload с AAD `userID + entityType + entityID`).
3. Сервисы и HTTP handlers: `internal/medicine`, `internal/favorite`, `internal/schedule`, `internal/doselog`.
4. `internal/sync`: согласие, `POST /api/v1/sync` (пакет, идемпотентность, `baseVersion`, tombstone, частичный успех), `GET /api/v1/sync/changes` (привязанный к владельцу непрозрачный курсор, `limit`, обработка просроченного курсора).
5. Интеграция всех маршрутов в `cmd/api/main.go` и проверка `/readyz`.
6. Unit- и PostgreSQL integration-тесты (включая race detector, конкурентность, откат транзакций, изоляцию двух аккаунтов).
7. GitHub Actions workflows (`.github/workflows/go.yml`, `.github/workflows/android.yml`).
8. OpenAPI 3.1 спецификация (`backend/openapi.yaml`), обновление `backend/README.md`, `docs/ARCHITECTURE.md`, `docs/BACKEND_SYNC.md`.
9. Проверка Android-сборки, тестов и Lint, подготовка предложений патчей для коллег, push ветки.
