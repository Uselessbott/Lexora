import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

// Permanent signing setup.
//
// The keystore and passwords are deliberately NOT committed. Local builds read
// `keystore.properties` (gitignored); CI supplies the same values as GitHub Actions
// secrets. Without this, every CI runner would use a fresh debug key, so each downloaded
// APK would conflict with the previously installed one.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

fun signingValue(propertyName: String, envName: String): String? =
    keystoreProperties.getProperty(propertyName)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envName)?.takeIf { it.isNotBlank() }

val signingStoreFile = signingValue("storeFile", "LEXORA_KEYSTORE_PATH")
val signingStorePassword = signingValue("storePassword", "LEXORA_KEYSTORE_PASSWORD")
val signingKeyAlias = signingValue("keyAlias", "LEXORA_KEY_ALIAS") ?: "lexora"
val signingKeyPassword = signingValue("keyPassword", "LEXORA_KEY_PASSWORD") ?: signingStorePassword
val permanentSigningReady = signingStoreFile?.let { rootProject.file(it).exists() } == true &&
    signingStorePassword != null

if (System.getenv("LEXORA_REQUIRE_PERMANENT_SIGNING") == "true" && !permanentSigningReady) {
    throw GradleException(
        "Permanent signing is required, but no keystore/password was found. " +
            "Add keystore.properties locally or configure the LEXORA_KEYSTORE_* secrets in CI."
    )
}

android {
    namespace = "com.lexora.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.lexora.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.0.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (permanentSigningReady) {
            create("permanent") {
                storeFile = rootProject.file(signingStoreFile!!)
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }
    buildTypes {
        debug {
            // Use the same permanent key for local and CI debug APKs so they can be
            // installed over each other without a signature conflict.
            if (permanentSigningReady) {
                signingConfig = signingConfigs.getByName("permanent")
            }
        }
        release {
            // Release builds use the same key as debug builds, so a debug APK can be
            // upgraded to a release APK later without uninstalling (data is preserved).
            if (permanentSigningReady) {
                signingConfig = signingConfigs.getByName("permanent")
            }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation("androidx.navigation:navigation-compose:2.7.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Room
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // WorkManager
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Glance (App Widgets)
    implementation("androidx.glance:glance-appwidget:1.1.0")
    implementation("androidx.glance:glance-material3:1.1.0")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // DocumentFile / SAF helpers
    implementation("androidx.documentfile:documentfile:1.0.1")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
