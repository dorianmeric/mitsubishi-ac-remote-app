# Mitsubishi136 protocol reference

Everything the app needs to emit, plus what a future iOS transport has to provide.
All values verified against IRremoteESP8266 and unit tests in `core/`.

The protocol is used by the `PAR-FL32MA` / `PAR-FL32MA-E` hand-held wireless MA remote that
pairs with the `PAR-FA32MA` / `PAR-FA32MA-W` receiver (IRremoteESP8266 labels the family
"PAR-FA32MA remote"), and by the `001CP T7WE10714` remote.

## 1. Frame

| Property | Value |
| --- | --- |
| Carrier | 38 kHz |
| State | 17 bytes (136 bits), LSB-first per byte, bytes in order |
| Repeats | none (`kMitsubishi136MinRepeat = kNoRepeat`) |
| Header | mark 3324 us, space 1474 us |
| Bit 1 | mark 467 us, space 1137 us |
| Bit 0 | mark 467 us, space 351 us |
| Footer | mark 467 us |
| Trailing gap | 100000 us |

Generated pattern: 276 entries, alternating mark/space, starting with a mark and ending
with the gap as a space.

## 2. Byte layout

| Byte | Bits | Meaning |
| --- | --- | --- |
| 0-4 | - | fixed prefix `23 CB 26 21 00` |
| 5 | 6 | power (1 = on) |
| 6 | 0-2 | mode: Fan `000`, Cool `001`, Heat `010`, Auto `011`, Dry `101` |
| 6 | 4-7 | temperature = C - 16 |
| 7 | 0 | reserved, always 1 in real captures |
| 7 | 1-2 | fan: Quiet `00`, Low `01`, Med `10`, High `11` |
| 7 | 4-7 | vane: Lowest `0000`, Low `0001`, High `0010`, Highest `0011`, Auto `1100` |
| 8-10 | - | opaque; known-good captures use `04 00 00` |
| 11-16 | - | checksum: bitwise NOT of bytes 5-10 |

Temperature is clamped to 17-30 C: the offset would allow 16-31, but the remote's own
limits are `kMitsubishi136MinTemp = 17` and `kMitsubishi136MaxTemp = 30`.

## 3. Reference vectors

```
reset vector   23 CB 26 21 00 40 C2 C7 04 00 00 | BF 3D 38 FB FF FF
               = On, Heat, 28 C, Fan High, Vane Auto
real capture   23 CB 26 21 00 40 41 37 04 00 00 | BF BE C8 FB FF FF
               = On, Cool, 20 C, Fan High, Vane Highest
```

The 275-entry mark/space capture from `IRremoteESP8266/test/ir_Mitsubishi_test.cpp` is
stored in `core/src/test/resources/mitsubishi136_real_capture.csv`.

## 4. USB dongle wire format (Tiqiaa / ZaZa / Tview)

Match: product id `0x8468` with vendor id `0x10C4` or `0x045E`, bulk IN + OUT endpoints.

```
handshake frame  02 09 <e> 01 01 53 54 <f> 53 45 4E
payload          53 54 <f> 44 00 <RLE body> 45 4E
frame            02 <len> <e> <chunks> <index> <payload chunk>
```

- `<e>` cycles 1..0x0F, `<f>` cycles 1..0x7F, advancing on every use
- payload is split into chunks of at most 56 bytes; `<len>` = chunk size + 3
- RLE body: each duration in units of 16 us (min 1), runs of at most 0x7F units,
  marks (even index) have bit 7 set
- even-length patterns: the last entry is replaced by `last - 3000`, or 10
- after the last frame, wait `total_us / 1000 + 2` ms and drain the IN endpoint

## 5. What an iOS port needs

iOS has no IR emitter. Options, in order of feasibility:

1. BLE or Wi-Fi IR bridge (ESP32-class board exposing a simple send API).
2. MFi/Bluetooth IR accessory.
3. Audio-jack IR LED adapters (not available on current iPhones).

The portable part is already in `core/`: `Mitsubishi136.toPattern()` returns a plain
`IntArray` of microseconds. A Swift/CoreBluetooth transport only has to hand that array to
the accessory, so only the transport layer needs re-implementing per platform.
