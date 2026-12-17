# Testing checklist (one section per phase)

Do these after Part C of [SETUP.md](SETUP.md), with the app installed on **both** Pixels. Phone 1 = your Pixel 10 Pro, Phone 2 = the Pixel 9 Pro XL.

Tick each box. If one fails, note which phase and box, and what you saw.

---

## Phase 1: Setup
- [ ] The app icon (pink, with an envelope and heart) shows up as **Our secret notes** on both phones.
- [ ] Opening it shows **"Hi there! 💌"** asking for a nickname (this means it connected to Firebase).
- [ ] Firebase console → **Authentication → Users** shows two **Anonymous** users (one per phone) after both apps were opened.

## Phase 2: Codes and pairing
- [ ] Each phone: type a nickname (e.g. `M` and `J`) → **Save**. A big 6-character code appears (like `K7P 2QX`).
- [ ] The two codes are different.
- [ ] Phone 1: type Phone 2's code → **Link**. Message: "Almost! Now enter your code on their phone." Phone 1 shows ⏳ *Waiting for J…*
- [ ] Phone 2 now shows 💌 *M typed your code! Now type theirs to finish.*
- [ ] Phone 2: type Phone 1's code → **Link**. **Both** phones switch to the main screen within a few seconds.
- [ ] Typing a wrong code (e.g. `ZZZZZZ`) says "No phone has that code".
- [ ] Close and reopen the app: still linked.

**Unlink test** (do this last, after the other phases):
- [ ] ⚙️ → **Unlink and re-pair…** → **Unlink**. That phone shows a new code. The other phone returns to the pairing screen within a few seconds (after Phase 7; before that, when its app is reopened).
- [ ] Pair again with the new codes. The old notes are gone (fresh start).

## Phase 3: Notes
- [ ] Phone 1: **✏️ Note** → type "hello 💕" → **Post**. It appears at the top of the list with **"M · just now"**.
- [ ] Phone 2 (app open): the note appears within a few seconds, in a different color (lavender = theirs, pink = yours).
- [ ] Long-press **your own** note → **Delete**. It disappears on both phones. (Long-pressing the other person's note does nothing.)
- [ ] **Offline test:** turn on Airplane mode on Phone 1 → post a note. It shows right away on Phone 1. Turn Airplane mode off → it appears on Phone 2 shortly after.

## Phase 4: Doodles
- [ ] **🎨 Doodle** → draw with your finger. Try each color, **Thick**, the **🧽 Eraser**, **↩️ Undo**, **🗑️ Clear**, then **Undo** after Clear (brings it back).
- [ ] **Post**. The doodle shows in the list on both phones with "M · just now".

## Phase 5: Photo of the day
- [ ] **📷 Photo → Take a photo** → take one → **Post 💌**. It shows at the top with "M · just now · 23h left".
- [ ] **📷 Photo → From gallery** → choose one → **Post**. It replaces the previous one (newest wins).
- [ ] Phone 2 sees the same photo.
- [ ] (Next day) After 24 hours the photo leaves the widget ("📷 no photo today") and shows up in **📸 Memories**.

## Voice notes 🎤
- [ ] Tap **🎤 Voice** → allow the microphone → tap 🎤, say something, tap ■. The timer counts up.
- [ ] **▶ Listen** plays it back. **↺ Redo** starts over. **Post 💌** sends it.
- [ ] Recording stops by itself at **1:00**.
- [ ] The other phone sees a voice bubble with ▶ and its length; tapping ▶ plays it.
- [ ] On the widget, the 🎤 bubble shows "M · 0:12 · just now". Tapping it opens the app and plays it.

## Memories 📸
- [ ] Tap **📸 Memories** at the top: every photo of the day is there, grouped by month, with "M · Dec 17".
- [ ] Tap a photo: it opens big. Tap anywhere to close.

## Phase 6: The widget
- [ ] Long-press the home screen → **Widgets** → **Our secret notes** → drag it on. Default size about 4×3.
- [ ] Photo in the **top right**, latest notes on the left, latest doodles along the bottom. Each one shows "M · 2h ago".
- [ ] Post something from the app, then go home: the widget shows it.
- [ ] Tap the widget: the app opens on the main screen (with Photo / Note / Doodle).
- [ ] Resize it smaller and bigger: it still looks tidy.
- [ ] Check it on a light wallpaper **and** a dark one, and with **dark theme** on (Quick Settings → Dark theme).

## Phase 7: Instant updates (after SETUP Part D)
- [ ] Both phones on the home screen, apps **closed** (swipe them away from Recents).
- [ ] Phone 1 posts a note. Phone 2's **widget** updates within about 2–10 seconds, without opening anything.
- [ ] Same the other way round, with a doodle and a photo.
- [ ] Works on Wi-Fi **and** on mobile data.
- [ ] Cloudflare dashboard → **Workers & Pages → our-secret-notes → Logs**: you see `POST /notify` requests with status 200.

## Phase 8: Security and APK (after SETUP Part E)
- [ ] Firebase console → **Firestore → Rules** shows the published rules (from `firestore.rules`).
- [ ] The service account key file was deleted from your computer, and `git status` doesn't show it.
- [ ] Release APK installed on both phones; pair, post, widget updates instantly.

### What the security rules guarantee (tested with Firebase's emulator)
`tests/rules/rules.test.mjs` runs 15 tests that pretend to be you, your partner and a stranger:
- A stranger can't read, post, delete, list or join your pair, even if they somehow learn a code.
- A pair only becomes active after **both** phones type the other's real code.
- Nobody can post as the other person, fake the time, make a photo last longer than ~24h, or upload huge files.
- Codes can be looked up one at a time but never listed; a taken code can't be stolen.
- Push tokens are private to each phone.

The Worker has its own tests in `worker/test/` (a stranger can't trigger pushes; fake tokens are rejected; the cleanup deletes only expired photos).

Want to run the tests yourself? Install Node.js and Java, then: `cd tests/rules && npm install && npm test`, and `cd worker && npm install && npm test`.
