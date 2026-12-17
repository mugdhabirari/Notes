# our secret notes 💌

a tiny private app for two phones. there's a widget on the home screen with a photo of the day in the corner (it moves to our memories after 24 hours) and our notes, doodles and voice notes underneath. when one of us posts something, it shows up on the other person's widget a few seconds later.

no accounts, no emails, no passwords. each phone gets a 6-character code, we type each other's codes, and that's it: linked. nobody else can see anything.

## what it does

- 📷 **photo of the day**: snap one or pick from the gallery. it's on the widget for 24h
- 📸 **memories**: every old photo of the day, saved in the app by month
- 🎤 **voice notes**: up to a minute. tap the bubble on the widget to play it
- ✏️ **notes**: little typed messages
- 🎨 **doodles**: draw with your finger, a few colors, eraser, undo
- 🏠 **widget**: about half the screen, resizable, cute on light and dark wallpapers
- ⚡ **instant**: updates on both phones in seconds (wifi or data)
- 📴 **offline-friendly**: shows the last saved stuff and catches up when back online

tap the widget to open the app and post something.

## getting it on your phone

the easy way, no computer needed: grab the latest `our-secret-notes.apk` from [releases](../../releases), open it on your phone, and install. github builds a fresh one every time the code changes.

full walkthroughs:
- [docs/NO-COMPUTER.md](docs/NO-COMPUTER.md): browser-only setup (firebase, install, instant updates)
- [docs/SETUP.md](docs/SETUP.md): if you want to build it yourself in android studio
- [docs/TESTING.md](docs/TESTING.md): checklist to make sure everything works

## how it works (the short version)

```
my phone ──┐                         ┌── your phone
           ├─► firebase (database) ◄─┤   notes, doodles, photos
           └─► cloudflare worker ────┘   "new post!" → pings the other phone
                                          → widget refreshes
```

- **firebase** stores everything and gives each phone a private id behind the scenes
- **security rules** make sure only our two linked phones can read or post
- **a cloudflare worker** sends the "hey, something new" ping so the widget updates right away
- all on free plans. no credit card 🙌

## what's in here

| folder | what |
|---|---|
| `app/` | the android app (kotlin, jetpack compose, glance for the widget) |
| `firestore.rules` | the security rules |
| `worker/` | the cloudflare worker (instant pings + cleanup after unlinking) |
| `tests/rules/` | tests that make sure strangers can't get in |

the firebase admin key only lives as a secret in cloudflare. it's never in this repo or in the app.

---

made with 💕
