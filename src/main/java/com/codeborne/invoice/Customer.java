package com.codeborne.invoice;

import static java.util.Objects.requireNonNull;

import org.jspecify.annotations.Nullable;

public record Customer(String name, @Nullable String email) {
  public Customer {
    requireNonNull(name, "name");
  }
}
