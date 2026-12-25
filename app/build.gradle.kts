import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// Release signing comes only from the environment (GitHub Actions secrets in CI).
val keystoreFile: String? = System.getenv("IORDER_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
val keystorePassword: String? = System.getenv("ANDROID_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val signingAlias: String? = System.getenv("ANDROID_KEY_ALIAS")?.takeIf { it.isNotBlank() }
val canSignRelease = keystoreFile != null && keystorePassword != null && signingAlias != null

// The one source of the version. CI adds "-rc.N" for test builds.
val baseVersion = rootProject.file("VERSION").readText().trim()
val versionSuffix = System.getenv("IORDER_VERSION_SUFFIX").orEmpty()
val number = "(0|[1-9][0-9]*)"
require(Regex("""^$number\.$number\.$number$""").matches(baseVersion)) { "VERSION must be X.Y.Z" }
require(Regex("""^(-rc\.[1-9][0-9]*)?$""").matches(versionSuffix)) { "IORDER_VERSION_SUFFIX must be empty or -rc.N" }

android {
    namespace = "com.cyberlap.btprint"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "br.app.iorder.print"
        minSdk = 26
        targetSdk = 35
        // CI sets an increasing number; 30 is only for local debug builds.
        versionCode = System.getenv("IORDER_VERSION_CODE")?.takeIf { it.isNotBlank() }?.toInt() ?: 30
        versionName = baseVersion + versionSuffix
        // Drop the libraries' other translations so the app is only English or Portuguese.
        androidResources {
            localeFilters += listOf("en", "pt", "pt-rBR", "pt-rPT")
        }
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

    buildFeatures {
        viewBinding = true
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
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
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.material)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
}
