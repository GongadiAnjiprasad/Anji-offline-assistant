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
