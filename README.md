# MitsuAC-Remote

Android IR remote for Mitsubishi Electric air conditioners that use the **Mitsubishi136**
protocol (e.g. `PEAD-RP71JAA` ducted units with the `001CP T7WE10714` remote).

Transmits through the phone's built-in IR blaster, or through a Tiqiaa/ZaZa style USB IR
dongle when the phone has no emitter of its own.

- Kotlin + Jetpack Compose (Material 3)
- Protocol logic lives in the platform independent `:core` module, ready for a future iOS port
- Units: `:core` (pure Kotlin/JVM), `:app` (Android)

See [PLAN.md](PLAN.md) for the implementation plan and [docs/PROTOCOL.md](docs/PROTOCOL.md)
for the full protocol reference.

![Control panel](docs/screenshot.png)

## Features

- Mode (auto/cool/dry/heat/fan), 17-30 C temperature, fan speed, vertical vane
- Separate green **On** and black **Off** buttons (both always enabled, since either state can
  legitimately be re-sent), with the current state shown underneath
- Multiple indoor units, each remembering its own last settings
- Automatic transport selection: USB dongle when attached and permitted, otherwise the
  built-in emitter; the current transport and every send result are shown in the app
- Graceful degradation when neither transport exists (nothing crashes, the reason is shown)

## Hardware support

| Transport | Requirement |
| --- | --- |
| Built-in IR | Phone exposes `ConsumerIrManager` and `hasIrEmitter()` returns true |
| USB dongle | USB host mode plus a dongle with PID `0x8468` (VID `0x10C4` or `0x045E`) |

USB dongles are the `Tiqiaa`/`ZaZa`/`Tview` family. The app asks for USB permission the first
time a dongle is plugged in, shows up as a handler for `USB_DEVICE_ATTACHED`, and releases the
interface when the dongle is unplugged.

## Building

Requirements: JDK 17+ (this workspace pins `C:/Program Files/Java/jdk-21` in
`gradle.properties`), Android SDK with platform 35 and build-tools 35.0.0 (this workspace
uses `C:/P/Android-CLI`, set via `sdk.dir` in the git-ignored `local.properties`), Gradle
wrapper 8.7.

```powershell
# SDK path lives in local.properties (git ignored); or export ANDROID_HOME
.\gradlew.bat :core:test # protocol, framing and storage tests
.\gradlew.bat :app:assembleRelease # signed, R8-minified APK in app/build/outputs/apk/release/
.\gradlew.bat clean test lint assembleRelease
```

Or just build and collect the APK in one step:

```powershell
.\build.ps1          # builds app-release.apk -> BUILD\MitsuAC-Remote-release.apk
.\build.ps1 -Clean   # same, after gradlew clean
```

`build.ps1` resolves `JAVA_HOME` (or a local JDK) and `ANDROID_HOME`/`sdk.dir` itself, so
it works from any directory, and echoes every command it runs.

Release builds are minified (R8) with resource shrinking and signed locally. On first run
the script generates `keystore/release.jks` with `keytool` and writes `keystore.properties`
(random password); both are git-ignored. Delete them to get a new key — note that a different
key means a full uninstall is required on any device that already has the app. The Gradle
build signs with that keystore only if `keystore.properties` exists, otherwise the release
output stays unsigned.

Adjust `local.properties` and `org.gradle.java.home` if your SDK/JDK paths differ.

## Testing status

Automated (`:core`, 39 tests):

- Mitsubishi136 state encoding/decoding against the upstream reference vectors, checksum,
  temperature clamping, mode/fan/vane round trips, hex round trips
- 276-entry pattern layout, LSB-first bit order, pattern to state parsing, rejection of
  malformed or checksum-broken patterns, parsing of the real 275-entry upstream capture
- USB dongle framing: handshake, RLE, chunking, counter wrap-around, tail-gap handling
- Transport selection policy and the unit store codec

Verified manually on an API 35 emulator: the app launches without IR hardware and explains
why, the controls update the state and surface send errors, and units persist across a process
restart.

Not verifiable without hardware: real IR emission (built-in emitter or dongle) and whether an
air conditioner reacts. Point the phone at the unit, press power, and watch
`adb logcat` if nothing happens.

## Known limitations

- Only Mitsubishi136 is implemented; other Mitsubishi families (144-bit `MITSUBISHI_AC`,
  112-bit) are not.
- Mitsubishi136 timer bytes (8-10) are carried through untouched, so timers are not exposed.
- Without an IR emitter the app is read-only and says so.
- `TransportPreference` exists in `:core` (auto / forced USB / forced built-in) but has no UI
  switch yet; the app always uses auto selection.

## Provenance and licensing

The Mitsubishi136 timings and byte layout are derived from
[IRremoteESP8266](https://github.com/crankyoldgit/IRremoteESP8266) (GPL-2.0). The USB dongle
wire format was reverse engineered from the behaviour of
[android-ir-blaster](https://github.com/iodn/android-ir-blaster) (GPL-3.0); the implementation
here is an independent one written against the documented byte framing, not a copy of that
code. Choose a project license deliberately before publishing, and keep these attributions.
