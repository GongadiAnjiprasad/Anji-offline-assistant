package com.anji.offlineassistant.semantic.sentencepiece;

import java.io.IOException;

/** Invalid or unsupported serialized SentencePiece model data. */
final class SentencePieceFormatException extends IOException {
  SentencePieceFormatException(String message) { super(message); }
}
