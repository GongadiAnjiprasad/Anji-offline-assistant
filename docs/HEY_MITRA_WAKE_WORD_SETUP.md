# Hey Mitra wake-word model

The application now expects the exact wake phrase **Hey Mitra**. A generic Sherpa-ONNX
keyword-spotting bundle is not sufficient: its `keywords.txt` must contain a BPE-tokenized
keyword with the original tag `@HEY_MITRA`. The Android importer rejects a stock model
that only contains a different keyword, instead of silently installing a listener that
can never match the requested phrase.

## Prepare the keyword file

Use the same English GigaSpeech Zipformer KWS model bundle as the encoder/decoder/joiner
and token table. Keep its `bpe.model` during keyword preparation.

Create `keywords_raw.txt` with:

```text
HEY MITRA @HEY_MITRA
```

Install the official Sherpa-ONNX CLI in a Python environment and generate the token file:

```bash
sherpa-onnx-cli text2token \
  --tokens tokens.txt \
  --tokens-type bpe \
  --bpe-model bpe.model \
  keywords_raw.txt keywords.txt
```

The imported folder must contain all five runtime files:

- `encoder-epoch-12-avg-2-chunk-16-left-64.onnx`
- `decoder-epoch-12-avg-2-chunk-16-left-64.onnx`
- `joiner-epoch-12-avg-2-chunk-16-left-64.onnx`
- `tokens.txt`
- `keywords.txt`

The final `keywords.txt` must include the `@HEY_MITRA` tag. Do not simply type
`hey mitra` into `keywords.txt`: it contains model-token sequences, not ordinary text.
The model's BPE vocabulary must encode the phrase correctly. If the generated sequence
contains unknown or fragmented tokens, this particular KWS model may not be suitable.

## Important limitations

- This is an English keyword model. Telugu-accented pronunciation, noisy rooms, false
  activations, missed activations and battery use must be measured on the target phone.
- The three-syllable phrase is a candidate, not a certified wake phrase.
- Keep the foreground-service notification and Android microphone permission enabled.
  The app does not bypass Android's microphone/background restrictions.
- Model files and CLI are separate from the APK. No model is downloaded automatically.

## References

- Sherpa-ONNX KWS model and custom keyword documentation:
  https://k2-fsa.github.io/sherpa/onnx/kws/pretrained_models/
- Sherpa-ONNX Kotlin KeywordSpotter API:
  https://github.com/k2-fsa/sherpa-onnx/blob/master/sherpa-onnx/kotlin-api/KeywordSpotter.kt
- Example of custom BPE keyword generation and token validation:
  https://github.com/vamshi-blender/android-assistant
