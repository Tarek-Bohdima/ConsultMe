// Copyright 2026 MyCompany
import org.gradle.accessors.dm.LibrariesForLibs

plugins {
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
}

val libs = the<LibrariesForLibs>()

// Hilt 2.61 bundles a kotlin-metadata-jvm whose max supported metadata version
// is 2.4.0, so its annotation processor rejects Kotlin 2.5.x metadata
// ("Provided Metadata instance has version 2.5.0, while maximum supported
// version is 2.4.0"). Force the metadata library to the project's Kotlin
// version so it can read current metadata. Remove this once a Hilt release
// raises its own metadata ceiling to 2.5+. See issue #185.
configurations.configureEach {
    resolutionStrategy.force("org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlin.get()}")
}

dependencies {
    "implementation"(libs.hilt.android)
    "ksp"(libs.hilt.compiler)
    // KSP 2.3.10 defaults ksp.allow.all.target.configuration to false, so the
    // global ksp(...) no longer propagates to test variants. Declare the Hilt
    // processor explicitly for androidTest/test so their component codegen runs.
    "kspAndroidTest"(libs.hilt.compiler)
    "kspTest"(libs.hilt.compiler)
}
