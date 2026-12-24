plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing comes only from the environment (GitHub Actions secrets in CI).
val keystoreFile: String? = System.getenv("IORDER_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
val keystorePassword: String? = System.getenv("ANDROID_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val signingAlias: String? = System.getenv("ANDROID_KEY_ALIAS")?.takeIf { it.isNotBlank() }
val canSignRelease = keystoreFile != null && keystorePassword != null && signingAlias != null

android {
    namespace = "com.cyberlap.btprint"
    compileSdk = 35

    defaultConfig {
        applicationId = "br.app.iorder.print"
        minSdk = 26
        targetSdk = 35
        // CI sets an increasing number; 30 is only for local debug builds.
        versionCode = System.getenv("IORDER_VERSION_CODE")?.toInt() ?: 30
        versionName = "1.0.0"
        // Drop the libraries' other translations so the app is only English or Portuguese.
        resourceConfigurations += listOf("en", "pt", "pt-rBR", "pt-rPT")
    }

    signingConfigs {
        if (canSignRelease) {
            create("release") {
                storeFile = file(keystoreFile!!)
                storeType = "PKCS12"
                storePassword = keystorePassword
                keyAlias = signingAlias
                keyPassword = keystorePassword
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
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { viewBinding = true }
}

// Never ship an unsigned or debug-signed release.
tasks.matching { it.name == "packageRelease" || it.name == "packageReleaseBundle" }.configureEach {
    val ready = canSignRelease
    doFirst {
        if (!ready) throw GradleException(
            "Release signing is not configured: set IORDER_KEYSTORE_FILE, ANDROID_KEYSTORE_PASSWORD and ANDROID_KEY_ALIAS."
        )
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.2")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
