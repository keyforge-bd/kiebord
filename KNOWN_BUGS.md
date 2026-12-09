# Known Bugs

This is a community fork of [JayedAhsan/Kiebord](https://github.com/JayedAhsan/Kiebord)
(Borno Community Edition, GPL-3.0) by **keyforge-bd**. Added in this fork:
screenshot support (screenshots show in the keyboard and clipboard) and a
translator with Gemini/Groq translation using the user's own free API key.

The bugs below are known and open. **Help fixing them is very welcome** —
issues labelled [`good first issue`](https://github.com/keyforge-bd/kiebord/labels/good%20first%20issue)
are a good place to start. Please verify an item against current `main`
before fixing it, and read [CONTRIBUTING.md](CONTRIBUTING.md) first.

## Main known bugs

### 1. Animation is not as smooth as the Borno keyboard
Panel/settings animation works, but there is still a slight jerk when panels
(translator, emoji, clipboard, text-edit, tools) open/close, and Settings
navigation can show a brief overlap/ghost feel.
→ Issue: https://github.com/keyforge-bd/kiebord/issues/2
(`bug`, `help wanted`, `good first issue`)

Hard constraints for any animation fix (learned from device videos):
no per-frame IME window resize (causes teal flash + ghost + height jump),
no alpha fade on panels (the fade *is* the ghost), opaque window/panels,
one panel at a time in a single slot, enter and exit both animated with
matching timing, no spring physics on panels, typing must never be blocked.

### 2. Themes are not fully fixed
Not every theme has been verified end-to-end. Known areas: preview sheet vs
real keyboard mismatch, label contrast on dark/gradient themes (translucent
key colours must be composited over the container before contrast maths),
gradient edge lines / black rounded corners, and theme import validation
(any JSON decoding as a default theme, deleted themes resurrecting,
import preview mutating live themes, path-traversal / oversized imports).
→ Issue: https://github.com/keyforge-bd/kiebord/issues/3
(`bug`, `help wanted`, `good first issue`)

## Other open items (verify before fixing)

- Panel height jump: full panels vs keyboard branch with emoji row /
  translator / emoji-search can shrink the IME on open.
- Translator: persisted languages can be ignored if the panel composes before
  DataStore's first emission; Enter/swap/close can consume stale output.
- Clipboard: password/incognito fields should gate clipboard capture/history;
  quick-paste pill timer runs while hidden.
- Emoji: horizontal emoji pager has no search button (search unreachable).
- Dictionary/clipboard import: atomicity, write locks, ID collisions,
  unbounded import size (zip bomb / OOM) guards.
- Updater: verify APK package/version/certificate, cap download size.
- Gesture typing: async commit needs session/cursor validation so a word
  cannot land in a different field/app.
- Settings: photo-permission state can go stale (no recheck on resume).

## Reporting a new bug

Please use the issue templates:
https://github.com/keyforge-bd/kiebord/issues/new/choose

Include your phone model, Android version, app version, steps to reproduce,
and a screenshot or screen recording if it is a visual/animation bug.
Never include API keys, passwords, or private clipboard/typing content.
