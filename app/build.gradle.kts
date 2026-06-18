plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

fun readEnvValue(key: String): String {
    val fromProject = project.findProperty(key)?.toString()
    if (!fromProject.isNullOrBlank()) return fromProject
    val localProperties = rootProject.file("local.properties")
    if (localProperties.exists()) {
        localProperties.readLines()
            .firstOrNull { it.trim().startsWith("$key=") }
            ?.substringAfter("=")
            ?.trim()
            ?.trim('"')
            ?.let { if (it.isNotBlank()) return it }
    }
    val envFile = rootProject.file(".env")
    if (!envFile.exists()) return ""
    return envFile.readLines()
        .firstOrNull { it.trim().startsWith("$key=") }
        ?.substringAfter("=")
        ?.trim()
        ?.trim('"')
        ?: ""
}

android {
    namespace = "kr.ac.pusan.sw_term"
    compileSdk = 34

    defaultConfig {
        applicationId = "kr.ac.pusan.sw_term"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "GEMINI_API_KEY", "\"${readEnvValue("GEMINI_API_KEY")}\"")
        buildConfigField("String", "MISTRAL_API_KEY", "\"${readEnvValue("MISTRAL_API_KEY").ifBlank { readEnvValue("GEMINI_API_KEY") }}\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"${readEnvValue("FIREBASE_API_KEY")}\"")
        buildConfigField("String", "FIREBASE_APP_ID", "\"${readEnvValue("FIREBASE_APP_ID")}\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${readEnvValue("FIREBASE_PROJECT_ID")}\"")
        buildConfigField("String", "KAKAO_REST_API_KEY", "\"${readEnvValue("KAKAO_REST_API_KEY")}\"")
    }

    buildFeatures {
        buildConfig = true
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
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.viewpager2)
    implementation(libs.androidx.drawerlayout)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.retrofit)
    implementation(libs.retrofit.moshi)
    implementation(libs.okhttp.logging)
    implementation(libs.moshi.kotlin)
    implementation(libs.glide)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.face.detection)
    implementation(libs.tflite)
    implementation(libs.play.services.auth)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.guava.android)
    implementation(libs.calendar.view)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
