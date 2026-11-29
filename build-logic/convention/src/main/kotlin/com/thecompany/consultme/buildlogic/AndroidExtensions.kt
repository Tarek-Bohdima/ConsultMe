// Copyright 2026 MyCompany
package com.thecompany.consultme.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.LibraryExtension
import com.android.build.api.dsl.ManagedVirtualDevice
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

internal fun Project.configureKotlinAndroid(commonExtension: CommonExtension) {
    commonExtension.apply {
        compileSdk = 37
        // Compile against the android-37.1 minor platform revision. Compose
        // 1.13.0 (BOM 2026.11.01) requires consumers to compile against 37.1+
        // via AAR metadata; targetSdk stays 37 (compile-only bump).
        compileSdkMinor = 1
        defaultConfig.minSdk = 26
        compileOptions.apply {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
    }
    // AGP 9 + built-in Kotlin: there's no `KotlinAndroidProjectExtension`
    // registered at the project level anymore. Java toolchain is set via
    // the Java extension (Kotlin inherits from it); the surviving Kotlin-
    // specific knob (`-Xcontext-parameters`) goes on KotlinCompile tasks.
    extensions.configure<org.gradle.api.plugins.JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(17))
    }
    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            freeCompilerArgs.add("-Xcontext-parameters")
        }
    }
}

internal fun CommonExtension.configureBuildFeatures() {
    // `compose` is managed by the dedicated `consultme.android.compose` plugin
    // so that applying it before/after this convention is order-independent.
    buildFeatures.aidl = false
    buildFeatures.buildConfig = false
    buildFeatures.renderScript = false
    buildFeatures.shaders = false
}

/**
 * Registers a Gradle Managed Device so CI can run `connectedCheck` without a
 * physical emulator. Device name picks the AGP task slug
 * (`pixel6api30DebugAndroidTest`); `aosp-atd` is the slimmed-down Android Test
 * Device system image — fastest boot, no Google Play services.
 */
internal fun CommonExtension.configureManagedDevices() {
    testOptions.managedDevices.allDevices.create<ManagedVirtualDevice>("pixel6api30") {
        device = "Pixel 6"
        apiLevel = 30
        systemImageSource = "aosp-atd"
    }
}

/**
 * Toggle `testOptions.unitTests.isIncludeAndroidResources` on whichever Android
 * extension the consuming module declared (library or application). Required
 * for `stringResource(R.string.…)` to resolve under JVM-runtime test frameworks
 * like Robolectric / Roborazzi.
 *
 * AGP 9 dropped the catch-all `CommonExtension<*, *, *, *, *, *>` generic shape
 * (the seventh arg shifted, breaking call sites that hardcoded the cardinality),
 * so this helper resolves the concrete extension type instead. Whichever applies
 * to the module gets configured; the other findByType returns null and is
 * skipped.
 */
internal fun Project.configureUnitTests(includeAndroidResources: Boolean = true) {
    extensions.findByType(LibraryExtension::class.java)?.apply {
        testOptions.unitTests.isIncludeAndroidResources = includeAndroidResources
    }
    extensions.findByType(ApplicationExtension::class.java)?.apply {
        testOptions.unitTests.isIncludeAndroidResources = includeAndroidResources
    }
}

internal fun Project.configureLint(commonExtension: CommonExtension) {
    // AGP 9 turned `lint` from a block helper on `CommonExtension` into a
    // property of type `Lint`. Most former toggles (textReport / htmlReport /
    // checkAllWarnings / abortOnError / checkDependencies, etc.) were also
    // dropped — most are defaults now; the rest live on individual lint tasks.
    commonExtension.lint.apply {
        baseline = file("lint-baseline.xml")
        quiet = true
        // Dependency freshness is Dependabot's job. These informational checks
        // only add noise and keep re-staling the baseline as versions drift.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}
