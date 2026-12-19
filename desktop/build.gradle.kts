import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.composeMultiplatform)
}

kotlin {
    jvmToolchain(libs.versions.jvmToolchain.get().toInt())
}

sourceSets {
    // The same asset files the Android app packages; here they ride along as classpath resources.
    main { resources.srcDir(rootProject.file("assets")) }

    // The recorder behind the README's gameplay GIF; see recordGameplay below. Its own source
    // set, so none of it ships in the app, but built on the app's classes and classpath, so it
    // hosts the game exactly as the window does.
    val recorder = create("recorder") {
        compileClasspath += main.get().output
        runtimeClasspath += main.get().output
    }

    // Its tests sit with the app's, which is also what has every build compile it.
    test {
        compileClasspath += recorder.output
        runtimeClasspath += recorder.output
    }
}

configurations["recorderImplementation"].extendsFrom(configurations.implementation.get())
configurations["recorderRuntimeOnly"].extendsFrom(configurations.runtimeOnly.get())

// The classifier of LWJGL's natives for the machine building: each installer is built on the system
// it is for, and carries only that system's.
val lwjglNatives: String = run {
    val os = System.getProperty("os.name").lowercase()
    val arm = System.getProperty("os.arch") in setOf("aarch64", "arm64")
    val system = when {
        os.startsWith("windows") -> "windows"
        os.startsWith("mac") -> "macos"
        else -> "linux"
    }
    if (arm) "natives-$system-arm64" else "natives-$system"
}

dependencies {
    implementation(project(":game"))
    // The menu's view models outlive the window they are shown in, which is made again whenever
    // its mode changes, so the desktop keeps them itself rather than leaving them to the window.
    implementation(libs.jetbrains.lifecycle.viewmodel.compose)
    testImplementation(libs.kotlin.test.junit)
    // Compose for the window. Its ui brings Skia's natives for every desktop system, and the
    // installers keep only their own system's.
    implementation(libs.jetbrains.compose.runtime)
    implementation(libs.jetbrains.compose.ui)
    implementation(libs.jetbrains.compose.foundation)
    implementation(libs.kotlinx.coroutines.core)
    // Provides Dispatchers.Main on the JVM, backed by the Swing event queue.
    implementation(libs.kotlinx.coroutines.swing)
    // Reads game controllers, which the JDK and Compose have no way to, through SDL 3, with the
    // natives for the machine building it; see lwjglNatives.
    implementation(libs.lwjgl)
    implementation(libs.lwjgl.sdl)
    runtimeOnly(variantOf(libs.lwjgl) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.sdl) { classifier(lwjglNatives) })
}

// Flies every stage on an autopilot, headless and faster than real time, and writes one reel of
// them to docs/gameplay.gif. Arguments pass through:
// --args="--stages=2 --out=build/cave.gif --frames=build/frames".
tasks.register<JavaExec>("recordGameplay") {
    group = "documentation"
    description = "Records the README's gameplay GIF by flying each stage on an autopilot."
    classpath = sourceSets["recorder"].runtimeClasspath
    mainClass = "at.smiech.cyanbat.desktop.recorder.RecordGameplayKt"
    workingDir = rootDir
    jvmArgs("-Djava.awt.headless=true", "--enable-native-access=ALL-UNNAMED")
    maxHeapSize = "2g"
}

// Renders the endless stage's card for the stage select from the game's own scenery code, since
// that stage's art is made as it runs; see EndlessPreview.kt.
tasks.register<JavaExec>("renderEndlessPreview") {
    group = "documentation"
    description = "Renders the endless stage's preview card from its generated scenery."
    classpath = sourceSets["recorder"].runtimeClasspath
    mainClass = "at.smiech.cyanbat.desktop.recorder.EndlessPreviewKt"
    workingDir = rootDir
    jvmArgs("-Djava.awt.headless=true", "--enable-native-access=ALL-UNNAMED")
}

compose.desktop {
    application {
        // Skia loads its native library through System.load, which the JDK warns about otherwise.
        jvmArgs += "--enable-native-access=ALL-UNNAMED"
        // Lets the sound code have the JDK list the audio devices again once they have changed,
        // which on Windows it otherwise does only when their number does; see SoundDevices.
        jvmArgs += "--add-opens=java.desktop/com.sun.media.sound=ALL-UNNAMED"
        mainClass = "at.smiech.cyanbat.desktop.MainKt"
        // Left alone, the run task and the installers take the JDK Gradle itself runs on, not the
        // toolchain the classes are compiled for: a daemon on an older JDK cannot load them, and
        // the installers would bundle a runtime that cannot either.
        javaHome = javaToolchains.launcherFor(java.toolchain).get()
            .metadata.installationPath.asFile.absolutePath
        nativeDistributions {
            // The installers bundle a runtime cut down to the modules the app needs, and the cut
            // leaves out sun.misc.Unsafe. The game asks LWJGL for its other way to native memory
            // (see DesktopGamepads), but kept, it is there should LWJGL fall back on it.
            modules("jdk.unsupported")
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "CyanBat"
            // jpackage insists on major.minor.patch; see the root build.gradle.kts.
            packageVersion = rootProject.extra["cyanbatPackageVersion"] as String
            // Each installer takes the icon in its own platform's format, all three generated by
            // tools/generate_icons.py; without them the plugin packages its default, the Kotlin logo.
            // On macOS the run task hands the .icns to the Dock too. The window sets its own; see
            // WindowIcon.
            macOS { iconFile.set(project.file("icons/cyanbat.icns")) }
            windows { iconFile.set(project.file("icons/cyanbat.ico")) }
            linux { iconFile.set(project.file("icons/cyanbat.png")) }
        }
    }
}
