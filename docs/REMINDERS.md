# Напоминания

## Расчёт времени

`OccurrenceCalculator` (`domain/Occurrences.kt`) — чистая функция от правила
(`ScheduleRule`: время, дни недели, даты, пояс) и момента «сейчас». Время
считается в поясе расписания (`zoneId`), поэтому смена пояса телефона не
сдвигает приём. Переход на летнее время: несуществующее локальное время
переносится вперёд, повторяющееся берётся первым. Покрыто
`OccurrenceCalculatorTest`: полночь, конец недели/месяца, високосный год, DST,
конец раньше начала, пустые дни недели.

## Планирование

- `ReminderCoordinator` держит один будильник на расписание: изменение
  перепланирует, отключение и архивирование отменяют.
- `AlarmReminderScheduler`: `setExactAndAllowWhileIdle`, если
  `canScheduleExactAlarms()`; иначе (или при `SecurityException`)
  `setAndAllowWhileIdle` и предупреждение в UI с кнопкой
  `ACTION_REQUEST_SCHEDULE_EXACT_ALARM`. Разрешение `SCHEDULE_EXACT_ALARM`, без
  `USE_EXACT_ALARM`.
- Идентичность PendingIntent — data URI `dariq://reminder/<owner>/<scheduleId>`,
  поэтому разные аккаунты и расписания не перезаписывают друг друга.

## Получатели

- `ReminderReceiver` проверяет action, активный аккаунт, что время — настоящий
  приём, что прошло не больше 2 часов и что приём ещё не отмечен. После показа
  планирует следующий приём.
- `DoseActionReceiver` («Принято»/«Пропустить») берёт расписание и время из URI,
  а не из extras, и записывает через `LocalStore.markDose` — повторное нажатие
  не создаёт вторую запись.
- `SystemEventsReceiver` (`exported=false`): BOOT_COMPLETED, MY_PACKAGE_REPLACED,
  TIME_SET, TIMEZONE_CHANGED, SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED →
  `Reminders.restoreAll`. Старые задачи WorkManager с тегом `dariq-reminder` отменяются.
- При выходе из аккаунта `Reminders.cancelOwner` снимает будильники и уведомления.

## Уведомления

Канал `medicine_reminders` (название на языке приложения), `POST_NOTIFICATIONS`
запрашивается на экране расписания. Текст: название препарата, время и
дозировка, введённая пользователем. На заблокированном экране — публичная
версия без названия препарата (`VISIBILITY_PRIVATE`).

## История

Будущие приёмы не считаются пропущенными: `DoseHistory` различает
«Запланировано», «Ожидает отметки» (2 часа), «Не отмечено». Автоматических
отметок нет. Отметка возможна только для реального приёма не раньше чем за
2 часа.

## Проверка

`ReminderCoordinatorTest` (JVM): создание, изменение, отключение, архив,
восстановление после перезагрузки, идемпотентность, смена часов, выход из
аккаунта, неточные будильники. Ручная проверка на устройстве: `adb shell
dumpsys alarm | findstr kz.aiu.dariq`.
