// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    id("com.google.devtools.ksp") version "2.3.9" apply false
    id("androidx.room") version "2.8.4" apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
// Start the local Go API in the IDE's Run tool window.
tasks.register<Exec>("runGoApi") {
    group = "application"
    description = "Starts the local DariQ Go API and PostgreSQL for development."
    workingDir(rootDir)
    commandLine("/bin/bash", rootProject.file("scripts/run-go-api.sh").absolutePath)
}
