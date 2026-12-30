import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The release key is kept outside the project. Without it, builds use the local debug key.
val releaseKey = rootProject.file("../dumb-launcher-signing/keystore.properties")

android {
    namespace = "dev.dumblauncher"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.dumblauncher"
        minSdk = 26
        targetSdk = 35
        versionCode = 9
        versionName = "3.4"
    }
    signingConfigs {
        if (releaseKey.exists()) create("release") {
            val key = Properties().apply { releaseKey.inputStream().use { load(it) } }
            storeFile = releaseKey.resolveSibling(key.getProperty("storeFile"))
            storePassword = key.getProperty("storePassword")
            keyAlias = key.getProperty("keyAlias")
            keyPassword = key.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.viewpager:viewpager:1.0.0")
    testImplementation("junit:junit:4.13.2")
}
