# Защита: зона Саята (Room, напоминания, синхронизация)

## 20 вопросов

1. **Почему отдельная база на аккаунт?** Данные двух людей физически не
   смешиваются; выход из аккаунта не требует фильтров в каждом запросе.
   `DariqDatabase.fileName`, `forOwner` (`data/Storage.kt`).
2. **Как работает офлайн-вход?** Открывается только последний аккаунт,
   подтверждённый сервером (`DariqDatabase.activeOwner`), — `MainActivity`, `LaunchedEffect` при `restoreDeferred`.
3. **Почему миграция, а не destructive?** Это медицинская история пользователя.
   `Migrations.v1to2`, проверка `MigrationTest.upgradeFromVersion1KeepsEveryRecordAndLink`.
4. **Зачем UUID вместо autoincrement?** Сервер хранит id глобально; две
   устройства не должны создать один и тот же id. `newId()`.
5. **Почему убран CASCADE?** Удаление расписания стирало историю. Теперь
   `LocalStore.archive` ставит `archived = 1`.
6. **Как избежать двойной отметки приёма?** Уникальный индекс
   `(scheduleId, scheduledAt)` + `insert IGNORE` в `LocalStore.markDose`;
   тест `repeatedAndConcurrentMarksStoreOneRecord`.
7. **Можно ли отметить будущий приём?** Только реальный приём не раньше чем за
   2 часа (`EARLY_WINDOW`), иначе `MarkResult.Stale`.
8. **Как считается следующий приём?** `OccurrenceCalculator.next` в поясе
   расписания; DST и границы дат — `OccurrenceCalculatorTest`.
9. **Почему AlarmManager, а не WorkManager для напоминаний?** WorkManager не
   гарантирует время. `AlarmReminderScheduler`: точный будильник, если
   разрешён, иначе неточный и предупреждение.
10. **Что после перезагрузки или смены пояса?** `SystemEventsReceiver` →
    `Reminders.restoreAll`; тест `restoreAfterRebootRegistersEverySchedule`.
11. **Как защищены receivers?** `exported=false`, проверка action, данные из
    URI, проверка активного аккаунта и реального приёма (`reminders/Receivers.kt`).
12. **Что видно на заблокированном экране?** Публичная версия без названия
    препарата (`Reminders.notify`, `setPublicVersion`).
13. **Как обновляется кэш OpenFDA?** `LocalStore.cacheMedicines` обновляет
    текст, сохраняя `syncId`, избранное и расписания; тест `cacheRefreshUpdatesTextAndKeepsUserData`.
14. **Что при 429/500/офлайне?** `OpenFdaException(SearchFailure)` и локальный
    поиск `searchLocal` (`data/OpenFda.kt`).
15. **Как изменение попадает на сервер?** Данные и операция `sync_outbox`
    пишутся в одной транзакции (`LocalStore.enqueue`), отправляет `SyncWorker`.
16. **Что если ответ сервера потерян?** Операция заморожена (`SyncEngine.freeze`),
    повтор с тем же `operationId` — сервер возвращает прежний результат;
    тест `lostResponseIsRetriedWithoutDuplicates`.
17. **Как решаются конфликты?** Сохраняются в `sync_conflicts`, пользователь
    выбирает версию; `SyncEngine.resolve`, тесты с KEEP_LOCAL/KEEP_SERVER.
18. **Когда данные уходят на сервер?** Только после согласия:
    `SyncRepository.setConsent` → `PUT /api/v1/sync/consent`; миграция в очередь не ставит.
19. **Как не потерять изменения при истёкшем курсоре?** 410 → сброс курсора и
    полная загрузка, применение идемпотентно по версии; тест `expiredCursorTriggersFullReload`.
20. **Что не проверено?** Сквозной прогон с настоящим Go/PostgreSQL (нет Go и
    Docker на машине) и скриншоты. Клиент проверен против `FakeSyncServer`.

## Демо (3–5 минут)

1. Поиск по действующему веществу, сохранение препарата.
2. Расписание: время через 2 минуты, выбранные дни, дата окончания.
3. Уведомление → «Принято»; история и недельная статистика обновились.
4. Авиарежим: правка расписания сохраняется, статус «Ожидает отправки».
5. Включение синхронизации с согласием; второй телефон получает расписание.
6. Правка на двух телефонах → конфликт → выбор версии.
7. Удаление расписания: история осталась.
