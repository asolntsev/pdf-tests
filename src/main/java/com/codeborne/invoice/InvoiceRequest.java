package com.codeborne.invoice;

import static java.util.Objects.requireNonNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record InvoiceRequest(
    Customer customer, String invoiceNumber, LocalDate date, BigDecimal amount) {
  public InvoiceRequest {
    requireNonNull(customer, "customer");
    requireNonNull(invoiceNumber, "invoiceNumber");
    requireNonNull(date, "date");
    requireNonNull(amount, "amount");
  }
}
