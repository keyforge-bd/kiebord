# Contributing to Kiebord (keyforge-bd fork)

Thank you for your interest in making **Kiebord** better! We welcome contributions ranging from bug fixes, code optimizations, and documentation improvements to new layout definitions and themes.

This repository is a community fork of [JayedAhsan/Kiebord](https://github.com/JayedAhsan/Kiebord)
(Borno Community Edition) by **keyforge-bd**. Original developer:
**Jayed Ahsan Saad (Codepotro)** — full credit to him.

Added in this fork:

- **Screenshot support** — screenshots show in the keyboard (thumbnail pill)
  and in the clipboard panel, so they can be sent quickly.
- **Translator** — Gboard-style translator bar (Compact and Large) with
  on-device ML Kit translation plus Gemini/Groq translation using the
  user's own free API key (translator text only, never regular typing).

Fork contributors:

- **keyforge-bd** — fork maintainer
- **Muse** — contributor (screenshot support, translator, bug fixes and QC
  for this fork)

**Known bugs needing help** — see [KNOWN_BUGS.md](KNOWN_BUGS.md). In short:
the panel/settings **animation is not as smooth as the Borno keyboard** yet
([issue #2](https://github.com/keyforge-bd/kiebord/issues/2)), and **themes
are not fully fixed** yet
([issue #3](https://github.com/keyforge-bd/kiebord/issues/3)).
Issues labelled
[`good first issue`](https://github.com/keyforge-bd/kiebord/labels/good%20first%20issue)
are a good place to start.

Please take a few moments to read through this guide before you begin.

---

## 1. Project Overview & Licensing Model

Kiebord is maintained by **Codepotro**.

- **Open Source Track (Kiebord):** The source code of Kiebord is publicly available and licensed under the **GNU General Public License v3.0 (GPLv3)**.
- **Proprietary Ecosystem (Borno):** Codepotro also develops and maintains **Borno**, a closed-source, proprietary keyboard application and ecosystem.

To allow seamless collaboration between the open-source community and Codepotro's software ecosystem, **all contributors are required to agree to the [Kiebord Contributor License Agreement (CLA)](CLA.md)**.

### What the CLA Means For You:
1. **You keep your copyright:** You retain ownership of your submitted code and are free to use your own code elsewhere.
2. **Dual-Licensing Permission:** You grant Codepotro permission to use, adapt, and distribute your contribution both within the open-source Kiebord project (GPLv3) and within the closed-source Borno application (proprietary).
3. **No GPL Obligations for Borno:** Codepotro is not required to open-source Borno when incorporating contributions.

---

## 2. Code Purity & Intellectual Property Guidelines

To ensure the safety, integrity, and legality of both Kiebord and Borno:

- **100% Original Work:** All contributions must be your original creation.
- **No Decompiled Code:** Do **not** submit code, resources, or algorithms reverse-engineered, extracted, or decompiled from third-party APKs, binaries, or proprietary software.
- **No Copied Code:** Do not copy code snippets from proprietary sources without legally documented authorization.
- **No proprietary Borno fonts/assets:** Use repo fonts or open-license fonts with honest names.
- **Third-Party Open Source Code:** If your contribution relies on code from permissively licensed open-source projects (e.g., MIT, Apache 2.0, BSD), you must clearly disclose this in your Pull Request description, retain the original author's copyright notices, and include their license text.

---

## 3. Fork-specific rules (please read before changing UI/animation)

These rules come from real device testing. Breaking them reintroduces
glitches users can see:

- **Do not redesign.** Fix only the broken place; design, size, colours and
  layout stay as they are unless an issue explicitly asks for a change.
  No fake/dead UI buttons or toggles.
- **Animation:** no per-frame IME window resize (teal flash + ghost +
  height jump), no alpha fade on panels (the fade *is* the ghost),
  opaque window and panel backgrounds, one panel at a time in a single
  composition slot, enter and exit both animated with matching timing,
  no spring physics on panels. Typing speed is sacred — animation must
  never block input.
- **Privacy:** cloud AI (Gemini/Groq) is allowed **only inside the
  translator**, with the user's own API keys stored encrypted on the
  device. Never send general keyboard typing anywhere. Never commit API
  keys, keystores, or tokens. Screenshot/clipboard features are local-only.
- **Translator:** two bar sizes only (Compact default, Large). Compact is
  one chip (`Auto ⇄ BN ▾`) + typing area + provider logo, toolbar stays
  visible. Language popup uses the same chip UI, floats below the
  translator bar overlapping the keyboard, and must not change keyboard
  height. Closing the translator commits the translated text.
- **Themes:** check *all* themes' previews, not one sample. Preview must
  match the real keyboard; labels must stay readable (composite
  translucent key colours over the container before contrast maths);
  gradient backgrounds edge-to-edge with no edge lines or black corners.
- **Verify on a real device** for animation/UI changes — emulator
  screenshots cannot prove smoothness. Attach screenshots or a screen
  recording to your PR.

---

## 4. Development & Local Setup

### Prerequisites
- **Android Studio** (Ladybug / Koala or newer recommended)
- **JDK 17**
- **Android SDK & NDK** (NDK configured for native engine builds)
- **Rust Toolchain** (with `cargo-ndk` if compiling native dictionary/gesture engines under `native/borno-engine`)

### Building the Project
Clone this fork:
```bash
git clone https://github.com/keyforge-bd/kiebord.git
cd kiebord
```

Build the debug APK:
```bash
./gradlew assembleDebug
```

Run unit tests:
```bash
./gradlew testDebugUnitTest
```

Known pre-existing unit-test failures (do not chase, do not hide):
`PhoneticAutoCorrectTest`, `NumberPadToolbarTest`.

Project structure: `app/` (settings UI), `core/` (common/data/theme),
`feature/ime/` (InputMethodService, Compose keyboard, translator),
`feature/themedesigner/` (Theme Studio), `native/borno-engine/` (Rust).
Translator UI: `feature/ime/.../ui/TranslatePanelView.kt`;
panel animation: `feature/ime/.../ui/PanelAnimation.kt`.

---

## 5. Pull Request Workflow

1. **Fork & Branch:** Create a dedicated feature branch from `main`:
   ```bash
   git checkout -b fix/your-fix-name
   ```
2. **Write Clean Code:** Follow existing architectural patterns (Kotlin, Jetpack Compose, modular Gradle structure). Preserve existing comments and docstrings. Keep PRs small and focused — one bug or one theme family at a time.
3. **Run Tests:** Ensure unit tests pass locally before submitting (except the known pre-existing failures above):
   ```bash
   ./gradlew testDebugUnitTest
   ```
4. **Open a Pull Request:**
   - Use a descriptive PR title (e.g. `feat(ime): ...` or `fix(translator): ...`).
   - Link the issue it fixes (e.g. `Fixes #2`).
   - Fill out the Pull Request template, including how you verified it
     (device model/Android version, screenshots or recording for UI fixes).
   - Check the mandatory **Contributor License Agreement (CLA)** confirmation box.
   - If prompted by the automated CLA Assistant bot, comment on the PR to confirm your agreement.

## 6. Reporting bugs

Use the issue templates:
https://github.com/keyforge-bd/kiebord/issues/new/choose

Check [KNOWN_BUGS.md](KNOWN_BUGS.md) first. Include phone model, Android
version, app version, steps to reproduce, and a screenshot/recording for
visual bugs. Never include API keys, passwords, or private typing/clipboard
content.

Thank you for contributing to Kiebord and supporting the Codepotro ecosystem!

