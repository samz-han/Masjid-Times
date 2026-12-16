# Masjid Times (مسجد ٹائمز)

A native Android application built with Kotlin, Jetpack Compose, and Material 3 for finding nearby mosques, checking verified Azan and Jamaat schedules, managing prayer timetables as an Imam or Mosque Admin, and receiving local prayer reminders.

## Features

- **Public Visitor Experience**
  - Discover nearby verified mosques by GPS or manual city selection (`Lahore`, `Karachi`, `Islamabad`, `Riyadh`, `London`, `New York`, and worldwide presets)
  - View 5 daily Azan & Jamaat timings, Sunrise notice, Jummah sessions, and Eid prayer schedules
  - Switch seamlessly between **List** and interactive **Google Maps** views
  - Save favourite mosques locally in Room for instant **offline caching**
  - Schedule local Jamaat prayer reminders (`5–120` minutes configurable per prayer)
  - Suggest new mosques or report incorrect timings/details

- **Imam & Mosque Admin Portal**
  - Google Sign-In via Jetpack `CredentialManager` and Firebase Auth
  - Register mosques for verification and update mosque metadata
  - Manage Daily, Monthly, Seasonal, and Custom Range prayer schedules with conflict checks and offline sync queue
  - Copy schedules across months/ranges, preview before publishing, and resolve user reports

- **Super-Admin Governance**
  - Overview metrics dashboard, mosque approval/suspension/deletion, visitor suggestion review, admin assignment delegation, report moderation, and audit logs

- **Bilingual RTL/LTR & Responsive Mobile UI**
  - Full **Urdu (default, RTL)** and **English (LTR)** localization with custom bundled typography (`Noto Sans Arabic` & `Plus Jakarta Sans`)
  - Material 3 Light & Dark themes
  - Adaptive layouts across compact (`<360dp`), standard (`360dp–599dp`), and tablet/landscape (`600dp+`) screens

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material 3, Navigation Compose
- **Local Storage & Offline Sync**: Room (`androidx.room`), DataStore Preferences
- **Backend & Auth**: Firebase Authentication + Credential Manager (Google Sign-In), Cloud Firestore + Security Rules (`firestore.rules`), Firebase Cloud Messaging
- **Maps & Location**: Google Maps Compose (`maps-compose`), Fused Location Provider
- **Testing**: JUnit 4, Robolectric, Compose UI Test (`androidx.compose.ui.test`)

## Repository Structure

```text
├── app/
│   ├── src/main/java/com/example/
│   │   ├── data/            # Room entities/DAO, DataStore prefs, Firebase repositories
│   │   ├── di/              # AppContainer dependency wiring
│   │   ├── domain/          # Domain models & schedule resolution logic
│   │   ├── i18n/            # Urdu (RTL) & English (LTR) string resources
│   │   ├── notifications/   # AlarmManager reminder scheduler, FCM service, boot receiver
│   │   ├── ui/              # Compose screens, responsive components, theme, ViewModels
│   │   └── util/            # Geohash, location, time, and security helpers
│   ├── src/test/            # Unit, Robolectric, and multi-width Compose UI tests
│   └── google-services.json # Firebase client configuration
├── .github/workflows/       # Android CI workflow
├── firebase-blueprint.json  # Firestore schema & security rules blueprint
├── firestore.rules          # Production Cloud Firestore security rules
├── firestore.indexes.json   # Firestore composite indexes
├── firestore.test.js        # Firestore rules unit tests (Emulator Suite)
└── .env.example             # Environment variable template (MAPS_API_KEY)
```

## Getting Started

### Prerequisites

- Android Studio Ladybug+ (or JDK 17 + Android SDK 36)
- A Google Maps Android SDK API key (for interactive maps)
- Firebase CLI & Node.js (optional, only if deploying or testing `firestore.rules`)

### Setup

1. **Configure environment secrets**
   ```bash
   cp .env.example .env
   ```
   Edit `.env` (gitignored) and set your key:
   ```env
   MAPS_API_KEY=your_google_maps_api_key
   ```

2. **Ensure a local debug keystore exists** (for signing local debug builds, gitignored)
   ```bash
   if [ ! -f debug.keystore ]; then
     if [ -f debug.keystore.base64 ]; then
       base64 -d debug.keystore.base64 > debug.keystore
     else
       keytool -genkeypair -v -keystore debug.keystore \
         -storepass android -alias androiddebugkey -keypass android \
         -keyalg RSA -keysize 2048 -validity 10000 \
         -dname "CN=Android Debug,O=Android,C=US"
     fi
   fi
   ```

3. **Firebase Configuration**
   - If you are forking to your own Firebase project, replace `app/google-services.json`, update `app/src/main/res/values/firebase_applet_config.xml` (`firestore_database_id`), update `firebase.json`, and deploy `firestore.rules`.
   - Ensure Google Sign-In is enabled in Firebase Authentication and your debug/release SHA-1 & SHA-256 fingerprints are registered in Firebase Console.

## Build & Test Commands

Run all JVM unit, Robolectric, and responsive Compose UI tests:
```bash
./gradlew :app:testDebugUnitTest
```

Build a debug APK:
```bash
./gradlew :app:assembleDebug
```

Run Firestore security rules tests against the Firebase Local Emulator:
```bash
firebase emulators:exec --only firestore "node --test firestore.test.js"
```
