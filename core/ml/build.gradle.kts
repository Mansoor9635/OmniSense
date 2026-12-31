plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

android {
    namespace = "com.omnisense.core.ml"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 26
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

dependencies {
    api(project(":core:domain"))
    api(project(":core:common"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.barcode.scanning)
    // Forced to ensure 16 KB page-size compliant libimage_processing_util_jni.so
    implementation(libs.androidx.camera.core)
    // Phase 3 offline inference runtime (MIT license)
    implementation(libs.onnxruntime.android)
    // On-device text-to-image runtime (Apache 2.0).
    // tasks-vision-image-generator invokes Any$Builder.build()->Any, which exists in
    // protobuf-java:4.26.1 (also includes GeneratedMessageLite) rather than protobuf-javalite.
    implementation(libs.mediapipe.image.generator) {
        exclude(group = "com.google.protobuf", module = "protobuf-javalite")
    }
    implementation(libs.protobuf.java)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit4)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
}
