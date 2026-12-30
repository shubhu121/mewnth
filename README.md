# Mewnth

An illustrated calendar for Android, iOS and Windows. Turn the page for a new scene each month, mark a date with a sticker, or plan your day with timed and all-day events.

I’m a Capy Ambassador, and I built Mewnth with [Capy.ai](https://capy.ai).

![December calendars in Doodle, Meadow, Peekaboo, Pantry and Riso, from left to right](docs/images/android-0.2.3.webp)

*Doodle, Meadow, Peekaboo, Pantry and Riso in the Android 0.2.3 emulator preview. The full-screen layout may differ from your checkout.*

Choose from five themes with 60 monthly illustrations. On mobile, you can also set up repeating events and reminders. The **Today**, **Coming up** and **Month** home screen widgets can follow the app theme or use their own.

| Target | Source |
| --- | --- |
| Android 8.0+ (API 26) | [Android app and Glance widgets](androidApp/) |
| iOS 17+ | [Swift host and WidgetKit extension](iosApp/) |
| Windows 11 x64 | [Mewnth Desk](desktop/), a native Rust app built with GPUI |
| Shared mobile code | [Kotlin Multiplatform, Compose UI and SQLDelight](shared/) |

The [0.3.0 mobile preview](https://github.com/shubhu121/mewnth/pull/4) adds a daily timeline, month picker and year grid.

## Run from source

For **Mewnth Desk**, follow the [desktop build instructions](docs/desktop.md) for Windows or Linux development. The desktop app uses Cargo, not Gradle, and stores its calendar separately from your phone.

For **Android and iOS**, start with **JDK 21**. The Gradle wrapper downloads the build tools and dependencies on the first run. You can run the shared tests without a phone or an Android SDK.

```sh
git clone https://github.com/shubhu121/mewnth.git
cd mewnth
./gradlew :shared:jvmTest
```

### Android

Set `ANDROID_HOME` to your SDK directory and put `cmdline-tools/latest/bin` and `platform-tools` on your `PATH`. Install SDK Platform **37.2** (not just 37), Build Tools **36.0.0** for Gradle and **37.0.0** for the verification tools. Use Android Studio's SDK Manager or the current Android CLI:

```sh
android --no-metrics --sdk="$ANDROID_HOME" sdk install platform-tools platforms/android-37.2 build-tools/36.0.0 build-tools/37.0.0
./gradlew :androidApp:assembleDebug
```

With one emulator or development device connected:

```sh
./gradlew :androidApp:installDebug
adb shell am start -n app.mewnth/app.mewnth.android.MainActivity
```

On Windows use `gradlew.bat` instead of `./gradlew`. A local debug key cannot update an install signed with a different key. Use a clean emulator rather than uninstalling a copy with data you want to keep.

### iOS

Use an Apple silicon Mac with current Xcode, an iOS 17+ simulator runtime and JDK 21 available to Xcode. Open `iosApp/Mewnth.xcodeproj`, select the **Mewnth** scheme and an iPhone simulator, then press **Run**. Xcode builds the shared framework through Gradle.

For a device build, configure your signing team and bundle IDs for the app and widget. Use a matching App Group in both entitlements and [WidgetSnapshot.swift](iosApp/SharedSwift/WidgetSnapshot.swift).

## Data and permissions

- No Mewnth account or sync service. Your events, stickers and settings are stored locally. Device backups can include app data.
- Showing phone calendars is optional. Mewnth reads events alongside your own and does not write back. iOS calls the permission **Full Access** even for reading.
- Notifications are optional for reminders. Delivery and widget refresh depend on the OS. Event titles can appear in widgets and notifications; the iOS widget reads a local snapshot shared with the app.

## Contribute and reuse

See [Contributing](CONTRIBUTING.md) for development checks and [Security](SECURITY.md) for private reporting.

Mewnth's original program code is licensed under the [GNU GPL version 3 only](LICENSE) (`GPL-3.0-only`). That grant does **not** cover the illustrations or branding. Read the [asset and third-party notices](NOTICES.md) before redistributing a checkout or build.
