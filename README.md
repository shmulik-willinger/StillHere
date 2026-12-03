<p align="center">
  <img src="docs/images/logo.svg" width="96" height="96" alt="StillHere logo">
</p>

<h1 align="center">StillHere</h1>

<p align="center">
  <strong>Keep your WhatsApp messages, even after the sender deletes them.</strong><br>
  A private message archive for Android that never leaves your phone.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-10%2B-0A574A?style=flat-square&logo=android&logoColor=white" alt="Android 10 or newer">
  <img src="https://img.shields.io/badge/version-1.0.0-0A574A?style=flat-square" alt="Version 1.0.0">
  <img src="https://img.shields.io/badge/price-free-0A574A?style=flat-square" alt="Free">
  <img src="https://img.shields.io/badge/internet-not%20used-0A574A?style=flat-square" alt="No internet access">
</p>

<p align="center">
  <a href="https://github.com/shmulik-willinger/StillHere/raw/main/build/release/StillHere-1.0.0.apk"><strong>⬇&nbsp; Download StillHere 1.0.0 (APK, 105 kB)</strong></a>
  &nbsp;·&nbsp;
  <a href="#set-up-in-5-minutes">Setup guide</a>
  &nbsp;·&nbsp;
  <a href="#frequently-asked-questions">FAQ</a>
</p>

---

## What StillHere does

Someone sends you a message on WhatsApp, and a minute later it's gone: *"This message was deleted."* StillHere makes sure you still have it.

When a WhatsApp message arrives, your phone shows a notification. StillHere quietly keeps a private, encrypted copy of it on your phone. If the sender later uses **Delete for everyone**, your copy stays in StillHere.

<p align="center">
  <img src="docs/images/how-it-works.svg" width="100%" alt="How StillHere works: a message arrives, StillHere keeps a copy, and the message is still there after it is deleted">
</p>

- **Text, photos, voice notes, documents and videos.** You can view them all inside the app, and voice notes play right in the chat.
- **Private by design.** StillHere has no internet access, needs no account, and never sends anything anywhere. Everything is encrypted and stays on your phone.
- **Hands-free.** Once it's set up, there's nothing to do. Open StillHere whenever you want to look something up.
- **Free and open source.** No ads, no subscription and no license fee. The code is available under the [MIT License](LICENSE).

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/images/screen-chats.svg" width="250" alt="Chat list"></td>
    <td align="center" width="33%"><img src="docs/images/screen-chat.svg" width="250" alt="A saved chat"></td>
    <td align="center" width="33%"><img src="docs/images/screen-settings.svg" width="250" alt="Settings"></td>
  </tr>
  <tr>
    <td align="center"><strong>Your saved chats</strong><br><sub>Search every name and message</sub></td>
    <td align="center"><strong>Messages and media</strong><br><sub>Photos, voice notes, files and videos</sub></td>
    <td align="center"><strong>You're in control</strong><br><sub>Choose what to keep, and for how long</sub></td>
  </tr>
</table>

---

## Set up in 5 minutes

<p align="center">
  <img src="docs/images/setup-steps.svg" width="100%" alt="Setup in four steps: install the app, accept the terms, allow notifications, link WhatsApp files">
</p>

### Step 1: Install the app

1. On your Android phone, open the **[download link](https://github.com/shmulik-willinger/StillHere/raw/main/build/release/StillHere-1.0.0.apk)** and download `StillHere-1.0.0.apk`.
2. Open the downloaded file from the notification, or from the **Downloads** or **Files** app.
3. If your phone asks, allow your browser or Files app to **install unknown apps**, then go back and tap **Install**.
4. If Google Play Protect shows a warning, tap **More details → Install anyway**. You see this warning because StillHere comes directly from its maker rather than from the Play Store.

### Step 2: Accept the terms

Open **StillHere**. Read the short terms of use, tick **"I will use StillHere only on my own device, and I agree to these terms"**, and tap **Accept and continue**.

### Step 3: Allow notification access *(required)*

StillHere saves messages by reading the WhatsApp notifications on your phone, so it needs your permission to see them.

1. In StillHere, open **Settings** and tap **Open Android settings**.
2. Find **StillHere · Message archive** and turn it **on**, then confirm with **Allow**.

> [!IMPORTANT]
> **Does the switch look grey, or does your phone say "Restricted setting"?** Newer Android versions add this extra step for apps that don't come from the Play Store:
> 1. Open your phone's **Settings → Apps → StillHere**.
> 2. Tap the **⋮** menu in the top corner, then **Allow restricted settings**, and confirm with your PIN or fingerprint.
> 3. Go back and turn on notification access again.

### Step 4: Allow background activity *(recommended)*

To save battery, some phones stop apps that run in the background, and messages that arrive while StillHere is stopped aren't saved. If StillHere shows an **Allow background activity** card in **Settings**, tap **Allow**, or tap **Open app settings** and choose **Battery → Unrestricted**.

### Step 5: Link your WhatsApp files *(recommended)*

WhatsApp doesn't put documents and videos inside its notifications, so StillHere copies them from WhatsApp's own folder on your phone. Give it access once, right after installing:

1. In StillHere, open **Settings**. Until it's linked, the **WhatsApp files** row is shown in **red** with the words **"Not linked"**.
2. Tap **WhatsApp files**. Android opens WhatsApp's **Media** folder.
3. Tap **Use this folder**, then **Allow**.
4. The row turns back to normal and reads **"Linked · documents and videos are copied from WhatsApp"**.

> [!TIP]
> **Using WhatsApp Business too?** Tap **WhatsApp files** again and choose **Link WhatsApp Business folder**.

If you skip this step, text, photos and voice notes are still saved. Documents and videos then show **"Tap to get the file from WhatsApp"**, and tapping one takes you through the same steps.

### Check that it works

Ask a friend to send you a WhatsApp message while WhatsApp is closed or in the background. The message should appear in StillHere under **Chats** within a few seconds. You're all set! 🎉

---

## What gets saved

| ✅ Saved | ❌ Not saved |
| --- | --- |
| Text messages, in personal chats and groups | Messages you **send** |
| Photos, when WhatsApp includes them in the notification | Messages that arrive while that chat is **open on your screen** (WhatsApp shows no notification) |
| Voice notes and audio | Messages from **muted** chats, or when WhatsApp notifications are turned off |
| Documents and videos, once WhatsApp files are linked (step 5) and WhatsApp has downloaded the file | Messages received **before** StillHere was installed and set up |
| Files you share to StillHere yourself (**Share → StillHere**) | Calls, Status updates, and messages deleted *before* the notification arrived |

StillHere works with both **WhatsApp** and **WhatsApp Business**.

---

## Using StillHere

| To… | Do this |
| --- | --- |
| Find a message | Use the search bar in **Chats**. It searches names, group names and message text. |
| View a photo or play a video | Tap it. |
| Play a voice note | Tap ▶ in the chat. |
| Open or save a file | Tap the file, then choose **Open with another app** or **Save a copy**. |
| Delete one saved message | Press and hold the message, then confirm **Delete**. |
| Delete a whole chat | Open the chat and use the **⋮** menu. |
| Delete everything | **Settings → Delete all saved messages**. |
| Choose which chats to save | **Settings → Save messages from**: All chats, 1:1 chats only, or Groups only. |
| Save text only | **Settings → Save formats → Text only**. All available formats is the default. |
| Keep messages longer | **Settings → Keep messages for**: 1, 7, 30 or 90 days, or until you delete them. |
| Stop saving for a while | **Settings → Pause capture**. |
| Lock the app | **Settings → App lock** uses your phone's PIN, pattern or fingerprint. |

---

## Privacy and security

- **Nothing leaves your phone.** StillHere doesn't ask for internet access, so it can't send your messages anywhere. It has no servers, accounts, analytics or ads.
- **Encrypted storage.** Messages, names and attachments are encrypted with a key stored in your phone's secure hardware (Android Keystore).
- **No cloud backup.** The archive is excluded from Google backups and phone-to-phone transfers, so your saved messages stay on this phone only.
- **Only WhatsApp.** Android gives notification access to all notifications, but StillHere saves only WhatsApp and WhatsApp Business messages and ignores everything else.
- **You decide what stays.** Saved messages expire automatically after the period you choose (30 days by default), and you can delete anything at any time. Uninstalling StillHere erases all of its data.

---

## Frequently asked questions

### Installing

<details>
<summary><strong>How do I install an app that isn't on the Play Store?</strong></summary>
<br>

Download the APK on your phone and open it. Android asks you to allow your browser or Files app to install unknown apps. Allow it, go back and tap **Install**. You only need to allow this once. You can turn the permission off again afterwards in **Settings → Apps → (your browser) → Install unknown apps**.
</details>

<details>
<summary><strong>Play Protect says the app is unsafe or unrecognised. Is it safe?</strong></summary>
<br>

Play Protect warns about any app that doesn't come from the Play Store. StillHere asks for very few permissions and has no internet access, so it can't send your data anywhere. To continue, tap **More details → Install anyway**.
</details>

<details>
<summary><strong>Which phones are supported?</strong></summary>
<br>

Any Android phone with **Android 10 or newer**, including Samsung, Pixel, Xiaomi, OnePlus and others. There's no iPhone version, because iOS doesn't let apps read other apps' notifications.
</details>

<details>
<summary><strong>How do I update to a new version?</strong></summary>
<br>

Download the new APK and install it over the existing app. Your saved messages and settings are kept.

If you installed an early **test build** of StillHere, Android won't install the official version over it. Uninstall the test build first. Note that uninstalling erases the messages saved by the test build.
</details>

### Permissions and setup

<details>
<summary><strong>Why does StillHere need notification access?</strong></summary>
<br>

That's how StillHere sees new messages. WhatsApp doesn't share messages with other apps, but it does show them in notifications. StillHere keeps a copy of each WhatsApp notification as it arrives, and it ignores notifications from all other apps.
</details>

<details>
<summary><strong>I can't turn on notification access. The switch is grey or says "Restricted setting".</strong></summary>
<br>

Android 13 and newer protect this setting for apps installed outside the Play Store. Open **Settings → Apps → StillHere**, tap **⋮** in the top corner, choose **Allow restricted settings**, and confirm. Then turn on notification access again. On some phones, the ⋮ menu only appears after you've tried to turn on notification access once.
</details>

<details>
<summary><strong>Which WhatsApp settings should I check?</strong></summary>
<br>

- **Notifications on.** In WhatsApp, go to **Settings → Notifications** and make sure message and group notifications are on. StillHere can only save what WhatsApp shows as a notification.
- **Chats not muted.** Muted chats don't show notifications, so their messages aren't saved.
- **Media auto-download** *(for documents and videos)*. In WhatsApp, go to **Settings → Storage and data → Media auto-download** and allow documents and videos. StillHere copies files only after WhatsApp has downloaded them.
</details>

<details>
<summary><strong>Do I need to keep StillHere open?</strong></summary>
<br>

No. StillHere works in the background, even after a restart. On some phones, especially Samsung, Xiaomi and OnePlus, battery saving can stop background apps. If StillHere shows an **Allow background activity** card in **Settings**, follow it and set **Battery → Unrestricted**.
</details>

### Saving messages

<details>
<summary><strong>Some messages are missing. Why?</strong></summary>
<br>

The usual reasons are:

1. **The chat was open on your screen.** WhatsApp doesn't show a notification for a chat you're looking at.
2. **The chat is muted**, or WhatsApp notifications are off.
3. **Background activity is restricted.** See step 4 of the setup guide.
4. **Capture is paused.** Check **Settings → Pause capture**.
5. **Notification access was turned off.** Some phones turn it off after an update. **Settings** in StillHere shows whether capture is active.
6. **The sender deleted the message before the notification reached your phone**, for example while your phone was offline.
</details>

<details>
<summary><strong>Can StillHere recover messages deleted before I installed it?</strong></summary>
<br>

No. StillHere can only save messages that arrive after it's set up. It doesn't read your WhatsApp history or backups.
</details>

<details>
<summary><strong>A photo only shows the word "Photo". Why?</strong></summary>
<br>

WhatsApp doesn't always include the picture in its notification. This happens, for example, when several messages arrive together or when auto-download is off. In those cases, StillHere only receives the text "Photo". To keep a specific photo, open it in WhatsApp and use **Share → StillHere**.
</details>

<details>
<summary><strong>Documents and videos say "Tap to get the file from WhatsApp". What should I do?</strong></summary>
<br>

Link WhatsApp's **Media** folder (step 5 of the setup guide). If **Settings → WhatsApp files** is red, it isn't linked yet. You can also just tap the document or video, and StillHere asks you to link the folder. Once it's linked, StillHere finds the file and keeps its own encrypted copy, which stays available even if the file is later deleted from WhatsApp. StillHere also checks automatically a few times in the minutes after the message arrives. If the file isn't found, open the chat in WhatsApp, download the file, and tap it again in StillHere.
</details>

<details>
<summary><strong>Does it work with groups and WhatsApp Business?</strong></summary>
<br>

Yes, both. You can choose to save **All chats**, **1:1 chats only** or **Groups only** in **Settings → Save messages from**.
</details>

<details>
<summary><strong>Does the sender know I saved their message?</strong></summary>
<br>

No. StillHere doesn't change anything in WhatsApp. It doesn't mark messages as read, and it doesn't send anything to anyone.
</details>

### Privacy and data

<details>
<summary><strong>Where are my messages stored? Can anyone else see them?</strong></summary>
<br>

Only on your phone, encrypted. StillHere has no internet access, no account and no server, so nobody else, including the app's maker, can see your messages. Turn on **Settings → App lock** to require your PIN or fingerprint to open the app.
</details>

<details>
<summary><strong>How long are messages kept?</strong></summary>
<br>

**30 days** by default, counted from when each message was sent. You can change this in **Settings → Keep messages for** to 1, 7, 30 or 90 days, or keep messages until you delete them yourself.
</details>

<details>
<summary><strong>What happens if I uninstall the app or change phones?</strong></summary>
<br>

Uninstalling StillHere permanently erases everything it saved. To keep your messages private, the archive isn't included in Google backups or phone transfers, so it doesn't move to a new phone.
</details>

<details>
<summary><strong>Is it legal to use?</strong></summary>
<br>

StillHere is meant for saving messages that were sent **to you**, on **your own phone**. Don't install it on someone else's device. The rules about keeping messages differ from country to country, and you're responsible for how you use what you save. The full terms are shown when you first open the app and in **Settings → Terms of use**.
</details>

### About

<details>
<summary><strong>Is StillHere really free?</strong></summary>
<br>

Yes. It's free to use, with no ads, subscriptions or in-app purchases, and its source code is open under the [MIT License](LICENSE).
</details>

<details>
<summary><strong>How do I send feedback or report a problem?</strong></summary>
<br>

Message the maker, Shmulik Willinger, on **[LinkedIn](https://www.linkedin.com/in/shmulikwillinger)**, or tap **Settings → Made by Shmulik Willinger** in the app.
</details>

---

## For developers

<details>
<summary><strong>Build from source</strong></summary>
<br>

**Requirements:** Android SDK Platform 36, Build-Tools 36.0.0, JDK 17.

- **Android Studio:** open this folder and run the `app` configuration on an Android 10+ device.
- **Gradle:** `./gradlew :app:assembleDebug` writes `app/build/outputs/apk/debug/StillHere.apk`.
- **Offline script:** set `ANDROID_HOME` and `JAVA_HOME`, then run `./scripts/build-local-debug.sh`. It writes `build/local-debug/StillHere.apk`.

Debug builds log a capture trace, which helps when you're diagnosing missed messages. Release builds don't.
</details>

<details>
<summary><strong>Release build and signing</strong></summary>
<br>

The release APK isn't debuggable and is signed with a private release key.

1. **Once:** run `./scripts/create-release-key.sh`. It writes `~/.stillhere/stillhere-release.jks` and `~/.stillhere/release.properties` with a random password. **Back up both files.** Every future release must be signed with the same key, or Android refuses to install it as an update. If the key is lost, users must uninstall the app, which erases their archive, before they can install a new build.
2. Raise `versionCode` and `versionName` in `app/build.gradle`.
3. Run `./scripts/build-release.sh`. It writes `build/release/StillHere-<version>.apk`. In Android Studio, **Build → Generate App Bundles or APKs → APK** with the `release` build type uses the same key.

A release build can't be installed over a debug build, because they're signed with different keys.
</details>

<details>
<summary><strong>Architecture</strong></summary>
<br>

| Folder | Responsibility |
| --- | --- |
| `app/src/main/java/com/stillhere/archive/capture` | Notification listener and message extraction (MessagingStyle) |
| `app/src/main/java/com/stillhere/archive/data` | SQLite archive, encryption, WhatsApp media lookup, settings, retention and terms |
| `app/src/main/java/com/stillhere/archive/ui` | Native Android screens, media viewers, search, navigation and device authentication |
| `app/src/main/res` | App identity, light and dark themes, and backup rules |
| `scripts` | Offline debug build, release key creation and release build |
| `build/release` | Published release APKs |

- Native Android views and Java 17, with no third-party runtime dependencies and no `INTERNET` permission.
- Message text, names, titles and attachment bytes are encrypted with AES-GCM using an Android Keystore key. Attachments are stored in encrypted chunks and played back through a `MediaDataSource`, so no decrypted temporary file is ever written.
- Photos and voice notes come from the notification's content URI. Documents and videos are matched in WhatsApp's media folder, which the user grants through the Storage Access Framework: documents by file name, videos by time. Lookups are retried for up to 5 minutes after the message arrives.
- Indexes use keyed identifiers. Backup and device transfer are disabled.
- The terms of use live in `data/Terms.java`. Raising `Terms.VERSION` asks every user to accept them again.
</details>

<details>
<summary><strong>Verification checklist</strong></summary>
<br>

Run `./gradlew :app:assembleDebug :app:lintDebug`. On a device, check each of these:

- Capture a message, have the sender use **Delete for everyone**, and confirm the text is still in StillHere.
- Repeat with groups, identical incoming texts, paused capture and hidden previews.
- Receive a photo, a voice note, a document and a video, and confirm each one opens or plays.
- Try both save formats, share files to StillHere, and open a saved file after deleting the source.
- Confirm that expiry and deletion remove both the text and its attachments.
</details>

---

## License

StillHere is licensed under the [MIT License](LICENSE).

The Gradle wrapper files (`gradlew`, `gradlew.bat` and `gradle/wrapper/gradle-wrapper.jar`) are part of Gradle and stay under the Apache License 2.0, as stated in the script headers and in the license file inside the jar. The MIT License doesn't apply to them.

## Terms and trademarks

By using StillHere you agree to the terms of use shown when you first open the app, which you can also find in **Settings → Terms of use**. StillHere is provided as is, without warranty.

StillHere is an independent project. It isn't affiliated with, endorsed by or sponsored by WhatsApp LLC or Meta Platforms, Inc. WhatsApp is a trademark of WhatsApp LLC.

<p align="center"><sub>Made by <a href="https://www.linkedin.com/in/shmulikwillinger">Shmulik Willinger</a></sub></p>
