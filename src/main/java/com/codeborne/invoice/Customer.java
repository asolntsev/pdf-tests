package com.codeborne.invoice;

import static java.util.Objects.requireNonNull;

public record Customer(String name) {
  public Customer {
    requireNonNull(name, "name");
  }
}
