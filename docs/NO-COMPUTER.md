# The easy way: no Android Studio needed

GitHub builds the app for you in the cloud. You only use a web browser (a computer's browser is easiest, but a phone works too) and then download the app onto each phone.

| Step | Where | Time |
|---|---|---|
| 1 | Firebase website: create the free project | 15 min |
| 2 | GitHub website: upload one file | 2 min |
| 3 | Phones: download and install the APK | 5 min |
| 4 | Cloudflare website: instant updates | 15 min |

---

## Step 1: Firebase (free Spark plan, no card)

1. Go to **https://console.firebase.google.com** → **Create a project** → name `our-secret-notes` → turn **Google Analytics off** → **Create project**.
2. **Build → Authentication → Get started → Sign-in method → Anonymous → Enable → Save.**
3. Project home → **Android robot icon** (Add app):
   - Package name, exactly: `com.oursecretnotes.app`
   - Nickname: `Our secret notes` → **Register app**
   - **Download google-services.json** (keep it; you need it in step 2) → **Next → Next → Continue to console**
4. **Build → Firestore Database → Create database** → Standard → location closest to you (e.g. `us-west2`) → **Start in production mode** → **Create**.
5. Open the **Rules** tab. Delete what's there.
   In another tab open **https://github.com/mugdhabirari/notes/blob/main/firestore.rules**, click the **Copy raw file** button (two squares icon, top right of the file), paste it into Firebase, and click **Publish**.

## Step 2: Give GitHub your Firebase file

1. Open **https://github.com/mugdhabirari/notes/tree/main/app**.
2. **Add file → Upload files** → choose the downloaded **google-services.json**.
   (The name must be exactly `google-services.json`. If your browser saved it as `google-services (1).json`, rename it first.)
3. Click **Commit changes**.

GitHub now builds your app automatically. It takes about 5–8 minutes.

> Prefer not to do this? You can also paste the file's contents to Claude in the chat and Claude will add it. It isn't a password: the security rules protect your data.

## Step 3: Install on both phones

On **each** phone:
1. Open **https://github.com/mugdhabirari/notes/releases** in Chrome (log in to GitHub; the repo is private).
2. Tap the newest release → tap **our-secret-notes.apk** to download.
3. Tap the download notification (or **Files → Downloads**) → **Install**.
   - If asked, allow **Install unknown apps** for Chrome (**Settings** → toggle on → back).
   - If Play Protect warns, tap **More details → Install anyway**. It's your own app.
4. Open the app, pick a nickname, and pair (each phone types the other's code).
5. Add the widget: long-press the home screen → **Widgets** → **Our secret notes** → drag it on.

The partner's phone doesn't need a GitHub account: download the APK on your phone and send the file to them (e.g. Quick Share or Google Drive).

Now everything works, except the other phone's widget refreshes only when its app opens or every ~30 minutes. Step 4 makes it instant.

## Step 4: Instant updates (free Cloudflare Worker)

1. Sign up at **https://dash.cloudflare.com/sign-up** (free, no card).
2. **Workers & Pages → Create → Create Worker** (pick "Start with Hello World" if asked) → name it `our-secret-notes` → **Deploy**.
3. **Edit code** → select all the code and delete it.
   Open **https://github.com/mugdhabirari/notes/blob/main/worker/paste-into-cloudflare.js** → **Copy raw file** → paste into Cloudflare → **Deploy**.
4. Back on the Worker's page → **Settings → Variables and Secrets → Add**:
   - Type: **Secret** · Name: `FIREBASE_SERVICE_ACCOUNT`
   - Value: in Firebase go to ⚙️ **Project settings → Service accounts → Generate new private key**. Open the downloaded `.json` file with a text editor, copy **everything**, and paste it here.
   - **Deploy**. Then **delete the downloaded key file**. ⚠️ It's a master key: never share it, never upload it to GitHub, never paste it into a chat.
5. **Settings → Trigger events → Add → Cron Triggers** → enter `17 * * * *` → **Add**. (Hourly cleanup of expired photos.)
6. Copy the Worker's address shown on its page (like `https://our-secret-notes.yourname.workers.dev`). Open it in the browser: it should say **"Our secret notes worker is running 💌"**.
7. **Send that address to Claude.** (It isn't secret.) Claude puts it in the app, GitHub builds a new APK, and you install it over the old one (step 3 again).

Then run the Phase 7 test in [TESTING.md](TESTING.md).

---

## Optional: a permanent signing key (recommended before step 4)

Every APK is "signed". Without your own key, each GitHub build gets a temporary one. Then Android refuses to install a new version over an old one, so you'd have to uninstall first and pair again.

To fix that once and for all, add two **secrets** in GitHub. Claude can give you the two values.
1. **https://github.com/mugdhabirari/notes/settings/secrets/actions** → **New repository secret**.
2. Name `KEYSTORE_BASE64`, then paste the long text → **Add secret**.
3. **New repository secret** again: Name `KEYSTORE_PASSWORD`, then paste the password → **Add secret**.

From the next build on, updates install over the old version and keep your pairing. Because the build before the key existed used a temporary key, uninstall that one version once.
