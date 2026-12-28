# Mobile checks and Android drafts

**Mobile CI** runs on pull requests into `main` and pushes to `main`. Linux uses JDK 21, the Gradle wrapper, Android 37.2 and build-tools 37.0.0. It runs the shared JVM tests, requires an actual iOS simulator KLIB, and builds the normal R8-shrunk `release` variant, not `measure`. It checks the revision, widget receivers and installed APK digest on a fresh Android 17 emulator, then requires two cold starts that reach the calendar.

After Linux passes, changes to shared app code, iOS, Gradle or CI also build the Apple silicon simulator app and check the embedded WidgetKit extension and theme resources. Draft PRs defer macOS until **Ready for review**. Superseded CI runs are cancelled. The optional tours are separate: a build check does not claim UI, widget placement, or midnight behavior passed.

## Dry run

Merge a reviewed PR that increments both Android `versionName` (`X.Y.Z`) and `versionCode` in `androidApp/build.gradle.kts`. Wait for green Mobile CI on the resulting **main push**. In Actions → **Android release** → **Run workflow**, select `main` and enter the proposed unused tag, e.g. `v0.1.3`. Manual runs always use disposable signing. They check the commit, tag, version, build and emulator; they never upload an APK, access the release environment, create a tag or write a release.

## Set up signing once, before tagging

1. Protect `main` against direct pushes; require PR review and Mobile CI. Restrict creation of `v*` tags to trusted maintainers and block changes/deletion. A real run requires GitHub to report the tag as protected.
2. Create the **android-release** environment. Allow only `v*` **tags** (no branches or PR refs), require a trusted reviewer, and verify the workflow and exact commit before approval. If the repository plan cannot enforce these controls, leave signing unconfigured. Do not put signing credentials in repository or organization secrets.
3. Use a dedicated, backed-up Android distribution key. Set environment secrets `MEWNTH_KEYSTORE_BASE64` (base64 of the binary keystore), `MEWNTH_KEYSTORE_PASSWORD`, `MEWNTH_KEY_ALIAS`, `MEWNTH_KEY_PASSWORD`. Set the environment **variable** `MEWNTH_SIGNING_SHA256` to the public signing certificate's SHA-256 fingerprint (64 lowercase hex characters without colons). Keep this identity unchanged for future updates.

The preview builds use an Android debug certificate. Never promote that key. A production-signed APK **cannot upgrade those installs in place**. Removing a preview can delete local calendar data; plan data preservation with preview users before switching. CI and dry-run binaries are not updates.

## Create a draft

After a successful dry run and explicit release approval, a maintainer creates the matching `vX.Y.Z` tag on the unchanged reviewed `main` tip. The tag push rechecks the merged PR, green main run and increasing version (baseline 0.1.2 / 3 before the first release tag). Approve the protected job only for that commit. Missing or invalid signing inputs fail closed. Only this job decodes the key, in a private temporary directory with Gradle caches disabled for signing.

The job tests the **signed** APK before transferring it to the draft job for one day. The draft job alone has write access; it rechecks the tag, `main` and checksum, and creates a GitHub **draft** with release notes, `Mewnth-X.Y.Z.apk` and its `.sha256`. Verify the downloaded pair together with `sha256sum -c Mewnth-X.Y.Z.apk.sha256`. Review the notes and device behavior separately. Nothing publishes automatically to users, Google Play or the App Store.
