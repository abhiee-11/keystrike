import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The ntfy topic the "report a problem" feature publishes to. It is read from
// local.properties, which is machine-local and git-ignored, so the topic never enters
// the repository — a topic hard-coded here would let anyone who reads the source read
// the reports and publish fake notifications to the maintainer.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

// It is validated here as well as at runtime: a typo must fail the build with a clear
// message rather than producing an app whose only way out is a field the user cannot see.
val ntfyTopic = localProperties.getProperty("ntfy.topic", "").trim()
if (ntfyTopic.isNotEmpty() && !Regex("^[A-Za-z0-9_-]{1,64}$").matches(ntfyTopic)) {
    throw GradleException(
        "local.properties: ntfy.topic must match [A-Za-z0-9_-]{1,64} (letters, digits, " +
            "hyphen and underscore). Got \"$ntfyTopic\".",
    )
}

android {
    namespace = "com.hidgamepad"
    compileSdk = 37

    // Release signing is read from local.properties, which is machine-local and git-ignored: the
    // keystore and its passwords never enter the repository. When the entries are absent the
    // release build is simply unsigned, so a fresh checkout still compiles.
    val releaseStore = localProperties.getProperty("release.storeFile", "").trim()
    val releaseStorePassword = localProperties.getProperty("release.storePassword", "").trim()
    val releaseKeyAlias = localProperties.getProperty("release.keyAlias", "").trim()
    val releaseKeyPassword = localProperties.getProperty("release.keyPassword", "").trim()
    val haveReleaseKey = releaseStore.isNotEmpty() &&
        releaseStorePassword.isNotEmpty() && releaseKeyAlias.isNotEmpty() &&
        releaseKeyPassword.isNotEmpty() && rootProject.file(releaseStore).exists()

    signingConfigs {
        if (haveReleaseKey) {
            create("release") {
                storeFile = rootProject.file(releaseStore)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    defaultConfig {
        applicationId = "com.hidgamepad"
        minSdk = 28
        targetSdk = 37
        versionCode = 3
        versionName = "1.2"

        buildConfigField(
            "String",
            "NTFY_TOPIC",
            "\"$ntfyTopic\"",
        )
    }

    flavorDimensions += "app"
    productFlavors {
        create("controller") {
            dimension = "app"
            applicationId = "com.hidgamepad"
            manifestPlaceholders["appLabel"] = "Bluetooth Controller"
        }
        create("keystrike") {
            dimension = "app"
            applicationId = "com.hidgamepad.keystrike"
            manifestPlaceholders["appLabel"] = "Keystrike"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (haveReleaseKey) {
                signingConfig = signingConfigs.getByName("release")
            }
            // The handover build ships without the maintainer's ntfy topic: the topic is a
            // capability, not a configuration, and anyone who can read it can also read every
            // report or spam the channel. Reports from a release build are not sent.
            buildConfigField("String", "NTFY_TOPIC", "\"\"")
        }

        // Side-loadable showcase build for the portfolio page: installs straight from a
        // browser, and deliberately ships without the maintainer's ntfy topic, so anyone
        // who downloads it cannot reach (or flood) the report topic. Signed with the debug
        // keystore, which is what regular debug installs use — this is not a release key.
        // It is deliberately the SAME app, not a second one: same package name, same label,
        // so downloading a new showcase build simply updates the app.
        create("portfolio") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("String", "NTFY_TOPIC", "\"\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
}
