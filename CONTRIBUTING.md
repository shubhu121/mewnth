# Contributing to Mewnth

Start with a small, reproducible change. To report a bug or discuss a larger change, [search the issues](https://github.com/shubhu121/mewnth/issues) first. For a security or privacy problem, follow [Security](SECURITY.md) instead.

## Make a change

1. Create a branch from the latest `main` in your fork or authorized checkout. Follow the [build instructions](README.md#run-from-source). A normal development build needs no release credentials.
2. Keep calendar rules, shared UI and database changes in `shared/`; platform integrations and widgets live in `androidApp/`, `iosApp/` and the platform source sets under `shared/src/`. Native Rust desktop work belongs in `desktop/`, not the Gradle JVM target.
3. Add a focused test for a behavior change. Useful cases include a month ending on the 31st, a time-zone change, denied calendar access and a widget after midnight.
4. Open a pull request against `main`. Explain the user-visible change, what you tested and any platform you could not check. For UI changes, use a clean emulator or simulator and invented events. Keep local settings, databases, logs, recordings, keys and build products out of the diff.

## Check your work

| Change | Local check from the repository root |
| --- | --- |
| Shared mobile code | `./gradlew :shared:jvmTest` |
| Android app or widget | `./gradlew :androidApp:assembleDebug`, then try the affected flow on a test device |
| Shared iOS code | `./gradlew :shared:compileKotlinIosSimulatorArm64` checks Kotlin compilation, not the Swift host |
| iOS app or widget | Run the **Mewnth** scheme on an Apple silicon iOS simulator and test the widget from the home screen |

For a database change, test upgrading an existing **synthetic** database as well as a fresh install. GitHub may ask a maintainer to approve checks on a fork. Never pass signing credentials to a pull request build, even locally. Use a clean environment with release signing variables unset.

## Licensing

Submit original code you have the right to contribute under **GPL-3.0-only** ([license](LICENSE)). Preserve authorship, third-party licenses and notices. Identify the source, terms and changes for any third-party material you propose. Do not copy reference images, videos or other creators' work without appropriate rights. See [Notices](NOTICES.md) for the separate status of illustrations, branding and fonts.
