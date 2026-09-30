# Privacy Policy & Terms of Service for Zas key board

**Last Updated:** September 30, 2026  
**Application Name:** Zas key board  
**Package Name:** `com.zaswix.edition`  
**Developer:** [Zaswix](https://github.com/iyuji9041-ops) (`iyuji9041-ops`)

---

## 1. Overview & Commitment to User Privacy

**Zas key board** is designed from the ground up to respect your digital privacy and security. As an input method editor (IME), the software handles sensitive input including personal messages, search queries, code snippets, and terminal commands. 

We maintain an unconditional **Zero Data Collection Policy**:
- **No Keystroke Logging:** We do not capture, record, or track individual key presses.
- **No Analytics / Telemetry Trackers:** The application contains zero third-party tracking SDKs, analytics suites, or telemetry beacons.
- **No Background Network Monitoring:** The keyboard does not run any hidden background network services.

---

## 2. Data Storage & Local Persistence

All application states, preferences, and user-generated data are stored **strictly on your local device** within Android's sandboxed private application directories:

1. **User Preferences (`SharedPreferences`):**
   - Active keyboard theme selection (AMOLED Black, Cyber Neon, Slate Dark, Frost Light).
   - Layout adjustments (key height in dp, swipe sensitivity threshold in px, one-handed mode).
   - Dedicated top number row toggle and haptic vibration preferences.
   - Unicode font style settings.

2. **Custom Text Expansion & Short Macros:**
   - User-defined trigger keywords and replacement expansion phrases (e.g. `;email`, `;phone`, or custom abbreviations) are saved locally and never exported.

3. **Custom Symbols & Kaomoji Collections:**
   - User-defined category names and added Unicode glyphs are stored in private JSON storage.

4. **Clipboard History:**
   - Recent clipboard clips and pinned clips are stored in a local private SQLite database.
   - **Password Guard Protection:** When typing inside an input field identified as a password (`TYPE_TEXT_VARIATION_PASSWORD`, `TYPE_TEXT_VARIATION_WEB_PASSWORD`, etc.), clipboard history logging is automatically suspended to safeguard your credentials.
   - Users can manually delete individual items or clear the entire history at any time with a single tap.

---

## 3. Microphone & Voice-to-Text Privacy

- **Permission:** `android.permission.RECORD_AUDIO`
- **Purpose:** Used exclusively to provide voice typing when the user actively taps the microphone icon on the keyboard toolbar.
- **Processing Architecture:** Speech audio is processed directly through the Android operating system's native `SpeechRecognizer` service.
- **Real-Time Streaming:** Audio is converted into text in real time via temporary composing spans and is committed directly into the active application's input buffer.
- **No Audio Recording or Cloud Archival:** Zas key board does not record, save, compress, or transmit voice recordings to any private server or proprietary backend.
- **Offline Capability:** If your device has offline speech recognition packages installed (via Android Language Settings or Google Speech Services), voice typing functions 100% locally with zero internet access.

---

## 4. In-Keyboard Live Translation Services

- **Permission:** `android.permission.INTERNET`
- **Purpose:** Enables the optional inline language translation tool accessible from the keyboard toolbar.
- **Mechanism:** Text entered into the translation buffer is sent via HTTPS to Google Translate's public translation endpoints.
- **Data Minimization:** Only the specific text you submit for translation is transmitted. No metadata, user IDs, device serial numbers, or surrounding text are included.
- **Advisory:** Users should refrain from translating confidential passwords, banking tokens, or proprietary credentials through the live translation tool.

---

## 5. Permissions Used

| Permission | Justification |
| :--- | :--- |
| `android.permission.VIBRATE` | Provides tactile haptic feedback when tapping keys and scrubbing the spacebar trackpad cursor. |
| `android.permission.RECORD_AUDIO` | Converts speech to text on demand when the microphone button is pressed. |
| `android.permission.INTERNET` | Queries translation endpoints when the user triggers in-keyboard live translation. |

---

## 6. Permitted Usage & Guidelines

- **General Compatibility:** Zas key board is built for universal compatibility across communication apps (WhatsApp, Signal, Telegram), productivity suites (Google Docs, Notion), web browsers, and command-line terminals (**Termux**, ConnectBot, JuiceSSH).
- **Terminal Key Ergonomics:** Keyboard shortcuts (`Ctrl`, `Alt`, `Esc`, `Tab`, directional arrows) operate using standard Android hardware keycodes (`KeyEvent.KEYCODE_CTRL_LEFT`, etc.) for safe and predictable terminal interaction.

---

## 7. Open Source & License Compliance

Zas key board is distributed under the **GNU General Public License v3.0 (GPLv3)**.  
The source code is publicly accessible for audit and verification at:  
[https://github.com/iyuji9041-ops/Zas-key-board](https://github.com/iyuji9041-ops/Zas-key-board)

For questions, audit requests, or suggestions, please open an issue on the GitHub repository or reach out to the developer.
