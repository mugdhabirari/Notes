plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services) // reads app/google-services.json
}

android {
    namespace = "com.oursecretnotes.app"
    compileSdk = 36

    defaultConfig {
        // Must match the package name you type in the Firebase console exactly.
        applicationId = "com.oursecretnotes.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        // Address of your Cloudflare Worker (set in gradle.properties after Phase 7).
        // Not a secret: the Worker checks every request with Firebase sign-in tokens.
        val workerUrl = (project.findProperty("ourSecretNotesWorkerUrl") as String?)?.trim().orEmpty()
        buildConfigField("String", "WORKER_URL", "\"$workerUrl\"")
    }

    // Signing key for release APKs. On GitHub it comes from the repository secrets
    // (see the "Build APK" workflow); nothing secret is stored in the code.
    val keystorePath = System.getenv("OSN_KEYSTORE")
    signingConfigs {
        create("release") {
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("OSN_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("OSN_KEY_ALIAS") ?: "osn"
                keyPassword = System.getenv("OSN_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (keystorePath != null) signingConfigs.getByName("release")
                else signingConfigs.getByName("debug")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.messaging)

    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.play.services)

    // Widget privacy: face / fingerprint / PIN check before the widget shows anything
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment.ktx)
}
