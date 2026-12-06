package com.codeborne.invoice;

/** Where the logo goes, so that it shows through the window of the country's envelopes. */
public enum LogoPosition {
  LEFT,
  CENTER,
  RIGHT;

  String cssClass() {
    return name().toLowerCase();
  }
}
