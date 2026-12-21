plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.siduri.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.siduri.app"
        // Android 4.4 (keypad phones such as the Qin 1S+) and up
        minSdk = 19
        targetSdk = 35
        versionCode = 14
        versionName = "0.6.0"
        // vector icons become PNGs for Android 4.4
        vectorDrawables.generatedDensities("mdpi", "hdpi", "xhdpi", "xxhdpi")
    }

    signingConfigs {
        // A fixed debug key in the repo so every CI build installs over the previous one.
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }

    lint {
        // calls to APIs newer than Android 4.4 must fail the build
        fatal += "NewApi"
        abortOnError = true
        checkReleaseBuilds = true
        disable += setOf("MissingTranslation", "ExpiredTargetSdkVersion", "OldTargetApi")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    // Prayer engine + texts fetched by tools/fetch-engine.sh (not stored in git).
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("engine"))
}

val fetchEngine by tasks.registering(Exec::class) {
    description = "Downloads the siduron prayer engine into build/engine and makes it run on Android 4.4's WebView"
    commandLine("bash", rootProject.file("tools/fetch-engine.sh").absolutePath)
    outputs.dir(layout.buildDirectory.dir("engine"))
    outputs.upToDateWhen { file("build/engine/siddur/vendor/polyfills.js").exists() }
}
tasks.named("preBuild") { dependsOn(fetchEngine) }

dependencies {
    implementation("com.kosherjava:zmanim:2.5.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
