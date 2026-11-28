# P005 — Devis Vocal

> **Voice-Enabled On-Site Data Collection**
>
> Native Android application (Kotlin + Jetpack Compose) for hands-free construction quote measurement entry in French, engineered to operate **100% offline** (airplane mode, zero `INTERNET` permission).

- **GitHub Repository:** `https://github.com/FLepron/P005`
- **Package / Application ID:** `com.aistudio.devisvocal.bptxmw` (Namespace: `com.example`)
- **Min SDK / Target SDK:** Android 7.0 (API 24) / Android 16 (API 36)

---

## Overview & Core Workflow

On construction sites, basements, or renovations without cellular signal, technicians need to record room dimensions (`Hauteur`, `Largeur`, `Longueur`) hands-free. **Devis Vocal** captures French voice dictation, extracts measurements and converts units locally, updates the form fields in real time, speaks back an audio confirmation (or clarification request) in French, and persists quotes locally.

### Supported Voice Acceptance Criteria

| Spoken French Input | Extracted Fields | Spoken Confirmation Behavior |
| :--- | :--- | :--- |
| *« La pièce à une hauteur de 2,5 mètres »* | `Hauteur = 2.5 m` | Confirms *"Bien compris : hauteur à 2 virgule 5 mètres."* |
| *« Hauteur de 2,5 mètres »* | `Hauteur = 2.5 m` | Confirms *"Bien compris : hauteur à 2 virgule 5 mètres."* |
| *« Hauteur de 2,5 mètres, Longeur 4 mètres »* | `Hauteur = 2.5 m`, `Longueur = 4.0 m` | Confirms both dimensions in one French sentence (handles STT typos like `longeur`) |
| *« Largeur 312 centi-mètres »* | `Largeur = 3.12 m` | Auto-converts `cm` / `mm` / `dm` to meters and confirms conversion |
| Vosk spoken numbers (*« deux virgule cinq mètres »*, *« trois cent douze centimètres »*, *« quatre mètres cinquante »*) | Converted `Double` in meters | Parses French number words, compound meter expressions, and reversed word orders |
| Unrecognized phrase (*« bonjour il fait beau »*) | Fields untouched | Speaks *"Je n'ai pas compris les dimensions..."* and asks again |

---

## Architecture

The project follows a clean **MVVM + Repository** architecture separated into UI, Domain NLU, Local Data, and Offline Voice Engines:

```text
app/src/main/java/com/example/
├── MainActivity.kt                      # Edge-to-edge host, adaptive NavigationBar / NavigationRail, type-safe NavHost
├── domain/nlu/
│   ├── DimensionModels.kt               # DimensionField, ParsedDimensionValue, DimensionParseResult, FrenchFormatters
│   ├── FrenchNumberParser.kt            # Spoken French numbers ("trois cent douze", "deux virgule cinq") -> Double
│   └── FrenchDimensionInterpreter.kt    # Multi-dimension extraction, unit conversion (cm/mm/dm/m), typo tolerance
├── data/local/
│   ├── DevisEntity.kt                   # Room entity + computed floor area (m²), wall area (m²), volume (m³), € HT
│   ├── DevisDao.kt                      # Reactive Flow<List<DevisEntity>> queries
│   ├── DevisDatabase.kt                 # Room singleton ("devis_vocal_offline.db")
│   ├── DevisRepository.kt               # Repository abstraction over Room DAO
│   └── OfflinePreferencesRepository.kt  # DataStore preferences (STT mode, preferred TTS engine, auto-speak, €/m²)
├── voice/
│   ├── VoskModelManager.kt              # Safe ZIP import (SAF) + validation of conf/ and am/ folders
│   ├── VoskSpeechManager.kt             # Vosk Model/Recognizer/SpeechService (16 kHz), asset unpacking & segment accumulation
│   ├── OfflineSttManager.kt             # Unified STT coordinator (Vosk primary + Android EXTRA_PREFER_OFFLINE fallback + 4s countdown)
│   ├── RhVoiceTtsHelper.kt              # RHVoice detection, offline French Voice filtering, utterance parameters
│   └── OfflineTtsManager.kt             # TextToSpeech lifecycle manager preferring RHVoice and offline French voices
└── ui/
    ├── AppNavigation.kt                 # @Serializable Navigation Compose routes
    ├── MainViewModel.kt                 # StateFlow orchestration (STT -> NLU -> TTS -> Room)
    ├── theme/                           # "Atelier Chantier" M3 color palette, shapes & bundled Google Fonts
    └── screens/
        ├── VoiceQuoteScreen.kt          # Blueprint summary card, 3 dimension fields, Mic dock & 4s countdown bar
        ├── SavedQuotesScreen.kt         # Offline saved quotes list with cumulative m² / € summary
        └── OfflineEnginesScreen.kt      # Vosk ZIP import, RHVoice/TTS engine picker, voice test & phrasing guide
```

### Continuous Dictation & Silence Countdown

Instead of cutting off on the first short pause, `VoskSpeechManager` accumulates all recognized segments (`onResult` + live `onPartialResult`) continuously:
1. Tapping **Dicter (FR)** starts a **4.0-second** silence timer (`OfflineSttManager.SILENCE_TIMEOUT_MS = 4000L`).
2. A live `LinearProgressIndicator` directly below the **Dicter** button counts down from **100% (`4,0 s`)** to **0%**.
3. Every newly recognized word or partial segment resets the silence timer back to **100%**, allowing multi-clause dictation at natural pace.
4. Dictation finalizes and triggers interpretation + TTS confirmation either when **Arrêter l'écoute** is tapped or when the 4-second countdown reaches **0%**.

---

## What Works 100% Offline

- **Zero Network Permissions:** `AndroidManifest.xml` does **not** request `android.permission.INTERNET` or `ACCESS_NETWORK_STATE`. All cloud/network dependencies (Firebase, Retrofit, OkHttp, Moshi) are commented out in `app/build.gradle.kts`.
- **Offline French STT (Vosk):** Uses `com.alphacephei:vosk-android:0.3.75` + `net.java.dev.jna:jna:5.18.1@aar` at 16 kHz. Supports either a model bundled in `app/src/main/assets/model-fr/` or imported offline from device storage (`vosk-model-small-fr-0.22.zip`) via Android's Storage Access Framework (`OpenDocument`, zero storage permissions required).
- **Offline Android STT Fallback:** Falls back to `android.speech.SpeechRecognizer` configured strictly with `EXTRA_PREFER_OFFLINE = true` and `fr-FR` if a device-level offline French language pack is present.
- **Offline French NLU (`FrenchDimensionInterpreter`):** Runs deterministically in < 1 ms on-device with zero network or GPU requirements.
- **Offline French TTS (`RhVoiceTtsHelper` + `OfflineTtsManager`):** Automatically detects **RHVoice** (`com.github.olga_yakovleva.rhvoice.android`) via Android `<queries>` + `TextToSpeech` IPC, and strictly filters `Voice` instances where `!voice.isNetworkConnectionRequired` for `fr-FR` / `fr`.
- **Offline Storage:** Room SQLite (`devis_chantier`) stores quotes, dimensions, and estimates locally; Jetpack DataStore persists engine preferences; fonts (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`) and drawables are bundled in `res/`.

---

## Development Setup & Build

### Prerequisites
- Android Studio / Android Gradle Plugin `9.1.1`
- JDK 11+
- Kotlin `2.4.21` (with KSP `2.3.5` and Kotlin Serialization `1.8.0`)

### Build & Run Unit Tests
```bash
# Compile debug APK
gradle :app:assembleDebug

# Run JVM unit tests & Robolectric tests
gradle :app:testDebugUnitTest
```

Tests included under `app/src/test/java/com/example/`:
- `FrenchDimensionInterpreterTest.kt`: Validates all 4 acceptance criteria, spoken French words, compound expressions (`quatre mètres cinquante`), reversed phrasing, and unrecognized utterances.
- `VoskSpeechManagerTest.kt`: Validates asset detection, `MissingModel` handling, Vosk JSON hypothesis parsing, and the 4-second silence timeout configuration.
- `RhVoiceTtsHelperTest.kt`: Validates RHVoice package detection, priority resolution, and exclusion of network-dependent voices.
- `ExampleRobolectricTest.kt`: Validates Android context & app name resources (`Devis Vocal`).

### Setting Up Offline Voice Models on Device / Emulator

1. **Vosk French Model (Recommended for true offline / emulator use):**
   - **Option A — Bundle in APK:** Download `vosk-model-small-fr-0.22.zip` (~41 MB) from [alphacephei.com/vosk/models](https://alphacephei.com/vosk/models) and extract its contents (`am/`, `conf/`, `graph/`, `ivector/`) into `app/src/main/assets/model-fr/`.
   - **Option B — Import in-app:** In the app's **Moteurs** tab, tap **Télécharger vosk-model-small-fr-0.22.zip**, then tap **Importer Vosk FR (.zip)** to unpack it into internal storage (`filesDir/vosk-model-fr`).
2. **RHVoice French TTS:**
   - Install the **RHVoice** Android app (`com.github.olga_yakovleva.rhvoice.android`, available on F-Droid / Google Play) and download a French voice inside RHVoice. **Devis Vocal** automatically detects and prioritizes RHVoice.
   - *(Note: RHVoice is a standalone Android TTS service APK rather than a Maven/JitPack AAR; `app/build.gradle.kts` also supports dropping a locally compiled `*.aar` into `app/libs/`.)*

---

## Roadmap: Making It Even More Efficient

1. **Pre-Bundled or On-Demand Dynamic Feature Vosk Asset:**
   Ship `vosk-model-small-fr-0.22` inside an Android **Play Asset Delivery** (`install-time` asset pack) so the app works out-of-the-box in airplane mode on first launch while keeping the base APK small.
2. **On-Device SLM / Gemma Integration (MediaPipe Tasks GenAI / Gemini Nano):**
   Add an optional local LLM layer (`com.google.mediapipe:tasks-genai` with a quantized Gemma model, or ML Kit Prompt API via AICore on supported Pixel/Android devices) behind `FrenchDimensionInterpreter` to handle complex multi-turn site notes (e.g., *"Enlève la surface de la porte de 90 par 210 et ajoute deux couches de peinture"*).
3. **Multi-Room Quote Grouping & Trade Templates:**
   Group multiple rooms (`Salon`, `Cuisine`, `Chambre`) under a single `Chantier` parent entity in Room with trade-specific calculation presets (painting m² + ceiling, flooring + 10% waste margin, drywall linear meters).
4. **Offline Document Export (PDF & CSV):**
   Generate branded client-ready PDF quotes locally via Android's `android.graphics.pdf.PdfDocument` and share via `FileProvider` without network access.
5. **Noisy-Site Audio & Hands-Free Loop:**
   Add WebRTC/Android `NoiseSuppressor` + `AcousticEchoCanceler` on a custom `AudioRecord` stream feeding Vosk `Recognizer.acceptWaveForm`, plus a continuous hands-free mode (`"Suivant"`, `"Valider"`, `"Répéter"`) for gloved/ladder use with Bluetooth headsets.
6. **Expanded Compose UI & End-to-End Tests:**
   Add Robolectric Compose UI tests targeting existing `testTag` modifiers (`mic_button`, `hauteur_input`, `largeur_input`, `longueur_input`, `silence_countdown_bar`, `save_quote_button`).

---

## Versioning to GitHub (`FLepron/P005`)

To push this project from a local export to `https://github.com/FLepron/P005`:
```bash
git init
git add .
git commit -m "Initial commit: P005 Voice-Enabled On-Site Data Collection"
git branch -M main
gh repo create FLepron/P005 --public --description "Voice-Enabled On-Site Data Collection" --source=. --remote=origin --push
```
*(Or connect your GitHub account directly in AI Studio's settings menu via **Push to GitHub** and select repository name `P005`.)*
