import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
    alias(libs.plugins.ktlint)
}

version = "1.0.0"

dependencies {
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.resources)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.coroutines.swing)
    implementation(libs.filekit.dialogs)
    implementation(libs.jna.platform)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.compose.ui.test)
}

kotlin {
    jvmToolchain(
        libs.versions.jdk
            .get()
            .toInt(),
    )
}

tasks.test {
    useJUnitPlatform()
    // Optional run with the real MakeMKV: ./gradlew test -PtestDisc=<folder with BDMV>
    providers.gradleProperty("testDisc").orNull?.let { systemProperty("testDisc", it) }
    testLogging {
        events("passed", "failed", "skipped")
        showStandardStreams = true
        exceptionFormat =
            org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

ktlint {
    version = libs.versions.ktlint.cli
    filter { exclude { "generated" in it.file.path } }
}

compose.resources { packageOfResClass = "ripper.resources" }

compose.desktop.application {
    mainClass = "ripper.MainKt"
    nativeDistributions {
        targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
        packageName = "Folgen-Ripper"
        packageVersion = version.toString()
        modules("jdk.unsupported", "jdk.security.auth")
    }
}
