import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.baselineprofile)
}

/**
 * Release signing comes from keystore.properties (never committed): storeFile, storePassword,
 * keyAlias, keyPassword. Without it, release builds are signed with the debug key so they can be
 * installed for testing; Google Play rejects those.
 */
val releaseSigning = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use(::load) }
}

android {
    namespace = "app.frostlauncher"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.frostlauncher"
        // Android 7.0, the lowest the Compose libraries support: older TVs still in use can
        // install it (their installer reports a too-new app as a parsing error), including
        // Fire OS 6 (API 25). Google Play's TV quality guidelines ask for 31 or lower.
        // Glass blur needs API 31, so older versions draw glass as a solid dark material;
        // refraction needs API 33 and is skipped below that. Continue watching needs API 26
        // (Watch Next); Power Off and the Sleep Timer need API 28 (the lock-screen action).
        minSdk = 24
        targetSdk = 37
        versionCode = 4
        versionName = "1.0.3"
    }

    signingConfigs {
        if (releaseSigning != null) {
            create("release") {
                storeFile = rootProject.file(releaseSigning.getProperty("storeFile"))
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
                // v2 alone covers Android 7+; v3 is added so the key can be rotated later.
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
                ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            // Kotlin's built-in declarations, read only by kotlin-reflect, which the app doesn't use.
            excludes += "/kotlin/**"
        }
    }

    compileOptions {
        // java.time (clock, Sleep Timer, daily shuffle, backups) is in Android only from API 26.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

baselineProfile {
    // Profiles are generated on request (generateBaselineProfile) and committed, never on
    // every release build, which would need a device.
    automaticGenerationDuringBuild = false
    // The Quick Settings hook exists only in the build the generator drives.
    filter { exclude("app.frostlauncher.profiling.**") }
}

// The baselineprofile plugin adds the nonMinifiedRelease build type late, so its source set's
// manifest isn't picked up by convention; add it to that variant directly.
androidComponents {
    onVariants(selector().withBuildType("nonMinifiedRelease")) { variant ->
        variant.sources.manifests.addStaticManifestFile(
            "src/nonMinifiedRelease/AndroidManifest.xml",
        )
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

// Android Lint resolves its own libraries in AGP's androidLintTool configuration, apart from the
// plugin classpath. Raise the ones with security advisories; see gradle/libs.versions.toml.
configurations.configureEach {
    if (name == "androidLintTool") {
        listOf(
            "org.bouncycastle:bcprov-jdk18on:${libs.versions.bouncycastle.get()}",
            "org.bouncycastle:bcpkix-jdk18on:${libs.versions.bouncycastle.get()}",
            "com.google.guava:guava:${libs.versions.guava.get()}",
            "org.apache.httpcomponents:httpclient:${libs.versions.httpclient.get()}",
            "org.apache.commons:commons-lang3:${libs.versions.commonsLang3.get()}",
        ).forEach { dependencyConstraints.add(project.dependencies.constraints.create(it)) }
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.palette)
    // Installs the Baseline Profile on devices where the app store doesn't.
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.savedstate)
    implementation(libs.coil.compose)
    // Images download over the platform HTTP client (UrlConnectionNetworkClient), not OkHttp.
    implementation(libs.coil.network.core)
    implementation(libs.kyant.backdrop)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.zxing.core)

    debugImplementation(libs.androidx.compose.ui.tooling)

    // Generated by :baselineprofile on a connected TV; see docs/BASELINE_PROFILE.md.
    baselineProfile(project(":baselineprofile"))

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.org.json)
    testImplementation(libs.kotlinx.coroutines.test)

    constraints {
        // Truth 1.4.5 brings in Guava 33.4.3-android, which has a published security advisory.
        // A minimum only: a newer Truth that needs a higher version still wins.
        testImplementation("com.google.guava:guava:${libs.versions.guavaAndroid.get()}")
    }
}
