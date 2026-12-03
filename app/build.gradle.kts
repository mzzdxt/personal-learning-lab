plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val profileExperiment = providers.gradleProperty("profileExperiment").orNull
require(profileExperiment == null || profileExperiment in setOf("plain", "baseline", "r8", "startup")) {
    "profileExperiment must be plain, baseline, r8, or startup"
}

android {
    namespace = "dev.learninglab.performance"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.learninglab.performance"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            if (profileExperiment == "r8" || profileExperiment == "startup") {
                isMinifyEnabled = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            }
        }
    }

    sourceSets.named("benchmark") {
        if (profileExperiment in setOf("baseline", "r8", "startup")) {
            baselineProfiles.srcDir(rootProject.file("labs/04-profiles-and-r8/rules/baseline"))
        }
        if (profileExperiment == "startup") {
            baselineProfiles.srcDir(rootProject.file("labs/04-profiles-and-r8/rules/startup"))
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

if (profileExperiment != null) {
    dependencies {
        add("benchmarkImplementation", "androidx.profileinstaller:profileinstaller:1.4.1")
    }
}
