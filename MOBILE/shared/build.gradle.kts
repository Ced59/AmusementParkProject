import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
kotlin {
    androidTarget { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
    iosX64()
    iosArm64()
    iosSimulatorArm64()
    targets.withType<org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget>().configureEach {
        binaries.framework {
            baseName = "ApfShared"
            isStatic = true
        }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(libs.ktor.client.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
        }
        androidMain.dependencies { implementation(libs.ktor.client.okhttp) }
        iosMain.dependencies { implementation(libs.ktor.client.darwin) }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
android {
    namespace = "apf.mobile.shared"
    compileSdk = 36
    defaultConfig { minSdk = 24 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
val verifyArchitecture by tasks.registering {
    val common = fileTree("src/commonMain/kotlin") { include("**/*.kt") }
    inputs.files(common)
    doLast {
        common.forEach { f ->
            val relative = f.relativeTo(file("src/commonMain/kotlin")).invariantSeparatorsPath
            f.readLines().map(String::trim).filter { it.startsWith("import ") }.forEach { line ->
                val name = line.removePrefix("import ")
                check(listOf("android.", "platform.", "java.", "javax.").none { name.startsWith(it) }) { "OS import in " + relative }
                if (relative.contains("/domain/")) {
                    check(listOf("apf.mobile.application.", "apf.mobile.infrastructure.", "apf.mobile.presentation.", "io.ktor.", "androidx.compose.").none { name.startsWith(it) }) { "Domain dependency in " + relative }
                }
                if (relative.contains("/application/")) {
                    check(listOf("apf.mobile.infrastructure.", "apf.mobile.presentation.", "io.ktor.", "androidx.compose.").none { name.startsWith(it) }) { "Application dependency in " + relative }
                }
            }
        }
    }
}
tasks.matching { it.name == "testDebugUnitTest" || it.name == "iosSimulatorArm64Test" || it.name == "iosX64Test" }.configureEach {
    dependsOn(verifyArchitecture)
}

// Metadata-only .NET export runs on the existing Linux Android CI job; never on APK assembly/signing.
val verifyPublicOpenApi by tasks.registering(Exec::class) {
    group = "verification"
    description = "Export and compare the public catalogue HTTP contract without MongoDB."
    workingDir(rootProject.projectDir)
    commandLine("python3", rootProject.file("tools/export_catalog_contract.py").absolutePath)
}
if (System.getenv("GITHUB_ACTIONS") == "true" &&
    System.getenv("GITHUB_WORKFLOW") == "Production CI/CD" &&
    System.getProperty("os.name").startsWith("Linux")) {
    tasks.matching { it.name == "testDebugUnitTest" }.configureEach {
        dependsOn(verifyPublicOpenApi)
    }
}
