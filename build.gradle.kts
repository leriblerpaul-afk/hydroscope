buildscript {
    // Le plugin Android et KSP ne sont chargés que si les modules Android sont inclus
    // (voir settings.gradle.kts). Versions alignées sur gradle/libs.versions.toml.
    if (System.getenv("HYDROSCOPE_JVM_ONLY") != "1") {
        repositories {
            google()
            mavenCentral()
            gradlePluginPortal()
        }
        dependencies {
            classpath("com.android.tools.build:gradle:9.5.3")
            classpath("com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.14")
        }
    }
}

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
