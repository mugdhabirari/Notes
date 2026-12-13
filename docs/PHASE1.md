# Phase 1: Set up your computer, Firebase and a first test run

**Goal:** the app opens on your phone and says **"Connected ✓"**. That proves the app, Firebase and the silent sign-in all work.

**Time:** about 45 to 60 minutes, mostly waiting for downloads.

You only do this on **your computer**. The other person's phone gets the app from your computer (step 7).

---

## Step 1: Install Android Studio

1. Go to **https://developer.android.com/studio** and click **Download Android Studio**. Accept the terms and download.
2. Install it:
   - **Windows:** run the `.exe` and click **Next** through everything (keep the defaults).
   - **Mac:** open the `.dmg` and drag **Android Studio** into **Applications**.
3. Open Android Studio. A **Setup Wizard** appears:
   - "Import settings?" → **Do not import settings** → OK.
   - Install type → **Standard** → Next.
   - Pick a theme you like → Next.
   - **License Agreement:** click each item on the left, select **Accept**, then click **Finish**.
   - It downloads the Android SDK (several GB). Wait until it says **Finish**, then click it.

## Step 2: Download the project code

1. On the Android Studio welcome screen, click **Clone Repository** (in some versions: **Get from VCS**).
2. On the left, pick **GitHub** → **Log In via GitHub…** → approve in the browser.
3. Choose **mugdhabirari/Notes**, then click **Clone**.
4. If asked **"Trust and open project?"**, click **Trust Project**.
5. Wait. At the bottom right you'll see "Gradle sync" running. The first sync takes 5 to 10 minutes. ☕

> ⚠️ The first sync will **fail** with a message about `google-services.json`. That's expected. You'll fix it in Step 4.

## Step 3: Create the Firebase project (free plan, no card)

1. Go to **https://console.firebase.google.com** and sign in with your Google account.
2. Click **Create a project** (or **Add project**).
3. Name: **our-secret-notes** → Continue.
4. **Google Analytics:** turn the switch **off** (we don't need it) → **Create project** → wait → **Continue**.
5. At the bottom of the left menu it should say **Spark** (that's the free plan). If it ever asks you to upgrade, **don't**.

## Step 4: Connect the Android app to Firebase

1. On the project's home page, click the **Android icon** (a little robot) labeled "Add app".
2. **Android package name:** type exactly
   ```
   com.oursecretnotes.app
   ```
3. **App nickname:** `Our secret notes`. Leave the SHA-1 box empty → **Register app**.
4. Click **Download google-services.json**.
5. Move that file into the project's **app** folder:
   - In Android Studio's left panel, click the dropdown at the top (it probably says **Android**) and switch it to **Project**.
   - Drag `google-services.json` from your Downloads folder onto the **app** folder (`Notes/app/`). Click **OK/Refactor** if asked.
   - It must sit right next to `build.gradle.kts` inside `app`, **not** inside `app/src`.
6. Back in the browser, click **Next → Next → Continue to console**. Skip the "add SDK" instructions; the code already does that.
7. In Android Studio, click the 🐘 **Sync Project with Gradle Files** button (elephant icon at the top right), or **File → Sync Project with Gradle Files**. This time it should finish without errors.

> `google-services.json` is deliberately **not** saved to GitHub (it's listed in `.gitignore`). It isn't a password, but there's no need for it to be online. Keep a copy somewhere safe.

## Step 5: Turn on silent sign-in and the database

**Anonymous sign-in:**
1. Firebase console left menu → **Build** → **Authentication** → **Get started**.
2. Tab **Sign-in method** → click **Anonymous** → turn on **Enable** → **Save**.

**Firestore database** (used from Phase 2 onward; create it now):
1. Left menu → **Build** → **Firestore Database** → **Create database**.
2. Edition (if asked): **Standard**. Database ID: leave as **(default)**.
3. **Location:** pick the one closest to you (for California: `us-west2` or the multi-region `nam5`). This **can't be changed later**.
4. **Start in production mode** → **Create**. (Production mode locks everyone out. That's what we want until Phase 2 adds our own rules.)

## Step 6: Prepare your Pixel for testing

Do this on **your** phone first:

1. **Settings → About phone** → scroll down and tap **Build number** **7 times**. Enter your PIN. You'll see "You are now a developer!"
2. **Settings → System → Developer options** → turn on **USB debugging**.
3. Plug the phone into your computer with a USB-C cable.
4. On the phone, a pop-up asks **"Allow USB debugging?"** → tick **Always allow from this computer** → **Allow**.
5. If the phone shows a "USB" notification, choose **File transfer**. (Some computers need this before they detect the phone.)

> No cable that fits? Use Wi-Fi instead: Android Studio → **Device Manager** (phone icon on the right edge) → **Pair devices using Wi-Fi**, and follow the QR code instructions (the phone needs **Developer options → Wireless debugging** turned on).

## Step 7: Run the app

1. At the top of Android Studio, next to the green ▶ button, there's a **device dropdown**. Pick your **Pixel 10 Pro**.
2. Click the green ▶ **Run** button.
3. The first build takes a few minutes. Then the app opens on your phone by itself.

Then do the same with the **Pixel 9 Pro XL**: Developer options, USB debugging, plug in, pick it in the dropdown, ▶ Run.

---

## ✅ Phase 1 test checklist

- [ ] The app icon (pink with an envelope and heart) shows up as **"Our secret notes"**.
- [ ] Opening it shows a spinner, then a green card: **"Connected ✓"** with 6 letters/numbers.
- [ ] Firebase console → **Authentication → Users**: one row per phone (type "Anonymous").
- [ ] Both phones show **different** 6-character starts.
- [ ] Close and reopen the app: it shows the **same** characters as before (the ID is remembered).
- [ ] Turn on dark mode (Quick Settings → Dark theme): the app switches to soft dark colors.

When all six boxes are ticked, tell me **"Phase 1 works"** and I'll start Phase 2 (pairing codes).

---

## 🆘 If something goes wrong

| What you see | What to do |
|---|---|
| Build error: `File google-services.json is missing` | The file isn't in the right spot. It must be `Notes/app/google-services.json`. Then sync again (elephant 🐘). |
| Build error: `No matching client found for package name` | You typed a different package name in Firebase. Firebase console → ⚙️ **Project settings** → **Add app** → Android, use `com.oursecretnotes.app` exactly, download the new json, replace the old one. |
| App says `This operation is restricted to administrators only` | Anonymous sign-in isn't turned on. Do Step 5 (Anonymous) again. |
| App says something about network/unreachable | Check the phone has internet, then tap **Try again**. |
| Phone doesn't appear in the device dropdown | Unplug and replug, set USB mode to **File transfer**, and check for the "Allow USB debugging?" pop-up on the phone. |
| Gradle error mentioning **JDK** or **Java version** | **File → Settings** (Mac: **Android Studio → Settings**) → **Build, Execution, Deployment → Build Tools → Gradle** → **Gradle JDK** → choose **jbr-21** (the one bundled with Android Studio) → OK → sync again. |
| Gradle error saying a plugin/library **requires a newer version** | Copy the full red error text and send it to me. I'll fix the version numbers. |
| Android Studio shows yellow hints like "newer version available" | Safe to ignore. |

Stuck anywhere? Send me a screenshot or copy the red error text. Errors are normal; we'll fix them together.
