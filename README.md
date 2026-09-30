# Zas key board

<div align="center">
  <img src="app/src/main/res/drawable/zaswix_logo.png" width="120" height="120" style="border-radius: 24px; box-shadow: 0 4px 20px rgba(56, 189, 248, 0.4);" alt="Zas key board Logo"/>
  <h2>Zas key board</h2>
  <p><b>High-performance, gesture-driven Android keyboard built with Jetpack Compose</b></p>
  <p>4-Corner Swipe Gesture Typing • Full Termux Support • Glassmorphism UI • Real-time Voice Typing • Live In-Keyboard Translation • Floating Window • Dynamic Country Localization</p>
  
  <p>
    <a href="https://github.com/iyuji9041-ops"><img src="https://img.shields.io/badge/Author-Zaswix-38BDF8?style=for-the-badge&logo=github" alt="Zaswix GitHub"></a>
    <img src="https://img.shields.io/badge/Platform-Android_7.0+-3DDC84?style=for-the-badge&logo=android" alt="Android">
    <img src="https://img.shields.io/badge/UI-Jetpack_Compose-4285F4?style=for-the-badge&logo=jetpackcompose" alt="Compose">
    <img src="https://img.shields.io/badge/License-GPLv3-yellow.svg?style=for-the-badge" alt="GPLv3">
  </p>
</div>

---

## ❤️ Credits & Acknowledgements

This project draws deep inspiration from the pioneering work of **Julien Olivain ([@Julow](https://github.com/Julow))**, creator of the acclaimed **[Unexpected-Keyboard](https://github.com/Julow/Unexpected-Keyboard)**.

### Attribution to Unexpected Keyboard
- **4-Corner Gesture Concept:** The genius 4-corner directional swipe layout (accessing numbers, punctuation, modifiers, and code symbols directly from the main letter keys without opening sub-menus) was conceived and created by Julien Olivain.
- **Terminal Key Placement:** The keyboard ergonomics for programmers (including `Ctrl`, `Alt`, `Esc`, `Tab`, and arrow keys) follow the principles pioneered in Unexpected Keyboard.
- **License Compliance:** In accordance with the open-source spirit and GNU General Public License (GPLv3), full credit is attributed to the original design and conceptual work of the Unexpected Keyboard project.

---

## 🚀 Key Features

- ⚡ **Pure Jetpack Compose Architecture:** Modern, declarative, reactive keyboard pipeline built from the ground up using Jetpack Compose with custom hardware-accelerated Canvas rendering (zero lag, zero jank).
- 💎 **Glassmorphism Material 3 UI:** Frosted obsidian canvas (`#090B10`), translucent cards, Electric Ice Cyan accents (`#38BDF8` / `#0284C7`), soft slate/silver text, and zero red colors.
- 🎙️ **Real-Time Voice-to-Text:** Live dictation streams words directly into your active text field in real-time as you speak. Works 100% offline if your Android system has an offline speech pack installed.
- 🌐 **In-Keyboard Live Translator:**
  - Type directly into the keyboard translation buffer.
  - Automatic language detection to 8+ languages (English, Hindi, Urdu, Bengali, Spanish, French, etc.).
  - 1-tap "Insert ➔" directly writes the translated text into your chat or document without needing copy-paste.
- 🌍 **Dynamic Country / Locale Adaptation:**
  - **India:** Spacebar shows `English (IN)` and automatically sets `₹` (Rupee) on key 4, key r, and numpad `+`.
  - **USA:** Spacebar shows `English (US)` with `$` currency.
  - **UK / Europe:** `English (UK)` with `£`, Europe with `€`.
- ⏱️ **Universal Text Expansion & Short Macros:**
  - Works universally across all apps, WebViews, and terminal emulators like **Termux**!
  - Built-in shortcuts: `;date` (current date), `;time` (current time), `;sh` (`#!/bin/bash\n`).
  - Create custom shortcuts with or without `;` (e.g. `omw` -> `On my way!`, `email` -> `user@example.com`).
- 🪟 **Floating Keyboard Window:**
  - 1-tap toggle to detach the keyboard into a compact, draggable floating window with position clamping.
- ★ **Custom Symbols & Kaomoji Pack Manager:**
  - Create your own **custom-named packs** (e.g. *Gaming*, *Kaomoji*, *MathX*, *Shortcuts*).
  - Add your favorite symbols and kaomoji faces directly to individual packs from the home screen.
- 💻 **Termux & Linux Terminal Ready:**
  - Native hardware keystroke dispatch with true `KEYCODE_CTRL_LEFT` and `KEYCODE_ALT_LEFT` modifier down/up events.
  - Works seamlessly with Termux terminal shortcuts (`Ctrl+C`, `Ctrl+D`, `Ctrl+Z`, `Ctrl+L`, `Ctrl+R`, `Tab` completion, `Esc` in Vim/Nano).
- ↩️ **Universal 20-Step Undo / Redo:**
  - Dispatches hardware `Ctrl+Z` and `Ctrl+Shift+Z`/`Ctrl+Y` shortcuts with full modifier down/up sequences.
- 🧮 **Live Math Calculator Engine:**
  - Evaluates math expressions (e.g. `12*8=`, `sqrt(144)=`) and shows an in-bar chip to replace the expression with the answer in one tap.
- 🔤 **Unicode Font Styler Engine:**
  - Converts text on-the-fly into stylized Unicode (Bold, Italic, Script, Double-Struck, Fraktur, Monospace).

---

## 📁 Project Directory Structure

```
wise-curie/
├── app/
│   ├── build.gradle.kts           # App configuration, applicationId (com.zaswix.edition), SDK versions
│   ├── proguard-rules.pro         # Proguard optimization rules
│   └── src/main/
│       ├── AndroidManifest.xml    # IME service declaration, speech & internet permissions
│       ├── res/
│       │   ├── drawable/          # Vector icons, launcher assets, and Zaswix logo (zaswix_logo.png)
│       │   ├── values/            # strings.xml (App name "Zas key board", subtypes), colors, themes
│       │   └── xml/
│       │       └── method.xml     # Input method declaration & subtypes (en_IN, en_US, en_GB, en)
│       └── java/com/example/
│           ├── MainActivity.kt           # Glassmorphism Onboarding, Live Sandbox, Settings, Compass Tutorial & Policy
│           ├── ComposeKeyboardService.kt # Core Android InputMethodService pipeline, live voice, macros & lifecycle
│           ├── KeyboardUI.kt             # Compose Canvas keyboard layouts, responsive keys & corner swipe gestures
│           ├── KeyboardTheme.kt          # Color palettes, theme definitions & SharedPreferences storage
│           ├── MacroEngine.kt            # Universal text expansion engine (works across all apps & Termux)
│           ├── VoiceInputHelper.kt       # Native Android SpeechRecognizer with real-time live typing
│           ├── TranslatorHelper.kt       # In-keyboard live translation via Google Translate API
│           ├── CustomSymbolsManager.kt   # Dynamic custom symbol packs & kaomoji storage
│           ├── CustomSymbolsPicker.kt    # Dedicated symbol picker UI with custom tabs
│           ├── MathCalculatorEngine.kt   # Live inline math evaluator
│           ├── UnicodeFontConverter.kt   # Monospace, Bold, Script & mathematical font styler
│           ├── ClipboardHistoryHelper.kt # Local secure clipboard history with password field guard
│           ├── CaseConverter.kt          # Instant uppercase / lowercase / title case switcher
│           ├── SwipeModifier.kt          # 9-direction swipe sensor & drag gesture handler
│           └── ui/theme/                 # Material 3 Glassmorphism theme, typography & Color palette
├── gradle/wrapper/                # Gradle wrapper binaries
├── build.gradle.kts               # Root Gradle build script
├── settings.gradle.kts            # Project include settings
├── README.md                      # Documentation, credits & build guide
└── .gitignore                     # Git ignore rules (strictly protecting keystores & secrets)
```

---

## 🔒 Privacy & Transparency Policy

1. **100% Zero Data Collection:**
   Zas key board does NOT collect, store, track, or upload any personal data, keystrokes, passwords, or clipboard history. Everything remains strictly on your local device.
2. **Microphone & Voice Typing:**
   Microphone access is used strictly on-demand when you tap the mic icon for voice typing. Audio is converted to text in real-time and is NEVER recorded, saved, or uploaded to any private server. Works 100% offline when on-device speech packs are installed.
3. **Live Translation Notice:**
   In-keyboard translation utilizes the Google Translate API and requires an active internet connection. We do not store your translation data, but translation queries are routed securely to Google's translation servers.

> 📖 **Full Policy Document:** Read our comprehensive [Privacy Policy & Terms of Service](PRIVACY_POLICY.md) for complete details on local storage, data minimization, and permissions.

---

## 🛠️ Building & Running Locally

### Prerequisites
- Android Studio Ladybug / Meerkat (or newer)
- JDK 17
- Android SDK 36 (minSdk 24)

### Clone & Build via Command Line
```bash
# Clone the repository
git clone https://github.com/iyuji9041-ops/Zas-key-board.git
cd Zas-key-board

# Build the Optimized Release APK (R8/ProGuard minified)
./gradlew assembleRelease

# Or build Debug APK
./gradlew assembleDebug

# Install on a connected Android phone or emulator
./gradlew installDebug
```

The compiled release APK will be generated at:
`app/build/outputs/apk/release/app-release.apk`

---

## 👨‍💻 Developer & Maintainer

- **Developer:** [Zaswix](https://github.com/iyuji9041-ops) (`iyuji9041-ops`)
- **Original Architecture Inspiration:** [Julow (Julien Olivain)](https://github.com/Julow/Unexpected-Keyboard)

---

## 📄 License
This project is distributed under the GNU General Public License v3.0 (GPLv3).
