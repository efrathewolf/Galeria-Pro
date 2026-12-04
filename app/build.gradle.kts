plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val releaseRunNumber = System.getenv("GITHUB_RUN_NUMBER") ?: "1"
val releaseStorePath = System.getenv("ANDROID_KEYSTORE_PATH")

android {
    namespace = "com.efrain.galeriapro"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.efrain.galeriapro"
        minSdk = 26
        targetSdk = 35
        versionCode = releaseRunNumber.toIntOrNull() ?: 1
        versionName = "1.0.$releaseRunNumber"
    }

    signingConfigs {
        create("release") {
            storeFile = file(releaseStorePath ?: error("Falta configurar ANDROID_KEYSTORE_PATH"))
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                ?: error("Falta ANDROID_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                ?: error("Falta ANDROID_KEY_ALIAS")
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
                ?: error("Falta ANDROID_KEY_PASSWORD")
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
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
}

dependencies {
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.lifecycle:lifecycle-process:2.8.1")
    testImplementation("junit:junit:4.13.2")
}
