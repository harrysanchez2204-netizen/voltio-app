plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "edu.utp.evchargemanager"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "edu.utp.evchargemanager"
        minSdk = 24
        targetSdk = 36
        versionCode = 3
        versionName = "3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // URL de la API propia (Flask + PostgreSQL en Railway).
        // Para probar con el backend local: gradlew assembleDebug -PvoltioApiUrl=http://10.0.2.2:5000/
        // (10.0.2.2 es el "localhost" del PC visto desde el emulador).
        val apiUrl = (project.findProperty("voltioApiUrl") as String?) ?: "https://voltio-app-production.up.railway.app/"
        buildConfigField("String", "VOLTIO_API_URL", "\"$apiUrl\"")
    }

    buildTypes {
        release {
            optimization {
                enable = false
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
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.compose)

    // MVVM: ViewModel y recolección de Flow consciente del ciclo de vida
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Room: almacenamiento local persistente
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Retrofit: API propia de reservas y API externa de clima (Open-Meteo)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)

    // Orientación correcta de las fotos tomadas con la cámara
    implementation(libs.androidx.exifinterface)

    // Fase 4: QR de llegada (lector ZXing), mapa (OpenStreetMap) y recordatorios (WorkManager)
    implementation(libs.zxing.android.embedded)
    implementation(libs.osmdroid.android)
    implementation(libs.androidx.work.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}