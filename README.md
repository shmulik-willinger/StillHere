# StillHere

StillHere is a personal Android archive for incoming WhatsApp and WhatsApp Business notifications. It saves message text and can also save photos, audio, videos, documents, and other files when Android gives it access to the attachment. Dismissing the notification or deleting the original in WhatsApp leaves a successfully saved copy in StillHere.

## Install and set up

1. Open this folder in Android Studio. Use Android SDK Platform 36 and JDK 17 or a compatible Gradle JDK.
2. Build and run the `app` configuration on an Android 10 or newer device. To build from a terminal, run `./gradlew :app:assembleDebug`. The APK is at `app/build/outputs/apk/debug/StillHere.apk`.
3. Open StillHere and accept the terms of use. From **Settings**, open Android notification access and enable **StillHere · Message archive**. On Android builds that mark sideloaded apps as restricted, Android may first require **Allow restricted settings** in StillHere's App info screen.
4. With WhatsApp in the background, have someone send you a test text. Check that Android shows the preview and that StillHere displays it in **Chats**.

For an offline debug build with Android SDK Platform 36 and Build-Tools 36.0.0 already installed, set `ANDROID_HOME` and `JAVA_HOME` and run `./scripts/build-local-debug.sh`. The script writes `build/local-debug/StillHere.apk`.

## Release build

The APK to share with people is the release build. It is not debuggable and is signed with your own release key.

1. Once, run `./scripts/create-release-key.sh`. It writes `~/.stillhere/stillhere-release.jks` and `~/.stillhere/release.properties` with a random password. Back up both files, for example in a password manager. Every later release must be signed with this same key, or Android refuses to install it as an update. If the key is lost, users have to uninstall StillHere, which deletes their archive, before they can install a new build.
2. Raise `versionCode` (and usually `versionName`) in `app/build.gradle` for each new release.
3. Run `./scripts/build-release.sh`. The APK is at `build/release/StillHere-<version>.apk`. In Android Studio, **Build → Generate App Bundles or APKs → APK** with the `release` build type uses the same key through `app/build.gradle`.

A release build cannot be installed over a debug build, because they are signed with different keys. Uninstall the debug build first. Release builds also don't write the capture trace to the log, so use a debug build when diagnosing missed messages.

## Terms of use

On first launch StillHere shows its terms of use, and the user must tick a consent box before continuing. The terms cover what the app reads, use on the user's own device only, the user's responsibility for saved content, independence from WhatsApp and Meta, and the absence of any warranty. Until the terms are accepted, the archive does not open, notifications are not saved, and shared files are refused. The accepted version and date are stored on the phone and shown under **Settings → About → Terms of use**. The text lives in `app/src/main/java/com/stillhere/archive/data/Terms.java`. Raising `Terms.VERSION` asks every user to accept again.

## Using the archive

- **Chats** lists conversations and provides search across saved titles, names, and message text.- Open **Settings → Save messages from** to choose **All chats** (the default), **1:1 chats only**, or **Groups only**. The choice applies to new notifications. Files shared to StillHere are always kept.
- Open **Settings → Save formats** to switch between **All available formats** (the default) and **Text only**. Switching modes affects new saves. Copies already in the archive stay until deleted or expired.
- If WhatsApp provides a readable file in the notification, **All available formats** saves it automatically. If the full file is only available in WhatsApp, use Android’s **Share → StillHere** while you can still access it. Imported items appear under **Shared files**. Each file can be up to 100 MB. The share screen accepts up to 20 files at a time.
- Tap an attachment to open it with an installed viewer or use **Save a copy** to write a file you choose. The encrypted archive still retains its own copy.
- **Settings** offers 1, 7, 30, or 90 days of retention, or manual deletion only. The default is 30 days. The period starts from the timestamp provided by the notification, or the import time for files shared directly. Expired entries are hidden when the archive is queried and removed when the app opens, when retention changes, or during scheduled cleanup.
- Long-press a message to delete its local copy. Use the menu inside a conversation to delete that conversation, or **Delete all saved messages** in Settings to clear the archive.
- **Pause capture** keeps existing messages and skips new notifications until you resume. **App lock** uses the device's screen lock to restrict the archive view.

Capture depends on what WhatsApp exposes in Android notifications. Messages can be missed when the chat is open or previews are hidden. A preview that says “Photo” or “Voice message” may only contain text. When WhatsApp withholds the attachment itself, StillHere cannot copy the original automatically or recover it after deletion. Capture begins when notification access is enabled and does not read prior WhatsApp history. Android conversation identifiers are used when available. When metadata is limited, grouping and duplicate detection are best effort.

## Project structure

| Folder | Responsibility |
| --- | --- |
| `app/src/main/java/com/stillhere/archive/capture` | Android notification listener and message extraction |
| `app/src/main/java/com/stillhere/archive/data` | SQLite archive, encryption, user preferences, and retention job |
| `app/src/main/java/com/stillhere/archive/ui` | Native Android screens, search, navigation, and device authentication |
| `app/src/main/res` | App identity, light and dark themes, and backup rules |
| `scripts` | Offline debug APK build with the Android SDK |

The app uses native Android views and Java 17. It has no server, network permission, analytics, or third-party runtime dependencies. The archive is stored in app-private SQLite. Message text, sender and file names, conversation titles, and attachment bytes are protected with AES-GCM using an Android Keystore key. Attachments are encrypted in chunks so they can be read locally without writing a decrypted temporary file. The indexes use keyed identifiers. Message timestamps are stored separately for sorting and retention. The optional app lock protects the UI, while Android Keystore allows background capture. Backup and device transfer are disabled for the archive. Uninstalling StillHere clears its local data.

## Verification

Run `./gradlew :app:assembleDebug :app:lintDebug` to verify the build. The core device check is to capture a message, have the sender use WhatsApp's **Delete for everyone**, and verify the original text is still visible in StillHere. Repeat with group messages, identical incoming texts, paused capture, and hidden previews. Try both save formats, share files to StillHere, and open a saved file after removing the source. Test that expiry and deletion remove both the text and attached files.

## Trademarks

StillHere is an independent project. It is not affiliated with, endorsed by, or sponsored by WhatsApp LLC or Meta Platforms, Inc. WhatsApp is a trademark of WhatsApp LLC.
