# MitsuAC-Remote — Mitsubishi Electric air conditioner remote for Android

**MitsuAC-Remote turns an Android phone into an infrared remote control for Mitsubishi
Electric air conditioners** that speak the 136-bit **Mitsubishi136** IR protocol — the
generation used by remotes such as the `001CP T7WE10714` and `PAR-FA32MA`, including `PEAD`
ducted units.

No Wi-Fi adapter, no cloud account, no subscription, no vendor app: the phone builds the
complete 136-bit frame itself and fires it from either the **built-in IR blaster** or a cheap
**USB IR dongle**.

![MitsuAC-Remote control panel: unit selector, green On and black Off buttons, mode, temperature, fan and vane](docs/screenshot.png)

If you searched for *Mitsubishi air conditioner remote app*, *Mitsubishi AC IR remote for
Android*, *PEAD / PAR-FA32MA remote replacement*, *USB IR blaster Android* or *Mitsubishi136
protocol*, this is that app.

## Is this the remote you are replacing? (PAR-FA32MA / PAR-FL32MA)

<img src="docs/par-fl32ma-remote.jpg" alt="Mitsubishi Electric PAR-FL32MA hand-held wireless remote: white body, small LCD, orange ON/OFF key, two grey TEMP arrow keys" width="170" align="right" />

If your air conditioner comes with a **white hand-held Mitsubishi Electric remote like the one
on the right** — small LCD at the top showing the set temperature, one orange round **ON/OFF**
key and two grey **TEMP** arrow keys — this app is meant to replace it.

The IRremoteESP8266 protocol source calls this protocol family the **PAR-FA32MA remote**
(`MITSUBISHI136`). To be precise about the hardware names:

| Name | What it actually is |
| --- | --- |
| `PAR-FA32MA` / `PAR-FA32MA-W` | the **wireless signal receiver** box wired into the indoor unit |
| `PAR-FL32MA` / `PAR-FL32MA-E` | the **hand-held controller** that transmits the 136-bit frames (the photo) |

So the remote in your hand is a `PAR-FL32MA`-(E) talking to a `PAR-FA32MA` receiver, and that
pair is what this app replaces. The `PEAD-RP71JAA` ducted unit captured by IRremoteESP8266 is
the same family.

_Photo: Mitsubishi Electric product image of the PAR-FL32MA, reproduced only so you can
recognise the remote._

## Will it work with my air conditioner?

| | |
| --- | --- |
| IR protocol | **Mitsubishi136** — 136-bit (17 byte) frame, 38 kHz carrier, one frame per press |
| Supported hand remotes | `PAR-FL32MA` / `PAR-FL32MA-E` (pairs with the `PAR-FA32MA` / `PAR-FA32MA-W` receiver), `001CP T7WE10714` |
| Known-good unit | `PEAD-RP71JAA` ducted split (upstream capture, replayed byte-for-byte in the tests) |
| Controls | On, Off, mode (Auto / Cool / Dry / Heat / Fan), 17-30 °C, fan speed, vertical vane |
| Send paths | built-in IR emitter (`ConsumerIrManager`) **or** Tiqiaa/ZaZa USB IR dongle (`10C4:8468`, `045E:8468`) |
| Android | 7.0+ (minSdk 24), built and tested against Android 15 (API 35) |
| Download size | ~1.2 MB release APK (R8 minified, no third-party runtime dependencies) |
| Works offline | yes, entirely — nothing is sent anywhere |

**Not** supported: the 144-bit `MITSUBISHI_AC` family used by most current `MSZ` wall units
with `RH` / `SG` / `KM` remotes, the 112-bit `MUH` / `MSH` family, Wi-Fi modules (`MELCloud`,
`MAC-*` adapters) and every other brand.

### 30-second compatibility test

1. Build and install the APK, then open the app.
2. Point the phone (or the USB dongle) at the indoor unit from a few metres.
3. Press **On**.

If the unit beeps, plays a tone or starts running, the protocol matches. Nothing happens? It
is almost certainly a different Mitsubishi protocol — see *Known limitations* below. The most
reliable clue is the model number on the back of your physical remote or the rating label on
the indoor unit.

## Features

- Mode (Auto / Cool / Dry / Heat / Fan), 17-30 °C target, fan speed and vertical vane
- Separate green **On** and black **Off** buttons, both always enabled because re-sending a
  state is a valid action on the real remote; the last commanded state is shown beneath them
- Multiple indoor units ("Living room", "Bedroom"), each remembering its own last settings
- Automatic transport selection: USB dongle when attached and permitted, otherwise the
  built-in emitter, with the chosen path and every send result shown in the app
- Graceful degradation: with no IR hardware the app explains why instead of failing silently
- State survives app restarts (DataStore); no permissions beyond USB, nothing leaves the phone

## Install

Build the release APK (see *Building*), then sideload it:

```powershell
adb install BUILD/MitsuAC-Remote-release.apk
```

Or let Android's "install unknown apps" flow do it from a file manager. Android 7.0 or newer.
The APK is signed with a locally generated release key, so builds from two different machines
cannot overwrite each other — uninstall first when you switch.

## Hardware support

| Transport | Requirement |
| --- | --- |
| Built-in IR blaster | phone exposes `ConsumerIrManager` and `hasIrEmitter()` returns true |
| USB IR dongle | USB host mode plus a Tiqiaa / ZaZa / Tview dongle with PID `0x8468` and VID `0x10C4` or `0x045E` |

USB dongles are handled with the Android USB host API: the app asks for permission the first
time a dongle appears, registers as a handler for `USB_DEVICE_ATTACHED`, handshakes once per
connection, writes the framed pattern over the bulk endpoint and drains the response endpoint
before releasing the interface on unplug.

## Which USB IR dongle should I buy?

The USB path expects a **Tiqiaa / ZaZa "Tview" style USB IR blaster** — the small USB stick
with an IR LED head that was sold for Android phones alongside the ZaZa Remote app. It
identifies itself as **USB `10C4:8468`** (some units enumerate as `045E:8468`), a Silicon Labs
CP210x bridge with IR head firmware.

Where to get one (it is a generic accessory, Mitsubishi does not sell it):

- **AliExpress**, **eBay**, **Amazon**, **Taobao** — search for
  `Tiqiaa Tview USB IR blaster`, `ZaZa Remote USB IR`, or `USB IR blaster Android OTG`
- Typical price is around **10-20 EUR / USD**; shipping from China usually takes a few weeks
- Listings that mention **ZaZa Remote**, **Tview**, **Android OTG** and an IR LED head are
  normally the right device

Check the USB IDs before or after buying — this is exactly what the app filters on:

```text
VID 0x10C4  (or 0x045E)    PID 0x8468

Windows : Device Manager -> dongle -> Properties -> Details -> Hardware Ids
          expects USB\VID_10C4&PID_8468
Linux   : lsusb
          expects "ID 10c4:8468"
Android : the app prints the id once the dongle opens ("USB dongle 10C4:8468 ready")
```

The in-app filter is defined in `app/src/main/res/xml/usb_device_filter.xml`.

**Buying the wrong thing:** a plain USB-to-serial IR board (CH340, FTDI, unflashed CP2102),
a Wi-Fi IR hub such as Broadlink RM4 (not USB, different protocol), or an ElkSmart-family
dongle (`045C:xxxx`, different wire format not implemented here) will not work. If the app
reports `Dongle has no bulk IN/OUT pair` or `Handshake failed`, the dongle is not this family.

If your phone still has a **built-in IR blaster** (many Xiaomi, Huawei, LG, HTC and Samsung
models up to ~2016), you do not need a dongle at all — the app uses it automatically.

## Building

Requirements: JDK 17+ (this workspace pins `C:/Program Files/Java/jdk-21` in
`gradle.properties`), Android SDK with platform 35 and build-tools 35.0.0 (this workspace uses
`C:/P/Android-CLI`, set via `sdk.dir` in the git-ignored `local.properties`), Gradle wrapper 8.7.

```powershell
# SDK path lives in local.properties (git ignored); or export ANDROID_HOME
./gradlew.bat :core:test            # protocol, framing and storage tests
./gradlew.bat :app:assembleRelease  # signed, R8-minified APK
./gradlew.bat clean test lint assembleRelease
```

Or build and collect the APK in one step:

```powershell
./build.ps1          # builds app-release.apk -> BUILD/MitsuAC-Remote-release.apk
./build.ps1 -Clean   # same, after a clean build
```

`build.ps1` resolves `JAVA_HOME` (or a local JDK) and `ANDROID_HOME` / `sdk.dir` itself, so it
works from any directory, and echoes every command it runs.

Release builds are minified with R8 and resource-shrunk, and signed locally: on first run the
script generates `keystore/release.jks` with `keytool` and writes `keystore.properties` (random
password). Both are git-ignored — keep them, they are the app's signing identity. Delete them
for a new key, but then a full uninstall is required on devices that already have the app.

## Testing status

Automated (`:core`, 39 unit tests):

- Mitsubishi136 state encode/decode against the upstream reference vectors, checksum,
  temperature clamping, mode/fan/vane round trips, hex round trips
- 276-entry pattern layout, LSB-first bit order, pattern back to state parsing, rejection of
  malformed or checksum-broken patterns, parsing of the real 275-entry upstream capture
- USB dongle framing: handshake, RLE, chunking, counter wrap-around, tail-gap handling
- Transport selection policy and the unit store codec

Verified by hand on an API 35 emulator: signed release APK installs and launches, transport
status explains missing hardware, controls update state and surface send errors, and unit
settings survive a process restart after R8 minification.

Not verifiable without hardware: real IR emission (built-in emitter or dongle) and whether an
air conditioner reacts.

## Known limitations

- Only Mitsubishi136 is implemented. Universal remote apps usually cover NEC-like Mitsubishi
  codes instead, which is why they fail on these units.
- Mitsubishi136 timer bytes are carried through untouched, so start/stop timers are not exposed.
- Without an IR emitter the app is read-only and says so.
- `TransportPreference` (auto / forced USB / forced built-in) exists in `:core` and is tested,
  but there is no UI switch yet; the app always uses auto selection.
- Android only. iOS has no IR emitter, so an iOS port needs an external BLE/Wi-Fi bridge.

## Roadmap

- iOS app reusing `:core` as a Kotlin Multiplatform module (protocol work is already portable)
- Timer fields, raw hex state editor, transport preference switch
- Quick Settings tile and home screen widget

## Related projects and prior art

- [IRremoteESP8266](https://github.com/crankyoldgit/IRremoteESP8266) — where the Mitsubishi136
  timings, byte layout and reference captures come from
- [android-ir-blaster](https://github.com/iodn/android-ir-blaster) — thorough Android IR app;
  its USB dongle handling documents the wire format reimplemented here
- [Flipper Zero](https://github.com/flipperdevices/flipperzero-firmware) IR files — a good
  source of captures if you want to double-check a unit before buying a dongle

## Provenance

The Mitsubishi136 timings and byte layout are published facts derived from IRremoteESP8266
(GPL-2.0). The USB dongle framing was reverse engineered from the observed behaviour of
android-ir-blaster (GPL-3.0); the implementation in this repository is written against the
documented byte framing rather than copied from it.

Not affiliated with, endorsed by or supported by Mitsubishi Electric. "Mitsubishi" is used
only to describe what the app talks to.

## License

[MIT](LICENSE) — do what you want, keep the copyright notice.
