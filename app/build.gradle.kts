plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization") version "1.9.24"

}

android {
    namespace = "com.example.nursync"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.nursync"
        minSdk = 23
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        vectorDrawables.useSupportLibrary = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        kotlinOptions { jvmTarget = "17" }
    }
    packaging {
        jniLibs {
            pickFirsts += listOf(
                "**/libhermes-inspector.so",
                "**/libc++_shared.so"
            )
        }
    }
}

// ✅ MOVE THIS TO PROJECT-LEVEL build.gradle.kts OR settings.gradle.kts
// Not needed here again
// allprojects block is removed

dependencies {

    // -------------------- React Native --------------------
    implementation("com.facebook.react:react-android:0.74.5")
    implementation("com.facebook.react:hermes-android:0.74.5")

    // -------------------- AndroidX Core --------------------
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.0")
    implementation("androidx.fragment:fragment-ktx:1.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-process:2.8.6")

    // -------------------- UI & Material --------------------
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.viewpager2:viewpager2:1.0.0")

    // -------------------- Navigation --------------------
    implementation("androidx.navigation:navigation-fragment-ktx:2.8.3")
    implementation("androidx.navigation:navigation-ui-ktx:2.8.3")

    // -------------------- Networking --------------------
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-moshi:2.11.0")
    implementation("com.google.code.gson:gson:2.10.1")

    // -------------------- Coroutines --------------------
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // -------------------- UI Utilities --------------------
    implementation("com.github.bumptech.glide:glide:4.14.2")
    implementation(libs.androidx.gridlayout)
    implementation(libs.google.material)
    annotationProcessor("com.github.bumptech.glide:compiler:4.14.2")
    implementation("com.github.PhilJay:MPAndroidChart:v3.1.0")
    implementation("com.github.f0ris.sweetalert:library:1.6.2")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")

    // -------------------- Volley (optional legacy) --------------------
    implementation("com.android.volley:volley:1.2.1")

    // -------------------- Compose (if used in project) --------------------
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.compose.material3:material3:1.2.0")

    // -------------------- Java 8+ Features --------------------
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")

    // -------------------- Testing --------------------
    testImplementation("androidx.test:core:1.5.0")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:core-ktx:1.5.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.moshi:moshi-kotlin:1.15.1")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-moshi:2.11.0")
 // <-- add this
    implementation("com.google.android.flexbox:flexbox:3.0.0")


    implementation ("com.github.bumptech.glide:glide:4.15.1")
    annotationProcessor ("com.github.bumptech.glide:compiler:4.15.1")

    // OkHttp for network testing
}

