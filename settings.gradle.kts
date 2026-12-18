pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenLocal()
        google()
        mavenCentral()
        providers.gradleProperty("kobvlc.maven").orNull?.let {
            maven(it) { content { includeGroup("dev.kobbler.vlc") } }
        }
        // libvlc as github.com/Kobbler-Media/kobvlc builds it, from that repo's releases.
        ivy("https://github.com/Kobbler-Media/kobvlc/releases/download") {
            patternLayout {
                artifact("v[revision]/[artifact]-[revision].[ext]")
                ivy("v[revision]/ivy-[revision].xml")
            }
            metadataSources { ivyDescriptor() }
            content { includeModule("dev.kobbler.vlc", "libvlc-all") }
        }
        providers.gradleProperty("kobmpv.maven").orNull?.let {
            maven(it) { content { includeGroup("dev.kobbler.mpv") } }
        }
        // libmpv as github.com/Kobbler-Media/kobmpv builds it, from that repo's releases.
        ivy("https://github.com/Kobbler-Media/kobmpv/releases/download") {
            patternLayout {
                artifact("v[revision]/[artifact]-[revision].[ext]")
                ivy("v[revision]/ivy-[revision].xml")
            }
            metadataSources { ivyDescriptor() }
            content { includeModule("dev.kobbler.mpv", "libmpv-android") }
        }
        ivy("https://github.com/Kobbler-Media/kobmpv/releases/download") {
            patternLayout { artifact("linux-v[revision]/[artifact]-[revision].[ext]") }
            metadataSources { artifact() }
            content { includeModule("dev.kobbler.mpv", "libmpv-linux-x64") }
        }
        ivy("https://github.com/Kobbler-Media/kobmpv/releases/download") {
            patternLayout { artifact("ios-v[revision]/[artifact]-[revision].[ext]") }
            metadataSources { artifact() }
            content { includeModule("dev.kobbler.mpv", "libmpv-ios") }
        }
        ivy("https://github.com/Kobbler-Media/kobvlc/releases/download") {
            patternLayout { artifact("linux-v[revision]/[artifact]-[revision].[ext]") }
            metadataSources { artifact() }
            content { includeModule("dev.kobbler.vlc", "libvlc-linux-x64") }
        }
        ivy("https://github.com/Kobbler-Media/kobvlc/releases/download") {
            patternLayout { artifact("ios-v[revision]/[artifact]-[revision].[ext]") }
            metadataSources { artifact() }
            content { includeModule("dev.kobbler.vlc", "libvlc-ios") }
        }
    }
}

rootProject.name = "kobbler-app"
include(":kobplayer")
include(":kobpalette")
include(":kobfocus")
include(":composeApp")
include(":androidApp")
include(":baselineprofile")
