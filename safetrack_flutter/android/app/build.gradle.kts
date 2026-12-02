import java.util.Properties

plugins {
    id("com.android.application")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

// Signature de production : keystore.properties à la racine de « SAFE TRACK » (fichier local, hors git).
// Même clé que l'application Android d'origine : le Play Store accepte la version Flutter comme mise à jour.
val keystorePropsFile = rootProject.file("../../keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

android {
    namespace = "com.safetrack.app"
    compileSdk = 37
    ndkVersion = flutter.ndkVersion

    compileOptions {
        // Requis par flutter_local_notifications
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "com.safetrack.app"
        minSdk = 26
        targetSdk = flutter.targetSdkVersion
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                storeFile = File(keystorePropsFile.parentFile, keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Tests : `-PqaSuffix` installe une copie isolée (com.safetrack.app.qa) sans toucher aux données existantes
            if (project.hasProperty("qaSuffix")) applicationIdSuffix = ".qa"
        }
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            if (project.hasProperty("qaSuffix")) applicationIdSuffix = ".qa"
            // Le code Dart est compilé à l'avance ; on évite R8 sur les bibliothèques natives (cartes, SQLCipher).
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

flutter {
    source = "../.."
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
}
