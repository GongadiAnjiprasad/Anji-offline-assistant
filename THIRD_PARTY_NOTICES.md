# Third-party notices

The pure-Java SentencePiece inference implementation in
`android/app/src/main/java/com/anji/offlineassistant/semantic/sentencepiece/`
is adapted from Apache OpenNLP Add-ons, project `opennlp-subword`,
`OPENNLP-1885-subword` source branch (2026). Copyright the Apache Software
Foundation and contributors. Licensed under the Apache License, Version 2.0.

The implementation has been adapted for Mitra's standalone Android runtime;
OpenNLP API interface dependencies were removed and local result/format types
were added. No pretrained SentencePiece model is bundled. The tiny test model
is an upstream-generated test fixture, not a production model.

License: https://www.apache.org/licenses/LICENSE-2.0
Source: https://github.com/apache/opennlp-addons/tree/OPENNLP-1885-subword/subword

The Android APK also bundles the English sherpa-onnx Zipformer KWS GigaSpeech
3.3M model directory from the official sherpa-onnx `kws-models` release:
`sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01`. The sherpa-onnx
maintainer confirmed that Apache-2.0 applies to the GigaSpeech and zh-en KWS
model directories; the GigaSpeech model README also states Apache License 2.0.
The model is trained on the GigaSpeech XL subset and supports English only.
Mitra uses the upstream INT8 encoder and joiner, FP32 decoder, tokens and BPE
model; its `MITRA` keyword file is generated locally from the bundled BPE model.

- Model source: https://github.com/k2-fsa/sherpa-onnx/releases/tag/kws-models
- Model documentation: https://k2-fsa.github.io/sherpa/onnx/kws/pretrained_models/
- Model directory license: Apache License 2.0
- Model maintainer clarification: https://github.com/k2-fsa/sherpa-onnx/issues/3802
- Archive SHA-256 is pinned and verified by the Android Gradle build before extraction.


The APK also bundles the Telugu VITS voice `syspin-te-male` from
`codebucketsolutions/bolo-syspin-telugu-male` (revision `6650e4c`).
The model card identifies the weights as MIT-licensed and the SYSPIN training
corpus as CC-BY-4.0. The voice is a Sherpa-ONNX-compatible ONNX conversion
of the SYSPIN Telugu Male model from IISc Bengaluru.

- Model: https://huggingface.co/codebucketsolutions/bolo-syspin-telugu-male/tree/6650e4c
- Upstream model card and attribution: https://huggingface.co/codebucketsolutions/bolo-syspin-telugu-male
- Weights license: MIT (see upstream LICENSE)
- Training corpus license: CC-BY-4.0


The Android APK also bundles the English Piper VITS voice converted for
sherpa-onnx as `vits-piper-en_US-libritts_r-medium`. The upstream model card
identifies the LibriTTS-R training dataset as CC BY 4.0; the sherpa-onnx
conversion and Piper runtime source are documented by the upstream projects.
The accompanying eSpeak NG phonemizer data is distributed under GPL-3.0.

- Sherpa-ONNX model archive: https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_US-libritts_r-medium.tar.bz2
- Model card: https://huggingface.co/csukuangfj/vits-piper-en_US-libritts_r-medium
- Training dataset and license: http://www.openslr.org/141/ (CC BY 4.0)
- eSpeak NG: https://github.com/espeak-ng/espeak-ng (GPL-3.0)

The Android APK also bundles the LiteRT-LM Qwen3-0.6B INT4 model from
`litert-community/Qwen3-0.6B`, pinned to revision
`e6bb3e4a1eb3f663153f0c1c12b735d64be657a7`. The model is based on Qwen3-0.6B
and is distributed under Apache License 2.0. The build pins the model revision
and checks that the downloaded artifact is larger than the expected minimum
before adding it to Android assets.

- Model: https://huggingface.co/litert-community/Qwen3-0.6B/tree/e6bb3e4a1eb3f663153f0c1c12b735d64be657a7
- License: https://www.apache.org/licenses/LICENSE-2.0
- Runtime: https://ai.google.dev/edge/litert-lm

The optional online hybrid build uses Android's platform `HttpURLConnection`
for its bounded HTTPS chat-completions client. No OkHttp/Okio dependency is
packaged in either variant. The online source-set manifest explicitly declares
`INTERNET`; the merged-APK check remains required for every offline variant.
