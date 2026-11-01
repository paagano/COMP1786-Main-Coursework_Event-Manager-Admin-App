plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services")
}

android {
    namespace = "com.example.eventmanageradminapp"

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.eventmanageradminapp"
        minSdk = 25
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)

    // Firebase BoM manages compatible Firebase library versions.
    implementation(platform("com.google.firebase:firebase-bom:35.1.0"))

    // Cloud Firestore for cloud synchronisation.
    implementation("com.google.firebase:firebase-firestore")

    // Firebase Authentication
    implementation("com.google.firebase:firebase-auth")

    implementation("androidx.work:work-runtime:2.10.1")

    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)

    // QR code generation for saved sessions.
    implementation("com.google.zxing:core:3.5.3")

    // Firebase Storage for event and session photo uploads.
    implementation("com.google.firebase:firebase-storage")

}
