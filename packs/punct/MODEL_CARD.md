---
license: apache-2.0
language:
  - bn
tags:
  - punctuation-restoration
  - bangla
  - on-device
  - onnx
  - voice-typing
base_model: olaverse/YellowMIST-Encoder-15M-INN
---

# KeyForgePunct

Bangla voice punctuation model by **Dhrubo Majumder (keyforge-bd)**.
GitHub: https://github.com/keyforge-bd

## What it does

KeyForgePunct restores punctuation in unpunctuated Bangla speech-to-text
output — dari (।), comma (,), question mark (?) and exclamation mark (!) —
fully on-device, with no internet connection and no text leaving the phone.
It is built for the voice typing feature of the Kiebord keyboard
(https://github.com/keyforge-bd/kiebord).

Example:

- Input: `আমি ঢাকায় থাকি তুমি কোথায় থাকো`
- Output: `আমি ঢাকায় থাকি, তুমি কোথায় থাকো?`

## Author and licence

- **Author:** Dhrubo Majumder (keyforge-bd) — https://github.com/keyforge-bd
- **Licence:** Apache License 2.0 — see `LICENSE-KeyForgePunct.txt` in this
  pack. Commercial use is allowed; keep the copyright and attribution
  notices.
- **Contact:** via GitHub (no email published).

## Model details

- **Base model:** YellowMIST-Encoder-15M-INN by Olaverse (Apache License 2.0),
  a 15M-parameter character encoder.
  https://huggingface.co/olaverse/YellowMIST-Encoder-15M-INN
- **Fine-tuning:** trained for Bangla punctuation for 10,000 steps on a
  consumer GPU (RTX 3070 Ti), then exported to int8 ONNX
  (`model.int8.onnx`, about 15.2 MB) for on-device inference.
- **Changes from the base model:** fine-tuned on the Bangla data below and
  quantized to int8 ONNX.
- **Runtime:** ONNX Runtime (Microsoft), MIT License.
- **Status:** test/preview build. Comma placement is still weaker than dari
  and question-mark placement, and training continues in further 10k-step
  stages. Note: in the current int8 export the quantization erased most of
  the fine-tune difference from the YellowMIST baseline, so this pack
  behaves close to the baseline until the export is fixed.

## Evaluation

Measured on a fixed internal Bangla punctuation test set (hard test,
same set for both models):

| Model | Punctuation F1 |
| --- | --- |
| YellowMIST-Punct-1.0-INN (baseline) | 0.876 |
| KeyForgePunct 10k checkpoint | **0.892** |

The author's own voice-typing test cases (embedded questions such as
"কাজ করে কি করে না" taking dari, not "?") pass. Comma recall is the known
weak point and the target of the next training stage.

## Training data and attribution

About 796,519 Bangla texts in the 10k training run:

- **Tatoeba** Bengali sentences (repeated with weight) — CC BY 2.0 FR,
  Tatoeba contributors. https://tatoeba.org
- **Public-domain Bangla books** via bn.wikisource (21,930 sentences,
  weighted) — Bankim Chandra Chattopadhyay, Rabindranath Tagore,
  Sarat Chandra Chattopadhyay, Bibhutibhushan Bandyopadhyay; all public
  domain in Bangladesh (life + 60 years). Kazi Nazrul Islam is excluded
  (copyright until 2037).
- **Ben-10** real-voice transcripts (49,213 sentences) — CC0, Bengali.AI.
  https://huggingface.co/datasets/bengaliAI/Ben-10
- **Own synthetic, grammar and voice-pattern sentences** by
  Dhrubo Majumder (keyforge-bd), including ASR-noise and joined-sentence
  variants.
- Not used in this version: IndicVoices (CC BY 4.0, AI4Bharat) and
  Project Vaani (CC BY 4.0, ARTPARK-IISc). If a later version trains on
  them, attribution will be added here.

## Credits

- Olaverse — YellowMIST encoder and punctuation models (Apache License 2.0).
- Tatoeba contributors — Bengali sentences (CC BY 2.0 FR).
- Bengali.AI — Ben-10 dataset (CC0).
- bn.wikisource contributors — public-domain Bangla book texts.
- Microsoft — ONNX Runtime (MIT License).
