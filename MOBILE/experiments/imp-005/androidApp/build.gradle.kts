import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val release = JsonSlurper().parse(rootProject.file("../../release-version.json")) as Map<*, *>
val baselineCode = (release["androidVersionCode"] as Number).toInt()
val devCode = providers.gradleProperty("apfDevVersionCode").orNull?.let {
    require(it.matches(Regex("[1-9][0-9]{0,9}"))) { "Invalid Dev build number" }
    it.toLong().also { code -> require(code in baselineCode.toLong()..2100000000L) }.toInt()
} ?: baselineCode

android {
    namespace = "com.amusementparks.spike"
    compileSdk = 36
    defaultConfig {
        applicationId = "fun.amusementparks.dev"
        minSdk = 24
        targetSdk = 36
        versionName = release["version"] as String
        versionCode = devCode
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
