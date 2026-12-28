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
    // No iosX64 target: androidx.sqlite 2.7+ publishes no iosX64 artifact, so
    // the KMP partially-resolved dependencies checker fails every iOS build
    // (IMP-027). Intel Macs are no longer supported as iOS build/simulation
    // hosts; Apple Silicon simulator and arm64 devices remain.
    iosArm64()
    iosSimulatorArm64()
    targets.withType<org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget>().configureEach {
        binaries.all { linkerOpts("-lsqlite3") }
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
            implementation(compose.components.resources)
            implementation(libs.ktor.client.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            // IMP-037 online park photo (arbitration A-V1-3, proposed in the
            // PR for owner confirmation): Coil 3 is the KMP/Compose image
            // loader; its Ktor 3 network backend reuses the existing client
            // stack instead of adding a second HTTP engine.
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            // IMP-023 offline marker map: MapLibre Native qualified by the
            // IMP-005 spike; local style only, no tiles or network.
            implementation(libs.maplibre.android)
            implementation(libs.androidx.lifecycle.runtime.compose)
            // IMP-024: runtime permission launcher for foreground GPS.
            implementation(libs.androidx.activity.compose)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.androidx.sqlite.framework)
        }
        iosTest.dependencies { implementation("org.jetbrains.compose.ui:ui-test:1.10.3") }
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
tasks.matching { it.name == "testDebugUnitTest" || it.name == "iosSimulatorArm64Test" }.configureEach {
    dependsOn(verifyArchitecture)
}

compose.resources {
    packageOfResClass = "apf.mobile.resources"
}

// Verify the exact Dev asset, without copying a fixture into production resources.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    systemProperty("apf.local.recipe.fixture", rootProject.file("androidApp/src/dev/assets/imp017-catalog-fixture.json").absolutePath)
    systemProperty("apf.install.recipe.fixture", rootProject.file("androidApp/src/dev/assets/imp019-install-fixtures.json").absolutePath)
}
