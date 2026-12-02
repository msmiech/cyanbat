import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.composeMultiplatform)
}

kotlin {
    jvmToolchain(libs.versions.jvmToolchain.get().toInt())

    jvm()

    android {
        namespace = "at.smiech.cyanbat.game"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
    }

    // iOS targets, for the iPhone and iPad app in :ios; see the engine's build file.
    iosArm64()
    iosSimulatorArm64()

    // The browser, for the web app in :web, without its tests, for the reason the engine's build
    // file gives.
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            testTask { enabled = false }
        }
    }

    sourceSets {
        commonMain {
            dependencies {
                // api, not implementation: consumers build a CyanBatEnvironment out of engine
                // types (Pixmap, Haptics) and so need them on their own compile classpath.
                api(project(":engine"))
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.jetbrains.compose.runtime)
                implementation(libs.jetbrains.compose.foundation)
                implementation(libs.jetbrains.compose.material3)
                implementation(libs.jetbrains.compose.components.resources)
                implementation(libs.jetbrains.lifecycle.viewmodel.compose)
            }
        }
        commonTest {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
        wasmJsMain {
            dependencies {
                // The page's navigator, typed, for whether the browser has a touch screen.
                implementation(libs.kotlinx.browser)
            }
        }
        androidMain {
            dependencies {
                // WindowCompat, for the menu's status and navigation bar icons.
                implementation(libs.androidx.core.ktx)
            }
        }
        jvmTest {
            dependencies {
                // The menu's own tests work it as a player would, through Compose's test harness,
                // which draws with Skia's native library for the machine the tests run on.
                implementation(libs.jetbrains.compose.ui.test.junit4)
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

// Generated resource accessors (Res.string.*, Res.drawable.*) for the shared UI.
compose.resources {
    publicResClass = true
    packageOfResClass = "at.smiech.cyanbat.resources"
}
