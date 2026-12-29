# Kobapp engineering conventions

KMP/CMP native client for Kobbler (self-hosted media library). Targets Android, Android TV,
iOS, Desktop and Web. A single `composeApp` module holds the app; `kobplayer`, `kobpalette`
and `kobfocus` are standalone support libraries.

Machine-specific notes — your build box, your device list, your deployment steps — belong in
`CLAUDE.local.md` / `AGENTS.local.md`, which are gitignored. Do not add them here.

## Style

- Modern, concise, idiomatic KMP/CMP. No over-engineering.
- **Zero comments by default.** Names and types are the documentation. Comment only
  non-obvious *why*: a constraint, a workaround, an invariant, or a coupling that is not
  visible from the code in front of you.
- No backwards-compatibility shims and no commented-out code. Delete what you replace.
- Keep files small and single-purpose. Check for an existing component or helper before
  adding a new one; consolidate duplicated logic rather than forking it.
- Always use latest stable dependency versions — check the current release, not memory.
  Versions live in `gradle/libs.versions.toml`, and pins carrying a comment are deliberate.

## Testing

Behaviour changes are test-first: write the failing test, watch it fail for the right reason,
fix, watch it pass. Prefer integration-level tests, and cover every entry point into the
logic being changed, not just the one that surfaced the bug.

- `composeApp/src/commonTest` — logic that runs on every target.
- `composeApp/src/desktopTest` — Compose UI tests via `runComposeUiTest`, plus anything that
  needs a real HTTP server (`StubServer`).

```bash
./gradlew :composeApp:allTests
./gradlew :composeApp:desktopTest --tests "dev.kobbler.app.ui.reader.*"
```

## Build

```bash
./gradlew :composeApp:hotRunDesktop      # Desktop (hot reload — code edits land without restart)
./gradlew :composeApp:run                # Desktop (cold run; only if hot reload misbehaves)
./gradlew :composeApp:wasmJsBrowserRun   # Web
./gradlew :androidApp:installDebug       # Android
```

`hotRunDesktop` launches a GUI window and will not exit on its own — run it in the background
and do not poll it. Resource changes and data-class signature changes need a restart.

**Desktop packaging:** `nativeDistributions` in `composeApp/build.gradle.kts`; user-facing
install via `./install-desktop.sh`, which builds and installs the native image below. The Linux
tarball on a GitHub release (`:composeApp:packageLinuxTarball`) and the `packageGraalvm*` installers
hold the same image; `packageDeb` and its siblings would bundle a JVM.

**Nucleus:** desktop windows come from [Nucleus](https://nucleusframework.dev) (`nucleus { application { … } }`
in `composeApp/build.gradle.kts`, `nucleusApplication` in `main.kt`): Tao windows, native Wayland
surfaces, no AWT window. Its Linux input has two bugs worked around app-side: Shift+wheel is not
turned horizontal (`RailPager`), and each touchpad step comes with a reversed one-notch echo
(`ScrollEcho`, at the window root). `main()` sets `nucleus.tao.trackpadPanEvents=false` so touchpad
swipes stay plain scrolls. Desktop Kotlin targets JVM 25: GraalVM's native-image runs on 25.

**Native image:** `./gradlew :composeApp:createGraalvmNativeDistributable` (needs `patchelf`;
~5 min, ~6.5 GB RAM) builds `composeApp/build/compose/binaries/main/graalvm-app/kobapp/`. Every
libVLC, EGL and GL call and callback shape must be listed in kobplayer's
`META-INF/native-image/dev.kobbler/kobplayer/reachability-metadata.json`; `NativeImageMetadataTest`
fails on a missing one. What dbus-java reflects on is listed in composeApp's
(`META-INF/native-image/dev.kobbler/kobapp/`, `DBusNativeImageTest`). Anything else reached by
reflection works on the JVM (`run`, tests) and fails only in the image, often silently.

iOS targets are only declared when the build host is a Mac. Declaring them elsewhere makes
`gradle build` fail on `:compileIosMainKotlinMetadata`.

iOS plays through libVLC 4's C API (`IosPlayer`, by cinterop), statically linked from the
`libvlc.xcframework` kobvlc builds (`libvlc-ios` in the version catalog). The archive names
the SDK frameworks it needs itself, so neither Gradle nor the Xcode project lists them. The
one exception is `-weak-lhvf` (in `OTHER_LDFLAGS` and `libvlc.def`): FreeType's HVF driver
calls libhvf, which only iOS 18.4+ has, and ld ignores a weak library named from an object file.
`-Pkobvlc.ios=<kobvlc>/work/ios/libvlc.xcframework` builds against a local kobvlc build.

The mpv engine on iOS (`IosMpvPlayer`) links kobmpv's `libmpv.xcframework` (`libmpv-ios`) the same
way, and draws through mpv's render API on OpenGL ES (`MpvGlRenderer`, a `CAEAGLLayer`).
`-Pkobmpv.ios=<kobmpv>/work/ios/libmpv.xcframework` builds against a local kobmpv build.
`IosPlaybackTest` plays sound through both engines in a simulator that must already be booted
(`xcrun simctl boot <device>`, then `:kobplayer:iosSimulatorArm64Test`); CI runs it after `sim-smoke.sh` has booted one.

## Desktop mpv

- Settings → Player picks VLC 4 (default) or mpv, as soon as nothing is playing
  (`PlayerEngineChoice`): the app's players are rebuilt on it. Desktop mpv
  (`DesktopMpvPlayer`, `LibMpv`, `DesktopMpvClient`) loads kobmpv's `libmpv-linux-x64`
  through `java.lang.foreign` (`-Pkobmpv.linux=<kobmpv>/work/linux/pkg` for a local build) and
  renders through mpv's render API into the same `GlFrames` textures as VLC (`MpvVideoSink`).
  mpv refuses to start under a non-C `LC_NUMERIC`, so `LibMpv.newHandle` sets it first.
- The state machine is common (`MpvPlayerBase`) across Android, desktop and iOS. Pause for a
  preload is set before `loadfile`, never as a per-file option: mpv applies those when the file
  starts, over any `play()` sent in between.
- A native call that never returns would freeze the app: `CommandLane` (shared with VLC) reports it and
  moves playback to a fresh mpv client, and so does a clock that stops while mpv says it is playing.
  Seeks sent before the file is loaded are held until it is: mpv drops them, or ends the title.
- Low-RAM Android devices get a smaller demuxer cache (`mpvOptions`), back buffer included.
- A frame's display time goes to SurfaceFlinger ahead of it (kobmpv's `vo_mediacodec_embed`). Judge it by
  `dumpsys SurfaceFlinger --latency`, polled on the device: it holds 128 frames, and a loop over adb misses some.
- Android: `adb shell setprop log.tag.kobplayer DEBUG` makes the next player log mpv verbosely
  (`VERBOSE`: mpv's debug level).
- Blu-ray images play raw, as on VLC: mpv loads `bd://mpls/<playlist>/<image URL>`, or `bd://menu/<image URL>` for
  the disc with its menus (`mpvTarget`), and kobmpv reads the image over HTTP once its hook is installed, once per process:
  `Mpv.installDiscIo` on Android, `kobmpv_bd_install` from `LibMpv` on desktop. kobmpv has
  none for iOS, where only VLC opens discs.
- Android output matches VLC's: MediaCodec pictures go straight to the screen (`vo=mediacodec_embed`),
  so the device switches display rate and HDR for them and the GPU does no work. Subtitles the
  player draws go onto `VideoFrameLayout`'s subtitle surface above, as libVLC's do
  (`Mpv.setSubtitleSurface`, kobmpv's side of it). Only software decoding moves the picture onto
  `gpu-next` (`mpvAndroidVo`), `profile=fast` on TVs, whose GPUs can't run the default path at 1080p60.
- A channel (`live`) starts only once its cache holds `cache-pause-wait`, as VLC plays its
  network-caching behind the input; at the live edge every tuner hiccup starved the audio.
  mpv's growing live `duration` is published in 1 s steps (`publishedLength`), and the media
  session (`Media3PlayerAdapter`) republishes only when a length becomes known or unknown: each
  republish reaches the system and Bluetooth, so a channel's growth rides the periodic sync.

## Blu-ray menus

- "Disc menu" on a film the server calls a disc image (`is_disc_image`) plays the disc as a disc player would
  (`DiscStart.Menus`: `bluray-menu`, no playlist); every other play opens the title the server
  named (`DiscStart.Title`). VLC and mpv both run menus, with [bodyjar](https://github.com/Kobbler-Media/bodyjar)
  linked into each; on Android they share one `libbodyjar.so`, a dependency of both AARs. What a disc changes about playing is one class for both, `DiscPlayback`.
- Who gets which key, click and tap is written in one place, `DiscControls` (`ui/DiscInput.kt`),
  for every platform, and `DiscSession` keeps to it, Back included. libVLC has no event for a menu on screen: kobvlc's patch flags the
  current title as a menu exactly while one shows, and `Player.discMenu` reads that. mpv has `disc-menu-active`.
- Whether the disc lets its menu be called (`Player.discTopMenu`) comes from kobvlc's flag on title 0 and
  kobmpv's `disc-top-menu`; the in-player "Disc menu" button shows only then.
- A disc's own PAUSE and RESUME reach the player as pauses do (kobvlc and kobmpv see to it), and either side resumes
  what the other paused: a play the app never asked for ends its pause (`VlcPlayer.onPlaying`).
- A disc's menus pick the tracks: `GlobalPlayer.load` gives them no `TrackIntent`.
- Touch screens get arrows and OK over a menu (`ui/DiscRemote.kt`): tapping a Java menu's buttons works by
  steering its highlight, which no disc has to make easy.
- A menu is shown whole whatever shape is picked for the film (`shownShape`): the engines map a tap by the
  whole picture.
- A menu has no clock worth trusting: `DiscPlayback` ignores times outside a known length, and the
  app saves a place only once the film itself, told by its length, has run a while (`watchDiscForFilm`).
- `-Pkobplayer.menuDiscs=<dir>` points `DiscMenuCases` (run by `VlcDiscMenuTest` and `MpvDiscMenuTest`) and `IosPlaybackTest` at bodyjar's test
  discs (`hdmv-pages.iso` …); they skip without them.

## Desktop libVLC

- Desktop calls VLC 4's C API directly through `java.lang.foreign` (`LibVlc`,
  `DesktopVlcBinding`), against the libvlc that
  [kobvlc](https://github.com/Kobbler-Media/kobvlc) builds for Linux (`libvlc-linux` in the
  version catalog), unpacked into the app's resources — never the system's VLC 3.
  `-Pkobvlc.linux=<kobvlc>/work/linux/pkg` runs against a local kobvlc build instead.
- Callbacks from libVLC (`PlayerCallbacks`, `VlcVideoSink`, `VlcLogFile`) are upcall stubs
  made once per process, each player told apart by its opaque pointer. An exception escaping
  an upcall kills the JVM, so every body runs inside `guarded`. Struct layouts follow the
  kobvlc headers (`include/vlc/`): re-check them when the VLC commit moves.
- Video: VLC's own GL renderer (`libvlc_video_set_output_callbacks`, GLES2) draws each
  picture, scaled, colour-converted and subtitled, into textures of an EGL context of ours
  (`VlcVideoSink`, `GlFrames`). The context lives on the EGL display Nucleus renders on
  (`VideoGl`, offered by `OfferVideoDisplay()` at the window root), so each texture is an EGLImage Skia samples in
  place: a VA-API picture goes decoder → VLC's dmabuf interop → screen without touching the
  CPU. VLC renders at the size `VideoSurface` reports, the on-screen part of the picture's
  frame, and covers it (aspect forced to the frame's), so subtitles stay on screen when the
  picture overhangs. GPU decoding goes through VLC's VA-API decoder device, chosen per load with
  kobvlc's `libvlc_video_set_decoder_device`; the "Video decoding" setting (`Player.setVideoDecoding`)
  picks the GPU (`decoderDevice`). VA-API decodes only on the GPU the UI renders on: a picture
  from another GPU fails VLC's GL import, and libavcodec's fall back to the CPU then aborts the
  process. NVIDIA always goes through NVDEC, which falls back cleanly. libavcodec is held to
  VA-API (`avcodec-hw`): its VDPAU hwaccel aborts the process under frame threading.
- Tests render through `TestGl` (desktopTest): an EGL display on the VA-API GPU and a Skia
  context on it, standing in for Nucleus. A test that makes a `DesktopPlayer` goes through
  `testPlayer`/`withPlayer` so VLC has a display to render on.
- `kobplayer/playback-probe.sh [--seconds N] [--burn N] media[@auto|@cpu|@/dev/dri/renderDN] …`
  plays each case muted in a real Nucleus window under a headless KWin and reports the VLC
  path, CPU and GPU-engine use, frame pacing and drops, plus a readback PNG (`--out`, default
  `build/probe`). `PROBE_GPU=/dev/dri/renderDN` picks the GPU the UI renders on; `--burn`
  adds busy loops to measure playback on a loaded machine.
