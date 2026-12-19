plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.adskipper.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.adskipper.app"
        minSdk = 24
        targetSdk = 28
        versionCode = 1
        versionName = "1.0"

        // MEmu 12 يعمل بمعمارية x86 (أندرويد 7.1 = x86، أندرويد 9 = x86_64)
        ndk {
            abiFilters.addAll(listOf("x86", "x86_64"))
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // توقيع تجريبي حتى يمكن تثبيت نسخة release مباشرة
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        // targetSdk = 28 مقصود (MEmu)، لذلك نمنع فشل البناء بسبب تحذير targetSdk القديم
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("org.opencv:opencv:4.9.0")
}
