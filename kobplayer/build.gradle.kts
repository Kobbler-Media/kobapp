plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.android.multiplatform.library)
}

// iOS needs an Apple host (the Xcode toolchain) to build at all. Declaring the targets
// off-Mac makes `gradle build` fail on :compileIosMainKotlinMetadata, so they are simply
// absent unless the host can build them.
val hostIsMac = org.jetbrains.kotlin.konan.target.HostManager.hostIsMac

// iOS links the static xcframeworks kobvlc and kobmpv build, unpacked to build/<lib>-ios.
// -Pkobvlc.ios=<kobvlc>/work/ios/libvlc.xcframework or -Pkobmpv.ios=<kobmpv>/work/ios/libmpv.xcframework
// tries a local build instead of the published one.
val iosLibraries = listOf("libvlc", "libmpv")
fun iosLibraryDir(lib: String) = layout.buildDirectory.dir("$lib-ios")

kotlin {
    targets.all {
        compilations.all {
            compileTaskProvider.configure {
                compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")
            }
        }
    }

    android {
        namespace = "dev.kobbler.kobplayer"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {}
    }

    jvm("desktop")

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        binaries.executable()
    }

    if (hostIsMac) {
        mapOf(iosArm64() to "ios-arm64", iosSimulatorArm64() to "ios-arm64-simulator").forEach { (target, slice) ->
            iosLibraries.forEach { lib ->
                target.compilations.getByName("main").cinterops.create(lib) {
                    val dir = iosLibraryDir(lib).get().dir("$lib.xcframework/$slice")
                    includeDirs(dir.dir("Headers"))
                    extraOpts("-libraryPath", dir.asFile.path)
                }
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.compose.material.icons.extended)
            implementation(libs.coil.compose)
            implementation(libs.lifecycle.runtime.compose)
            implementation(project(":kobfocus"))
            api(libs.kotlinx.coroutines.core)
        }

        getByName("desktopMain") {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.nucleus.window.runtime)
            }
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }

        getByName("desktopTest").dependencies {
            implementation(libs.nucleus.application)
        }

        wasmJsMain.dependencies {
            implementation(npm("hls.js", libs.versions.hlsjs.get()))
        }

        androidMain.dependencies {
            implementation(libs.libvlc.android)
            implementation(libs.libmpv.android)
            implementation(libs.media3.common)
            implementation(libs.media3.session)
        }

        getByName("androidHostTest").dependencies {
            implementation(kotlin("test-junit"))
            implementation(libs.junit)
            implementation(libs.robolectric)
        }
    }
}

// Desktop plays through the libvlc kobvlc builds for Linux. -Pkobvlc.linux=<kobvlc>/work/linux/pkg
// tries a local kobvlc build instead of the published one.
val libvlcLinux = configurations.create("libvlcLinux") { isCanBeConsumed = false }
dependencies { libvlcLinux("${libs.libvlc.linux.get()}@tar.gz") }
val libvlcDir = layout.buildDirectory.dir("libvlc")
val unpackLibvlc = tasks.register<Sync>("unpackLibvlc") {
    onlyIf { org.jetbrains.kotlin.konan.target.HostManager.hostIsLinux }
    val local = providers.gradleProperty("kobvlc.linux")
    from(provider<Any> { local.orNull?.let(::file) ?: tarTree(libvlcLinux.singleFile) })
    into(libvlcDir)
}
// mpv for Linux as kobmpv builds it. -Pkobmpv.linux=<kobmpv>/work/linux/pkg tries a local build.
val libmpvLinux = configurations.create("libmpvLinux") { isCanBeConsumed = false }
dependencies { libmpvLinux("${libs.libmpv.linux.get()}@tar.gz") }
val libmpvDir = layout.buildDirectory.dir("libmpv")
val unpackLibmpv = tasks.register<Sync>("unpackLibmpv") {
    onlyIf { org.jetbrains.kotlin.konan.target.HostManager.hostIsLinux }
    val local = providers.gradleProperty("kobmpv.linux")
    from(provider<Any> { local.orNull?.let(::file) ?: tarTree(libmpvLinux.singleFile) })
    into(libmpvDir)
}
tasks.named<Test>("desktopTest") {
    dependsOn(unpackLibvlc, unpackLibmpv)
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperty("kobplayer.libvlc.dir", libvlcDir.get().dir("lib").asFile.path)
    systemProperty("kobplayer.libmpv.dir", libmpvDir.get().dir("lib").asFile.path)
    // Discs with menus (bodyjar's test-discs) for DesktopDiscMenuTest, which skips without them.
    providers.gradleProperty("kobplayer.menuDiscs").orNull?.let { systemProperty("kobplayer.menuDiscs", it) }
}

// Plays media in a real Nucleus window and measures it (PlaybackProbe.kt). playback-probe.sh
// runs it inside a headless KWin: -Pprobe.wayland names that compositor's socket.
tasks.register<JavaExec>("playbackProbe") {
    dependsOn(unpackLibvlc)
    val test = kotlin.jvm("desktop").compilations.getByName("test")
    classpath(test.output.allOutputs, test.runtimeDependencyFiles)
    mainClass.set("dev.kobbler.kobplayer.PlaybackProbeKt")
    javaLauncher.set(tasks.named<Test>("desktopTest").flatMap { it.javaLauncher })
    jvmArgs("--enable-native-access=ALL-UNNAMED", "-XX:+UseCompactObjectHeaders")
    systemProperty("kobplayer.libvlc.dir", libvlcDir.get().dir("lib").asFile.path)
    providers.gradleProperty("probe.wayland").orNull?.let { socket ->
        environment("WAYLAND_DISPLAY", socket)
        environment.remove("DISPLAY")
    }
    args(providers.gradleProperty("probe.args").getOrElse("").split(' ').filter(String::isNotBlank))
}

if (hostIsMac) {
    // A hung native test is killed with its report unwritten: the log says which one it was.
    tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeTest>().configureEach {
        testLogging {
            events("started", "passed", "failed", "standardOut", "standardError")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
    // Runs in the booted simulator: a standalone process, the default, cannot start an AudioUnit (-10851).
    tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
        standalone = false
        device = "booted"
        // simctl hands the test whatever carries this prefix.
        providers.gradleProperty("kobplayer.menuDiscs").orNull?.let { environment("SIMCTL_CHILD_KOBPLAYER_MENU_DISCS", it) }
    }
    val published = mapOf("libvlc" to (libs.libvlc.ios to "kobvlc.ios"), "libmpv" to (libs.libmpv.ios to "kobmpv.ios"))
    val unpackIosLibraries = iosLibraries.map { lib ->
        val (module, localProperty) = published.getValue(lib)
        val archive = configurations.create("${lib}Ios") { isCanBeConsumed = false }
        dependencies { archive("${module.get()}@tar.gz") }
        tasks.register<Sync>("unpack${lib.replaceFirstChar(Char::uppercase)}Ios") {
            val local = providers.gradleProperty(localProperty).orNull
            if (local != null) from(local) { into("$lib.xcframework") } else from(provider { tarTree(archive.singleFile) })
            into(iosLibraryDir(lib))
        }
    }
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.CInteropProcess>().configureEach { inputs.files(unpackIosLibraries) }
}
