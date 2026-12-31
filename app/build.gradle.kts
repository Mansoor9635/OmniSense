import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

val signingPropsFile = rootProject.file("signing.properties")
val signingProps = Properties().apply {
    if (signingPropsFile.exists()) {
        signingPropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.omnisense.app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.omnisense.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*"
            )
        }
    }

    val isBuildingBundle = gradle.startParameter.taskNames.any { it.contains("bundle", ignoreCase = true) }
    splits {
        abi {
            isEnable = !isBuildingBundle
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = !isBuildingBundle
        }
    }

    signingConfigs {
        if (signingPropsFile.exists()) {
            create("release") {
                val sf = signingProps.getProperty("storeFile")?.trim().orEmpty()
                if (sf.isNotEmpty()) {
                    storeFile = file(sf)
                    storePassword = signingProps.getProperty("storePassword")?.trim()
                    keyAlias = signingProps.getProperty("keyAlias")?.trim()
                    keyPassword = signingProps.getProperty("keyPassword")?.trim()
                }
            }
        }
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("connected") {
            dimension = "distribution"
            isDefault = true
            buildConfigField("boolean", "MODEL_DOWNLOADS_ENABLED", "true")
        }
        create("offline") {
            dimension = "distribution"
            buildConfigField("boolean", "MODEL_DOWNLOADS_ENABLED", "false")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// Privacy invariant: fail the build if INTERNET permission or telemetry initializers ever enter offline manifests.
fun assertOfflineManifest(target: File) {
    val text = target.readText().replace(Regex("<!--[\\s\\S]*?-->"), "")
    if (text.contains("android.permission.INTERNET")) {
        error("PRIVACY VIOLATION: android.permission.INTERNET found in offline merged manifest: ${target.absolutePath}")
    }
    if (text.contains("TransportBackendDiscovery")) {
        error("PRIVACY VIOLATION: DataTransport telemetry backend found in offline merged manifest: ${target.absolutePath}")
    }
    if (text.contains("ai.onnxruntime.TelemetryInitializer")) {
        error("PRIVACY VIOLATION: ONNX Runtime TelemetryInitializer found in offline merged manifest: ${target.absolutePath}")
    }
}

tasks.register("verifyOfflineManifestNoInternet") {
    group = "verification"
    description = "Asserts merged offlineDebug manifest has zero INTERNET permission and zero telemetry initializers"
    dependsOn("processOfflineDebugMainManifest")
    doLast {
        val candidates = listOf(
            file("build/intermediates/merged_manifest/offlineDebug/processOfflineDebugMainManifest/AndroidManifest.xml"),
            file("build/intermediates/merged_manifests/offlineDebug/processOfflineDebugManifest/AndroidManifest.xml"),
            file("build/intermediates/merged_manifests/offlineDebug/processUniversalOfflineDebugManifest/AndroidManifest.xml"),
        )
        val target = candidates.firstOrNull { it.exists() }
            ?: error("Merged offlineDebug manifest not found under build/intermediates")
        assertOfflineManifest(target)
        logger.lifecycle("Verified offlineDebug privacy invariant: zero INTERNET, DataTransport, TelemetryInitializer in ${target.name}")
    }
}

tasks.register("verifyOfflineReleaseManifestNoInternet") {
    group = "verification"
    description = "Asserts merged offlineRelease manifest has zero INTERNET permission and zero telemetry initializers"
    dependsOn("processOfflineReleaseMainManifest")
    doLast {
        val candidates = listOf(
            file("build/intermediates/merged_manifest/offlineRelease/processOfflineReleaseMainManifest/AndroidManifest.xml"),
            file("build/intermediates/merged_manifests/offlineRelease/processOfflineReleaseManifest/AndroidManifest.xml"),
            file("build/intermediates/merged_manifests/offlineRelease/processUniversalOfflineReleaseManifest/AndroidManifest.xml"),
        )
        val target = candidates.firstOrNull { it.exists() }
            ?: error("Merged offlineRelease manifest not found under build/intermediates")
        assertOfflineManifest(target)
        logger.lifecycle("Verified offlineRelease privacy invariant: zero INTERNET, DataTransport, TelemetryInitializer in ${target.name}")
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:parser"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:permissions"))
    implementation(project(":core:media"))
    implementation(project(":core:ml"))
    implementation(project(":core:index"))
    implementation(project(":data:database"))
    implementation(project(":data:repository"))
    implementation(project(":data:workers"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:search"))
    implementation(project(":feature:create"))
    implementation(project(":feature:visualsearch"))
    implementation(project(":feature:peek"))
    implementation(project(":feature:explore"))
    implementation(project(":feature:collections"))
    implementation(project(":feature:privacy"))
    implementation(project(":feature:indexing"))
    implementation(project(":feature:saved"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.material3.adaptive.layout)
    implementation(libs.androidx.compose.material3.adaptive.navigation)
    implementation(libs.androidx.window)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.androidx.hilt.compiler)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.junit4)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
