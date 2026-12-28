# Mobile checks and Android drafts

**Mobile CI** runs on pull requests into `main` and pushes to `main`. Linux uses JDK 21, the Gradle wrapper, Android 37.2 and build-tools 37.0.0. It runs the shared JVM tests, requires an actual iOS simulator KLIB, and builds the normal R8-shrunk `release` variant, not `measure`. It checks the revision, all three widget receivers and distinct DEX classes, and installed APK digest on a fresh Android 17 emulator, then requires two cold starts that reach the calendar.

After Linux passes, changes to shared app code, iOS, Gradle or CI also build the Apple silicon simulator app and check the embedded WidgetKit extension and theme resources. The Kotlin/Native link runs separately before Xcode. If GitHub cannot assign the standard ARM runner, rerun only the iOS job: later attempts use a standard Intel host with the same Xcode and ARM64 simulator target. Draft PRs defer macOS until **Ready for review**. Superseded CI runs are cancelled. The optional tours are separate: a build check does not claim UI, widget placement, or midnight behavior passed.

**Public repositories are source-first.** Mobile CI and the artifact-free dry run still work, but signing inputs, local drafts and hosted signing are private-only, even on protected tags. A GitHub release draft does not hide a [public Actions artifact](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/download-workflow-artifacts): signed-in readers could download the APK before publication. Before making a private repository public, stop active release runs and remove or let any retained private artifacts expire.

## Dry run

Merge a reviewed PR that increments both Android `versionName` (`X.Y.Z`) and `versionCode` in `androidApp/build.gradle.kts`. Wait for green Mobile CI on the resulting **main push**. In Actions → **Android release** → **Run workflow**, select `main` and enter the proposed unused tag, e.g. `v0.2.3`. Manual runs always use disposable signing. They check the commit, tag, version, build and emulator; they never upload an APK, access the release environment, create a tag or write a release.

The preview builds use an Android debug certificate. Never promote that key. A production-signed APK **cannot upgrade those installs in place**. Removing a preview can delete local calendar data; plan data preservation with preview users before switching. CI and dry-run binaries are not updates.

## Private repository: owner-operated release (no plan upgrade)

Leave GitHub signing secrets **unset**. Only a private `main` push saves `android-signing-input` for three days. This is the tested, disposable-signed build, not an update. The owner can use it without running Gradle near a production key.

1. On a trusted Linux verification workstation use a fresh, full checkout of the reviewed `main`, with all tags, Python 3.10+, Git, `gh` authenticated as the owner, GNU coreutils, `unzip`, JDK 21, Android platform-tools and build-tools 37.0.0 under `ANDROID_HOME`. Inspect the merged PR and scripts. Use a private transfer directory **outside** the checkout. Example for `v0.2.3`:

   ```bash
   python3 tools/ci/check-release.py --local v0.2.3 --export /transfer/signing-input.bin
   ```

   This checks the repository, current SHA, merged PR, versions and successful main CI before downloading that run's input. If expired, rerun Mobile CI for that same main SHA. No release is created.

2. Transfer **only** that input to a separate trusted signing workstation, outside any checkout. The owner uses the backed-up distribution identity, never a debug key. Use the official SDK signer, not project scripts or Gradle. For a single-key keystore, let it prompt securely; never put passwords in arguments, files in the repository, or environment variables for this path.

   ```bash
   "$ANDROID_HOME/build-tools/37.0.0/apksigner" sign --ks /private/distribution.jks \
     --v1-signing-enabled false --v4-signing-enabled false \
     --out Mewnth-0.2.3.apk signing-input.bin
   ```

3. Return only the signed APK to the verification workstation. Set `MEWNTH_SIGNING_SHA256` from the **previously recorded public certificate fingerprint** (64 lowercase hex characters, no colons), not from the APK being tested. Set `ANDROID_SERIAL` to a clean running test emulator, e.g. `emulator-5554`. With no keys or passwords present, run:

   ```bash
   python3 tools/ci/check-release.py --local v0.2.3 --signed /transfer/Mewnth-0.2.3.apk
   ```

   This **dry run** re-fetches the green build, compares every ZIP entry to ensure only signing changed, checks the pinned signer, verifies the installed bytes and two launches, and checks the SHA-256 sidecar. It writes nothing to GitHub.

4. Only after explicit release approval, the owner creates the ordinary matching tag at that unchanged main SHA. No protected tag or GitHub environment is needed locally. Repeat step 3 on a clean emulator with **`--draft`** appended. This reruns verification, rechecks the private repository, main and existing tag, and creates only a private draft containing the tested APK, checksum and notes. The helper cannot create a tag or publish. If the tag moved, CI failed or the identity does not match, stop.

## Private repository: optional protected hosted signing

Do not enable this on a private Free plan. [GitHub's private rulesets](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/about-rulesets) require a paid plan; [required environment reviewers](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments) on private repositories require Enterprise. Unprotected tags never start hosted signing.

1. Protect `main` against direct pushes; require PR review and Mobile CI. Restrict creation of `v*` tags to trusted maintainers and block changes/deletion. A hosted release requires GitHub to report the tag as protected.
2. Create the **android-release** environment. Allow only `v*` **tags** (no branches or PR refs), require a trusted reviewer, and verify the workflow and exact commit before approval. If the repository plan cannot enforce these controls, leave signing unconfigured. Do not put signing credentials in repository or organization secrets.
3. Use a dedicated, backed-up Android distribution key. Set environment secrets `MEWNTH_KEYSTORE_BASE64` (base64 of the binary keystore), `MEWNTH_KEYSTORE_PASSWORD`, `MEWNTH_KEY_ALIAS`, `MEWNTH_KEY_PASSWORD`. Set the environment **variable** `MEWNTH_SIGNING_SHA256` to the public signing certificate's SHA-256 fingerprint (64 lowercase hex characters without colons). Keep this identity unchanged for future updates.

After a successful dry run and explicit release approval, a maintainer creates the matching **protected** `vX.Y.Z` tag on the unchanged reviewed `main` tip. The tag push rechecks the merged PR, green main run and increasing version (baseline 0.1.2 / 3 before the first release tag). Approve the protected job only for that commit. Missing or invalid signing inputs fail closed. Only this job decodes the key, in a private temporary directory with Gradle caches disabled for signing.

The job tests the **signed** APK before transferring it to the draft job for one day. The draft job alone has write access; it rechecks the tag, `main` and checksum, and creates a GitHub **draft** with release notes, `Mewnth-X.Y.Z.apk` and its `.sha256`. Verify the downloaded pair together with `sha256sum -c Mewnth-X.Y.Z.apk.sha256`. Review the notes and device behavior separately. Nothing publishes automatically to users, Google Play or the App Store.
