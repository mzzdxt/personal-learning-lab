plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val feedReleaseExperiment = providers.gradleProperty("feedReleaseExperiment").orElse("off").get()
require(feedReleaseExperiment in setOf("off", "baseline", "regressed", "fixed")) {
    "feedReleaseExperiment must be off, baseline, regressed, or fixed"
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
        buildConfigField("String", "FEED_RELEASE_EXPERIMENT", "\"off\"")
    }

    buildTypes {
        create("nativeProbe") {
            initWith(getByName("debug"))
        }
        create("benchmark") {
            initWith(getByName("release"))
            buildConfigField("String", "FEED_RELEASE_EXPERIMENT", "\"$feedReleaseExperiment\"")
            signingConfig = signingConfigs.getByName("debug")
            if (profileExperiment == "r8" || profileExperiment == "startup") {
                isMinifyEnabled = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            }
        }
    }

    sourceSets.named("nativeProbe") {
        jniLibs.srcDir(layout.buildDirectory.dir("native-lab/apk-libs"))
    }

    sourceSets.named("benchmark") {
        if (profileExperiment in setOf("baseline", "r8", "startup")) {
            baselineProfiles.srcDir(rootProject.file("labs/04-profiles-and-r8/rules/baseline"))
        }
        if (profileExperiment == "startup") {
            baselineProfiles.srcDir(rootProject.file("labs/04-profiles-and-r8/rules/startup"))
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
        aidl = true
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

dependencies {
    // The Compose compiler configures all variants. Only debug code uses Compose at runtime.
    compileOnly("androidx.compose.runtime:runtime:1.11.2")
    debugImplementation("androidx.activity:activity:1.13.0")
    debugImplementation("androidx.compose.foundation:foundation:1.11.2")
    debugImplementation("androidx.recyclerview:recyclerview:1.3.0")
}
