plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.learninglab.accessprobe"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.learninglab.accessprobe"
        minSdk = 31
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    flavorDimensions += "fixture"
    productFlavors {
        for (name in listOf("opaque", "visible", "authorized")) {
            create(name) {
                dimension = "fixture"
                applicationIdSuffix = ".$name"
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}
