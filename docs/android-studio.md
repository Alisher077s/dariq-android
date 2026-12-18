# Run DariQ in Android Studio

1. Open the repository root in Android Studio and allow Gradle to sync. Select the Project view to see the `backend` and `docs` folders alongside the Android module. Install the Android SDK version requested by the project.
2. Select the `app` configuration and an emulator. Run the app to view the journal, profile and settings.
3. For profile registration and the admin panel, start PostgreSQL and the Go API separately using [backend setup](../backend/README.md). Android Studio does not start those services automatically.
4. The debug app connects to `http://10.0.2.2:8080`, which maps to the host from the standard Android emulator. For a physical device, set a reachable URL in the local Gradle properties, for example `DARIQ_DEBUG_API_BASE_URL=http://192.168.1.10:8080/`. The server must listen on a reachable interface. Keep cleartext limited to trusted development networks.
5. Release builds require an HTTPS URL supplied with `-PDARIQ_API_BASE_URL=https://your-host`. Without it, profile requests are disabled.

The journal has a local cache. Account profiles require a working API connection. Local schedules and dose history are stored on the device and are not synchronized with PostgreSQL. Use synthetic information for demonstrations.
