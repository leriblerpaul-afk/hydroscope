import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(project(":core:model"))
    api(project(":core:network"))
    implementation(project(":core:common"))
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}

// Tests sur les API réelles : uniquement si HYDROSCOPE_LIVE=1 (CI, job dédié).
tasks.withType<Test>().configureEach {
    environment("HYDROSCOPE_LIVE", System.getenv("HYDROSCOPE_LIVE") ?: "0")
    environment("HYDROSCOPE_LIVE_REPORT", System.getenv("HYDROSCOPE_LIVE_REPORT") ?: "")
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
