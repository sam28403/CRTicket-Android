buildscript {
    repositories { google(); mavenCentral() }
    dependencies {
        // Keep both plugins aligned with kotlinRuntime in gradle/libs.versions.toml.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
        classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.5.0")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
}
