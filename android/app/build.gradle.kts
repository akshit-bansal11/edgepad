plugins {
    id("com.android.application")
    id("org.jlleitschuh.gradle.ktlint")
}

// A release build is always unsigned. .github/workflows/release.yml signs it afterwards with apksigner, in a
// job of its own, so the key is never on a machine where Gradle and the plugins it downloads are running.

/**
 * 5.5.0 is 50500, and so are its drafts ("5.5.0-draft.130"), so a draft and the release install over each other. It
 * comes from the version alone, never a CI run number, so a store that builds from source arrives at the same code.
 */
fun versionCodeOf(name: String): Int {
    val (major, minor, patch) = name.substringBefore('-').split('.').map(String::toInt)
    require(minor < 100 && patch < 100) { "$name does not fit the version code" }
    return maxOf(1, major * 10_000 + minor * 100 + patch)
}

android {
    namespace = "me.akshitbansal.edgepad"
    compileSdk = 37

    defaultConfig {
        applicationId = "me.akshitbansal.edgepad"
        // Android 9, the first with the Bluetooth keyboard and mouse profile. What later Androids added is split in code
        // (Platform.kt); CI starts the app on an Android 9 emulator.
        minSdk = 28
        targetSdk = 37
        // The release workflow passes the name from the tag.
        versionName = providers.gradleProperty("versionName").orNull ?: "0.0.0-dev"
        versionCode = versionCodeOf(versionName.orEmpty())
        // Settings shows it; a generated string avoids PackageManager's API-33 split for reading it back.
        resValue("string", "app_version", versionName ?: "")
        // Remote access: off unless the build sets EDGEPAD_REMOTE=1.
        val remote = providers.environmentVariable("EDGEPAD_REMOTE").orNull == "1"
        resValue("bool", "remote_enabled", remote.toString())
        // The Android 9 emulator check in CI (src/androidTest), written on the platform alone: no test library.
        testInstrumentationRunner = "me.akshitbansal.edgepad.SmokeRunner"
    }

    // direct: the GitHub APK, which updates itself. store: the same app for F-Droid and IzzyOnDroid, whose own
    // client updates it, so it has no updater and no install permission (src/store/AndroidManifest.xml).
    // Same applicationId and versionCode, so the two install over each other.
    flavorDimensions += "distribution"
    productFlavors {
        create("direct") {
            dimension = "distribution"
            isDefault = true
            resValue("bool", "updater_enabled", "true")
        }
        create("store") {
            dimension = "distribution"
            resValue("bool", "updater_enabled", "false")
        }
    }

    buildTypes {
        release {
            // No signingConfig, on purpose: see the note above android {}.
            // R8 shrinks and optimises the release APK and drops resources nothing reaches. It does not rename:
            // see proguard-rules.pro, which also says what was checked before this was turned on.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    androidResources {
        // Android 13 and later list Edgepad under Settings > Apps > Language, from the values-* folders.
        generateLocaleConfig = true
    }

    buildFeatures {
        // The version string Settings shows comes from resValue, which AGP 9 leaves off by default.
        resValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Edgepad's own language choice (AppLanguage) needs every language on the phone, also from a bundle.
    bundle {
        language {
            enableSplit = false
        }
    }

    lint {
        warningsAsErrors = true
        abortOnError = true
        // CI shows only the first finding otherwise, and every one costs a push to find.
        textReport = true
        textOutput = file("stdout")
        // Version-freshness checks turn a green build red on the day a new release ships, with no change
        // to this repo. Upgrading is a deliberate step, not a lint failure. Every other check stays on.
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable", "OldTargetApi")
    }
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

// CI is the only place the unit tests run, so a failure prints its assertion message, not only its class.
tasks.withType<Test>().configureEach {
    testLogging {
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// Pinned so CI and a local ktlint CLI run the same rule set.
ktlint {
    version.set("1.8.0")
}

dependencies {
    // The One UI page slide: Slide and Visibility transitions; the platform view framework has none that dims a page.
    implementation("androidx.transition:transition:1.7.2")
    // Renders the player logos from their SVGs in their own colours; the platform has no SVG renderer.
    implementation("com.caverock:androidsvg-aar:1.4")
    // Reads the QR code the laptop shows when pairing: the decoder only, no camera and no UI.
    implementation("com.google.zxing:core:3.6.0")
    // The camera for the Scan QR screen: a preview and a frame analyser, bound only while the scanner is open.
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")
    testImplementation("junit:junit:4.13.2")
}
