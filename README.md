# GitHub Commit Streak Widget

An Android home-screen widget that tracks your GitHub commit streak. It shows your current streak, which days you committed this week, and a mascot whose mood changes with your activity and the time of day. It gets happy when you've committed, worried when your streak is at risk, and panicked late in the evening. The app also has a screen with your weekly history.

Built with Kotlin, Jetpack Compose, [Glance](https://developer.android.com/jetpack/compose/glance) (for the widget) and WorkManager (for background sync).

## Requirements

- **Android Studio**: a recent stable release that supports Android Gradle Plugin 9.5 and compile SDK 37
- **Android SDK Platform 37**: install it from Android Studio's SDK Manager if you don't have it
- **JDK**: no manual setup needed. The Gradle daemon is pinned to a JDK 25 toolchain (`gradle/gradle-daemon-jvm.properties`), and Gradle downloads it automatically the first time you build.
- **A device or emulator** running Android 8.0 (API 26) or newer
- **A GitHub account** and a personal access token (see below)

## Setup

### 1. Clone the repository

```bash
git clone https://github.com/Tharshen2124/GitHub-streak-widget.git
cd GitHub-streak-widget
```

### 2. Create a GitHub personal access token

The app uses the GitHub GraphQL API to read the commit contributions of the account that owns the token.

1. Go to **GitHub → Settings → Developer settings → Personal access tokens**.
2. Create a token:
   - **Fine-grained token (recommended):** the default *Public repositories (read-only)* access is enough to count commits to public repos. To include commits to private repos, choose *All repositories* (or select specific ones) and grant **Contents: Read-only**.
   - **Classic token:** no scopes are needed for public repos. Add the `repo` scope to include private repos.
3. Copy the token. GitHub only shows it once.

### 3. Add the token to `secrets.properties`

Create a file called `secrets.properties` in the **project root** (next to `settings.gradle.kts`):

```properties
GITHUB_TOKEN=github_pat_xxxxxxxxxxxxxxxxxxxx
```

This file is already in `.gitignore`, so it won't be committed.

Or you can skip the file and set a `GITHUB_TOKEN` environment variable before building:

```bash
export GITHUB_TOKEN=github_pat_xxxxxxxxxxxxxxxxxxxx
```

> **Note:** The token is compiled into the app as `BuildConfig.GITHUB_TOKEN` at build time. If you change it, **rebuild and reinstall** the app. The token is stored in the APK as plain text, and anyone who has the file can extract it with a decompiler. Keep the APK private, don't share builds with anyone else, and give the token the least access it needs and an expiry date.

### 4. Install the app on your phone

There are two ways to do this. If you just want to use the widget, Option A is easier.

#### Option A: Build an APK and install it on your phone (no Developer options needed)

1. **Build the APK:**

   ```bash
   ./gradlew assembleDebug
   ```

   (Use `gradlew.bat` on Windows.) Or, in Android Studio: **Build → Generate App Bundles or APKs → Generate APKs**.

2. **Find the file.** It's saved here:

   ```
   app/build/outputs/apk/debug/app-debug.apk
   ```

   Android Studio's default *Android* project view hides the `build` folder. Use Finder or Explorer, or on macOS run `open -R app/build/outputs/apk/debug/app-debug.apk` to show the file in Finder.

3. **Copy it to your phone.** Upload it to Google Drive, email it to yourself, send it with Quick Share or AirDrop, or copy it over USB.

4. **Install it.** On the phone, tap the APK.
   - Android will ask you to allow **Install unknown apps** for the app you opened the file from (Files, Drive, Chrome, etc.). Allow it.
   - Google Play Protect may warn you that it doesn't recognise the app. That's normal for apps that don't come from the Play Store. Tap **More details → Install anyway**.

5. **Delete the APK** from Drive, email or wherever you sent it. It contains your GitHub token (see the note in step 3).

**Updating:** build a new APK and install it over the old one. Your cached data is kept. Debug builds are signed with your computer's debug key (`~/.android/debug.keystore`), so updates must be built on the same computer. Otherwise, uninstall the old app first.

#### Option B: Install directly from your computer (for development)

This needs **USB debugging** on a real phone. Go to **Settings → About phone** and tap **Build number** 7 times, then go to **Settings → Developer options** and turn on **USB debugging**. Connect the phone and accept the prompt. Emulators work without any of this.

- **From Android Studio:** open the project folder, let Gradle sync, choose your device or emulator, and press **Run** ▶.
- **From the command line:**

  ```bash
  ./gradlew installDebug      # build and install on a connected device/emulator
  ```

### 5. Add the widget to your home screen

1. Open the app once. This starts the hourly background sync.
2. Tap the **add widget** button in the app, or long-press your home screen → **Widgets** → **Commit Streak**, and drag it onto the home screen.
3. The widget is resizable. Its default size is 4×2 cells.

## How syncing works

- A WorkManager job syncs with GitHub about **once an hour** whenever the device has a network connection. It redraws every widget you've placed.
- Tap the **refresh** icon on the widget, or refresh in the app, to sync right away.
- Results are cached on the device, so the widget still shows your last data when you're offline.
- The app fetches the last ~13 weeks first. It only goes further back (up to about 2 years) if your streak goes past that window.

## Troubleshooting

| Problem | Fix |
| --- | --- |
| Widget says **"No GitHub token"** | `secrets.properties` is missing, in the wrong folder, or has no `GITHUB_TOKEN`. Fix it, then rebuild and reinstall. |
| **"GitHub rejected the token (401)"** | The token is wrong, expired or revoked. Create a new one, update `secrets.properties`, and rebuild. |
| **Rate limit / permission error (403/429)** | Temporary. The sync retries on its own. |
| Some commits aren't counted | The app follows GitHub's normal contribution rules. A commit only counts if it was authored with an email linked to your GitHub account and is on the repo's **default branch** (or `gh-pages`). Commits to private repos also need the token permissions listed above. Only commits count, not PRs, issues or reviews. |
| Widget doesn't appear in the widget picker | Make sure the app is installed, then open it once. Some launchers need a restart. |

## Running tests

```bash
./gradlew test                 # unit tests (streak calculation, mascot moods)
./gradlew connectedAndroidTest # instrumented tests (needs a device/emulator)
```

## Project structure

```
app/src/main/java/com/example/myapplication/
├── MainActivity.kt        # App entry point; schedules sync, hosts the history screen
├── data/                  # GitHub GraphQL client, repository/cache, streak + mood logic
├── sync/                  # CommitSyncWorker: hourly background sync
├── ui/                    # Compose screen, ViewModel and theme
└── widget/                # Glance widget and its receiver
```
