plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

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
    }

    buildTypes {
        debug {
            val seminarSearch = providers.gradleProperty("seminarSearch").orNull == "true"
            buildConfigField("boolean", "SEMINAR_SEARCH", seminarSearch.toString())
            val firebaseAuth = providers.gradleProperty("firebaseAuth").orNull == "true"
            buildConfigField("boolean", "FIREBASE_AUTH", firebaseAuth.toString())
            val solveUrl = providers.gradleProperty("f20BaseUrl").orElse("").get()
            require(solveUrl.none { it == '"' || it == '\\' || it.isWhitespace() }) { "Invalid f20BaseUrl" }
            buildConfigField("String", "F20_BASE_URL", "\"$solveUrl\"")
        }
        release {
            buildConfigField("boolean", "FIREBASE_AUTH", "true")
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
    debugImplementation(libs.androidx.navigation.compose)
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
