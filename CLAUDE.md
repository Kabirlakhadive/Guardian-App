# Guardian-App — Owner/Driver Android Client

> Part of the **Guardian** platform (AI-powered digital vehicle identity & emergency response). Read the platform-wide PRD for full product context; this file covers **only this repository**. This repo is developed independently and talks to the rest of the system **only through the Guardian-Server HTTP API** (`/api/v1`).

- **Repo:** `github.com/Kabirlakhadive/Guardian-App`
- **Sibling repos:** `Guardian-Server` (Python/FastAPI backend — the only thing this app talks to) · `Guardian-Webapp` (Next.js bystander interface — this app never talks to it directly).

---

## 1. What this component IS
The **owner/driver's** mobile app. A person installs this once, deliberately, to protect *their own* vehicle. Its jobs:
1. **Onboarding & profile management** — register a vehicle by its license plate, enter encrypted PII (owner name, phone), emergency contacts (with IVR priority), and the medical passport (blood group, allergies, organ-donor status).
2. **Automatic in-vehicle crash detection** — a foreground service watches the accelerometer and raises a full-screen siren on a high-G impact, giving a conscious driver a chance to cancel a false positive before the Server broadcasts an alert.
3. **Inbound courtesy alerts** — receive push notifications for parking-obstruction, vandalism, and fleet/maintenance alerts that bystanders filed against this vehicle, and show them on an owner dashboard.

## 2. What this component is NOT (hard boundaries)
- ❌ **Not the bystander scanner.** Plate OCR scanning, damage verification, and the emergency-trigger flow live in **Guardian-Webapp**. Do not build camera-OCR scanning here.
- ❌ **Not the telephony/AI layer.** SMS, IVR voice calls, TTS, OCR, and CV verification all happen on **Guardian-Server**. This app never calls Twilio, OCR, or AI vendors directly.
- ❌ **Not where plate hashing or encryption lives.** Send the **raw** plate and **plaintext** PII to the Server over TLS; the Server computes `SHA256(plate)` and AES-GCM-encrypts PII. Never hash or encrypt on-device and never store the encryption key here.

---

## 3. Tech stack (already established in this repo)
- **Language:** Kotlin. **Native Android — not React Native / not Flutter.**
- **UI:** Jetpack Compose + Material3. `enableEdgeToEdge()`, `Scaffold`-based screens.
- **Build:** Gradle (Kotlin DSL, `.kts`) with a version catalog at `gradle/libs.versions.toml`.
- **Package:** `com.example.guardianai` · `minSdk = 24`, `targetSdk`/`compileSdk = 37`, `versionName = 1.0`.
- **Concurrency/state:** Kotlin Coroutines + `StateFlow` (see `GuardianService` companion flows consumed by Compose via `collectAsState()`).

### Current source map
- `app/src/main/java/com/example/guardianai/MainActivity.kt` — Compose UI; shows over lockscreen, requests `POST_NOTIFICATIONS`, starts the service, and renders the siren/sensitivity screen.
- `app/src/main/java/com/example/guardianai/GuardianService.kt` — foreground `Service` + `SensorEventListener`. Computes G-force from the accelerometer, drives the siren (`ToneGenerator` on `STREAM_ALARM`), posts a high-priority full-screen-intent notification, and exposes `isSirenActive` / `sensitivity` as `StateFlow`. Sensitivity persists in `SharedPreferences` (`guardian_prefs`).
- `app/src/main/java/com/example/guardianai/ui/theme/` — Compose theme (`Color.kt`, `Theme.kt`, `Type.kt`).
- `AndroidManifest.xml` — declares the `specialUse` foreground service + `FOREGROUND_SERVICE`, `USE_FULL_SCREEN_INTENT`, `WAKE_LOCK`, `POST_NOTIFICATIONS` permissions.

### What's built vs. what's next
- ✅ Accelerometer crash-detection service, siren, sensitivity slider, full-screen lockscreen alert.
- ⬜ Owner authentication (phone OTP against Server `/auth/*`).
- ⬜ Vehicle registration + medical-passport entry screens (write to `/vehicles/register`, `/vehicles/me`).
- ⬜ Networking layer to the Server (suggest **Retrofit + OkHttp + kotlinx.serialization/Moshi**; add to the version catalog).
- ⬜ FCM push integration + `/devices/push-token` registration; courtesy-alert dashboard from `/alerts`.
- ⬜ Wire the existing crash detection to `POST /crash/self-report` (currently local-only) with a cancel-countdown before reporting.
- ⬜ `INTERNET`, `ACCESS_FINE_LOCATION`, and (for self-report GPS) location permissions in the manifest.

---

## 4. This app's use of the Server API
Only these routes matter here (full contract in the platform PRD, §6.1):
| Method | Path | Used for |
|--------|------|----------|
| `POST` | `/auth/request-otp`, `/auth/verify-otp` | Owner sign-in. |
| `POST` | `/vehicles/register` | Register a vehicle (send raw plate + plaintext PII). |
| `GET`/`PUT` | `/vehicles/me` | View/edit profile & medical passport. |
| `POST` | `/devices/push-token` | Register FCM token. |
| `POST` | `/crash/self-report` | Report an auto-detected crash: `{ gForce, gps, timestamp }`. |
| `GET` | `/alerts` | Owner dashboard: parking / vandalism / fleet alerts. |

**Base URL:** keep it in a build-config field / gradle property, never hard-coded in UI code. Don't commit secrets.

## 5. Platform invariants this app must honor
1. PII is sent to the Server in plaintext over TLS and encrypted **there**; it is never exposed to bystanders.
2. Never compute the plate hash or encrypt PII on-device.
3. Self-reported crashes must offer the driver a cancel window (false-positive guard) before hitting `/crash/self-report`.
4. This app integrates with the platform **only** via Guardian-Server — never Twilio/OCR/AI vendors, never the Webapp.

---

## 6. Working conventions
- Match existing style: Compose-first UI, `StateFlow` for cross-component state, coroutines for async.
- Build/verify: `./gradlew assembleDebug` and `./gradlew test`; instrumented tests via `./gradlew connectedAndroidTest`.
- When adding a dependency, add it to `gradle/libs.versions.toml` and reference it via `libs.*` — don't inline version strings in `build.gradle.kts`.
- Keep the foreground-service subtype description accurate (`PROPERTY_SPECIAL_USE_FGS_SUBTYPE`) — Play Store review depends on it.
