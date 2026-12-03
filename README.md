# N 액티브 사운드 스튜디오 - 아이오닉 6 포크

이 포크는 기존 그랜저 지원에 **미국형 현대 아이오닉 6(CE1 EV)** Gen5W 헤드유닛(품번
`96560KL200`, 펌웨어 `CEEV.USA.S5W_M.V015.012.260507`)을 추가합니다. 자세한 내용은
**[docs/ioniq6-port.md](docs/ioniq6-port.md)** 에 있습니다. 원본 저장소는
[L3V3L-Z3R0/N-Active-Sound-Studio](https://github.com/L3V3L-Z3R0/N-Active-Sound-Studio).

---

# N Active Sound Studio

## 개발 중단 안내 · Development discontinued

N ASS를 찾아주셔서 감사합니다. 교통사고로 차를 폐차하게 되어 개발을 중단했습니다.

현재 버전은 아제라(그랜저)에서만 사용할 수 있습니다. 소스 코드는 GitHub에 공개해 두었습니다. 다른 차종에서 N ASS를 사용하고 싶으시다면 이 저장소를 포크해 해당 차종에 맞게 개발을 이어가 주세요.

Thank you for your interest in N ASS. I’ve stopped development because my car was totaled in a traffic accident.

The current version only supports the Hyundai Azera (Grandeur). I’ve made the source code available on GitHub. If you’d like to use N ASS in another vehicle, you’re welcome to fork the repository and add support for your model.

[English ↓](#english)

N Active Sound Studio(N ASS)는 현대 그랜저(해외명 아제라·Azera)의 순정 스피커로 나만의 엔진 사운드를 만드는 Gen5W용 Android 앱입니다. 엔진음과 배기음을 고른 뒤 터보 회전음, 블로오프음, 변속 크랙, 팝앤뱅 등 차종에서 제공하는 효과를 원하는 만큼 섞을 수 있습니다. 각 효과를 따로 켜거나 끄고 음량을 맞춘 뒤, 마음에 드는 조합은 15개 프리셋에 저장하세요. 주행 중에는 실제 RPM과 가속 페달, 변속 단수에 맞춰 소리가 변합니다.

현재 **0.11.0**에서 공식 지원하는 차량은 **2020년형 더 뉴 그랜저 IGPE 3.0 LPI**입니다. 기준 헤드유닛은 Gen5W V039, 품번은 `96560G8JA0`입니다.

## 그랜저에 설치하기

한국어판과 영문판 모두 전체 음원팩과 화면 데이터팩이 들어 있습니다. USB는 NEMESIS Manager로, 차량 내장 저장소는 PC의 ADB 설치기로 설치할 수 있습니다. [한국어 전체판](https://github.com/L3V3L-Z3R0/N-Active-Sound-Studio/releases/tag/v0.11.0) · [영문 전체판](https://github.com/L3V3L-Z3R0/N-Active-Sound-Studio/releases/tag/v0.11.0-en) · [설치 안내](docs/grandeur-install.md)

## 음량은 어디서 조절하나요?

현재 그랜저에서는 **순정 내비게이션의 안내 음량 채널**로 N ASS 소리를 출력합니다. 순정 내비에서 안내 음량을 줄이면 앱 소리도 함께 작아집니다. 길안내는 평소 음량으로 두고 N ASS 소리만 바꾸려면 앱 메인 화면에서 **전체 음량**을 조절하세요.

안내 음량과 별개로 사운드를 출력하고 조절할 수 있도록 **N ASS 전용 오디오 채널**도 연구하고 있습니다.

## 사운드 설정

브랜드와 차종을 고르면 해당 차량의 사진, 제원, 사운드 구성을 볼 수 있습니다. 사운드 구성 메뉴에는 그 차종에서 쓸 수 있는 **기본**, **사운드 타입 01**, **사운드 타입 02**가 이 순서로 표시됩니다. 처음에는 기본 구성으로 들어보고, 같은 차의 다른 음색이 궁금하면 타입을 바꿔 들어보세요.

- **엔진음과 배기음**은 따로 켜고 끌 수 있고 음량도 각각 조절할 수 있습니다. 한쪽 소리가 너무 튀면 그 채널의 **미리 듣기**로 음원을 비교해 보세요. 같은 차종에 여러 음원이 있으면 번호로 골라 쓸 수 있습니다.
- **실내음과 실외음**은 같은 차량을 안에서 들을 때와 밖에서 들을 때의 차이를 재현합니다. 선택한 카탈로그에 맞춰 엔진·배기·변속기 소리의 비율이 바뀌고, 해당 데이터가 있으면 필터와 잔향도 적용됩니다.
- **프리셋**은 15개입니다. 차량과 사운드 구성, 효과 설정, 전체 음량을 함께 저장합니다. 메인 화면에서 저장한 번호를 누르면 그 설정으로 사운드가 켜집니다.

### 효과음

앱에서 다루는 효과는 10종입니다. 터보 회전음, 블로오프음, 백파이어음, 팝앤뱅·감속 버블링, 안티랙, 변속 크랙, 변속기 와인음, 슈퍼차저 회전음, 리미터, 전기차 모터·후진음이 있습니다. 선택한 차종에 음원이 있는 효과를 개별적으로 켜거나 끄고, 음원과 음량, 강도를 바꿀 수 있습니다.

터보 회전음은 RPM과 페달 값으로 과급이 차오르는 느낌을 냅니다. 팝앤뱅은 페달을 놓았을 때 얼마나 자주 터질지와 한 번 터지기 시작하면 얼마나 오래 이어질지를 따로 정할 수 있습니다. 팝앤뱅과 백파이어가 매번 똑같이 들리지 않도록 재생 간격과 세기에도 변화를 줬습니다. 한 효과만 원래 설정으로 돌리려면 그 효과 카드의 초기화 버튼을 누르세요.

### 주차 중에 들어보는 REV 모드

설정을 조금 바꿀 때마다 차를 움직일 필요는 없습니다. 차속이 0이고 기어가 P 또는 N일 때 **REV 모드**를 켜면 680 RPM의 가상 공회전음부터 들을 수 있습니다. **REV**를 누르고 있으면 가상 페달 60%로 가속하면서 자동으로 변속합니다. 손을 떼면 서서히 감속하고, **REV Brake**를 누르면 더 빠르게 감속합니다. 변속 크랙이나 페달을 놓을 때의 배기음을 비교할 때 쓸 수 있습니다.

## 공개 데모와 전체 카탈로그

공개 소스를 그대로 빌드하면 **Studio Coupe 01** 한 대가 들어갑니다. 빌드 과정에서 엔진음과 배기음을 직접 합성하며, 두 채널에 공회전·가속·감속 음원이 각각 하나씩 들어갑니다. 데모 음원을 따로 내려받을 필요는 없습니다.

별도로 관리하는 전체 카탈로그에는 **39개 브랜드, 600개 차종의 음색, 1,774개 사운드 구성**이 있습니다. 여기서 600개 차종은 사운드 선택 화면에서 고를 수 있는 차량을 뜻합니다. 효과음까지 들어보려면 해당 음원이 있는 카탈로그를 연결하세요.

## 소스에서 빌드하기

Python 3.9 이상, JDK 17 이상, Android SDK Platform 19, Android SDK Build-Tools(aapt2 및 D8), Android NDK r25c를 사용합니다. `JAVA_HOME`과 `ANDROID_HOME`을 지정한 뒤 프로젝트 폴더에서 실행하세요.

```sh
python3 build.py
```

APK는 `build/Studio-unsigned.apk`에, 데모 음원팩과 화면 데이터팩은 `build/packs/`에 생성됩니다. APK를 배포할 때는 Android SDK의 zipalign과 apksigner를 사용하세요. 기존 설치본을 업데이트하려면 서명 인증서가 일치해야 합니다.

차량 프로필, 설정 복원, REV 동작과 데모 데이터는 PC에서도 테스트할 수 있습니다. JDK의 `java`와 `javac`가 실행 경로에 있어야 합니다.

```sh
python3 tests/check_runtime.py
python3 -m unittest discover -s demo
```

### 자체 카탈로그 사용하기

사용 권한이 있는 카탈로그의 내장 자산 폴더를 `--assets`로 지정하세요.

```sh
python3 build.py --assets ./owner-inputs/assets --output ./build/full/Studio-unsigned.apk
```

이 빌드에는 같은 카탈로그의 `.aspack` 음원팩과 화면 데이터 ZIP이 필요합니다. 두 파일의 이름과 해시는 APK에 기록된 값과 일치해야 합니다. 앱은 헤드유닛의 `/storage/upgrade/active-sound/packs` 또는 `/storage/usb0/ActiveSound/packs`에서 두 팩을 읽습니다. 음원·사진·고지 문서는 해당 카탈로그의 이용 조건에 따라 관리하세요.

## 다른 차량 지원하기

Gen5W 내연기관차(ICE), 전기차(EV), 하이브리드차(HEV) 모두 개발 기여를 환영합니다. 자기 차에 맞는 버전은 이 저장소를 포크해서 개발하면 됩니다. 시작할 때는 앱의 저장소 화면에서 **차량 호환 정보 저장**을 눌러 헤드유닛 품번과 펌웨어부터 확인해 보세요.

전기차라면 차속과 페달로 사운드용 RPM과 가상 변속을 계산할 수 있고, 하이브리드차라면 전기 주행에서 엔진이 켜지는 순간 두 소리를 어떻게 이을지 정할 수 있습니다. 차종별 설정 위치와 테스트 방법은 [차량 지원 기여 가이드](CONTRIBUTING.md)에 정리해 뒀습니다.

공식 앱에도 넣고 싶은 변경이 있으면 `main`을 대상으로 PR을 보내 주세요. 코드와 해당 차량에서 테스트한 결과를 직접 확인한 뒤 병합합니다.

---

## English

With N Active Sound Studio (N ASS), you can build your own engine sound for the Hyundai Grandeur (Azera) and hear it through the factory speakers. Choose an engine and exhaust sound, then mix in turbo whine, a blow-off valve, shift cracks or overrun pops, depending on the selected car. Turn each effect on or off, adjust its volume, and save up to 15 favorite mixes. The sound follows measured engine RPM, accelerator position and gear changes as you drive.

Version **0.11.0** targets the **2020 Grandeur IGPE 3.0 LPI** with a Korean Gen5W head unit, part number `96560G8JA0`, running `IGPE21.KOR.S5W_M.V039.001.260902`. The 600 cars in the sound catalog are choices you can listen to on this Grandeur.

### Install the English edition

Use `N-Active-Sound-Studio-0.11.0-Grandeur-Full-EN.zip`. The maintainer publishes the English package under the `v0.11.0-en` release tag. It includes the signed app and both packs. Use a USB drive with NEMESIS Manager, or install to the head unit’s internal storage from a computer with ADB. [English release](https://github.com/L3V3L-Z3R0/N-Active-Sound-Studio/releases/tag/v0.11.0-en) · [Installation guide](https://github.com/L3V3L-Z3R0/N-Active-Sound-Studio/blob/v0.11.0-en/docs/grandeur-install.en.md)

The official Korean and English editions share the app ID, signing certificate and packs. You can install either edition over the other and keep your profiles and presets.

### Set the volume

The Grandeur plays N ASS through the factory navigation guidance volume channel. Changing the guidance level in the navigation settings also changes how loud N ASS sounds. To keep route instructions at your usual level, use the app’s master volume to adjust the engine and exhaust together. A dedicated output channel with independent volume control is under investigation.

### Choose a sound

Select a brand and a car. The main screen shows its picture and specifications. Open **Sound configuration** to see the available choices. The default configuration appears first, followed by Sound Type 01 and Sound Type 02. The full release has **39 brands, 600 cars and 1,774 sound configurations**.

- **Engine and exhaust** have independent power and volume controls. Preview either channel on its own. When more than one recording is available, select it by number.
- **Interior and exterior sound** change the balance between the engine, exhaust and transmission. Cars with matching data also use different filters and reverb.
- **15 presets** store the car, sound configuration, effects and master volume. Tap a saved preset on the main screen to recall it and turn the sound on.
- **Effects** include turbo spool, blow-off, backfire, overrun pops and burbles, anti-lag, shift crack, transmission whine, supercharger whine, the rev limiter and EV motor/reverse sounds. Availability depends on the car and its sound configuration. Each effect has its own controls and reset button. For example, you can change how often overrun pops fire and how long a burst lasts. Turbo and supercharger effects respond to RPM and pedal input.

### Try REV while parked

Stop the car and select P or N, then turn on REV mode. The simulated engine idles at 680 RPM. Hold REV for 60% throttle and automatic shifts, release it to coast, or hold REV Brake for faster deceleration. You can compare shift sounds and overrun settings without driving.

### Build from source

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

#### Build with your own catalog

If you maintain a catalog, pass its embedded assets directory to the builder. Its audio pack and screen data pack must match the names and hashes recorded in the APK.

```sh
python3 build.py --language en --assets ./owner-inputs/assets --output ./build/full/Studio-unsigned.apk
```

On the head unit, the app reads these packs from `/storage/upgrade/active-sound/packs` or `/storage/usb0/ActiveSound/packs`.

### Add another vehicle

Developers are welcome to add support for ICE, electric and hybrid vehicles in their forks. Start with the compatibility report in the app’s storage screen and the vehicle profile used by the Grandeur. If you want your changes in the main project, open a pull request against `main` with the vehicle, firmware and test results. The maintainer reviews and merges the change. [Vehicle contribution guide](https://github.com/L3V3L-Z3R0/N-Active-Sound-Studio/blob/v0.11.0-en/CONTRIBUTING.en.md)
