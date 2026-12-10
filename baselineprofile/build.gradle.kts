import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/*
 * Generates Frost's Baseline and Startup Profiles on a connected TV, and measures cold start.
 *
 * Profile: ./gradlew :app:generateBaselineProfile
 * Startup timing: ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
 *     -P android.testInstrumentationRunnerArguments.class=app.frostlauncher.baselineprofile.StartupBenchmark
 */
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "app.frostlauncher.baselineprofile"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        minSdk = 28
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    targetProjectPath = ":app"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

baselineProfile {
    useConnectedDevices = true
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
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)

    constraints {
        // Macrobenchmark 1.5.0 brings in wire-runtime 6.4.0, which has a published security
        // advisory. A minimum only: a newer Macrobenchmark that needs a higher version still wins.
        implementation("com.squareup.wire:wire-runtime:${libs.versions.wire.get()}")
    }
}

androidComponents {
    onVariants { variant ->
        val artifactsLoader = variant.artifacts.getBuiltArtifactsLoader()
        variant.instrumentationRunnerArguments.put(
            "targetAppId",
            variant.testedApks.map { artifactsLoader.load(it)?.applicationId },
        )
    }
}
