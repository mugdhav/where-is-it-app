# Contributing to Yaad Rakho

Thank you for helping make **Yaad Rakho** simpler, faster, and more reliable for elders and loved ones! This guide covers the codebase structure, local Firebase setup (using your own project configuration — **no secrets or API keys are committed to this repository**), accessibility rules, and testing workflow.

---

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose, Material Design 3, Navigation Compose
- **Hardware & Media:** CameraX (`1.5.0`), Android `MediaRecorder` (`.m4a` AAC mono @ 32 kbps / 16 kHz), Android `SpeechRecognizer` (`en-IN`, `hi-IN`, `mr-IN`), `MediaPlayer`, `TextToSpeech`, Android `PdfDocument` + `FileProvider`
- **Cloud & AI (Firebase BOM `35.1.0`):**
  - **Firebase Auth + Credential Manager:** Google Sign-In (`GetSignInWithGoogleOption`)
  - **Cloud Firestore:** Named database with persistent local cache enabled
  - **Cloud Storage:** Background upload of compressed `photo.jpg` (max `800px` wide, `75%` JPEG) and `voice.m4a`
  - **Firebase AI Logic (`Firebase.ai`):** Multimodal indexing & semantic search (`gemini-3.8-flash` with `gemini-3.5-flash-lite` fallback and `gemini-3.5-transcribe`) protected by **Firebase App Check** (Play Integrity / reCAPTCHA / Debug token — no `GEMINI_API_KEY` required in client code)
- **Image Loading:** Coil Compose (`2.7.0`)

---

## Project Architecture

All Android source code lives under `app/src/main/java/com/example/`:

| Package / File | Responsibility |
| --- | --- |
| `MainActivity.kt` | Initializes Firebase App Check first, enables edge-to-edge layout, and gates UI behind Google Sign-In |
| `firebase/AppCheckInit.kt` | Configures App Check provider (`DebugAppCheckProviderFactory` / Play Integrity) |
| `firebase/GoogleAuthHelper.kt` | Credential Manager Google Sign-In, silent auto sign-in, and sign-out |
| `data/cloud/FirestoreProvider.kt` | Configures the named `FirebaseFirestore` instance with persistent cache |
| `data/cloud/FirestoreModels.kt` | `CloudSavedItem` schema matching `firestore.rules` |
| `data/cloud/FirestoreItemRepository.kt` | CRUD, offline-resilient writes, background Cloud Storage sync, and trilingual local keyword/synonym matching |
| `data/cloud/CloudStorageHelper.kt` | Uploads/deletes and authentically downloads `photo.jpg` and `voice.m4a` under `users/{uid}/items/{itemId}/` without tokenized URLs |
| `media/PhotoStorageHelper.kt` | Resizes captured CameraX photos to `<= 800px` width at `75%` JPEG quality |
| `media/VoiceRecorderManager.kt` & `VoicePlayerManager.kt` | Records `.m4a` voice clues and plays local/SDK-cached audio files |
| `media/MultilingualSpeechHelper.kt` | `SpeechRecognizer` wrapper for `en-IN` / `hi-IN` / `mr-IN` + heuristic transcript parser |
| `media/GeminiItemIntelligence.kt` & `GeminiAudioTranscriber.kt` | Single-shot multimodal JSON indexing, duplicate detection, cross-language search, lite fallback, and local timeout fallback |
| `media/TutorialVoiceNarrator.kt` | `TextToSpeech` narrator for the onboarding tutorial overlay |
| `telemetry/OperationLogger.kt` | Structured JSON logging (`YaadRakhoOps` tag) with `operationId`, per-stage timings, failure points, and usage counters |
| `ui/YaadRakhoViewModel.kt` | `StateFlow` UI state, cancellable coroutine jobs (`Clear & Try Again`), duplicate checks, and error handling |
| `ui/YaadRakhoNavGraph.kt` | Navigation routes (`home`, `save`, `find`, `all_items`, `result/{itemId}`) and `TutorialOverlay` host |
| `ui/screens/*` | `AuthScreen`, `HomeScreen`, `SaveScreen`, `FindScreen`, `ResultScreen`, `AllItemsScreen` |
| `ui/tutorial/*` | `TutorialDeckData.kt`, `TutorialOverlay.kt`, `TutorialPdfExporter.kt` |
| `ui/components/AccessibleComponents.kt` | `YaadRakhoButton`, `YaadRakhoOutlinedButton`, `YaadRakhoScreenHeader`, gentle haptics |

---

## Setting Up Your Own Development Environment (No Secrets Needed in Git)

Because sensitive/project-specific files (`.env`, `google-services.json`, `debug.keystore`, `local.properties`) are ignored by `.gitignore`, follow these steps after cloning:

### 1. Prerequisites
- **Android Studio** (supporting AGP `9.1.1` / JDK `17` or `11` target)
- **Android SDK** (`compileSdk 36`, `minSdk 24`, `targetSdk 36`)
- **Node.js + Firebase CLI** *(optional, only needed to run Firestore Security Rules tests locally)*

### 2. Connect Your Own Firebase Project
1. Create a project in the [Firebase Console](https://console.firebase.google.com/).
2. Register an Android app using your package name (`applicationId` in `app/build.gradle.kts`, or update `applicationId` to your own unique reverse-domain ID).
3. Add your **debug keystore SHA-1 fingerprint** in Firebase Project Settings so Google Sign-In works locally:
   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
   ```
4. Download your **`google-services.json`** from Firebase Console and place it at:
   ```text
   app/google-services.json
   ```
   *(This path is already listed in `.gitignore` so you won't accidentally commit it.)*
5. Enable these Firebase products in your Firebase Console:
   - **Authentication → Sign-in method → Google**
   - **Cloud Firestore** (create a database and deploy `firestore.rules`)
   - **Firebase AI Logic** (Gemini Developer API / App Check integration)
   - **Cloud Storage** *(optional — if omitted or on Spark without Storage enabled, the app falls back to local device media automatically)*

### 3. Configure App Strings & Resource IDs
Update the non-secret project identifiers in Android XML resources to match your own Firebase project:

- **`app/src/main/res/values/strings.xml`:**
  - `default_web_client_id`: Your Firebase project's **Web client ID** (OAuth `client_type: 3` from your Firebase Auth / `google-services.json` config) used by Credential Manager Google Sign-In.
- **`app/src/main/res/values/firebase_applet_config.xml`:**
  - `firestore_database_id`: Your Firestore database name (`(default)` or your named database ID).
  - `recaptcha_site_key`: Your App Check reCAPTCHA site key (if using App Check reCAPTCHA).

> **Important Security Rule:** Never hardcode private API keys, OAuth `client_secret`s, service-account JSON files, or release keystore passwords anywhere in Kotlin files, XML, or Gradle scripts. For local App Check debugging, inject a debug token via environment/intent (`FIREBASE_APPCHECK_DEBUG_TOKEN`) or register your Logcat App Check debug secret in Firebase Console → App Check → Apps.

### 4. Deploy Firestore & Storage Security Rules
Your database rules live in `/firestore.rules` and your bucket rules live in `/storage.rules`. Both enforce strict owner-only access (`request.auth.uid == userId`):
- **`firestore.rules`:** Field validation and immutable `userId`/`createdAt`.
- **`storage.rules`:** Owner-only read/write/delete under `users/{userId}/items/{itemId}/`, restricted to `photo.jpg` (`image/jpeg` `<= 5 MB`) and `voice.m4a` (`audio/mp4` `<= 10 MB`). Media is fetched via the authenticated Firebase Storage SDK (`StorageReference.getFile`) rather than tokenized `downloadUrl` links.

Deploy both rule sets to your own Firebase project using the Firebase CLI:

```bash
firebase deploy --only firestore:rules,storage
```

---

## Accessibility & UX Guardrails for Contributors

Every UI PR must preserve senior-citizen usability:

1. **Touch Targets:** Keep primary buttons at **`>= 72dp`** height (`minHeightDp = 72`) and secondary icon controls at **`>= 48dp`**.
2. **Spacing & Typography:** Maintain `16dp` gaps between controls, `22sp+` body text, and `30sp+` headlines using the theme tokens in `ui/theme/Color.kt` and `ui/theme/Type.kt` (no hardcoded colors inside Composables).
3. **Haptic Feedback:** Use `YaadRakhoButton`, `YaadRakhoOutlinedButton`, or `rememberGentleHaptic()` on interactive elements.
4. **No Dead-End Loading States:** Long-running capture, AI indexing, or search flows must remain cancellable (`Job.cancel()`) and offer a **Clear & Try Again** recovery path.
5. **Multilingual Consistency:** Keep user-facing strings in `app/src/main/res/values/strings.xml` and preserve English, Hindi (`हिंदी`), and Marathi (`मराठी`) support across voice capture, search, and the tutorial overlay.
6. **UI Test Tags & Accessibility Descriptions:** Add `Modifier.testTag("snake_case_name")` on interactive components and non-null `contentDescription` on meaningful icons/images.

---

## Building & Running Tests

### Build Debug APK
```bash
./gradlew assembleDebug
```

### Run Unit Tests (Pure JVM)
```bash
./gradlew :app:testDebugUnitTest --tests com.example.ExampleUnitTest
```

### Run Firestore Security Rules Tests (Optional)
Requires Firebase Emulator Suite:
```bash
firebase emulators:exec --only firestore "node --test firestore.test.js"
```

---

## Security Checklist Before Opening a Pull Request

- [ ] No `google-services.json`, `.env`, `*.jks`, or `debug.keystore` staged (`git status` is clean of config/key files)
- [ ] No hardcoded API keys, tokens, or personal emails in code, tests, or docs
- [ ] New Firestore fields are reflected in `FirestoreModels.kt`, `FirestoreItemRepository.kt`, and validated in `firestore.rules`
- [ ] Media files use `storage.rules` + authenticated Storage SDK downloads (no tokenized `downloadUrl` persistence)
- [ ] Anonymous auth (`signInAnonymously()`) is never used; all cloud operations require Google Sign-In
- [ ] Unit tests and debug build pass locally

---

## License

By contributing to **Yaad Rakho**, you agree that your contributions will be licensed under the **[Apache License, Version 2.0](LICENSE)** (per Section 5 of the license; see also [NOTICE](NOTICE)).

