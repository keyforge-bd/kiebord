# Emulator test (GitHub Actions)

VM emulator is too slow (no KVM), and the PC must stay free for video
work — so the keyboard smoke test runs on GitHub Actions, whose Linux
runners have KVM hardware acceleration.

## What it does

`.github/workflows/emulator-test.yml`:

1. Enables KVM, sets up JDK 17 + Rust (`x86_64-linux-android`) +
   cargo-ndk + Android SDK platform 36 / NDK 26.2.11394342.
2. Patches **only the CI checkout** to x86_64 (`abiFilters` in
   `app/build.gradle.kts`, cargo-ndk `-t` in `feature/ime/build.gradle.kts`).
   The phone release build is universal ARM; repo files are untouched.
3. Builds `assembleDebug` — debug signing is automatic, so **no
   release keystore / secrets are needed** (`keystore/` is gitignored).
4. Boots a Pixel 6 emulator (API 34, google_apis, x86_64, animations
   off) via `reactivecircus/android-emulator-runner` and runs
   `scripts/emulator-test.sh`:
   - installs the APK, `ime enable` + `ime set`
     `com.codepotro.borno.kiebord/com.codepotro.borno.feature.ime.KiebordService`
   - opens Settings search, taps the text field
   - **fails the job if the keyboard window never shows**
     (`dumpsys input_method` → `mInputShown=true`)
   - best-effort: taps Translate toolbar icon and mic icon
     (uiautomator coordinates) for extra screenshots
5. Uploads screenshots/logs as the **`emulator-screenshots`** artifact
   (`keyboard-open.png`, `keyboard-typed.png`, `translator.png`,
   `voice.png`; on failure also `failure.png`, `logcat.txt`,
   `input_method.txt`).

## How to run

- Push to `main`/`master`, or
- GitHub repo → **Actions** tab → *Emulator Test* → **Run workflow**.

Then open the finished run → **Artifacts** → `emulator-screenshots`.

Locally against any booted emulator/device:

```bash
APK_PATH=app/build/outputs/apk/debug/app-debug.apk bash scripts/emulator-test.sh
```

(APK must be an x86_64 build for x86_64 emulators.)

## Cost / minutes

- **Public repo:** Actions minutes are free.
- **Private repo:** free plan includes 2,000 minutes/month; Linux
  runners bill 1x. One run here is roughly 10–20 minutes
  (Rust + Gradle build dominates; caches help on repeat runs).

## Notes

- Do not push this fork to the upstream `JayedAhsan/Kiebord` repo —
  use your own fork/repo. The workflow needs no secrets.
- Translator/mic screenshots are best-effort: if uiautomator cannot
  see the toolbar nodes, those two shots are skipped but the job
  still passes on the keyboard-open check.
