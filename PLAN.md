# MitsuAC-Remote — Implementation Plan

Android IR remote control app for Mitsubishi Electric air conditioners, speaking the
**Mitsubishi136** IR protocol (the one used by the `001CP T7WE10714` / `PAR-FA32MA`
remotes and the `PEAD-RP71JAA` ducted unit). Transmission works through either the
phone's **built-in IR blaster** (`ConsumerIrManager`) or a **USB IR dongle**
(Tiqiaa/ZaZa-style, VID `0x10C4`/`0x045E`, PID `0x8468`).

- App name: **MitsuAC-Remote**
- Application id: `io.github.dorianmeric.mitsuremote`
- Language: Kotlin, UI in Jetpack Compose (Material 3)
- First release scope: control panel (power, mode, temperature, fan, vertical vane) +
  **presets / multiple indoor units** with per-unit remembered state.
- iOS is planned later, so all protocol/logic code lives in a platform-agnostic
  Kotlin module with **zero Android dependencies**.

---

## 1. Verified protocol facts

### 1.1 Mitsubishi136 frame (source: IRremoteESP8266 `ir_Mitsubishi.h/.cpp`)

| Property | Value |
| --- | --- |
| State size | **17 bytes / 136 bits**, transmitted **LSB-first** (see note below), one byte at a time |
| Carrier | 38 kHz, 50 % duty |
| Repeats | `kMitsubishi136MinRepeat = kNoRepeat` → **one frame only** |
| Header | mark `3324 µs`, space `1474 µs` |
| Bit | mark `467 µs`, space `1137 µs` (1) / `351 µs` (0) |
| Footer | mark `467 µs` |
| Trailing gap | `100000 µs` (`kDefaultMessageGap`) |

Resulting burst: `2 + 136*2 + 1 + 1 = 276` entries (starts with a mark, ends with a
space) = 275 timings if you drop the trailing gap.

**Bit order — verified, not assumed.** `sendMitsubishi136()` calls
`sendGeneric(..., 38, false, ...)` where `false` is `MSBfirst`, i.e. bits go out **LSB-first
per byte**, bytes in frame order. Decoding the real capture in §1.3 LSB-first reproduces the
documented state bytes exactly (`23 CB 26 …`); MSB-first produces `C4 D3 64 …` and a broken
checksum. The unit tests assert the LSB-first order.

### 1.2 Byte layout (`union Mitsubishi136Protocol`)

| Byte | Bits | Meaning |
| --- | --- | --- |
| 0–4 | — | Fixed prefix `23 CB 26 21 00` |
| 5 | 6 | **Power** (1 = on) |
| 6 | 0–2 | **Mode**: Fan `000`, Cool `001`, Heat `010`, Auto `011`, Dry `101` |
| 6 | 4–7 | **Temperature** = °C − 16 (implementation uses `kMitsubishiAcMinTemp`) |
| 7 | 1–2 | **Fan**: Min/Quiet `00`, Low `01`, Med `10`, Max `11` |
| 7 | 4–7 | **SwingV**: Lowest `0000`, Low `0001`, High `0010`, Highest `0011`, Auto `1100` |
| 8–10 | — | Opaque; both known-good captures use `04 00 00` |
| 11–16 | — | **Checksum**: bitwise NOT of bytes 5–10 |

Notes:
- `setTemp` clamps to `17..30 °C` (`kMitsubishi136MinTemp/MaxTemp`) but encodes with a
  `-16` offset; the UI must therefore restrict temperature to **17–30 °C**.
- "Quiet" is not a separate field: `setQuiet(true)` = fan `Min`.
- Bytes 9–10 are `00` in every verified capture; the ESP reference leaves them at 0 after
  `stateReset()` (which only initialises 9 of the 17 bytes) and then recomputes 11–16.

### 1.3 Reference frames (from `test/ir_Mitsubishi_test.cpp`)

```
reset state          23 CB 26 21 00 40 C2 C7 04 00 00 | BF 3D 38 FB FF FF
real capture #888    23 CB 26 21 00 40 41 37 04 00 00 | BF BE C8 FB FF FF
                     = On, Cool, 20 °C, Fan Max, SwingV Highest
```

These two vectors are the ground truth for the codec unit tests, together with the
275-entry `rawData` capture from the same test.

### 1.4 USB dongle wire protocol (source: `iodn/android-ir-blaster`)

Applies to the "legacy bulk" Tiqiaa/ZaZa family.

- **Matching**: PID `0x8468` with VID `0x10C4` or `0x045E`; needs one interface exposing a
  bulk OUT + bulk IN endpoint.
- **Session handshake** (sent once per connection, after draining stale IN data):
  `02 09 <e> 01 01 53 54 <f> 53 45 4E` (`ST`/`EN` = 0x53,0x54,0x53,0x45,0x4E).
- **Payload**: `53 54 <f> 44 00 <RLE body> 45 4E`.
- **RLE body**: each timing entry → `units = µs / 16` (min 1), split into chunks of
  `≤ 0x7F`; mark entries (even index) get bit 7 set.
- **Framing**: payload split into `≤ 0x38` (56) byte chunks; each frame is
  `02 (take+3) <e> <total-chunks> <chunk-index> <payload…>`.
- **Counters**: `e` cycles `1..0x0F`, `f` cycles `1..0x7F`; both advance per use.
- **Tail gap normalisation**: for even-length patterns the last entry is replaced by
  `last - 3000` (or `10` if that is `≤ 0`).
- Carrier frequency is not sent to the device — the dongle is fixed at 38 kHz.
- After a transmit: `bulkTransfer(out, frame, size, 400 ms)` per frame, then a short IN drain.

---

## 2. Architecture

```
mitsubishi-ac-remote/
├─ PLAN.md                     ← this file
├─ README.md                   ← user-facing build/run/limitations notes
├─ docs/PROTOCOL.md            ← protocol reference (kept for the iOS port)
├─ core/                       ← pure Kotlin/JVM, NO Android imports (iOS-ready)
│   ├─ model/  AcState, AcMode, FanSpeed, VanePosition, AcUnit
│   ├─ protocol/ Mitsubishi136Codec (state ⇄ 17 bytes ⇄ mark/space pattern)
│   ├─ usb/    UsbWireProtocol (framing/RLE), IrPattern helpers
│   ├─ store/  ProfilesCodec (dependency-free serialisation) + TransportPolicy
│   └─ src/test/kotlin/…       JUnit tests (reference vectors)
└─ app/                        ← Android: Compose + platform transports
    ├─ MainActivity, ui/…      Compose control panel, presets screen
    ├─ ir/  BuiltInIrTransmitter (ConsumerIrManager)
    │       UsbIrDongle (USB host API: discovery, permission, handshake, bulk)
    │       IrTransmitterHub (choose built-in vs USB)
    └─ data/ ProfilesRepository (DataStore)
```

Why `core` as a separate pure-Kotlin module: it can be converted to a Kotlin
Multiplatform module for iOS (add `iosArm64()`/`iosSimulatorArm64()` targets, move
`commonMain` sources unchanged) without touching the protocol logic. No `java.*`
or `android.*` types are allowed in `core`.

Transport contract (implemented on each platform, `core` stays platform-free):

```kotlin
interface RawTransmitter {          // app module
    val name: String
    fun transmit(pattern: IntArray, carrierHz: Int): TransmitResult
}
```

---

## 3. Execution batches (each batch = one commit, only after its gate passes)

### Batch 1 — Project scaffolding  → `chore: scaffold Gradle project`
Gradle wrapper 8.7, AGP 8.5.2, Kotlin 2.0.20, Compose BOM 2024.09.02, `:core` + `:app`
modules, manifest with optional `consumerir` / `usb.host` features, `.gitignore`,
`local.properties` (SDK `C:/P/Android-CLI`), JDK 21 toolchain pinning.
**Gate:** `gradlew :app:assembleDebug` succeeds.

### Batch 2 — Mitsubishi136 codec  → `feat(core): Mitsubishi136 codec + state model`
`AcState`/`AcMode`/`FanSpeed`/`VanePosition`, state ⇄ 17-byte encoding with checksum,
byte array → 276-entry mark/space pattern.
**Gate:** `gradlew :core:test` — reference vectors §1.3 (reset + real capture), checksum
round-trips, temp/mode/fan/vane boundary clamping, pattern structure (276 entries,
header/bit/tail timings).

### Batch 3 — USB dongle framing  → `feat(core): USB IR dongle wire protocol`
Handshake frame, chunked payload frames, RLE body, counter cycling, tail-gap
normalisation, `postTransmitDelayMs`.
**Gate:** `gradlew :core:test` — byte-exact framing, multi-chunk splitting, RLE for
zero/one spaces, normalization edge cases.

### Batch 4 — Android transports  → `feat(app): built-in and USB IR transmitters`
`ConsumerIrManager` transmitter with capability detection; USB host manager (device
filter, permission via mutable `PendingIntent`, attach/detach receiver, handshake,
bulk transfer, supervised IN drain, close/idle handling); hub that prefers USB when
attached & permitted, otherwise built-in; `TransportPolicy` selection tested in `core`.
**Gate:** `gradlew :app:assembleDebug :core:test` + manifest/USB filter review.

### Batch 5 — Control panel UI  → `feat(app): control panel`
Compose screen: power toggle, mode selector, 17–30 °C stepper, fan selector, vane
selector, live state readout, transmit feedback + error surface, IR availability banner.
State held in a `ViewModel`; every change sends the (possibly debounced) frame.
**Gate:** `gradlew :app:assembleDebug` + install & smoke-test on the API 35 emulator
(no IR hardware → must show the "no IR emitter, no dongle" state cleanly).

### Batch 6 — Presets / multiple units  → `feat(app): unit presets with persistence`
Profiles (name + last state) in DataStore, `ProfilesCodec` in `core` with tests,
add/rename/delete/select, remember last state per unit, restore on launch.
**Gate:** `gradlew :core:test :app:assembleDebug` + emulator smoke test (create, switch,
relaunch, state restored).

### Batch 7 — Polish & docs  → `docs: protocol reference and README`
App icon, theme, `docs/PROTOCOL.md` (iOS-port reference incl. Swift notes), README
(hardware support, build instructions, limitations, how to verify against a real AC).
**Gate:** full `gradlew clean test assembleDebug lint` green, APK produced.

---

## 4. Test strategy and known gaps

What is verifiable on this machine:
- `:core` unit tests against the upstream reference vectors (timing + byte level).
- Byte-exact USB framing tests against the reference implementation's semantics.
- Full Gradle build + Android lint + install/launch on the `echosonar_api35` emulator
  (emulator has no IR emitter and no USB dongle → exercises the graceful-degradation UI).

What cannot be verified here:
- Actual IR emission on hardware (needs a real phone with an IR blaster, or the USB dongle)
  and confirmation that the physical AC reacts.
- Behaviour of `ConsumerIrManager` on a device whose driver rejects long patterns.

Mitigation: batch 5/6 include a non-public debug affordance (logcat dump of the generated
17-byte state and pattern length) so a user with hardware can report mismatches quickly.

---

## 5. Status (what actually shipped)

| Batch | State | Notes |
| --- | --- | --- |
| 1 Scaffolding | done | Gradle 8.7 wrapper, AGP 8.5.2, Kotlin 2.0.20, Compose BOM 2024.09.02; SDK `C:/P/Android-CLI`, JDK 21 |
| 2 Codec | done | 12 state tests + 7 pattern tests, reference vectors green |
| 3 USB framing | done | 9 byte-exact framing tests |
| 4 Transports | done | built-in `ConsumerIrManager` + USB dongle + hub, 6 policy tests |
| 5 Control panel | done | Compose UI, emulator smoke test incl. error surfacing |
| 6 Presets | done | DataStore units, 5 codec tests, persistence verified across process restart |
| 7 Polish | done | adaptive icon, README, docs/PROTOCOL.md, lint clean (warnings only), full build |

Deviations from the original plan, and why:

- **Bit order is LSB-first**, discovered empirically while testing against the upstream
  capture (see §1.1). The plan originally assumed MSB-first.
- Scope follows the user's choices: presets/multiple units **in**, raw hex editor, timer
  fields and Quick Settings/widget **out**.
- `TransportPreference` (auto/forced) is implemented and tested in `:core`, but the UI always
  uses AUTO; a switch is left for a later iteration.
- The debug logcat affordance promised in §4 was not added; the send outcome is shown in the
  UI instead, and `Mitsubishi136.toHex()` is available for diagnostics.
- The project is licensed **MIT** (see `LICENSE`). Provenance of the protocol data
  (IRremoteESP8266, GPL) and of the USB wire format (android-ir-blaster, GPL) is documented in
  the README; if GPL code is ever copied in verbatim, the license needs revisiting.
- `build.ps1` produces a **release** APK (R8 minification + resource shrinking, signed with a
  locally generated `keystore/release.jks`). The debug variant still exists for day-to-day
  runs; verification in batches 1-6 used it. Keystore and `keystore.properties` are
  git-ignored.

Test count: 39 `:core` unit tests, all passing.

---

## 6. iOS port notes (future)

- `core` → Kotlin Multiplatform `shared` module: `commonMain` gets everything already
  written (no Android types are used); add `iosArm64()`/`iosSimulatorArm64()`.
- iOS has no IR emitter, so transmission will require an external accessory. Candidates:
  - BLE/Wi-Fi bridge (e.g. an ESP32/IR blaster with a documented protocol) — most feasible;
  - MFi/Bluetooth IR dongle
  - audio-jack IR LED adapters (no longer on modern iPhones).
- Keep the transport interface (`RawTransmitter`) as the seam: on iOS implement it with
  a BLE peripheral instead of `ConsumerIrManager`.
- The generated `IntArray` pattern is transport-independent, so the SwiftUI port only
  re-implements UI + one transport.

## 7. Sources

- Mitsubishi protocol: <https://github.com/crankyoldgit/IRremoteESP8266/blob/master/src/ir_Mitsubishi.h>
  (and `ir_Mitsubishi.cpp`, `IRremoteESP8266.h`, `IRsend.h`, `test/ir_Mitsubishi_test.cpp`)
- USB dongle handling: <https://github.com/iodn/android-ir-blaster>
  (`usb/UsbIrTransmitter.kt`, `usb/UsbProtocolFormatter.kt`, `usb/UsbDeviceFilter.kt`)
