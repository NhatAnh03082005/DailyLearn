plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// One HTTPS host serves the document, solver and community APIs in Release (C1).
val backendUrl = providers.gradleProperty("f20BaseUrl").orElse("").get()
require(backendUrl.none { it == '"' || it == '\\' || it.isWhitespace() }) { "Invalid f20BaseUrl" }

android {
    namespace = "com.example.dailylearn"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.dailylearn"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // F01-F05 Firebase settings. Without overrides the app targets the local Emulator Suite.
        fun firebaseSetting(name: String, fallback: String) =
            "\"" + (providers.gradleProperty(name).orNull ?: fallback) + "\""
        buildConfigField("String", "FIREBASE_PROJECT_ID", firebaseSetting("firebaseProjectId", "demo-dailylearn"))
        buildConfigField("String", "FIREBASE_API_KEY", firebaseSetting("firebaseApiKey", "demo-api-key"))
        buildConfigField(
            "String", "FIREBASE_APP_ID", firebaseSetting("firebaseAppId", "1:000000000000:android:0000000000000000")
        )
        buildConfigField(
            "String", "FIREBASE_STORAGE_BUCKET", firebaseSetting("firebaseStorageBucket", "demo-dailylearn.appspot.com")
        )
        buildConfigField("String", "FIREBASE_EMULATOR_HOST", firebaseSetting("firebaseEmulatorHost", "127.0.0.1"))
        buildConfigField("String", "F20_BASE_URL", "\"$backendUrl\"")
    }

    // Keep the keystore and passwords outside the repository, for example in ~/.gradle/gradle.properties.
    val releaseKeystore = providers.gradleProperty("releaseStoreFile").orNull
    if (releaseKeystore != null) {
        signingConfigs.create("release") {
            storeFile = file(releaseKeystore)
            storePassword = providers.gradleProperty("releaseStorePassword").get()
            keyAlias = providers.gradleProperty("releaseKeyAlias").get()
            keyPassword = providers.gradleProperty("releaseKeyPassword").get()
        }
    }

    buildTypes {
        debug {
            val seminarSearch = providers.gradleProperty("seminarSearch").orNull == "true"
            buildConfigField("boolean", "SEMINAR_SEARCH", seminarSearch.toString())
            val firebaseAuth = providers.gradleProperty("firebaseAuth").orNull == "true"
            buildConfigField("boolean", "FIREBASE_AUTH", firebaseAuth.toString())
            // Opens the Release navigation in a Debug build, so it can run against the Emulator Suite.
            val appHost = providers.gradleProperty("appHost").orNull == "true"
            buildConfigField("boolean", "APP_HOST", appHost.toString())
        }
        release {
            buildConfigField("boolean", "FIREBASE_AUTH", "true")
            // Release never talks to an emulator or a plain HTTP backend.
            buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"\"")
            // Release has its own names, so real values never point Debug builds or tests at the live project.
            mapOf(
                "FIREBASE_PROJECT_ID" to "releaseFirebaseProjectId",
                "FIREBASE_API_KEY" to "releaseFirebaseApiKey",
                "FIREBASE_APP_ID" to "releaseFirebaseAppId",
                "FIREBASE_STORAGE_BUCKET" to "releaseFirebaseStorageBucket",
            ).forEach { (field, property) ->
                providers.gradleProperty(property).orNull?.let { buildConfigField("String", field, "\"$it\"") }
            }
            val configuredUrl = providers.gradleProperty("releaseBackendUrl").orNull ?: backendUrl
            if (configuredUrl.startsWith("http://")) logger.warn("Release ignores a plain HTTP backend URL.")
            val releaseUrl = configuredUrl.takeIf { it.startsWith("https://") }.orEmpty()
            buildConfigField("String", "F20_BASE_URL", "\"$releaseUrl\"")
            signingConfig = signingConfigs.findByName("release")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets.getByName("debug").assets.directories.add(rootProject.file("fixtures").path)
}

ksp {
    arg("room.schemaLocation", layout.projectDirectory.dir("schemas").asFile.path)
}

dependencies {
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.work.runtime)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.storage)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.kotlinx.coroutines.rx3)
    implementation(libs.rxjava)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.navigation.compose)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.espresso.intents)
    androidTestImplementation(libs.androidx.work.testing)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
