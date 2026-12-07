import com.github.luben.zstd.ZstdInputStream
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.BufferedInputStream
import java.io.FileInputStream
import java.io.FileOutputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Resolve Yasvara App SDK:
// 1. Explicit -Pyasvara.sdk.dir=<path>
// 2. Local workspace export (../../../work/yasvara-app-sdk/stage) unless -Pyasvara.sdk.standalone=true
// 3. Auto-download release archive from GitHub Releases (cached in .yasvara-sdk/<tag>)
val sdkStandalone = providers.gradleProperty("yasvara.sdk.standalone").orNull?.toBoolean() == true
val sdkTag = providers.gradleProperty("yasvaraSdkTag").getOrElse("sdk-17.0")
val sdkRepo = providers.gradleProperty("yasvaraSdkRepo").getOrElse("Yasvara/android_vendor_yasvara")
val explicitSdkDir = providers.gradleProperty("yasvara.sdk.dir").orNull?.let { rootProject.file(it) }
val localStageDir = rootDir.resolve("../../../work/yasvara-app-sdk/stage")
val cachedSdkDir = rootDir.resolve(".yasvara-sdk/$sdkTag")

val sdkDir: File = when {
    explicitSdkDir != null -> explicitSdkDir
    !sdkStandalone && localStageDir.resolve("manifest.json").isFile -> localStageDir
    else -> {
        if (!cachedSdkDir.resolve("manifest.json").isFile) {
            cachedSdkDir.mkdirs()
            val archive = cachedSdkDir.resolve("yasvara-app-sdk.tar.zst")
            val tarFile = cachedSdkDir.resolve("yasvara-app-sdk.tar")
            val url = "https://github.com/$sdkRepo/releases/download/$sdkTag/yasvara-app-sdk.tar.zst"
            logger.lifecycle("Downloading Yasvara App SDK ($sdkTag) from $url ...")
            val dl = ProcessBuilder("curl", "-fSL", "--retry", "3", "-o", archive.absolutePath, url)
                .inheritIO().start().waitFor()
            check(dl == 0) { "Failed to download Yasvara App SDK from $url (exit $dl)" }

            logger.lifecycle("Decompressing ${archive.name} with zstd-jni ...")
            ZstdInputStream(BufferedInputStream(FileInputStream(archive))).use { zin ->
                FileOutputStream(tarFile).use { out ->
                    zin.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            val ex = ProcessBuilder("tar", "-xf", tarFile.absolutePath, "-C", cachedSdkDir.absolutePath)
                .inheritIO().start().waitFor()
            check(ex == 0) { "Failed to extract ${tarFile.absolutePath} (exit $ex)" }
            archive.delete()
            tarFile.delete()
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
        minSdk = 31
        targetSdk = 36
        versionCode = 2
        versionName = "17.0"
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("platform") {
            storeFile = rootProject.file("platform.jks")
            storePassword = "android"
            keyAlias = "platform"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        getByName("release") {
            signingConfig = signingConfigs.getByName("platform")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                rootProject.file("proguard.flags"),
            )
        }
    }

    sourceSets {
        named("main") {
            manifest.srcFile(rootProject.file("AndroidManifest.xml"))
            java.setSrcDirs(listOf(rootProject.file("src"), sdkDir.resolve("java")))
            kotlin.setSrcDirs(listOf(rootProject.file("src"), sdkDir.resolve("java")))
            aidl.setSrcDirs(listOf(sdkDir.resolve("aidl")))
            res.setSrcDirs(listOf(rootProject.file("res")))
            assets.setSrcDirs(listOf(rootProject.file("assets")))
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

dependencies {
    compileOnly(files(frameworkStubJar))
    implementation(files(larasSdkJars))
    implementation(files(larasSdkAars))

    implementation("androidx.activity:activity-compose:1.12.2")
    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.5.0-alpha16")
    implementation("androidx.compose.material:material-icons-core")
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
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-jvm-default=no-compatibility")
    }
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
