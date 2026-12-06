package com.codeborne.invoice;

public record Document(String fileName, byte[] pdf) {
  @Override
  public String toString() {
    return "Document[fileName=%s, size=%d bytes]".formatted(fileName, pdf.length);
  }
}
