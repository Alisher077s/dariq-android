<p align="center">
  <img src="docs/assets/dariq-banner.svg" alt="DariQ — дәрілер туралы анықтамалық және қабылдау еске салғышы" width="100%">
</p>

<p align="center"><strong>Дәрілерді түсінікті іздеңіз. Қабылдау уақытын ұмытпаңыз.</strong><br>
<em>Находите информацию о препаратах. Держите расписание приёма под рукой.<br>
Find medicine information. Keep your schedule in view.</em></p>

<p align="center">
  <a href="#kk">🇰🇿 Қазақша</a> ·
  <a href="#ru">🇷🇺 Русский</a> ·
  <a href="#en">🇬🇧 English</a> ·
  <a href="#screenshots">📱 Скриншоттар</a> ·
  <a href="#run">🚀 Іске қосу</a>
</p>

<p align="center">
  <a href="https://github.com/Alisher077s/dariq-android/actions/workflows/android.yml"><img alt="Android CI" src="https://github.com/Alisher077s/dariq-android/actions/workflows/android.yml/badge.svg?branch=main"></a>
  <a href="https://github.com/Alisher077s/dariq-android/actions/workflows/go.yml"><img alt="Go CI" src="https://github.com/Alisher077s/dariq-android/actions/workflows/go.yml/badge.svg?branch=main"></a>
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=flat-square&amp;logo=kotlin&amp;logoColor=white">
  <img alt="Go" src="https://img.shields.io/badge/Go-00ADD8?style=flat-square&amp;logo=go&amp;logoColor=white">
  <img alt="PostgreSQL" src="https://img.shields.io/badge/PostgreSQL-4169E1?style=flat-square&amp;logo=postgresql&amp;logoColor=white">
  <img alt="Android" src="https://img.shields.io/badge/Android-API%2026%2B-3DDC84?style=flat-square&amp;logo=android&amp;logoColor=black">
</p>

<a id="screenshots"></a>
## 📱 DariQ — қолданба көрінісі / Экраны приложения / App preview

<p align="center"><em>Төмендегі экрандар тестілік деректермен түсірілген. Скриншоты сделаны на тестовых данных. Screenshots use synthetic demo data.</em></p>

<table>
  <tr>
    <td align="center" width="33%"><a href="docs/screenshots/01_journal.png"><img src="docs/screenshots/01_journal.png" alt="DariQ медициналық журналы" width="220"></a><br><strong>Журнал · Журнал · Journal</strong><br>Материалдар мен кеңестер</td>
    <td align="center" width="33%"><a href="docs/screenshots/03_search_results.png"><img src="docs/screenshots/03_search_results.png" alt="DariQ препарат іздеу нәтижелері" width="220"></a><br><strong>Іздеу · Поиск · Search</strong><br>Дереккөз белгісімен</td>
    <td align="center" width="33%"><a href="docs/screenshots/08_schedule_day.png"><img src="docs/screenshots/08_schedule_day.png" alt="DariQ күндік қабылдау кестесі" width="220"></a><br><strong>Бүгін · Сегодня · Today</strong><br>Күндік жоспар және мәртебе</td>
  </tr>
  <tr>
    <td align="center"><a href="docs/screenshots/05_medicine_details.png"><img src="docs/screenshots/05_medicine_details.png" alt="DariQ препарат туралы ақпарат" width="220"></a><br><strong>Препарат · Препарат · Medicine</strong><br>Ақпарат көзі мен заттаңба деректері</td>
    <td align="center"><a href="docs/screenshots/11_history.png"><img src="docs/screenshots/11_history.png" alt="DariQ қабылдау тарихы" width="220"></a><br><strong>Тарих · История · History</strong><br>Күндер мен қабылдау белгілері</td>
    <td align="center"><a href="docs/screenshots/17_kz_market_demo.png"><img src="docs/screenshots/17_kz_market_demo.png" alt="Қазақстан дәріхана ұсыныстарының DariQ демонстрациялық карточкасы" width="220"></a><br><strong>Қазақстан каталогы · Каталог Казахстана · KZ demo</strong><br>Debug нұсқасындағы белгіленген макет</td>
  </tr>
</table>

<details>
  <summary>Барлық скриншоттарды көру / Все скриншоты / Browse all screenshots</summary>

  Журнал, іздеу, препарат картасы, кесте, тарих, синхрондау және қолжетімділік көріністері: [`docs/screenshots/`](docs/screenshots/).
  Полный набор экранов: [`docs/screenshots/`](docs/screenshots/).
  Full screenshot set: [`docs/screenshots/`](docs/screenshots/).
</details>

<a id="kk"></a>
## 🇰🇿 Қазақша

**DariQ** — дәрілер туралы анықтамалық ақпаратты табуға және қабылдау кестесін жүргізуге арналған Android оқу жобасы. Қонақ медициналық журналды оқып, дәрілерді іздей алады; аккаунт жеке кесте, тарих және синхрондау мүмкіндіктерін ашады.

### Мүмкіндіктер

- **Медициналық журнал:** Қазақстан Денсаулық сақтау министрлігі, FDA және басқа жария дереккөздер материалдары; сақталған материалдарды офлайн оқу.
- **Препарат іздеу:** АҚШ-тың OpenFDA таңбалау деректерін қарау; іздеу нәтижесінде дереккөз бен күн көрсетіледі.
- **Қазақстан тізілімі:** мемлекеттік реестрді Go API арқылы іздеу. `DARIQ_EGOV_API_KEY` тек Go серверінде қажет.
- **Қабылдау кестесі:** препараттарды кітапханаға сақтау, күндер мен уақыттарды белгілеу, еске салғыштан қабылдауды белгілеу және тарихты қарау.
- **Күн сайынғы кеңестер:** қазақша, орысша және ағылшынша 21 кеңес; дереккөз сілтемелерімен.
- **Профиль және синхрондау:** аккаунт, профиль, әкімші құралдары және пайдаланушының бөлек келісімімен бұлттық синхрондау.
- **Offline-first:** кесте, тарих пен таңдаулылар Room дерекқорында сақталады; желіге шыққанда фондық синхрондау қайталанады.
- **Жекелеу:** үш интерфейс тілі, ашық және қараңғы тақырып.

### Технологиялар

`Kotlin` · `Jetpack Compose` · `Room` · `Retrofit` · `WorkManager` · `Go net/http` · `PostgreSQL`

<a id="ru"></a>
## 🇷🇺 Русский

**DariQ** — учебное Android-приложение для поиска справочной информации о лекарствах и ведения расписания приёма. Гость может читать медицинский журнал и искать препараты; аккаунт добавляет личное расписание, историю и синхронизацию.

### Возможности

- **Медицинский журнал:** материалы Минздрава Казахстана, FDA и других открытых источников; сохранённое можно читать без сети.
- **Поиск препаратов:** сведения из американской базы маркировок OpenFDA с указанием источника и даты.
- **Реестр Казахстана:** поиск по государственному реестру через Go API. Ключ `DARIQ_EGOV_API_KEY` хранится только на Go-сервере.
- **Расписание приёма:** личная библиотека препаратов, расписание по дням и времени, локальные напоминания и история отметок.
- **Совет дня:** 21 короткий совет на казахском, русском и английском языках со ссылками на источники.
- **Профиль и синхронизация:** аккаунты, профиль, инструменты администратора и облачная синхронизация с отдельного согласия пользователя.
- **Offline-first:** расписание, история и избранное сохраняются в Room; WorkManager повторяет сетевую синхронизацию, когда появляется подходящая сеть.
- **Настройка вида:** три языка интерфейса, светлая и тёмная темы.

### Технологии

`Kotlin` · `Jetpack Compose` · `Room` · `Retrofit` · `WorkManager` · `Go net/http` · `PostgreSQL`

<a id="en"></a>
## 🇬🇧 English

**DariQ** is an educational Android app for finding medicine reference information and managing an intake schedule. Guests can browse the medical journal and search medicines; an account adds a personal schedule, history, and sync.

### Features

- **Medical journal:** material from Kazakhstan’s Ministry of Health, the FDA, and other public sources; saved articles remain available offline.
- **Medicine search:** US OpenFDA label information with its source and date shown.
- **Kazakhstan register:** search the state register through the Go API. `DARIQ_EGOV_API_KEY` stays on the Go server.
- **Intake schedule:** personal medicine library, weekday and time-based schedules, local reminders, and dose history.
- **Daily tip:** 21 short tips in Kazakh, Russian, and English, with source links.
- **Profile and sync:** accounts, profile, admin tools, and cloud sync enabled only with separate user consent.
- **Offline-first:** Room stores schedules, history, and favorites locally; WorkManager retries network sync when conditions allow.
- **Personalization:** three interface languages and light or dark themes.

### Technology

`Kotlin` · `Jetpack Compose` · `Room` · `Retrofit` · `WorkManager` · `Go net/http` · `PostgreSQL`

## 📄 Жобалық есеп / Отчёт / Project report

[Қазақша есепті Word форматында жүктеу](reports/DariQ_Group2_Report_KK.docx) · [PDF нұсқасы](reports/DariQ_Group2_Report_KK.pdf). Есепте архитектура, экрандар, тест нәтижелері, GitHub үлесі және шектеулер берілген. / В отчёте описаны архитектура, экраны, проверки, вклад участников и ограничения. / The report covers architecture, screens, verification, contributor history, and limitations.

## 🧭 Қалай жұмыс істейді / Как устроено / How it works

```mermaid
flowchart LR
    UI[Android · Kotlin + Compose] --> Local[(Room · local data)]
    UI --> FDA[OpenFDA · medicine labels]
    UI --> Feed[Public health feeds]
    Local --> BG[AlarmManager reminders<br/>WorkManager sync and refresh]
    BG <--> API[Go REST API]
    API <--> DB[(PostgreSQL)]
    API --> KZ[data.egov.kz register]
```

Android-та `AlarmManager` қабылдау еске салғыштарын жоспарлайды, ал `WorkManager` синхрондау мен журнал жаңартуларын желі жағдайына қарай орындайды. Android использует `AlarmManager` для напоминаний и `WorkManager` для фоновой синхронизации и обновления журнала. On Android, `AlarmManager` schedules intake reminders; `WorkManager` handles background sync and journal refresh when system constraints permit.

<a id="run"></a>
## 🚀 Іске қосу / Запуск / Run locally

### Android қолданбасы / Android-приложение / Android app

Түбірлік буманы Android Studio-да ашыңыз, Gradle синхрондауын аяқтап, `app` конфигурациясын таңдаңыз. Откройте корень репозитория в Android Studio, дождитесь синхронизации Gradle и запустите конфигурацию `app`. Open the repository root in Android Studio, sync Gradle, and run the `app` configuration. Android CI осы жоба үшін JDK 21 қолданады. Android CI использует JDK 21. Android CI uses JDK 21.

```bash
git clone https://github.com/Alisher077s/dariq-android.git
cd dariq-android
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

### Go API және PostgreSQL / Go API и PostgreSQL / Go API and PostgreSQL

Бұл бөлік профиль, әкімші құралдары, синхрондау және Қазақстан реестрін іздеу үшін қажет. Эта часть нужна для профилей, панели администратора, синхронизации и поиска по реестру Казахстана. Start this part for profiles, admin tools, cloud sync, and Kazakhstan register search.

Түбірлік бумадан іске қосыңыз. Запускайте команды из корня репозитория. Run these commands from the repository root. Қажет / Требуется / Requires: Go 1.24+, Docker Compose, OpenSSL.

Кілттерді жаңа дерекқор үшін бір рет жасаңыз; бар орнатуда бұрынғы мәндерді сақтаңыз. Кілт жоғалса, шифрланған профиль деректерін қалпына келтіру мүмкін емес. Для новой базы создайте ключи один раз; для существующей установки сохраните прежние значения. Без ключа зашифрованные профили восстановить нельзя. Generate keys once for a new database and keep the same values for an existing installation. Losing the key makes encrypted profile data unrecoverable.

```bash
export DARIQ_DB_PASSWORD="$(openssl rand -hex 24)"
export DARIQ_PROFILE_KEY="$(openssl rand -base64 32)"
export DATABASE_URL="postgres://dariq:${DARIQ_DB_PASSWORD}@127.0.0.1:5432/dariq?sslmode=disable"
docker compose -f backend/compose.yml up -d --wait
cd backend
go run ./cmd/migrate
go run ./cmd/api
```

`DARIQ_EGOV_API_KEY` is optional for the rest of the API; set it in the Go server environment to enable Kazakhstan register search. Never put it in the Android app or Git. Қосымша іске қосу және әкімші аккаунтын жасау нұсқаулығы / Подробная настройка и создание администратора / Full setup and admin creation: [`backend/README.md`](backend/README.md).

### Тексеру / Проверки / Checks

```bash
# Android: unit tests and debug APK
./gradlew :app:testDebugUnitTest :app:assembleDebug
# Android UI tests require a running emulator or device
./gradlew :app:connectedDebugAndroidTest
# Go: run from backend/
go test -race ./...
go vet ./...
```

## 🇰🇿 Қазақстан деректері / Данные Казахстана / Kazakhstan data

- OpenFDA — АҚШ дереккөзі және Қазақстандағы дәрі нұсқаулығын алмастырмайды. OpenFDA — источник США и не заменяет казахстанскую инструкцию. OpenFDA is a US source and does not replace Kazakhstan-approved medicine information.
- `data.egov.kz` мемлекеттік реестр деректерін береді, дәріханадағы нақты бағаны немесе қорды бермейді. Реестр не является витриной актуальных цен и наличия в аптеках. The state register does not provide live pharmacy prices or stock.
- Дәріхана ұсыныстары үшін қолданба `i-teka.kz` сайтын бөлек ашады. Нақты ұсынысты дәріханадан тексеріңіз. Для аптечных предложений приложение отдельно открывает `i-teka.kz`; актуальную цену и наличие нужно проверить у аптеки. The app opens `i-teka.kz` separately for pharmacy offers; confirm current price and stock with the pharmacy.
- Скриншоттағы қаптама мен бағалар — тек debug нұсқасындағы ойдан шығарылған макет, нақты өнім не ұсыныс емес. Упаковка и цены на скриншоте — вымышленные данные debug-макета, не реальное предложение. Package art and prices in the screenshot are fictional debug demo data, not a real product or offer.

## 👥 Group 2 · Astana International University

| Қатысушы / Участник / Member | Негізгі бағыт / Основная зона / Focus area |
|---|---|
| Сембек Алишер · Alisher Sembek | Интеграция, профиль, өнімді біріктіру · Интеграция, профиль, сведение функций · Integration, profile, product integration |
| Серік Саян · Sayan | Go API, PostgreSQL, серверлік синхрондау · Go API, PostgreSQL, серверная синхронизация · Go API, PostgreSQL, backend sync |
| Селбай Омар · Omar | Compose экрандары, дизайн және қолжетімділік · Compose-экраны, дизайн и доступность · Compose screens, design, accessibility |
| Сәндібек Саят · Sayat | Room, жергілікті деректер және еске салғыштар · Room, локальные данные и напоминания · Room, local data, reminders |

Бұл кесте команданың жоспарланған жауапкершілік аймақтарын көрсетеді; нақты үлес коммиттер мен PR тарихында көрінеді. Таблица показывает зоны ответственности команды; фактический вклад доступен в истории коммитов и PR. This table describes the team’s planned ownership areas; the actual contribution history is available in [GitHub contributors and commits](https://github.com/Alisher077s/dariq-android/graphs/contributors).

## 📚 Дереккөздер / Источники / Sources

- [OpenFDA Drug Label API](https://open.fda.gov/apis/drug/label/) · [Қазақстан мемлекеттік дәрілер тізілімі / Реестр лекарств Казахстана / Kazakhstan medicine register](https://data.egov.kz/datasets/view?index=gosudarstvenniy_reestr_lekarst)
- [Қазақстан Республикасы Денсаулық сақтау министрлігі / Минздрав Казахстана / Kazakhstan Ministry of Health](https://www.gov.kz/memleket/entities/dsm?lang=ru) · [FDA](https://www.fda.gov/) · [MedlinePlus](https://medlineplus.gov/)
- [Архитектура / Architecture](docs/ARCHITECTURE.md) · [Android Studio setup](docs/android-studio.md) · [Go API](backend/README.md) · [Дизайн жүйесі / Design system](docs/design-system.md)

## ⚕️ Медициналық ақпарат / Медицинская информация / Medical information

DariQ — оқу жобасы / учебный проект / educational project. Қолданба анықтамалық ақпарат береді, диагноз қоймайды және ем тағайындамайды. Приложение не ставит диагноз и не назначает лечение. It provides reference information and does not diagnose or prescribe treatment. Нақты дәрі мен ем бойынша медицина маманымен кеңесіңіз / По вопросам лечения обратитесь к медицинскому специалисту / Consult a qualified healthcare professional about treatment.
