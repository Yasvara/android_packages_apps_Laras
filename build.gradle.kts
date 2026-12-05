buildscript {
    repositories {
        mavenCentral()
    }
    dependencies {
        classpath("com.github.luben:zstd-jni:1.5.7-2")
    }
}

plugins {
    id("com.android.application") version "9.1.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
