<p align="center">
  <img src="docs/assets/dariq-banner.svg" alt="DariQ — Medicine Guide &amp; Smart Reminder" width="100%">
</p>

<p align="center">
  <a href="#kk">🇰🇿 Қазақша</a> ·
  <a href="#ru">🇷🇺 Русский</a> ·
  <a href="#en">🇬🇧 English</a> ·
  <a href="#setup">🚀 Іске қосу / Запуск / Setup</a>
</p>

<p align="center">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=flat-square&amp;logo=kotlin&amp;logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-2455AC?style=flat-square">
  <img alt="Go" src="https://img.shields.io/badge/Go-00ADD8?style=flat-square&amp;logo=go&amp;logoColor=white">
  <img alt="PostgreSQL" src="https://img.shields.io/badge/PostgreSQL-4169E1?style=flat-square&amp;logo=postgresql&amp;logoColor=white">
  <img alt="Room" src="https://img.shields.io/badge/Room-096B78?style=flat-square">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-API%2026%2B-3DDC84?style=flat-square&amp;logo=android&amp;logoColor=black">
</p>

## DariQ in screenshots / DariQ скриншоттары / Скриншоты DariQ

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/assets/journal-light.png" alt="Guest medical journal in light theme" width="260"><br>Журнал · Жарық · Светлая · Light</td>
    <td align="center" width="33%"><img src="docs/assets/journal-dark.png" alt="Guest medical journal in dark theme" width="260"><br>Журнал · Қараңғы · Тёмная · Dark</td>
    <td align="center" width="33%"><img src="docs/assets/profile.png" alt="Account profile and weekly activity with synthetic data" width="260"><br>Профиль · Profile</td>
  </tr>
</table>

<sub>Эмулятордағы нақты экрандар, профиль деректері ойдан шығарылған. Реальные экраны эмулятора, данные профиля вымышлены. Real emulator screenshots, with synthetic profile data.</sub>

<a name="kk"></a>
## 🇰🇿 Қазақша

**DariQ** — дәрі туралы анықтамалық пен қабылдау уақытын бақылауға арналған Android оқу жобасы. Қонақ ретінде медициналық жаңалықтарды оқып, дәрілерді іздеуге болады. Жеке кесте мен қабылдау тарихы аккаунтқа байланысты сақталады.

### Негізгі мүмкіндіктер

- OpenFDA арқылы дәріні іздеу, өндіруші, әсер етуші зат және енгізу жолы бойынша сүзу; дереккөз бен күні көрсетіледі.
- Қазақстанның мемлекеттік дәрілер тізілімін Go API арқылы іздеу; дәріхана ұсыныстары i-teka-да бөлек ашылады, баға мен бар-жоғын дәріханадан нақтылау қажет.
- Debug нұсқасында қаптамасы салынған және бағалары ойдан шығарылған, «ДЕМО» деп белгіленген оқу макеті бар. Ол мемлекеттік тізілім нәтижелеріне қосылмайды және release нұсқасында көрсетілмейді.
- Күн сайын қазақша, орысша және ағылшынша 21 кеңес кезекпен көрсетіледі; әрқайсысында ресми дереккөзге сілтеме бар.
- Қонақ таңдаулыларды телефонда сақтайды; кіргеннен кейін олар аккаунтқа өтеді.
- «Бүгін» экраны: келесі қабылдау, күндік кесте және нақты белгілер.
- Әкімші аккаунтты бұғаттай алады және әрекеттер журналын көреді.
- Дәрілерді жеке кітапханаға сақтау, күнделікті қабылдау кестесін құру, өзгерту, уақытша өшіру немесе жою.
- Жергілікті еске салғыштардан «Қабылданды» немесе «Өткізілді» әрекетін таңдап, тарихты қарау.
- Журналда Қазақстан Республикасы Денсаулық сақтау министрлігі мен FDA материалдарын оқу, бетбелгі қою және сақталған материалдарды офлайн қарау.
- Тіркелу, кіру, профильді өңдеу. Келісім берілгенде ғана медициналық мәліметтерді профильге қосу. Әкімшіге пайдаланушыларды қарау және рұқсат етілген деректерді өңдеу қолжетімді.
- Қазақша, орысша және ағылшынша интерфейс, ашық және қараңғы тақырыптар.

### Құрылымы мен шектеулері

Android жағында Kotlin, Compose, Room, Retrofit, Coroutines/Flow және WorkManager қолданылады. Go API мен PostgreSQL аккаунттар мен профильдерге қызмет көрсетеді. Қазақстан тізіліміне іздеу үшін Go серверінде `DARIQ_EGOV_API_KEY` қажет; оны APK-ға немесе репозиторийге қоспаңыз. Кестелер мен қабылдау тарихы әдепкіде құрылғыда сақталады; аккаунт иесі бөлек келісім беріп синхрондауды қосса, Go серверімен синхрондалады. Android фондық тапсырмаларды кешіктіруі мүмкін. OpenFDA — АҚШ дереккөзі, Қазақстанның ресми дәрілер тізілімі емес.

[Іске қосу](#setup) · [Android Studio нұсқаулығы](docs/android-studio.md) · [Backend](backend/README.md) · [Команда жоспары](docs/team-plan/README.md)

<a name="ru"></a>
## 🇷🇺 Русский

**DariQ** — учебное Android-приложение для поиска информации о лекарствах и отслеживания приёма. Гость может читать медицинский журнал и искать препараты. Личные расписания и история хранятся отдельно для каждого аккаунта.

### Возможности

- Поиск через OpenFDA с фильтрами по производителю, веществу и пути введения; у данных указаны источник и дата.
- Поиск в государственном реестре Казахстана через Go API; аптечные предложения открываются отдельно через i-teka, а цены и наличие нужно уточнять в выбранной аптеке.
- В debug-сборке есть явно помеченный учебный макет карточки аптеки с нарисованной упаковкой и вымышленными ценами. Он не попадает в результаты государственного реестра и не показывается в release-сборке.
- Совет дня меняется ежедневно: 21 краткий совет на казахском, русском и английском с прямой ссылкой на официальный источник.
- Гость сохраняет избранное на телефоне; после входа оно переходит в аккаунт.
- Экран «Сегодня»: следующий приём, расписание дня и фактические отметки.
- Администратор может блокировать аккаунты и смотреть журнал действий.
- Личная библиотека препаратов, создание, изменение, отключение и удаление ежедневных расписаний.
- Локальные напоминания с действиями «Принято» и «Пропущено», история отметок.
- Журнал материалов Минздрава Казахстана и FDA, закладки и чтение сохранённых материалов без сети.
- Регистрация, вход и редактор профиля. Медицинские сведения добавляются с согласия пользователя. Администратор может просматривать пользователей и изменять разрешённые поля.
- Русский, казахский и английский интерфейс, светлая и тёмная темы.

### Архитектура и ограничения

Android использует Kotlin, Compose, Room, Retrofit, Coroutines/Flow и WorkManager. Go API и PostgreSQL обслуживают аккаунты и профили. Для поиска в государственном реестре Казахстана Go-серверу нужен `DARIQ_EGOV_API_KEY`; его нельзя добавлять в APK или репозиторий. Расписания и история по умолчанию остаются на устройстве; владелец аккаунта может отдельно дать согласие и включить синхронизацию с Go API. Android может задерживать фоновые задачи. OpenFDA содержит американские данные и не заменяет официальный каталог Казахстана.

[Запуск](#setup) · [Android Studio](docs/android-studio.md) · [Показ проекта](docs/TEACHER_DEMO_RU.md) · [Backend](backend/README.md) · [План команды](docs/team-plan/README.md)

<a name="en"></a>
## 🇬🇧 English

**DariQ** is an educational Android app for looking up medicine information and tracking medication intake. Guests can read the medical journal and search for medicines. Personal schedules and intake history are stored separately for each account.

### Features

- Search OpenFDA, filter by manufacturer, substance and route; every result shows its source and date.
- Search Kazakhstan's state medicine register through the Go API; pharmacy offers open separately on i-teka, where users should confirm price and availability with the pharmacy.
- The debug build has a clearly marked demo card with drawn package art and fictional prices. It never appears among state-register results or in the release experience.
- One of 21 short daily tips rotates in Kazakh, Russian and English, with a direct official source link.
- Guests keep favorites on the phone; signing in moves them to the account.
- "Today" home: next intake, the day plan and what was actually marked.
- Administrators can block accounts and read the activity log.
- Save medicines to a personal library and create, edit, disable or delete daily schedules.
- Receive local reminders, mark doses as taken or skipped, and review recorded actions.
- Read journal articles from Kazakhstan’s Ministry of Health and the FDA, bookmark them, and access cached content offline.
- Register, sign in and edit a profile. Health information requires consent. Administrators can view users and edit permitted fields.
- Kazakh, Russian and English interfaces with light and dark themes.

### Architecture and limitations

The Android app uses Kotlin, Compose, Room, Retrofit, Coroutines/Flow and WorkManager. The Go API and PostgreSQL serve accounts and profiles. Kazakhstan register search requires `DARIQ_EGOV_API_KEY` on the Go server; never put this key in the APK or repository. Schedules and intake history stay on device by default; the account owner can give separate consent to enable Go API synchronization. Android may delay background work. OpenFDA is a US data source and does not replace Kazakhstan’s official medicine catalog.

[Setup](#setup) · [Android Studio](docs/android-studio.md) · [Backend](backend/README.md) · [Team plan](docs/team-plan/README.md)

<a name="setup"></a>
## 🚀 Іске қосу / Запуск / Setup

### 1. Android

Қажет / Требуется / Requirements — Android Studio, Android SDK 37, JDK compatible with the Gradle wrapper.

Қазақша: JDK нұсқасы Gradle wrapper нұсқасымен үйлесуі керек.

Русский: JDK должен быть совместим с версией Gradle из wrapper.

```bash
git clone https://github.com/Alisher077s/dariq-android.git
cd dariq-android
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Қазақша: Android Studio ішінде жоба түбірін ашыңыз, Gradle синхрондауын күтіңіз, `app` конфигурациясын таңдап, эмуляторда немесе құрылғыда іске қосыңыз.

Русский: откройте корень проекта в Android Studio, дождитесь синхронизации Gradle, выберите `app` и запустите на эмуляторе или устройстве.

English: open the repository root in Android Studio, sync Gradle, select `app` and run on an emulator or device.

APK: `app/build/outputs/apk/debug/app-debug.apk`.

### 2. Go + PostgreSQL

Профиль үшін серверді бөлек іске қосыңыз. Для профилей запустите сервер отдельно. Start the backend separately for account features. Нұсқаулық / Инструкция / Instructions — [backend/README.md](backend/README.md).

Қазақша: төмендегі пәрмендерді жоба түбірінде орындаңыз. Docker Compose, Go 1.24+ және OpenSSL қажет.

Русский: выполните команды из корня проекта. Нужны Docker Compose, Go 1.24+ и OpenSSL.

English: run these commands from the repository root with Docker Compose, Go 1.24+ and OpenSSL installed.

Қазақша: жаңа дерекқор үшін кілтті бір рет жасаңыз. Бар дерекқор үшін бұрынғы құпия кілт пен құпиясөзді қолданыңыз.

Русский: создайте ключ один раз для новой базы. Для существующей базы используйте прежние секретный ключ и пароль.

English: generate the key once for a new database. Reuse the original key and password with an existing database.

```bash
export DARIQ_DB_PASSWORD="$(openssl rand -hex 24)"
export DARIQ_PROFILE_KEY="$(openssl rand -base64 32)"
export DATABASE_URL="postgres://dariq:${DARIQ_DB_PASSWORD}@127.0.0.1:5432/dariq?sslmode=disable"
docker compose -f backend/compose.yml up -d --wait
cd backend
go run ./cmd/migrate
go run ./cmd/api
```

Профиль кілтін қауіпсіз сақтаңыз. Қазақстан тізілімін қосу үшін Go серверін іске қосатын ортада `DARIQ_EGOV_API_KEY` орнатыңыз; кілтті APK-ға немесе Git-ке салмаңыз. Сохраняйте ключ профилей в безопасном месте. Для казахстанского каталога задайте `DARIQ_EGOV_API_KEY` в окружении Go API; не добавляйте ключ в APK или Git. Keep the profile key secure and stable. Set `DARIQ_EGOV_API_KEY` in the Go server environment to enable the Kazakhstan register; never add the key to the APK or Git. Эмулятордың debug нұсқасы `http://10.0.2.2:8080` мекенжайына қосылады. Нақты құрылғы мен release нұсқасын баптау — [нұсқаулықта](docs/android-studio.md).

Debug-эмулятор подключается к `http://10.0.2.2:8080`. Настройка устройства и release-сборки описана в [инструкции](docs/android-studio.md).

The debug emulator connects to `http://10.0.2.2:8080`. See [Android Studio setup](docs/android-studio.md) for physical devices and release builds.

### 3. Tests / Тесттер / Тесты

```bash
# Repository root
./gradlew :app:testDebugUnitTest :app:assembleDebug
# Requires a running Android device or emulator
./gradlew :app:connectedDebugAndroidTest
# Go tests
cd backend
go test -race ./...
```

Қазақша: PostgreSQL интеграциялық тесттері үшін уақытша дерекқорға бағытталған DARIQ_TEST_DATABASE_URL қажет.

Русский: для интеграционных тестов PostgreSQL задайте DARIQ_TEST_DATABASE_URL для временной тестовой базы.

English: PostgreSQL integration tests need `DARIQ_TEST_DATABASE_URL` pointing to a disposable test database. See [backend tests](backend/README.md#tests).

## 📁 Project map / Жоба құрылымы / Структура

| Path / Жол / Путь | Description / Сипаттама / Описание |
|---|---|
| [app/](app/) | Android қолданбасы · Android-приложение · Android app, Compose, Room, reminders |
| [backend/](backend/) | Go API, PostgreSQL migrations, server tests |
| [docs/](docs/) | Архитектура, баптау, дизайн · Архитектура, запуск, дизайн · Architecture, setup, design |
| [docs/team-plan/](docs/team-plan/) | Міндеттер, API, промпттар · Задачи, API, промпты · Tasks, API, prompts |

## 👥 Group 2 · Astana International University

| Member / Қатысушы / Участник | Responsibility / Міндет / Ответственность |
|---|---|
| Alisher Sembek | Архитектура, профильдер, интеграция · Архитектура, профили, интеграция · Architecture, profiles, integration |
| Sayan | Go, PostgreSQL, синхрондау · синхронизация · synchronization |
| Sayat | Room, кестелер, еске салғыштар · расписания, напоминания · schedules, reminders |
| Omar | Compose, дизайн, қолжетімділік · доступность · accessibility |

## 📚 Sources / Дереккөздер / Источники

- [OpenFDA Drug Label API](https://open.fda.gov/apis/drug/label/) · [NDC documentation](https://open.fda.gov/apis/drug/ndc/)
- [Қазақстан Республикасы Денсаулық сақтау министрлігі / Минздрав РК / Kazakhstan Ministry of Health](https://www.gov.kz/memleket/entities/dsm?lang=ru)
- [Қазақстан дәрілерінің мемлекеттік тізілімі / Государственный реестр лекарств РК / State medicine register](https://data.egov.kz/datasets/view?index=gosudarstvenniy_reestr_lekarst) · [data.egov.kz API v4](https://data.egov.kz/pages/samples) · [NDDA](https://register.ndda.kz/register.php/)
- [FDA news feeds and MedWatch](https://www.fda.gov/about-fda/contact-fda/subscribe-podcasts-and-news-feeds)
- [Journal details and caching / Журнал туралы / О журнале](docs/JOURNAL.md)
- [Design system / Дизайн жүйесі / Дизайн-система](docs/design-system.md)

## ⚕️ Medical information / Медициналық ақпарат / Медицинская информация

DariQ is an educational project. Information is for reference and does not replace advice from a qualified healthcare professional. The app does not diagnose or prescribe treatment. Use synthetic data for demonstrations. Review privacy and security before collecting real health information.

DariQ — оқу жобасы. Ақпарат анықтамалық сипатта және медицина маманының кеңесін алмастырмайды. Қолданба диагноз қоймайды және ем тағайындамайды. Көрсету үшін ойдан шығарылған деректерді пайдаланыңыз.

DariQ — учебный проект. Информация носит справочный характер и не заменяет консультацию специалиста. Приложение не ставит диагнозы и не назначает лечение. Для демонстрации используйте вымышленные данные.
