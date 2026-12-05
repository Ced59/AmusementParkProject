import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val release = JsonSlurper().parse(rootProject.file("../../release-version.json")) as Map<*, *>

android {
    namespace = "com.amusementparks.spike"
    compileSdk = 36
    defaultConfig {
        applicationId = "fun.amusementparks.dev"
        minSdk = 24
        targetSdk = 36
        versionName = release["version"] as String
        versionCode = (release["androidVersionCode"] as Number).toInt()
    }
    buildTypes {
        // The ephemeral CI debug certificate must never compete with the signed Dev channel.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["apfAppLabel"] = "APF Dev (debug)"
        }
        release {
            isMinifyEnabled = false
            // No signingConfig here: the protected signer signs the unsigned APK.
            manifestPlaceholders["apfAppLabel"] = "APF Dev"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":shared"))
    implementation("androidx.activity:activity-compose:1.10.1")
}
