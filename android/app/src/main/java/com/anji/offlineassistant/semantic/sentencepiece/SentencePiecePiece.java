package com.anji.offlineassistant.semantic.sentencepiece;

/** One SentencePiece vocabulary item and its UTF-16 source span. */
public final class SentencePiecePiece {
  private final String piece;
  private final int id;
  private final int start;
  private final int end;

  public SentencePiecePiece(String piece, int id, int start, int end) {
    if (piece == null || piece.isEmpty() || id < 0 || start < 0 || end < start) {
      throw new IllegalArgumentException("Invalid SentencePiece item.");
    }
    this.piece = piece;
    this.id = id;
    this.start = start;
    this.end = end;
  }
  public String piece() { return piece; }
  public int id() { return id; }
  public int start() { return start; }
  public int end() { return end; }
}
