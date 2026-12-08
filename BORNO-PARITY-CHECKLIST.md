# Kiebord — Borno parity checklist

Compiled 2026-12-08 from the user's 25 Borno settings screenshots
(Borno 2026.12.04.02) sent in the "Find Borno open source keyboard" side chat,
plus the earlier requests in the main chat. Use as the QC gate for the
next APK: every box must be checked on-device or explicitly reported as
not done. No dead buttons.

## Core requests (main chat, before the screenshots)
- [ ] Optimized like Borno: light, fast typing, small overhead
- [ ] Smooth animation everywhere: key press, popup, screenshot pill,
      layout switch, settings screen transitions, toggles, buttons, options
- [ ] Liquid Auto / Light / Dark themes with tint slider + border toggle
- [ ] Gboard-style translator, Bangla <-> English, on-device
      (internet only for first language-pack download)

## Screenshot feature (v1 delivered, user-tested: pill appears)
- [ ] Pill auto-hides after 15s with no action; same screenshot never reappears
- [ ] Screenshots also in clipboard panel, max 5 latest, tap to send from there
- [ ] X / send also removes pill, screenshot stays in clipboard
- [ ] Opt-in toggle, default off, Photos "Allow all", local-only
- [ ] Hidden in password fields; clipboard-copy fallback where image
      paste is unsupported

## Settings screens (from the 25 screenshots)
- [ ] Settings home: "Kiebord is Active" card + Wizard button, grouped
      rounded menu cards, light + dark both correct
- [ ] Themes (Liquid detail came from main chat, not this screenshot set)
- [ ] Keyboard Height: height %, bottom padding dp, key gaps %, row height %,
      portrait/landscape separate, Reset Defaults, test field + Show button,
      sliders change the real keyboard live
- [ ] Font & Emoji Manager: Keyboard/Emoji tabs, Bangla preview cards,
      tap applies, selected = blue border + check; free fonts only
      (Borno's own fonts cannot be copied)
- [ ] Emoji Fonts: Active card + preview, Install from File (.ttf/.otf),
      back to System Default
- [ ] Preferences: vibrate + haptic mode + intensity, sound, number row,
      globe key, secondary hints, popup, long-press delay/shortcuts,
      emoji pager vertical/horizontal — every setting affects the keyboard
- [ ] Keyboard Layouts: Active list (QWERTY, Borno Phonetic, National,
      Avro Phonetic) drag-to-reorder = switch order; Available by
      English/Bangla/Arabic category with on/off
- [ ] Language Extensions: install .bornolang from file, installed list
      with info/delete
- [ ] Corrections & Suggestions: suggestion strip, next-word prediction,
      phonetic auto-correct, emoji suggestions, bar mode, proximity
      suggestions, English input candidate, remember choice, personalized
      learning + delete learnt words, glide typing + vapor trail,
      auto-capitalization, double-space period, auto-space EN/BN
- [ ] Smart Gestures: fast delete, selective delete (word/character),
      spacebar trackpad + swipe action choice, volume-key gestures
- [ ] Voice Typing: enable toggle, provider select, microphone
      permission card, dictation language follows active layout
- [ ] Clipboard: manage clips count, delete-recent toggle, screenshot
      toggle here, Manage Clips with search + All/Recent/Pinned chips,
      two-column cards (pin/delete/age), Select + Clear Recent buttons
- [ ] Personal Dictionary: add word, language filters, shortcut expands
      via suggestion
- [ ] Backup & Restore: clipboard + dictionary export/restore
- [ ] About: icon, name/version card, build number, licenses, Report Issue

## Open gaps to state honestly, not paper over
- Share screen: no screenshot sent yet — not specified.
- "Downloadable Emoji Fonts" and language-extension "Available from
  Catalog": no catalog source identified yet; either wire a real source
  or drop the section rather than ship a dead section.
- Borno backup import (.bornoclip / .bornopdb): file format unknown;
  import compatibility is unproven until a real Borno export is tested.
  Kiebord's own export/restore is the safe promise.
- Translator pack size/download source not yet verified on-device.

## Delivery rule
One APK, signed with the existing persistent keystore in this folder so
it updates over the screenshot v1 build. Report per-section what was
checked on-device vs only compiled.
