package com.codeborne.invoice;

/** The generated invoice: the PDF and the HTML it was rendered from. */
public record Document(String fileName, byte[] pdf, String html) {
  @Override
  public String toString() {
    return "Document[fileName=%s, size=%d bytes]".formatted(fileName, pdf.length);
  }
}
