# 💌 Our secret notes

A private Android app with a home screen widget that two people share: a photo of the day (gone after 24 hours) plus notes and doodles. No accounts and no sign-in. Two phones pair with 6-character codes.

**Runs completely free:** Firebase free (Spark) plan and a free Cloudflare Worker. No credit card.

## Start here

**Easiest (no Android Studio):** **[docs/NO-COMPUTER.md](docs/NO-COMPUTER.md)**. GitHub builds the APK for you; you download it under **Releases**.

Or build it yourself:
1. **[docs/SETUP.md](docs/SETUP.md)**: step-by-step setup (Android Studio, Firebase, Cloudflare, APK).
2. **[docs/TESTING.md](docs/TESTING.md)**: a checklist to test each phase on both phones.

## Phases

| Phase | What | Status |
|---|---|---|
| 1 | Project + Firebase setup | ✅ built, ready to test |
| 2 | 6-character codes and pairing (+ unlink / re-pair) | ✅ built, ready to test |
| 3 | Typed notes (works offline) | ✅ built, ready to test |
| 4 | Doodle canvas (colors, eraser, undo, clear) | ✅ built, ready to test |
| 5 | Photo of the day, gone after 24h | ✅ built, ready to test |
| 6 | Home screen widget (4×3, resizable, light/dark) | ✅ built, ready to test |
| 7 | Instant updates: FCM sent by a free Cloudflare Worker | ✅ built and tested (Worker) |
| 8 | Security rules + APK install guide | ✅ rules tested (15 emulator tests) |

## What's where

| Folder / file | What it is |
|---|---|
| `app/` | The Android app (Kotlin, Jetpack Compose, Glance widget) |
| `firestore.rules` | Security rules: paste into Firebase console → Firestore → Rules |
| `worker/` | Cloudflare Worker: sends the instant push and deletes expired photos hourly |
| `tests/rules/` | Automated tests for the security rules (Firebase emulator) |
| `gradle.properties` | Put your Worker's address here (`ourSecretNotesWorkerUrl=`) |

## How it fits together

```
Phone A ──┐                         ┌── Phone B
          ├─► Firestore (free) ◄────┤     notes, doodles, photos (compressed)
          │                         │
          └─► Cloudflare Worker ────┘     "I posted!" → sends a push (FCM) to the other phone
              (free, holds the                  → its widget refreshes in seconds
               Firebase admin key
               as a secret)
```

**Security:** the Firebase service account (admin) key exists **only** as a Cloudflare Worker secret. It is never in this repository and never inside the app.
