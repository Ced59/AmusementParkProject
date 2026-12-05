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
        applicationId = "com.amusementparks.spike"
        minSdk = 24
        targetSdk = 36
        versionName = release["version"] as String
        versionCode = (release["androidVersionCode"] as Number).toInt()
    }
    buildTypes {
        release { isMinifyEnabled = false }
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
