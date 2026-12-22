plugins {
    id("com.android.application")
}

android {
    namespace = "com.timemanagement.keepawake"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.timemanagement.keepawake"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.2"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}


dependencies {
    implementation("com.google.android.gms:play-services-ads:25.6.0")
}
