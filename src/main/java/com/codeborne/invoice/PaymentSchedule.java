package com.codeborne.invoice;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Splits an amount into equal monthly installments. Each installment consists of the base amount
 * and fees, which are a fixed percentage of the whole amount (a fee that does not apply in a
 * country has a zero rate, and the country's template just does not show its column).
 */
public final class PaymentSchedule {
  private PaymentSchedule() {}

  /** Number of installments and fee rates (fractions, e.g. 0.06 for 6%) of one country. */
  public record Terms(
      int months, BigDecimal interestRate, BigDecimal adminRate, BigDecimal insuranceRate) {}

  /** A formatted schedule row, or the totals if it is the last one. */
  public record Row(
      String number,
      String date,
      String principal,
      String interest,
      String admin,
      String insurance,
      String total) {}

  public record Schedule(List<Row> rows, Row total) {}

  /**
   * @param scale number of decimal places of all amounts: rows add up exactly to the totals
   */
  static Schedule of(
      Terms terms,
      LocalDate invoiceDate,
      BigDecimal amount,
      int scale,
      DateTimeFormatter dateFormat,
      Function<BigDecimal, String> money) {
    BigDecimal base = amount.setScale(scale, RoundingMode.HALF_UP);
    List<BigDecimal> principal = split(base, terms.months(), scale);
    List<BigDecimal> interest = split(fee(base, terms.interestRate(), scale), terms.months(), scale);
    List<BigDecimal> admin = split(fee(base, terms.adminRate(), scale), terms.months(), scale);
    List<BigDecimal> insurance = split(fee(base, terms.insuranceRate(), scale), terms.months(), scale);

    List<Row> rows = new ArrayList<>();
    for (int i = 0; i < terms.months(); i++) {
      BigDecimal total =
          principal.get(i).add(interest.get(i)).add(admin.get(i)).add(insurance.get(i));
      rows.add(
          new Row(
              String.valueOf(i + 1),
              dateFormat.format(invoiceDate.plusMonths(i + 1)),
              money.apply(principal.get(i)),
              money.apply(interest.get(i)),
              money.apply(admin.get(i)),
              money.apply(insurance.get(i)),
              money.apply(total)));
    }
    BigDecimal interestSum = sum(interest);
    BigDecimal adminSum = sum(admin);
    BigDecimal insuranceSum = sum(insurance);
    Row totals =
        new Row(
            "",
            "",
            money.apply(base),
            money.apply(interestSum),
            money.apply(adminSum),
            money.apply(insuranceSum),
            money.apply(base.add(interestSum).add(adminSum).add(insuranceSum)));
    return new Schedule(rows, totals);
  }

  private static BigDecimal fee(BigDecimal base, BigDecimal rate, int scale) {
    return base.multiply(rate).setScale(scale, RoundingMode.HALF_UP);
  }

  /** Equal parts, rounded; the last one takes the remainder, so the parts add up to the total. */
  private static List<BigDecimal> split(BigDecimal total, int parts, int scale) {
    BigDecimal part = total.divide(BigDecimal.valueOf(parts), scale, RoundingMode.HALF_UP);
    List<BigDecimal> result = new ArrayList<>();
    for (int i = 0; i < parts - 1; i++) result.add(part);
    result.add(total.subtract(part.multiply(BigDecimal.valueOf(parts - 1))));
    return result;
  }

  private static BigDecimal sum(List<BigDecimal> values) {
    return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
  }
}
