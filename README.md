# 💌 Our secret notes

A private Android app with a home screen widget that two people share: a photo of the day (gone after 24 hours) plus notes and doodles. No accounts and no sign-in. Two phones pair with 6-character codes.

**Runs completely free:** Firebase free (Spark) plan and a free Cloudflare Worker. No credit card.

## Progress

| Phase | What | Status |
|---|---|---|
| 1 | Project + Firebase setup, silent sign-in test | 🟡 ready to test, see [docs/PHASE1.md](docs/PHASE1.md) |
| 2 | 6-character codes and pairing | ⏳ |
| 3 | Typed notes | ⏳ |
| 4 | Doodle canvas | ⏳ |
| 5 | Photo of the day with 24h expiry | ⏳ |
| 6 | Home screen widget | ⏳ |
| 7 | Instant updates (FCM via Cloudflare Worker) | ⏳ |
| 8 | Security rules review + install APK on both phones | ⏳ |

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
