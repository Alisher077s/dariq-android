# DariQ — Протокол синхронизации и интеграция с Android

Документ описывает реализованный серверный протокол синхронизации Room <-> PostgreSQL, обработку конфликтов, примеры запросов на вымышленных данных и предлагаемые патчи для зон коллег.

## 1. Архитектура обмена

```mermaid
sequenceDiagram
    participant A as Android (Room)
    participant API as Go API (/api/v1)
    participant DB as PostgreSQL
    A->>API: PUT /sync/consent {enabled: true}
    API->>DB: Lock user_sync_state, enable consent, audit event
    A->>API: POST /sync {operations: [...]}
    API->>DB: Per-op TX: lock user_sync_state, check operationId & baseVersion
    DB-->>API: applied / conflict / rejected + seq
    API-->>A: {results: [...]}
    A->>API: GET /sync/changes?cursor=...&limit=100
    API->>DB: Verify HMAC cursor bound to userID, read seq > cursor
    DB-->>API: Ordered events + tombstones
    API-->>A: {changes: [...], nextCursor, hasMore}
```

## 2. Ключевые гарантии

- **Отдельное согласие**: `sync_enabled` по умолчанию `false`. Поле профиля `shareHealth` его не включает.
- **Идемпотентность**: ключ `(user_id, operation_id)` в `sync_operations` + SHA-256 хэш содержимого (`request_hash`).
  - Повтор с тем же телом возвращает исходный результат с `"replayed": true`.
  - Повтор с другим телом отклоняется со статусом `"rejected"` и кодом `"OPERATION_MISMATCH"`.
- **Порядок изменений без пропусков (`SYAN007`)**: каждая запись пользователя блокирует строку `user_sync_state` (`SELECT ... FOR UPDATE`), инкрементирует `next_seq` и добавляет событие в `sync_changes` в одной транзакции.
- **Привязка курсора к владельцу**: курсор — `base64url([0x01][seq:8][HMAC-SHA256(key, userID + "\0" + body)])`. Чужой или подделанный курсор отклоняется с `400 CURSOR_INVALID`.
- **Просроченный курсор**: после удаления облачных данных старое поколение курсора становится недействительным. Если поколение устарело или `cursor.seq < min_available_seq`, сервер возвращает `410 Gone` с `{"error":"cursor expired","code":"CURSOR_EXPIRED","resetRequired":true}`. После удаления облачных данных клиент может начать с пустого `cursor`. После уплотнения журнала может потребоваться восстановление снимка через REST-списки сущностей перед продолжением синхронизации.
- **Сохранность истории при удалении расписания**: расписания используют мягкое удаление (`deleted_at`), `dose_logs` не имеют `ON DELETE CASCADE`, поэтому история приёмов не удаляется.
- **Конфликты без молчаливой перезаписи**: при несовпадении `baseVersion` операция получает `"status": "conflict"`, `serverVersion`, `serverDeleted` и расшифрованный `serverPayload`. Клиент показывает оба варианта пользователю и повторяет отправку с актуальным `baseVersion`.

## 3. Ограничения пакета (`SYAN008`)

- `POST /api/v1/sync`: от 1 до 50 операций, размер тела <= 256 KiB.
- `GET /api/v1/sync/changes`: `limit` от 1 до 200 (по умолчанию 100).
- Статусы `doseLog`: канонические значения `taken`, `skipped`, `missed` (Android маппит `"Принято"` -> `"taken"`, `"Пропущено"` -> `"skipped"`).
- Дни недели `weekdays`: ISO-8601 (`1` = понедельник .. `7` = воскресенье).
- Даты `startDate`/`endDate`: `YYYY-MM-DD`, `endDate >= startDate` или `null`.
- Часовой пояс `zoneId`: валидный IANA TZ (например, `Asia/Almaty`).

## 4. Примеры JSON (синтетические данные)

### Создание препарата (`medicine`)
```json
{
  "operationId": "11111111-1111-4111-8111-111111111111",
  "entityType": "medicine",
  "entityId": "93f37a2a-62f8-47c1-8933-e2cc986174aa",
  "baseVersion": 0,
  "deleted": false,
  "payload": {
    "sourceMedicineId": "fda-synth-001",
    "name": "Example Relief",
    "generic": "SyntheticCompound"
  }
}
```

### Создание расписания (`schedule`)
```json
{
  "operationId": "7dd20927-1f69-4bf6-bca8-3bcd46eaf334",
  "entityType": "schedule",
  "entityId": "a11ca360-a6e8-43ea-919c-72ecb77d8e1b",
  "baseVersion": 0,
  "deleted": false,
  "payload": {
    "medicineId": "93f37a2a-62f8-47c1-8933-e2cc986174aa",
    "dosageText": "Тестовая запись",
    "hour": 9,
    "minute": 0,
    "weekdays": [1],
    "startDate": "2026-12-21",
    "endDate": null,
    "enabled": true,
    "zoneId": "Asia/Almaty"
  }
}
```

### Запись приёма (`doseLog`)
```json
{
  "operationId": "22222222-2222-4222-8222-222222222222",
  "entityType": "doseLog",
  "entityId": "33333333-3333-4333-8333-333333333333",
  "baseVersion": 0,
  "deleted": false,
  "payload": {
    "scheduleId": "a11ca360-a6e8-43ea-919c-72ecb77d8e1b",
    "scheduledAt": "2026-12-22T04:00:00Z",
    "actualTakenAt": "2026-12-22T04:03:00Z",
    "status": "taken"
  }
}
```

### Ответ при конфликте версий
```json
{
  "results": [
    {
      "operationId": "44444444-4444-4444-8444-444444444444",
      "entityType": "schedule",
      "entityId": "a11ca360-a6e8-43ea-919c-72ecb77d8e1b",
      "status": "conflict",
      "code": "VERSION_CONFLICT",
      "error": "version conflict",
      "serverVersion": 2,
      "serverDeleted": false,
      "serverPayload": {
        "medicineId": "93f37a2a-62f8-47c1-8933-e2cc986174aa",
        "dosageText": "Updated by device 1",
        "hour": 9,
        "minute": 30,
        "weekdays": [1, 3],
        "startDate": "2026-12-21",
        "endDate": null,
        "enabled": true,
        "zoneId": "Asia/Almaty"
      }
    }
  ]
}
```

### Ответ при повторной отправке (`operationId` replay)
```json
{
  "results": [
    {
      "operationId": "7dd20927-1f69-4bf6-bca8-3bcd46eaf334",
      "entityType": "schedule",
      "entityId": "a11ca360-a6e8-43ea-919c-72ecb77d8e1b",
      "status": "applied",
      "version": 1,
      "seq": 2,
      "replayed": true
    }
  ]
}
```

### Получение изменений (`GET /api/v1/sync/changes?cursor=...&limit=50`)
```json
{
  "changes": [
    {
      "seq": 2,
      "entityType": "schedule",
      "entityId": "a11ca360-a6e8-43ea-919c-72ecb77d8e1b",
      "version": 1,
      "deleted": false,
      "payload": {
        "medicineId": "93f37a2a-62f8-47c1-8933-e2cc986174aa",
        "dosageText": "Тестовая запись",
        "hour": 9,
        "minute": 0,
        "weekdays": [1],
        "startDate": "2026-12-21",
        "endDate": null,
        "enabled": true,
        "zoneId": "Asia/Almaty"
      },
      "changedAt": "2026-12-23T12:00:00Z"
    }
  ],
  "nextCursor": "<opaque-hmac-cursor>",
  "hasMore": false
}
```

### Отзыв согласия и удаление облачных данных (`PUT /api/v1/sync/consent`)
```json
{
  "enabled": false,
  "deleteCloudData": true
}
```

## 5. Примеры вызовов curl

```sh
# 1. Включить согласие на облачную синхронизацию
curl -X PUT http://127.0.0.1:8080/api/v1/sync/consent \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"enabled":true}'

# 2. Отправить операцию создания расписания (см. docs/team-plan/CONTRACT.md)
curl -X POST http://127.0.0.1:8080/api/v1/sync \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d @backend/testdata/sync_contract_example.json

# 3. Получить изменения
curl "http://127.0.0.1:8080/api/v1/sync/changes?limit=50" \
  -H "Authorization: Bearer $TOKEN"

# 4. Отозвать согласие и удалить облачные данные
curl -X PUT http://127.0.0.1:8080/api/v1/sync/consent \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"enabled":false,"deleteCloudData":true}'
```

## 6. Предлагаемые патчи для зон коллег (не вносились без согласования)

Чтобы не перезаписывать работу команды, файлы Android-клиента оставлены нетронутыми. Рекомендуемые шаги:

1. **Саят (`data/Storage.kt`, `data/OpenFda.kt`, `reminders/Reminders.kt`, `sync/`)**:
   - Миграция Room: добавить стабильные UUID (`remoteId` / PK), поля расписания (`weekdays`, `startDate`, `endDate`, `zoneId`, `version`, `deletedAt`) и очередь `sync_outbox`.
   - Убрать `onDelete = ForeignKey.CASCADE` у `dose_logs` -> `schedules`, чтобы история приёма сохранялась после удаления расписания.
   - В `OpenFda.kt`: заменить `OnConflictStrategy.IGNORE` на обновление не-пользовательских полей кэша (не затирая флаг `saved`).
   - Маппить локальные статусы `"Принято"`/`"Пропущено"` в `"taken"`/`"skipped"` при отправке на сервер.
2. **Алишер (`profile/ProfileViewModel.kt`, `profile/ProfileScreen.kt`)**:
   - Сохранять безопасный кэш профиля для отображения при `restoreDeferred = true` (старт без сети).
   - Проверить ошибки Lint в `ProfileScreen.kt` (например, чтение `LocalContext.current.resources.configuration.locales[0]`).
   - Согласовать политику продления сессии (текущие непрозрачные токены на 12 ч или добавление rotating refresh).
3. **Омар (Compose UI)**:
   - Отображать состояния подключения, синхронизации, конфликта (выбор локальной или серверной версии), кнопку повтора и баннер истёкшей сессии на RU/KK/EN с существующей палитрой Material 3.

### Повтор конфликтов

Снимок `serverPayload` хранится отдельно в зашифрованном виде и возвращается при повторе операции. Для старых записей без снимка сервер возвращает `REPLAY_PAYLOAD_UNAVAILABLE`. Клиент должен запросить актуальную версию и использовать новый `operationId`.
