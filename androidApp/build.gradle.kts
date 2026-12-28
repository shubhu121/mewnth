import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "app.mewnth.android"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "app.mewnth"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 10
        versionName = "0.3.0"
    }

    val signingInputs = listOf("MEWNTH_KEYSTORE", "MEWNTH_KEYSTORE_PASSWORD", "MEWNTH_KEY_ALIAS", "MEWNTH_KEY_PASSWORD")
    val signUpdate = providers.gradleProperty("signUpdate").map { it.toBooleanStrict() }.getOrElse(false)
    val releaseKey = if (signUpdate || signingInputs.any { providers.environmentVariable(it).isPresent }) {
        fun required(name: String) = providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }
            ?: error("Missing $name for Android release signing")
        signingConfigs.create("update") {
            storeFile = file(required("MEWNTH_KEYSTORE")).also { require(it.isFile) { "Missing release keystore file" } }
            storePassword = required("MEWNTH_KEYSTORE_PASSWORD")
            keyAlias = required("MEWNTH_KEY_ALIAS")
            keyPassword = required("MEWNTH_KEY_PASSWORD")
        }
    } else {
        signingConfigs.getByName("debug")
    }

    androidResources {
        // The packs are already compressed, and stored files are read without unzipping.
        noCompress += listOf("webp", "ttf")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = releaseKey
        }
        // The release build plus a "Mewnth speed test" icon that measures start-up and month turns on the phone itself.
        create("measure") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

dependencies {
    implementation(projects.shared)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.work)
    implementation(libs.compose.ui)
}
