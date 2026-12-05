# N Active Sound Studio on the Ioniq 6 (CE1 EV)

A fork of [L3V3L-Z3R0/N-Active-Sound-Studio](https://github.com/L3V3L-Z3R0/N-Active-Sound-Studio)
for the **US Ioniq 6**, head unit part number `96560KL200`, firmware
`CEEV.USA.S5W_M.V015.012.260507`, with NEMESIS 1.17.1.

Everything below was derived from the owner's own firmware image
(`G5W_SYSTEM_ECOHMCSE_USA_0001_00_015_012_260507_105936`, decrypted `system.img`) and a
read-only dump of the running unit. Nothing was written to the car to produce it.

---

## 1. Why the Grandeur build does not just work

The Ioniq 6 unit is the same Gen5W `wp_daudioplus` platform as the Grandeur IGPE — API 19,
`armeabi-v7a`, `/system/bin/hscand`, `com.hkmc.media.MicomAudioManager` — on the newer
`tcc803x` board instead of `tcc897x`. `VehiclePlatforms.family()` already accepts it.

What differs is what the signals *mean*.

| Layer | Grandeur IGPE V039 | Ioniq 6 CEEV V015.012 | Port |
| --- | --- | --- | --- |
| `/system/bin/hscand` | sha256 `04ad3867…`, 13 584 B | **byte identical** | reused unchanged |
| `hscan_mux` framing | 264 B frame, `0xff` SOF, xor8, sender `0x0b`/`3` | same binary, so same framing | reused unchanged |
| BCM speed getters | `getSpeedUnit` 0x2e, `getSpeed_KMHUnit` 0x2f | **same codes**, same descriptor | reused unchanged |
| OEM mix route | `MicomAudioManager`, channel 4, type 53, position 6 | same classes, same `StreamTypeParameter` fields, `TYPE_TTS_MIXING` 53, `CHANNEL_TTS` 4, `POSITION_FRONT_REAR` 6 | reused, registered as its own `OEM_MIX_CEEV` |
| Spec-step gate | needs `STEP_OF_SPEC` ≥ 55 | `ro.product.opt.stepofspec` is **105** | passes |
| Guidance volume group | reads stream 3, requires group 6 | `StreamType.NAVI` is 3, `VolumeGroup.VOLUMEGROUP_NAVI` is 6 | same pin, now verified for this firmware too |
| CAN matrix | `ro.daudio.telematics.features` index 3 = **0** | index 3 = **1** → GEN3 CAN | different decoder family |
| MICOM function codes | 0x20 EMS11 RPM, 0x73 pedal, 0x5e/0x5f gear, 0x30 ESP12 | those codes address **other messages** here (0x20 is BMS2) | not reused; stream read for liveness only |
| Engine speed | measured, EMS11 | **no engine, no multi-speed gearbox** | modeled |
| `tm_hscan_service` code 37 | RPM cache getter | **`setCanSignalValue` — a vehicle write** | never called |

That last row is the one that matters most. Porting `GrandeurV039Input.rpmCache()` as-is
would have transacted code 37 against this unit's HSCAN service twenty times a second, and
on this build code 37 writes a CAN signal value. `Ioniq6EvInput` has a three-entry
whitelist and transacts nothing else.

---

## 2. What the fork adds

| File | What it does |
| --- | --- |
| [`Ioniq6CeevV015.java`](../app/src/com/grandeur5w/activesound/Ioniq6CeevV015.java) | The installation profile: the seven pinned identity properties, the framework manifest (five common files plus the `automotive-service` pair), EV powertrain, 0 actual and 6 modeled forward gears, `OEM_MIX_CEEV`, NEMESIS 1.17.1 |
| [`Ioniq6EvInput.java`](../app/src/com/grandeur5w/activesound/Ioniq6EvInput.java) | The input adapter: read-only getters, the liveness read of `hscan_mux`, and a function-code survey for the diagnostics |
| [`EvGearboxModel.java`](../app/src/com/grandeur5w/activesound/EvGearboxModel.java) | The sound-only engine and six-speed gearbox |
| [`EvGearboxChecks.java`](../tests/EvGearboxChecks.java) | 3 000-plus host checks on that model, runnable without the Android SDK |
| [`ioniq6_probe.py`](../tools/ioniq6_probe.py) | A read-only probe that confirms the profile against a connected unit before anything is installed |
| [`packaging/ioniq6/`](../packaging/ioniq6/) | The NEMESIS 1.17 LivePatch package |

`VehiclePlatforms.APPROVED` now holds both cars, as `CONTRIBUTING.md` asks of a fork.
`OemFeatureReadPlan` accepts this firmware's `framework2.odex` hash as well, so the
compatibility report can read the OEM feature flags on this car.

### Where the drive values come from

All four are read-only, and all were taken from this firmware's own
`ITM_HSCANService$Stub` and `IBCMService$Stub` transaction tables.

| Value | Source | Code | Returns |
| --- | --- | --- | --- |
| accelerator | `ITM_HSCANService.getAccelPdlVal` | `0xbd` | float percent — on an EV the service routes this to `getAccelPdlValEV()`, which is `CR_Vcu_AccPedDep_Pc` |
| selector | `ITM_HSCANService.getGearPosition` | `0x78` | int — `CF_Vcu_GarSelDisp`: P 0, B 1, ECO 2, D 5, N 6, R 7 |
| brake | `ITM_HSCANService.getCylPrsrVal` | `0xbe` | float cylinder pressure, **reference only, uncalibrated** |
| road speed | `BCM.getSpeedUnit` + `getSpeed_KMHUnit` | `0x2e`, `0x2f` | km/h regardless of the display unit |

`getGearPosition`'s values line up exactly with `LiveModel.Selector`, so no translation is
needed; `B` is published as `D` because it is a forward driving mode with stronger regen.

`getCarSpeed` is deliberately unused: it is the one getter on this build that enforces
`com.hkmc.permission.AUTOMOTIVE_STATE`, and the BCM getter the Grandeur already uses needs
no permission.

Because the transaction codes are pinned rather than resolved through
`ITM_HSCANService$Stub.asInterface`, they are only safe while the framework is the one the
profile pins — and `VehicleReader` verifies those hashes *before* it creates the input
source. If a firmware update lands, both the hashes and the codes have to be re-derived.

### How engine speed is invented

The car has one reduction gear and no engine, so `rpmSource` and `gearSource` are both
`modeled`, `actualForwardGears` is 0 and `modeledForwardGears` is 6 — the shape
`CONTRIBUTING.md` prescribes for an EV. The result goes to `LiveModel.modeledGear()`, never
to `current()`, so nothing in the app can mistake it for a measured gear.

`EvGearboxModel` locks engine speed to road speed through a geometric ratio set (step 1.40,
spread 5.4, 105.5 RPM/km·h⁻¹ in first down to 19.6 in sixth), and shifts on
pedal-dependent thresholds: it upshifts at 2 600 RPM with the pedal released and 6 300 RPM
flat out, and downshifts at 1 250 to 3 100 RPM. Shifts ramp over 320–380 ms on a smoothstep
and a gear is held at least 900 ms. Standing still, the pedal alone drives idle (700 RPM) up
to a 2 300 RPM stall. Reverse uses one short ratio and never shifts.

The thresholds are picked so the gearbox cannot hunt: the engine speed after an upshift
always stays above the downshift threshold, and after a downshift below the upshift one.
`EvGearboxChecks` asserts that, the 450–8 000 RPM playback range, and that no single 20 ms
frame moves engine speed more than 450 RPM.

They are a starting point, not a measurement. Drive it and change the numbers.

---

## 3. Build it

This fork adds no build dependency, and `build.py` needed no change. What follows is the
toolchain this port was actually built with, on WSL2 (Fedora 44) with the repository on the
Windows filesystem under `/mnt/c`.

### Toolchain

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
sdkmanager --sdk_root="$ANDROID_HOME" --install     'platforms;android-19' 'build-tools;36.0.0' 'ndk;25.2.9519653'
```

`platforms;android-19` and `ndk;25.2.9519653` are the versions upstream's README names.
**Build-tools 36.0.0 is this fork's requirement, not upstream's 34.0.0**, for a toolchain
reason worth writing down:

> A current JDK's `javac` (27 here, with `-source 8 -target 8`) emits anonymous inner
> classes that D8 from build-tools 34.0.0 (R8 8.2.2-dev) cannot read. It dies with
> `NullPointerException: Cannot invoke "String.length()" because "<parameter1>" is null`
> on the first `Foo$1.class` it reaches. It is not the app's code — six lines with an
> anonymous `Comparator` reproduce it. D8 from build-tools 36.0.0 reads the same class
> files and still accepts `--min-api 19`, so that is the fix. Build-tools 34.0.0 is still
> fine if you compile with a JDK of its era (17).

Any JDK that accepts `-source 8 -target 8` works; `javac 27` warns that 8 is obsolete and
compiles anyway.

### Checks and build

```sh
python3 tests/check_runtime.py          # compiles all of app/src against android-19
python3 -m unittest discover -s demo
python3 build.py --build-tools "$ANDROID_HOME/build-tools/36.0.0"     --output build/N-Active-Sound-Studio-Ioniq6-unsigned.apk
```

`check_runtime.py` is the one that matters before touching the car: it type-checks the
whole source tree against the real `android.jar`, then runs the option-order, saved-
selection, REV, vehicle-profile and EV-model suites. `build.py` has no `--language`
option; the UI is Korean, as upstream wrote it.

The EV model checks also run with no SDK at all, which is what you want while tuning the
gearbox:

```sh
javac -d build/hostcheck app/src/com/grandeur5w/activesound/EvGearboxModel.java tests/EvGearboxChecks.java
java -cp build/hostcheck com.grandeur5w.activesound.EvGearboxChecks
```

### What a good build looks like

`aapt2 dump badging` on the result should say:

```
package: name='com.grandeur5w.activesound' versionCode='62' versionName='0.11.0-ioniq6'
minSdkVersion:'19'  targetSdkVersion:'19'
native-code: 'armeabi-v7a'
```

`versionName` carries `-ioniq6` so you can tell a fork build from an upstream one with
`dumpsys package com.grandeur5w.activesound` on the unit. `versionCode` stays at upstream's
62; raise it if you ever install over an earlier fork build.

### Signing

`build.py` writes an **unsigned** APK. Sign it with your own key — upstream's release
certificate is theirs, and their ADB installer (`installer/install_grandeur.py`) checks for
it, so that installer is not the path for this fork.

This fork's key lives **outside the repository**, at
`aidangerzone/nass-ioniq6-signing/` (alias `ioniq6`, RSA 2048, SHA256withRSA, 30 years);
that directory's `README.txt` has the certificate digests and the exact commands. It is
deliberately not in the tree, and `.gitignore` covers `*.jks` as a second line of defence.

```sh
BT="$ANDROID_HOME/build-tools/36.0.0"
SD=../nass-ioniq6-signing
$BT/zipalign -p -f 4 build/N-Active-Sound-Studio-Ioniq6-unsigned.apk build/aligned.apk
$BT/apksigner sign --ks "$SD/ioniq6-release.jks" --ks-key-alias ioniq6     --ks-pass "file:$SD/.storepass" --key-pass "file:$SD/.keypass"     --min-sdk-version 19     --v1-signing-enabled true --v2-signing-enabled true     --v3-signing-enabled false --v4-signing-enabled false     --out build/N-Active-Sound-Studio-Ioniq6.apk build/aligned.apk
```

Two things bite here:

- **`--ks-pass` and `--key-pass` cannot share one `file:`.** apksigner consumes one line
  per field, so pointing both at the same single-line file fails with
  `end of file reached in …`. Two files, or two lines.
- **v1 (JAR) signing is the only scheme API 19 understands.** A v2/v3-only APK installs on
  nothing here. Check it, every time, before going near the car:

```sh
$BT/apksigner verify --verbose --min-sdk-version 19 build/N-Active-Sound-Studio-Ioniq6.apk
# Verified using v1 scheme (JAR signing): true
```

Android will not update an installed app with one signed by a different certificate, so
once this is on the unit, that keystore is the only way to ship an update — back it up.
Losing it means uninstalling first, which drops the saved selection and installed packs.

---

## 4. Package it for NEMESIS

```sh
python3 packaging/ioniq6/build_package.py     --apk build/N-Active-Sound-Studio-Ioniq6.apk     --packs build/packs     --out build/ioniq6.activesound-0.11.0.zip
```

The descriptor is NEMESIS 1.17's `version=1.2` form, `id=ioniq6.activesound`, with
`os=CEEV.USA.*.V015.012.260507` so `nemesis compat` gives a straight verdict. Run that
verdict before anything else:

```sh
nemesis compat build/ioniq6.activesound-0.11.0.zip
```

### LivePatch

There is **one** package and it is the LivePatch form. `[file.1]` mounts the APK at
`/system/app/NActiveSoundStudio.apk` through LivePatch's stock-directory overlay:

```
[file.1]
target=/system/app/NActiveSoundStudio.apk
source=app/N-Active-Sound-Studio-Ioniq6.apk
```

So `/system` is never written, `nemesis livepatch status` lists the target, and uninstall
unmounts it at the next reboot with no backup to restore. The app becomes a system app,
which costs nothing today and matters if a later version ever wants
`ITM_HSCANService.getCarSpeed` — that getter enforces
`com.hkmc.permission.AUTOMOTIVE_STATE`, which only a system app is granted. The sound packs
are not in the overlay; they are ordinary files the postinstall hook places on `/storage`.

What is not settled, stated plainly:

- **Whether this unit's package manager accepts a `/system/app` APK signed with a non-OEM
  key at scan time is not verified.** If it refuses, the app simply will not appear, and
  the fallback is an `[app.0]` `pm install` descriptor instead of `[file.1]` — NEMESIS
  clears `sys.boot_completed` for that one call so the OEM signer allowlist does not reject
  it. That descriptor is in this repository's history; it is deliberately not shipped,
  because two packages for one app name invite installing both, which will not resolve.
- The first boot after install runs dexopt on the APK, so that boot is slower.
- `pm uninstall` is not involved, so `/data/data/com.grandeur5w.activesound` outlives an
  uninstall. Delete it by hand to clear profiles and presets.

`packaging/ioniq6/NEMESIS.data` carries a commented template for `[patch.N]` and `[prop.N]`,
so a later change that needs a stock file or a boot property is added there rather than in a
hook. **A hook must never write a LivePatch target: LivePatch owns what is mounted on it.**
The two hooks this package does have only copy packs to `/storage` and remove them.

Keep safe mode in reach: a USB stick holding `NEMESIS.emergency`, or
`nemesis livepatch safe on`, brings the next boot up fully stock.

---

## 5. Check the unit before installing

```sh
python3 tools/ioniq6_probe.py --out build/ioniq6-probe.json
```

Read-only: `adb shell` with read-only commands, `adb pull`, `adb get-state`. It pushes
nothing, sets no property, starts no service, reboots nothing, and calls no vehicle setter.

It reports PASS or FAIL for the pinned identity, the framework hashes, the two services, the
`hscan_mux` socket, the NEMESIS version and the spec step, and prints the GEN3 flag. If
identity or framework fails, the app will refuse to read the car by design — a firmware
update is the usual reason, and then both `Ioniq6CeevV015` and the probe's tables have to be
updated from the new image.

---

## 6. What still has to be confirmed in the car

Nothing below could be settled from the firmware alone.

1. **The OEM mix route opens.** The classes, fields and constants are all present and the
   spec step passes, but no one has called `createStreamType` on this unit. The app logs
   `oem_mix_config` and `oem_mix_volume_group` with the group it actually read; if that is
   not 6, the pin in `OEM_MIX_CEEV` is wrong for this car and the route will refuse to open
   rather than play somewhere unexpected.
2. **Which speakers position 6 reaches.** On the Grandeur it is a front/rear candidate. The
   NEMESIS `engine_sound` reference package, written for this same `260507` build, notes
   that on this spec `POSITION_FRONT_REAR` is every speaker.
3. **Volume behaviour.** As on the Grandeur, the level follows the navigation guidance
   volume, so changing guidance volume changes the sound. Use the app's master volume.
4. **`getAccelPdlVal` scaling.** It should already be a percent. The NEMESIS reference
   package documents it as `CR_Vcu_AccPedDep_Pc * 0.3921568627`. Confirm 0 % released and
   near 100 % flat out before trusting the shift thresholds.
5. **`getCylPrsrVal` units.** Published as `brakeBar` with
   `brake_physical_calibration_verified` false. It is a cylinder pressure, not the parking
   brake switch, but the scale is unverified. Nothing in the sound depends on it yet.
6. **The gearbox feel.** The ratios and thresholds are a first guess.
7. **The selector codes other than P/D/N/R.** `getGearPosition` reports
   `P0 B1 ECO2 D5 N6 R7` on this build. The adapter drives **B as D**, so one-pedal mode
   makes sound; **ECO (2) and anything unexpected are treated as not engaged**, so the
   sound stops. If the diagnostics show `selector_raw: 2` while the car is actually
   driving, map 2 to `SEL_DRIVE` in `readSelector` the same way B is mapped. The
   diagnostics publish `selector_raw`, `selector_published` and `selector_b_driven_as_d`
   precisely so this can be read off the unit instead of guessed.
8. **The GEN3 function codes.** `Ioniq6EvInput` counts every function code it sees on
   `hscan_mux` and publishes the histogram as `hscan_functions` in the diagnostics and the
   runtime log. That survey, matched against the vehicle's own decoder ring, is what would
   let a later version decode pedal and gear from the frames directly and drop two of the
   binder pollers.

The app's **Save vehicle compatibility information** button on the storage screen writes a
report with all of this in it.

---

## 7. Sending it upstream

Upstream has stopped development — the maintainer's car was written off — and invites forks.
If you do open a pull request, `pull_request_template.md` asks for the vehicle, the firmware
and the test results. Do not attach firmware images, a VIN, or trip data.
