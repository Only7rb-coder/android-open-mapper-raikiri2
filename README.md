<h1 align="center">🎮 OpenMapper</h1>

> **Fork notice:** This repository is an independent fork based on [kinou-p/android-open-mapper](https://github.com/kinou-p/android-open-mapper). See [NOTICE](NOTICE) for attribution and [LICENSE](LICENSE) for the retained upstream license. This fork is not affiliated with the upstream author or ASUS.

<p align="center">
  <b>Android gamepad-to-touch mapper powered by Shizuku.</b><br>
  <i>The 100% Free, Modern & Open-Source Alternative to Mantis Gamepad Pro, Panda Gamepad & Octopus.</i><br>
  Map Android-recognized gamepad input to touch events without rooting the device. End-to-end latency has not been benchmarked.
</p>

<p align="center">
  <a href="https://github.com/Only7rb-coder/android-open-mapper-raikiri2/releases/latest"><img src="https://img.shields.io/github/v/release/Only7rb-coder/android-open-mapper-raikiri2?color=00F0FF&label=Latest%20Release" alt="Latest Release"></a>
  <img src="https://img.shields.io/badge/Status-Early%20Development%20%2F%20Beta-yellow.svg" alt="Early Development">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-PolyForm%20Noncommercial-orange.svg" alt="License"></a>
  <img src="https://img.shields.io/badge/Android-8.0%20to%2017-green.svg" alt="Android 8.0 to 17">
  <img src="https://img.shields.io/badge/Root-Not%20Required-blue.svg" alt="No Root Required">
  <img src="https://img.shields.io/badge/CI-GitHub%20Actions-blue.svg" alt="GitHub Actions CI">
  <img src="https://img.shields.io/badge/Ads%20%2F%20Paywall-None-success.svg" alt="No Ads / No Paywall">
</p>

---

> [!WARNING]
> **⚠️ Early Development & Alpha/Beta Notice**
> OpenMapper is actively under **early development**. The repository includes a gamepad mapping engine and in-game HUD editor, but runtime behavior can vary by Android release, ROM, Shizuku state, input device, and game. Physical-device coverage is not claimed.
> 
> If you encounter any bugs, controller recognition issues, or have ideas for improvements, please feel free to [**Open an Issue on GitHub**](https://github.com/Only7rb-coder/android-open-mapper-raikiri2/issues) with your device model, controller model, and Android version!

---

## ⚡ Quick Start & Installation

**Shizuku is currently required for injection.** Shizuku can be started on-phone on supported Android versions or through ADB from a computer. Root detection and a root-backed touch injector are not yet implemented; having root does not currently bypass the Shizuku requirement.

### Step 1: Download the App
1. Go to the [**Latest Releases**](https://github.com/Only7rb-coder/android-open-mapper-raikiri2/releases/latest) page.
2. Download and install **`OpenMapper-vX.X.X.apk`** on your Android device.

---

### Step 2: Install & Start Shizuku (Required)
OpenMapper requires **Shizuku** to inject touch events into games with high-speed `shell` privileges without requiring root.

1. **Install Shizuku** on your phone:
   - 🐙 [**Download APK from Shizuku GitHub Releases**](https://github.com/RikkaApps/Shizuku/releases) *(Direct APK)*
   - 🌐 [**Shizuku Official Website & Documentation**](https://shizuku.rikka.app/)
   - 🏪 [**Shizuku on Google Play Store**](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api)

2. **Start Shizuku** using **Option A** (Phone only) or **Option B** (PC Cable):

#### 📱 Option A: 100% On Phone (Android 11+ • No PC Needed)
1. Go to *Settings* ➔ *About Phone* ➔ Tap **Build Number** 7 times to unlock **Developer Options**.
2. In *Developer Options*, enable **Wireless Debugging**.
3. Open the **Shizuku** app, tap **Pairing** (enter code from notification), then tap **Start**.

#### 💻 Option B: Via Computer (USB Cable • Android 8.0+)
1. Enable **USB Debugging** in *Developer Options*.
2. Connect your phone to your PC with a USB cable.
3. Open a terminal / command prompt on your PC and run:
   ```bash
   adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh
   ```

> 💡 *Once started, Shizuku remains active in the background until your phone is rebooted.*

---

### Step 3: Launch OpenMapper
1. Connect your controller (Bluetooth or USB-C OTG): Xbox, PlayStation, Switch Pro, 8BitDo, Razer Kishi, etc.
2. Open **OpenMapper** and grant:
   - **Shizuku Permission** (Click *Authorize*).
   - **Display Over Other Apps** (Overlay permission).
3. Select your game profile (e.g., *CoD Mobile*, *Warzone*, *PUBG*, *Genshin*).
4. Tap **🚀 LAUNCH OVERLAY & MAPPING**.

---

### Step 4: Customize Controls in Game
1. Launch your game.
2. Swipe the **side handle 🎮** on the edge of the screen to open the fullscreen HUD Editor.
3. Drag and position buttons directly over your game's touchscreen controls.
4. Tap **💾 Save** and enjoy full gamepad controls!

---

## ✨ Key Features & Highlights

### 🏎️ High-Performance Mapping Engine
  - **Linux input event processing**: Reads Android/Linux input event streams and maps events to injected touch actions. No end-to-end latency benchmark is published.
  - **Configurable engine polling loop**: The source clamps configured polling to 30–240 Hz; achieved rates vary by device and workload and have not been benchmarked here.
  - **Seamless 360° Camera**: Dual-pointer handoff technology eliminating screen edge locks and angle snapping during continuous 360° rotations.
  - **Dynamic Flick & Boost Curve**: Micro-precision center deadzone combined with instant 180° turn acceleration at outer stick reach.
  - **Twin-Stick Right Stick Mode**: Turn the right stick into a second on-screen joystick (direction × deflection × radius) instead of a swipe camera, for twin-stick and MOBA-style games.
  - **Optional exclusive input capture**: Attempts to grab the evdev device through Shizuku; availability depends on device permissions and kernel support, and grab failure is not yet surfaced as a reliable UI status.
  - **Injection recovery**: Rejected touch events now trigger a best-effort whole-gesture cancellation and clear local pointer state. This does not replace device-side verification of Shizuku injection behavior.

### 🎯 Tactical Assists & Aim Enhancements
  - **Organic Jiggle Strafe**: Automated left/right dodge patterns during weapon fire with randomized feints and humanized timing variations.
  - **Vertical Anti-Recoil**: Smooth automated pull-down compensation with configurable speed (0.1x – 10.0x) and dedicated ADS-Only mode.
  - **Rotational Aim Assist (RAA) Keep-Alive**: Micro-dithering ensures in-game aim assist rotational tracking remains active even when stationary.
  - **Controller Rumble & Recoil**: Dynamic physical gamepad vibration with continuous firing recoil pulses and mechanical reload double-pulses.
  - **Controller Gyro Aim**: Tilt a DualSense, Switch Pro or similar controller to fine-tune the camera (Android 12+), with LT-hold or always-on activation, sensitivity and smoothing.

### 🪟 In-Game HUD & Key Customization
  - **In-Game Floating HUD Editor**: Retractable side-drawer to drag, scale, and test button mappings live without leaving your match — press a physical button in the editor to learn it.
  - **Floating Quick-Menu Bubble**: Optional draggable bubble that opens the quick menu without the edge handle, handy with gesture navigation.
  - **Two-Button Combos**: Bind a HUD action to a chord such as `R1+X` right from the editor — more on-screen actions than the controller has buttons.
  - **Virtual Cursor Mode (`L3+R3`)**: Drive an on-screen pointer with either stick and tap with `A` to use menus, shops and dialogs without placing a HUD button on every item. Speed is adjustable in game with the D-pad or from the profile editor (0.25x – 5x) and saved per profile.
  - **Special Button Roles**: One-tap assignment for *Primary Fire*, *Reload Magazine*, and *ADS Scope* with dedicated sensitivities.
  - **Multi-Profile Management**: Create, duplicate, rename, backup, and export custom mappings for any game.
  - **Per-Profile Game Package**: Tag a profile with a game's package from a built-in app picker, so it is obvious which mapping belongs to which game.
  - **Multi-Language UI**: Full English, French, Spanish, Portuguese and Hebrew translations, switchable from the home screen.

### 🌐 Cloud Community & Hardware Diagnostic
  - **1-Click Community Hub**: Search, download, and vote on community-made game presets backed by Cloudflare D1 edge database.
  - **Hardware Diagnostic Suite**: Real-time analog stick visualizer, 3-second automated drift test, circularity error check, and polling rate (Hz) monitor.
  - **In-App Auto-Updater**: Direct background detection and 1-tap installation of new GitHub releases directly within the app.
  - **In-App Bug Report**: One-tap report with app version, device/ROM, Shizuku status, connected controllers, active profile and a bounded log — built from a strict whitelist, so no device token or signing secret can leak.

---

## 🗺️ Roadmap & Planned Features

See [**TODO.md**](TODO.md) for the current feature backlog. It includes shipped items for historical traceability; MOBA-style aim controls and two-button combos are already implemented, not upcoming.

### Controller validation status

Raikiri II compatibility has **not** been verified for USB-C, 2.4 GHz receiver, or Bluetooth transport. The shipped verified-controller registry is intentionally empty; no Raikiri II hardware identifiers or transport capabilities are claimed. Generic Android/Linux gamepad input handling is implemented, but this is not evidence that a specific controller or transport works on a given device.


---

## 🛠️ Building from Source

```bash
# Clone the repository
git clone https://github.com/Only7rb-coder/android-open-mapper-raikiri2.git
cd android-open-mapper-raikiri2/android

# Run unit tests
./gradlew testDebugUnitTest

# Compile debug APK
./gradlew assembleDebug

# Install on connected device via ADB
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Release builds and signing

The GitHub Release workflow requires the `APP_SECRET` repository/environment secret because the existing Gradle release variant refuses to build without it. Version-tag releases additionally require `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, and `KEY_ALIAS`; set `KEY_PASSWORD` too if the key password differs from the store password. The workflow verifies the APK signature with `apksigner` before publishing and refuses to publish unsigned version-tag releases. A manually dispatched artifact-only build on a non-tag ref may be unsigned and is not published as a GitHub Release. Unsigned APKs do not establish publisher authenticity. See [REFACTOR_PLAN.md](REFACTOR_PLAN.md) for the staged architecture plan and Raikiri II capture requirements.

### Android 17 (API 37) support

OpenMapper compiles and targets Android 17 (API 37) while keeping `minSdk` 26 (Android 8.0). All system interactions (input injection, overlays, foreground service, Bluetooth/USB/InputDevice, WindowInsets, permissions, Shizuku binder paths) are audited for API 37 with version-gated code (`Build.VERSION.SDK_INT >= 37`) and clean fallbacks. CI builds, lints, and tests against API 37 on every push and PR; the debug APK is uploaded as a workflow artifact on every green run.

### Automated verification

GitHub Actions run [#18](https://github.com/Only7rb-coder/android-open-mapper-raikiri2/actions/runs/52446232465) at commit `b521fff256c0a8a046a29ea04c29e209baa4af8b` passed backend tests (49 tests across 4 files), `npm audit --audit-level=moderate` (zero vulnerabilities), Android JVM unit tests, `assembleDebug`, and Android lint. The run uploaded the `openmapper-debug-apk-18` artifact; it is retained through **2027-01-12**. To download it, open the Actions run above and choose the `openmapper-debug-apk-18` item under Artifacts, or use GitHub CLI while authenticated to this private repository:

```bash
gh run download 52446232465 --repo Only7rb-coder/android-open-mapper-raikiri2 --name openmapper-debug-apk-18
```

The downloaded `app-debug.apk` SHA-256 is `d786c72dc3f58b2fbe3d423f057631d0d8f80de1a8cfa1d26b4047d884c4414c`. These are CI build results only: no emulator, physical-device, Shizuku, live-backend, or controller end-to-end validation is implied.

After the reliability changes in this working copy, local verification also passed with Android SDK 34 and JDK 17: `./gradlew lintDebug testDebugUnitTest assembleDebug --no-daemon`. The JVM test reports contain 426 tests with zero failures; `apksigner` verified the generated debug APK's v2 signature. No emulator, physical-device, Shizuku, or controller test was run. The locally built APK SHA-256 is `9d177d4ef8c24ddbd22b8f3285e04fbbeaa8732ed53ad08509df4d7b617648e4`.

---

## ⚖️ Legal Disclaimer & Trademarks

- **Independent Open-Source Project**: OpenMapper is a community-driven project for personal, non-commercial use. It is not affiliated with, endorsed, or sponsored by Activision, Tencent, HoYoverse, Krafton, or any other game publisher.
- **Trademarks**: All game titles, trademarks, and logos (*Call of Duty: Mobile*, *PUBG*, *Genshin Impact*, *Mantis Gamepad Pro*, *Panda*, *Octopus*, etc.) belong to their respective owners.
- **Responsibility**: Use of this tool is at the user's sole discretion and responsibility.

---

## 📄 License

This project is licensed under the [**PolyForm Noncommercial License 1.0.0**](LICENSE) (Free for personal, non-commercial and educational use. Commercial exploitation and resale are strictly prohibited).
