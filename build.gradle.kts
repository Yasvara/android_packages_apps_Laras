import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.3.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.0"
}

// Resolve Yasvara App SDK:
// 1. Explicit -Pyasvara.sdk.dir=<path>
// 2. Local workspace export (../../../work/yasvara-app-sdk/stage) unless -Pyasvara.sdk.standalone=true
// 3. Auto-download release archive from GitHub Releases (cached in .yasvara-sdk/<tag>)
val sdkStandalone = providers.gradleProperty("yasvara.sdk.standalone").orNull?.toBoolean() == true
val sdkTag = providers.gradleProperty("yasvaraSdkTag").getOrElse("sdk-17.0")
val sdkRepo = providers.gradleProperty("yasvaraSdkRepo").getOrElse("Yasvara/android_vendor_yasvara")
val explicitSdkDir = providers.gradleProperty("yasvara.sdk.dir").orNull?.let { file(it) }
val localStageDir = rootDir.resolve("../../../work/yasvara-app-sdk/stage")
val cachedSdkDir = rootDir.resolve(".yasvara-sdk/$sdkTag")

val sdkDir: File = when {
    explicitSdkDir != null -> explicitSdkDir
    !sdkStandalone && localStageDir.resolve("manifest.json").isFile -> localStageDir
    else -> {
        if (!cachedSdkDir.resolve("manifest.json").isFile) {
            cachedSdkDir.mkdirs()
            val archive = cachedSdkDir.resolve("yasvara-app-sdk.tar.zst")
            val url = "https://github.com/$sdkRepo/releases/download/$sdkTag/yasvara-app-sdk.tar.zst"
            logger.lifecycle("Downloading Yasvara App SDK ($sdkTag) from $url ...")
            val dl = ProcessBuilder("curl", "-fSL", "--retry", "3", "-o", archive.absolutePath, url)
                .inheritIO().start().waitFor()
            check(dl == 0) { "Failed to download Yasvara App SDK from $url (exit $dl)" }
            val ex = ProcessBuilder("tar", "--zstd", "-xf", archive.absolutePath, "-C", cachedSdkDir.absolutePath)
                .inheritIO().start().waitFor()
            check(ex == 0) { "Failed to extract ${archive.absolutePath} (exit $ex)" }
            archive.delete()
        }
        cachedSdkDir
    }
}

val frameworkStubJar = sdkDir.resolve("stubs/framework.jar")
check(frameworkStubJar.isFile) { "Missing ${frameworkStubJar.absolutePath} in Yasvara App SDK" }

val larasSdkJars = listOf(
    "libs/SystemUIPluginLib.jar",
    "libs/SystemUIPluginLib-java.jar",
    "libs/PlatformAnimationLib.jar",
    "libs/PlatformAnimationLib-java.jar",
    "libs/SystemUILogLib.jar",
    "libs/SystemUILogLib-java.jar",
    "libs/SystemUIClocks-CommonLib-java.jar",
    "libs/com_android_systemui_flags_lib.jar",
    "libs/monet.jar",
    "libs/libmonet.jar",
    "libs/YasvaraMonet.jar",
    "libs/yasvara.pasang-java.jar",
    "libs/yasvara.pantau-java.jar",
    "libs/yasvara-kait-ipc.jar",
).map { sdkDir.resolve(it) }.filter { it.isFile }

val larasSdkAars = listOf(
    "aars/SystemUIClocks-YasvaraLib.aar",
    "aars/SystemUIClocks-CommonLib.aar",
).map { sdkDir.resolve(it) }.filter { it.isFile }

android {
    namespace = "org.yasvara.laras"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.yasvara.laras"
        minSdk = 36
        targetSdk = 36
        versionCode = 1
        versionName = "17.0"
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        create("platform") {
            storeFile = file("platform.jks")
            storePassword = "android"
            keyAlias = "platform"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("platform")
        }
        getByName("release") {
            signingConfig = signingConfigs.getByName("platform")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard.flags",
            )
        }
    }

    sourceSets {
        named("main") {
            manifest.srcFile("AndroidManifest.xml")
            java.setSrcDirs(listOf("src", sdkDir.resolve("java")))
            aidl.setSrcDirs(listOf(sdkDir.resolve("aidl")))
            res.setSrcDirs(listOf("res"))
            assets.setSrcDirs(listOf("assets"))
            jniLibs.setSrcDirs(listOf(sdkDir.resolve("jni")))
        }
    }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }

    androidResources {
        noCompress += listOf("tflite", "bin")
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xjvm-default=all")
    }
}

dependencies {
    compileOnly(files(frameworkStubJar))
    implementation(files(larasSdkJars))
    implementation(files(larasSdkAars))

    implementation("androidx.activity:activity-compose:1.12.2")
    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.5.0-alpha16")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.graphics:graphics-shapes:1.1.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.navigation3:navigation3-runtime:1.0.0")
    implementation("androidx.navigation3:navigation3-ui:1.0.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // Depth Studio & Samar map runtimes (identical Maven artifacts to vendor/yasvara/prebuilts)
    implementation("com.google.ai.edge.litert:litert:1.4.2")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.21.0")
    implementation("org.maplibre.gl:android-sdk:13.7.1")
}

// framework.jar must precede android.jar so hidden platform & Yasvara APIs resolve.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    doFirst {
        val prev = libraries.from.toList()
        libraries.setFrom(frameworkStubJar, prev)
    }
}

tasks.withType<JavaCompile>().configureEach {
    doFirst {
        classpath = files(frameworkStubJar) + classpath
    }
}
