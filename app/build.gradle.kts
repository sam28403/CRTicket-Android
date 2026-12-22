plugins {
    alias(libs.plugins.android.application)
    id("org.jetbrains.kotlin.plugin.compose")
}

apply(from = rootProject.file("gradle/versioning.gradle.kts"))
val gitVersionCode = extra["androidVersionCode"] as Int
val gitVersionName = extra["androidVersionName"] as String
val fullDeviceTests = providers.gradleProperty("crticket.fullDeviceTests")
    .map(String::toBoolean).getOrElse(false)
val stationDataVersion = Regex("Station Version (\\d+)")
    .find(rootProject.file("web/src/views/MainView.vue").readText())
    ?.groupValues?.get(1) ?: error("Missing bundled station data version")

android {
    namespace = "cc.samlab.ticket"
    testBuildType = providers.gradleProperty("crticket.testBuildType").getOrElse("debug")
    compileSdk {
        version = beta(38) {
            minorApiLevel = 0
            betaVersion = 2
        }
    }
    buildToolsVersion = "38.0.0-rc2"
    defaultConfig {
        applicationId = "cc.samlab.ticket"
        minSdk = 26
        targetSdk = 38
        versionCode = gitVersionCode
        versionName = gitVersionName
        buildConfigField("String", "STATION_DATA_VERSION", "\"$stationDataVersion\"")
        buildConfigField("boolean", "UPDATE_ENABLED", "true")
        buildConfigField("boolean", "CI_BUILD", "false")
        manifestPlaceholders["applicationLabel"] = "@string/home_title"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    sourceSets.getByName("main").assets.directories.add(layout.buildDirectory.dir("welcome-assets").get().asFile.path)
    sourceSets.getByName("main").assets.directories.add(
        layout.buildDirectory.dir("generated/railway-line-assets").get().asFile.path,
    )
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    buildTypes {
        create("ci") {
            initWith(getByName("debug"))
            isMinifyEnabled = false
            applicationIdSuffix = ".ci"
            versionNameSuffix = "-ci"
            matchingFallbacks += "debug"
            buildConfigField("boolean", "UPDATE_ENABLED", "false")
            buildConfigField("boolean", "CI_BUILD", "true")
            manifestPlaceholders["applicationLabel"] = "CRTicket CI"
        }
        getByName("release") {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        create("ciOffline") {
            initWith(getByName("ci"))
            matchingFallbacks.clear()
            matchingFallbacks += listOf("ci", "debug")
        }
        create("releaseOffline") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
        }
        create("benchmark") {
            initWith(getByName("release"))
            if (fullDeviceTests) proguardFiles("proguard-benchmark-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            matchingFallbacks += "release"
            testProguardFiles("proguard-test-rules.pro")
        }
    }
    sourceSets.getByName("ci") {
        kotlin.directories.add(file("src/debug/java").path)
        manifest.srcFile("src/debug/AndroidManifest.xml")
    }
    sourceSets.getByName("ci") {
        res.srcDir(layout.buildDirectory.dir("generated/ci-branding/res").get().asFile.path)
        assets.srcDir(layout.buildDirectory.dir("generated/ci-branding/assets").get().asFile.path)
    }
    sourceSets.getByName("ciOffline") {
        res.directories.add(file("src/ci/res").path)
        kotlin.directories.add(file("src/debug/java").path)
        manifest.srcFile("src/debug/AndroidManifest.xml")
        res.directories.add(layout.buildDirectory.dir("generated/ci-branding/res").get().asFile.path)
        assets.directories.add(layout.buildDirectory.dir("generated/ci-branding/assets").get().asFile.path)
    }
    sourceSets.getByName("ciOffline").kotlin.directories.add(file("src/ci/java").path)
    sourceSets.getByName("ciOffline").assets.directories.add(file("src/ci/assets").path)
    listOf("ci", "ciOffline").forEach { variant ->
        sourceSets.getByName(variant).assets.directories.add(
            layout.buildDirectory.dir("generated/web-ci").get().asFile.path,
        )
    }
    listOf("debug", "release", "releaseOffline", "benchmark").forEach { variant ->
        sourceSets.getByName(variant).kotlin.directories.add(file("src/nonCi/java").path)
        sourceSets.getByName(variant).assets.directories.add(
            layout.buildDirectory.dir("generated/web-public").get().asFile.path,
        )
    }
    sourceSets.getByName("androidTest").kotlin.directories.apply {
        if (testBuildType.startsWith("ci")) add(file("src/androidTestCi/java").path)
        if (testBuildType == "debug" || testBuildType.startsWith("ci")) {
            add(file("src/androidTestDebug/java").path)
        }
    }
    sourceSets.getByName("testCiOffline").kotlin.directories.add(file("src/testCi/java").path)
    listOf("ciOffline", "releaseOffline").forEach { variant ->
        sourceSets.getByName(variant).assets.directories.add(
            layout.buildDirectory.dir("generated/offline-assets").get().asFile.path,
        )
    }
}

apply(from = rootProject.file("gradle/web-assets.gradle.kts"))
apply(from = rootProject.file("gradle/ci-branding.gradle.kts"))
apply(from = rootProject.file("gradle/offline-assets.gradle.kts"))
apply(from = rootProject.file("gradle/railway-line-assets.gradle.kts"))

dependencies {
    implementation(libs.konfetti.compose)
    implementation(libs.markwon.core)
    implementation(libs.markwon.tables)
    implementation(libs.markwon.strikethrough)
    constraints {
        implementation(libs.androidx.navigationevent.core) {
            because("1.2.0 ignores late predictive back events after a navigation input is detached")
        }
        implementation(libs.androidx.navigationevent.compose)
        implementation(libs.androidx.fragment) {
            because("Play services brings Fragment 1.1.0; Activity Result requires 1.3.0 or newer")
        }
    }
    implementation(libs.kotlin.stdlib)
    implementation(libs.okhttp)
    implementation(libs.play.services.location)
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.window)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.android.fastscroll)
    implementation(libs.androidx.appcompat)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test)
    androidTestImplementation(libs.androidx.window.testing)
}

val packageChangelogs = tasks.register<Sync>("packageChangelogs") {
    from(rootProject.file("Announcement.md"))
    from(rootProject.file("changelogs")) {
        include("*.md")
        exclude("README.md")
        into("changelogs")
    }
    into(layout.buildDirectory.dir("welcome-assets"))
}
tasks.named("preBuild") { dependsOn(packageChangelogs) }
