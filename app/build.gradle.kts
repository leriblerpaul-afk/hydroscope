import java.util.Properties

plugins {
    id("com.android.application")
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Version : fichier VERSION (ou -PappVersionName en CI). versionCode = MAJ×10000 + MIN×100 + PATCH.
val appVersionName: String = (findProperty("appVersionName") as String?)
    ?: rootProject.file("VERSION").takeIf { it.exists() }?.readText()?.trim()
    ?: "0.0.0"
val appVersionCode: Int = appVersionName
    .substringBefore('-')
    .split('.')
    .map { it.toIntOrNull() ?: 0 }
    .let { p -> (p.getOrElse(0) { 0 } * 10000) + (p.getOrElse(1) { 0 } * 100) + p.getOrElse(2) { 0 } }
    .coerceAtLeast(1)

// Signature : variables d'environnement (CI) ou keystore.properties local (jamais commité).
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(env: String, prop: String): String? =
    System.getenv(env)?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(prop)
val releaseStoreFile = signingValue("KEYSTORE_PATH", "storeFile")

android {
    namespace = "fr.hydroscope.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // Identifiant provisoire, sous réserve de disponibilité sur Google Play.
        applicationId = "fr.hydroscope.app"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
        vectorDrawables { useSupportLibrary = true }
        // Clé PUBLIQUE de licence Google Play (pas un secret) : vérification locale des signatures
        // d'achat. Vide tant que l'application n'existe pas dans la Play Console.
        val licenseKey = (findProperty("playLicenseKey") as String?) ?: System.getenv("PLAY_LICENSE_KEY") ?: ""
        buildConfigField("String", "PLAY_LICENSE_KEY", "\"" + licenseKey.trim() + "\"")
        // Tout débloqué : uniquement dans le type « perso » ci-dessous (jamais dans la version publiée).
        buildConfigField("boolean", "OWNER_UNLOCK", "false")
        // Nouveautés en test (feuille de route post-lancement) : visibles seulement dans « perso ».
        buildConfigField("boolean", "LABS", "false")
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = signingValue("KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        // Version personnelle du propriétaire (tout débloqué), signée avec la clé de debug, installée
        // à côté des autres versions. Jamais envoyée sur Google Play (non publiable : débogable).
        create("perso") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".perso"
            versionNameSuffix = "-perso"
            matchingFallbacks += "debug"
            buildConfigField("boolean", "OWNER_UNLOCK", "true")
            buildConfigField("boolean", "LABS", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.jvmArgs("-Xmx3g")
            it.systemProperty("robolectric.logging", "stdout")
            it.environment("SCREENSHOTS", System.getenv("SCREENSHOTS") ?: "")
            it.testLogging {
                events("failed", "skipped")
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                showStandardStreams = true
            }
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.billing)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
