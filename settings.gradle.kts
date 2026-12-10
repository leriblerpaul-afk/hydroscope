// HYDROSCOPE_JVM_ONLY=1 : environnement sans accès au dépôt Maven de Google (modules purs seulement).
val jvmOnly = System.getenv("HYDROSCOPE_JVM_ONLY") == "1"

pluginManagement {
    repositories {
        if (System.getenv("HYDROSCOPE_JVM_ONLY") != "1") google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (System.getenv("HYDROSCOPE_JVM_ONLY") != "1") google()
        mavenCentral()
    }
}

rootProject.name = "HydroScope"

// Modules Kotlin purs (JVM) : compilables et testables sans SDK Android.
include(
    ":core:model",
    ":core:common",
    ":core:hydrology",
    ":core:network",
    ":data:hubeau",
    ":data:vigicrues",
)

// Modules Android. HYDROSCOPE_JVM_ONLY=1 permet de travailler sur les modules
// purs dans un environnement sans SDK Android (voir CLAUDE.md).
if (!jvmOnly) {
    include(
        ":core:designsystem",
        ":core:database",
        ":core:data",
        ":app",
    )
}
