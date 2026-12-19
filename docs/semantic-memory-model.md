# Multilingual semantic memory model (offline)

Mitra supports optional on-device semantic memory using **multilingual-e5-small LiteRT**.

## Required files

Download these files manually; Mitra does not download models or use cloud services:

1. TFLite model: [Bombek1/multilingual-e5-small-litert](https://huggingface.co/Bombek1/multilingual-e5-small-litert), file `intfloat_multilingual-e5-small.tflite` (about 449 MB). Rename to `model.tflite`.
2. Matching tokenizer: [intfloat/multilingual-e5-small](https://huggingface.co/intfloat/multilingual-e5-small), file `sentencepiece.bpe.model` (about 5 MB).

Place both files in one folder and choose **Import semantic model** in Mitra. The importer validates tensor names, dtypes, fixed input shape, output dimensions, XLM-R special tokens and performs a real local inference before atomically replacing the active model. Failed validation preserves the previous model.

The upstream model supports 94 languages, includes Telugu in its multilingual training/evaluation coverage, uses 512-token input and 384-dimensional output, and is MIT-licensed. The LiteRT export is about 449 MB and is not bundled in the APK. Low-resource language performance can vary.

## Retrieval behavior

- Stored messages use the E5-required `passage: ` prefix.
- Recall queries use the E5-required `query: ` prefix.
- Matching SentencePiece model supplies XLM-R tokenization and `<s>`, `</s>`, `<pad>` IDs.
- Embeddings are generated offline, normalized and stored in private SQLite.
- Model-version isolation is retained; importing a new model triggers a separate backfill.

## Validation

Android instrumentation includes an optional real-model end-to-end test. It is skipped if the large model is absent from the test app; with the model installed, it runs Telugu-memory / English-query retrieval. A skipped CI test is not represented as a completed real-model validation.
