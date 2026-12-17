# Setup guide: from zero to the widget on both phones

Do these parts in order. Each part ends with a small check so you know it worked.

| Part | What | Time |
|---|---|---|
| A | Install Android Studio and download the code | 30–45 min (mostly downloads) |
| B | Create the Firebase project (free, no card) | 15 min |
| C | Run the app on both Pixels and test phases 2–6 | 30 min |
| D | Cloudflare Worker for instant updates (Phase 7) | 20 min |
| E | Build an installable APK (Phase 8) | 15 min |

Got a red error anywhere? Copy the text (or take a screenshot). Errors are normal and usually quick to fix.

---

## Part A: Android Studio and the code

### A1. Install Android Studio
1. Go to **https://developer.android.com/studio** → **Download Android Studio** → accept → download.
2. Install it. **Windows:** run the `.exe` and keep clicking **Next**. **Mac:** open the `.dmg` and drag it into **Applications**.
3. Open it. In the **Setup Wizard**: **Do not import settings** → **Standard** → pick a theme → on **License Agreement** click each item on the left and **Accept** → **Finish**. Wait for the SDK download, then **Finish**.

### A2. Download the project
1. On the welcome screen click **Clone Repository** (older versions: **Get from VCS**).
2. Choose **GitHub** on the left → **Log In via GitHub…** → approve in the browser.
3. Pick **mugdhabirari/notes** → **Clone** → if asked, **Trust Project**.
4. Gradle sync starts (bottom right). The first time takes 5–10 minutes.
   It will **fail** complaining about `google-services.json`. That's expected; you'll add that file in B3.

> **Later, to get the newest code:** menu **Git → Pull…** → **Pull**. Then click the 🐘 elephant (Sync Project with Gradle Files).

---

## Part B: Firebase (free Spark plan)

### B1. Create the project
1. Go to **https://console.firebase.google.com** and sign in with your Google account.
2. **Create a project** → name `our-secret-notes` → Continue.
3. Turn **Google Analytics off** → **Create project** → **Continue**.
4. The bottom-left of the console should say **Spark** (free). If you're ever asked to upgrade, **don't**.

### B2. Turn on silent sign-in
**Build → Authentication → Get started → Sign-in method → Anonymous → Enable → Save.**

### B3. Register the Android app and get `google-services.json`
1. Project home → click the **Android robot icon** ("Add app").
2. Package name, exactly: `com.oursecretnotes.app` · Nickname: `Our secret notes` · leave SHA-1 empty → **Register app**.
3. **Download google-services.json**.
4. In Android Studio, switch the left panel's dropdown from **Android** to **Project**. Drag the file onto the **app** folder so it sits at `notes/app/google-services.json` (next to `build.gradle.kts`, **not** inside `src`).
5. Back in the browser: **Next → Next → Continue to console**.
6. In Android Studio click the 🐘 **Sync Project with Gradle Files** button (top right). It should finish without red errors now.

> This file is deliberately kept out of GitHub (see `.gitignore`). Keep a backup copy somewhere.

### B4. Create the database and add the security rules
1. **Build → Firestore Database → Create database**.
2. Edition **Standard** (if asked), ID **(default)**, location **closest to you** (for California: `us-west2`). This can't be changed later.
3. **Start in production mode** → **Create**.
4. Open the **Rules** tab. Delete everything in the editor.
5. In Android Studio, open **`firestore.rules`** (top level of the project), select all (Ctrl+A / Cmd+A), copy, and paste it into the Firebase Rules editor.
6. Click **Publish**.

✅ **Check:** the Rules tab shows the text starting with `rules_version = '2';` and a "last published" time.

---

## Part C: Run on both phones and test

### C1. Prepare each Pixel (do on both phones)
1. **Settings → About phone** → tap **Build number** 7 times → enter your PIN → "You are now a developer!"
2. **Settings → System → Developer options** → turn on **USB debugging**.
3. Plug the phone into the computer (USB-C). On the phone: **Allow USB debugging?** → tick **Always allow** → **Allow**.
   If it isn't detected, pull down the notification shade, tap the USB notification and pick **File transfer**.

> No cable? Turn on **Developer options → Wireless debugging**, then in Android Studio use **Device Manager → Pair devices using Wi-Fi**.

### C2. Install the app
1. At the top of Android Studio, choose the phone in the **device dropdown** (next to the green ▶).
2. Click ▶ **Run**. The first build takes a few minutes. The app opens on the phone.
3. Plug in the **other** Pixel, select it in the dropdown, and click ▶ again.

Now follow **[TESTING.md](TESTING.md)** for Phases 2–6.

---

## Part D: Instant updates with a free Cloudflare Worker (Phase 7)

Until this part is done, the app works fully, but the *other* phone's widget only refreshes when its app is opened or every ~30 minutes. This part makes it refresh within seconds.

### D1. Install Node.js
Download the **LTS** version from **https://nodejs.org** and install it with the default options. Restart Android Studio afterwards.

### D2. Create a free Cloudflare account
Sign up at **https://dash.cloudflare.com/sign-up** (free, no card needed). Verify your email.

### D3. Deploy the Worker
In Android Studio open the terminal: **View → Tool Windows → Terminal**. Type these one at a time and press Enter after each:

```
cd worker
npm install
npx wrangler login
```
A browser opens. Click **Allow**, then come back.

```
npx wrangler deploy
```
- If it asks to **register a workers.dev subdomain**, type a name (for example your initials) and confirm.
- At the end it prints an address like **`https://our-secret-notes.yourname.workers.dev`**. Copy it.

✅ **Check:** open that address in your browser. It says **"Our secret notes worker is running 💌"**.

### D4. Give the Worker the Firebase key (kept secret)
1. Firebase console → ⚙️ (next to "Project Overview") → **Project settings** → **Service accounts** tab → **Generate new private key** → **Generate key**. A `.json` file downloads.
   ⚠️ This file is a master key to your Firebase project. Never send it to anyone, never put it in the app or in GitHub.
2. In the Android Studio terminal (still inside `worker`), type the command for your computer. Replace the path with where the file downloaded.

   **Mac:**
   ```
   npx wrangler secret put FIREBASE_SERVICE_ACCOUNT < ~/Downloads/our-secret-notes-firebase-adminsdk-xxxxx.json
   ```
   **Windows (PowerShell, the default Terminal):**
   ```
   Get-Content "$HOME\Downloads\our-secret-notes-firebase-adminsdk-xxxxx.json" -Raw | npx wrangler secret put FIREBASE_SERVICE_ACCOUNT
   ```
   (Tip: type the start of the file name and press **Tab** to auto-complete it.)
3. It prints **✨ Success! Uploaded secret FIREBASE_SERVICE_ACCOUNT**.
4. **Delete the downloaded key file** (and empty the trash/recycle bin). Cloudflare now keeps it encrypted, so you don't need the file anymore. If you ever do, generate a new one.

### D5. Tell the app the Worker's address
1. In Android Studio open **`gradle.properties`** (top level of the project).
2. Change the last line to your address from D3, for example:
   ```
   ourSecretNotesWorkerUrl=https://our-secret-notes.yourname.workers.dev
   ```
3. Click 🐘 **Sync**, then ▶ **Run** again on **both** phones.

✅ **Check:** do the Phase 7 test in [TESTING.md](TESTING.md).

> Pixels deliver these pushes quickly. If updates ever seem slow: long-press the app icon → **App info → App battery usage → Unrestricted**.

---

## Part E: Build an APK and install it without the Play Store (Phase 8)

Running from Android Studio (▶) already installs a working app. Part E makes a proper **release APK**: a single file you can keep and reinstall any time, no computer needed.

### E1. Build the signed APK
1. Menu **Build → Generate Signed App Bundle or APK…** → choose **APK** → **Next**.
2. **Key store path → Create new…**
   - Save it somewhere safe **outside** the project, e.g. `Documents/our-secret-notes.jks`.
   - Choose a password (and the same for the key), Alias: `key0`, fill in just your first name → **OK**.
   - ⚠️ **Back up this .jks file and its password.** Future updates must be signed with the same key, or you'll need to uninstall first (which wipes the pairing).
3. **Next** → choose **release** → **Create**.
4. When it finishes, click **locate** in the pop-up (bottom right). The file is `app/release/app-release.apk`.

### E2. Install on each phone
1. Copy `app-release.apk` to the phone: USB (**File transfer** mode, drop it into **Download**), or upload it to Google Drive and open it on the phone.
2. On the phone, open **Files → Downloads → app-release.apk**.
3. If asked, allow **Install unknown apps** for Files/Drive (**Settings** button → toggle on → back).
4. **Install**. If Play Protect says "unknown app", tap **More details → Install anyway**. (It's your own app.)

> If the phone already has the version from ▶ Run, Android may say "App not installed" because the signature differs. Uninstall the old one first, then install the APK, and **pair again** (unlinking isn't needed; the old pair is simply replaced).

### E3. Add the widget
1. Long-press an empty spot on the home screen → **Widgets**.
2. Find **Our secret notes** → drag it onto the home screen. It's 4×3 by default.
3. Long-press the widget → drag the handles to resize.

---

## How much does this cost?

Nothing. Two people posting all day use a tiny slice of the free limits:

| Service | Free limit | You'll use about |
|---|---|---|
| Firestore reads | 50,000 / day | a few hundred |
| Firestore writes | 20,000 / day | a few dozen |
| Firestore storage | 1 GB | photos ~250 KB, voice notes ~240 KB/min, doodles ~50 KB. Thousands fit |
| Cloudflare Worker | 100,000 requests / day | a few dozen |
| FCM pushes | unlimited | a few dozen |
