# N Active Sound Studio - Ioniq 6 fork

This fork adds the **US Hyundai Ioniq 6 (CE1 EV)** Gen5W head unit, part `96560KL200`,
firmware `CEEV.USA.S5W_M.V015.012.260507`, alongside the original Grandeur support.
Start at **[docs/ioniq6-port.md](docs/ioniq6-port.md)**: what was verified from the
firmware, what the EV sound model does, how to build, package for NEMESIS, and what still
has to be confirmed in the car. The upstream project is
[L3V3L-Z3R0/N-Active-Sound-Studio](https://github.com/L3V3L-Z3R0/N-Active-Sound-Studio).

---

# N Active Sound Studio

## 개발 중단 안내 · Development discontinued

N ASS를 찾아주셔서 감사합니다. 교통사고로 차를 폐차하게 되어 개발을 중단했습니다.

현재 버전은 아제라(그랜저)에서만 사용할 수 있습니다. 소스 코드는 GitHub에 공개해 두었습니다. 다른 차종에서 N ASS를 사용하고 싶으시다면 이 저장소를 포크해 해당 차종에 맞게 개발을 이어가 주세요.

Thank you for your interest in N ASS. I’ve stopped development because my car was totaled in a traffic accident.

The current version only supports the Hyundai Azera (Grandeur). I’ve made the source code available on GitHub. If you’d like to use N ASS in another vehicle, you’re welcome to fork the repository and add support for your model.

[한국어](README.md)

With N Active Sound Studio (N ASS), you can build your own engine sound for the Hyundai Grandeur (Azera) and hear it through the factory speakers. Choose an engine and exhaust sound, then mix in turbo whine, a blow-off valve, shift cracks or overrun pops, depending on the selected car. Turn each effect on or off, adjust its volume, and save up to 15 favorite mixes. The sound follows measured engine RPM, accelerator position and gear changes as you drive.

Version **0.11.0** targets the **2020 Grandeur IGPE 3.0 LPI** with a Korean Gen5W head unit, part number `96560G8JA0`, running `IGPE21.KOR.S5W_M.V039.001.260902`. The 600 cars in the sound catalog are choices you can listen to on this Grandeur.

## Install the English edition

Use `N-Active-Sound-Studio-0.11.0-Grandeur-Full-EN.zip`. The maintainer publishes the English package under the `v0.11.0-en` release tag. It includes the signed app and both packs. Use a USB drive with NEMESIS Manager, or install to the head unit’s internal storage from a computer with ADB. [English release](https://github.com/L3V3L-Z3R0/N-Active-Sound-Studio/releases/tag/v0.11.0-en) · [Installation guide](https://github.com/L3V3L-Z3R0/N-Active-Sound-Studio/blob/v0.11.0-en/docs/grandeur-install.en.md)

The official Korean and English editions share the app ID, signing certificate and packs. You can install either edition over the other and keep your profiles and presets.

## Set the volume

The Grandeur plays N ASS through the factory navigation guidance volume channel. Changing the guidance level in the navigation settings also changes how loud N ASS sounds. To keep route instructions at your usual level, use the app’s master volume to adjust the engine and exhaust together. A dedicated output channel with independent volume control is under investigation.

## Choose a sound

Select a brand and a car. The main screen shows its picture and specifications. Open **Sound configuration** to see the available choices. The default configuration appears first, followed by Sound Type 01 and Sound Type 02. The full release has **39 brands, 600 cars and 1,774 sound configurations**.

- **Engine and exhaust** have independent power and volume controls. Preview either channel on its own. When more than one recording is available, select it by number.
- **Interior and exterior sound** change the balance between the engine, exhaust and transmission. Cars with matching data also use different filters and reverb.
- **15 presets** store the car, sound configuration, effects and master volume. Tap a saved preset on the main screen to recall it and turn the sound on.
- **Effects** include turbo spool, blow-off, backfire, overrun pops and burbles, anti-lag, shift crack, transmission whine, supercharger whine, the rev limiter and EV motor/reverse sounds. Availability depends on the car and its sound configuration. Each effect has its own controls and reset button. For example, you can change how often overrun pops fire and how long a burst lasts. Turbo and supercharger effects respond to RPM and pedal input.

## Try REV while parked

Stop the car and select P or N, then turn on REV mode. The simulated engine idles at 680 RPM. Hold REV for 60% throttle and automatic shifts, release it to coast, or hold REV Brake for faster deceleration. You can compare shift sounds and overrun settings without driving.

## Build from source

Install Python 3.9 or later, JDK 17 or later, Android SDK Platform 19, Android SDK Build-Tools with aapt2 and D8, and Android NDK r25c. Set `JAVA_HOME` and `ANDROID_HOME` and run the following from the project directory.

```sh
git fetch origin tag v0.11.0-en
git switch --detach v0.11.0-en
python3 build.py --language en
```

The default source build generates a small catalog for a fictional **Studio Coupe 01**, with synthesized idle, acceleration and deceleration recordings for both engine and exhaust. It writes an unsigned APK to `build/Studio-unsigned.apk` and the two matching packs to `build/packs/`. The Korean interface is the default when you omit the language option. Use Android SDK zipalign and apksigner when preparing your own signed release.

To check vehicle profiles, saved selections, REV controls and the generated catalog, put `java` and `javac` on your path and run these checks.

```sh
python3 tests/check_runtime.py
python3 -m unittest discover -s demo
```

### Build with your own catalog

If you maintain a catalog, pass its embedded assets directory to the builder. Its audio pack and screen data pack must match the names and hashes recorded in the APK.

```sh
python3 build.py --language en --assets ./owner-inputs/assets --output ./build/full/Studio-unsigned.apk
```

On the head unit, the app reads these packs from `/storage/upgrade/active-sound/packs` or `/storage/usb0/ActiveSound/packs`.

## Add another vehicle

Developers are welcome to add support for ICE, electric and hybrid vehicles in their forks. Start with the compatibility report in the app’s storage screen and the vehicle profile used by the Grandeur. If you want your changes in the main project, open a pull request against `main` with the vehicle, firmware and test results. The maintainer reviews and merges the change. [Vehicle contribution guide](https://github.com/L3V3L-Z3R0/N-Active-Sound-Studio/blob/v0.11.0-en/CONTRIBUTING.en.md)
