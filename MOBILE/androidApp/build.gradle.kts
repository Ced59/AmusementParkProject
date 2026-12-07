import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}
val release = JsonSlurper().parse(rootProject.file("release-version.json")) as Map<*, *>
val baseline = (release["androidVersionCode"] as Number).toInt()
val devCode = providers.gradleProperty("apfDevVersionCode").orNull?.let {
    require(it.matches(Regex("[1-9][0-9]{0,9}"))) { "Invalid Dev build number" }
    it.toLong().also { n -> require(n in baseline.toLong()..2100000000L) }.toInt()
} ?: baseline

android {
    namespace = "apf.mobile.android"
    compileSdk = 36
    defaultConfig {
        applicationId = "fun.amusementparks"
        minSdk = 24
        targetSdk = 36
        versionName = release["version"] as String
        versionCode = baseline
    }
    buildFeatures { buildConfig = true }
    flavorDimensions += "environment"
    productFlavors {
        create("dev") {
            dimension = "environment"
            applicationId = "fun.amusementparks.dev"
            versionCode = devCode
            buildConfigField("String", "APF_ENVIRONMENT", "\"dev\"")
            manifestPlaceholders["apfAppLabel"] = "APF Dev"
        }
        create("staging") {
            dimension = "environment"
            applicationId = "fun.amusementparks.staging"
            buildConfigField("String", "APF_ENVIRONMENT", "\"staging\"")
            manifestPlaceholders["apfAppLabel"] = "APF Staging"
        }
        create("production") {
            dimension = "environment"
            applicationId = "fun.amusementparks"
            buildConfigField("String", "APF_ENVIRONMENT", "\"production\"")
            manifestPlaceholders["apfAppLabel"] = "Amusement Parks Fun"
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
}
