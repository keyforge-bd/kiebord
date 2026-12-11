# KeyForgePunct

Bangla voice punctuation model for the Kiebord keyboard. It restores
punctuation (dari, comma, question mark, exclamation mark) in unpunctuated
Bangla speech-to-text output, fully on-device (int8 ONNX).

- **Author:** Dhrubo Majumder (keyforge-bd) — https://github.com/keyforge-bd
- **Base model:** YellowMIST-Encoder-15M-INN by Olaverse (Apache License 2.0),
  fine-tuned for Bangla punctuation (10k steps).
  https://huggingface.co/olaverse/YellowMIST-Encoder-15M-INN
- **Licence:** Apache License 2.0 (see LICENSE-KeyForgePunct.txt).
  Changes from the base model: fine-tuned on the Bangla data below and
  exported to int8 ONNX.

## Training data and attribution

- Tatoeba Bengali sentences — CC BY 2.0 FR, Tatoeba contributors.
  https://tatoeba.org
- Public-domain Bangla books via bn.wikisource (Bankim Chandra Chattopadhyay,
  Rabindranath Tagore, Sarat Chandra Chattopadhyay, Bibhutibhushan
  Bandyopadhyay — all public domain, life + 60 years).
- Ben-10 real-voice transcripts — CC0, Bengali.AI.
  https://huggingface.co/datasets/bengaliAI/Ben-10
- Own synthetic and grammar sentences by Dhrubo Majumder (keyforge-bd).
- (If used in later versions) IndicVoices — CC BY 4.0, AI4Bharat;
  Project Vaani — CC BY 4.0, ARTPARK-IISc. Attribution required.

## Runtime

ONNX Runtime (Microsoft), MIT License.
