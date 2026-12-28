# Run DariQ in Android Studio

1. Open the repository root in Android Studio and allow Gradle to sync. Select the Project view to see the `backend` and `docs` folders alongside the Android module. Install the Android SDK version requested by the project.
2. Select the `app` configuration and an emulator. Run the app to view the journal, profile and settings.
3. For profile registration and the admin panel, start PostgreSQL and the Go API using the **Run Go API** configuration described below, or follow [backend setup](../backend/README.md). Public registration always creates a regular user; create the administrator once with the documented `go run ./cmd/create-admin` command, then sign in and open **Profile → Administrator panel**.
4. The debug app connects to `http://10.0.2.2:8080`, which maps to the host from the standard Android emulator. For a physical device, set a reachable URL in the local Gradle properties, for example `DARIQ_DEBUG_API_BASE_URL=http://192.168.1.10:8080/`. The server must listen on a reachable interface. Keep cleartext limited to trusted development networks.
5. Release builds require an HTTPS URL supplied with `-PDARIQ_API_BASE_URL=https://your-host`. Without it, profile requests are disabled.

The journal has a local cache. Account profiles require a working API connection. Local schedules and dose history are stored on the device and are not synchronized with PostgreSQL. Use synthetic information for demonstrations.

For the Kazakhstan medicine tab, choose **Search → Kazakhstan**. The debug build shows a sample pharmacy card to demonstrate the layout; all shop names, prices and package art there are fictional. Use the **Compare offers on i-teka** link to open the live public search and choose a city. The live page owns its prices and availability; confirm stock directly with the pharmacy. Release builds do not include the fictional sample card.

## Run Go API from Android Studio

1. Install Go 1.24+ and start Docker Desktop. From the repository root, create `.env.local` for a **new** development database if it does not exist:

   ```bash
   umask 077
   python3 - <<'PY'
   import base64, os, secrets
   password = secrets.token_hex(24)
   key = base64.b64encode(secrets.token_bytes(32)).decode()
   with open('.env.local', 'x') as f:
       f.write(f'DARIQ_DB_PASSWORD={password}\nDARIQ_PROFILE_KEY={key}\n')
       f.write(f'DATABASE_URL=postgres://dariq:{password}@127.0.0.1:5432/dariq?sslmode=disable\n')
   PY
   ```

   Keep this file private. If reusing a database volume, restore its original password and profile key instead of generating new ones.
2. Sync Gradle, select **Run Go API** in the run configuration menu, and press Run. The task starts PostgreSQL, applies migrations and runs the API on port 8080. Stop it with the IDE Stop button.
3. Select `app` and run the Android application. For a USB-connected phone, run `adb reverse tcp:8080 tcp:8080` after connecting and set `DARIQ_DEBUG_API_BASE_URL=http://127.0.0.1:8080/` in your local Gradle properties. The default emulator URL remains `http://10.0.2.2:8080/`.

The task can replace the specific background API created by the local phone setup. It refuses to take over port 8080 if another process is listening.

## UI tests and screenshots

1. Create an emulator in **Device Manager** (a Pixel profile with API 36 was used for the UI tests)
   and start it.
2. Run JVM tests from the `app/src/test` folder (right click → **Run Tests**) or with
   `./gradlew :app:testDebugUnitTest`.
3. Run Compose UI tests from `app/src/androidTest/java/kz/aiu/dariq/ui` (right click → **Run
   Tests in 'ui'**) or with `./gradlew :app:connectedDebugAndroidTest`. They use fictional data
   and do not need the Go API, OpenFDA or the RSS feeds.
4. To preview a language without changing the emulator language:
   `adb shell cmd locale set-app-locales kz.aiu.dariq --locales kk-KZ` (or `ru-RU`, `en-US`).
5. Screenshots for the report: see `docs/screenshots/README.md`.

Test results and the scenario list are in [UI testing](UI_TESTING.md); screen flows and states
are in [user flows](USER_FLOWS.md).
