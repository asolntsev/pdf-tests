package com.codeborne.invoice;

import static java.util.Objects.requireNonNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record InvoiceRequest(
    String customerName, String invoiceNumber, LocalDate date, BigDecimal amount) {
  public InvoiceRequest {
    requireNonNull(customerName, "customerName");
    requireNonNull(invoiceNumber, "invoiceNumber");
    requireNonNull(date, "date");
    requireNonNull(amount, "amount");
  }
}
