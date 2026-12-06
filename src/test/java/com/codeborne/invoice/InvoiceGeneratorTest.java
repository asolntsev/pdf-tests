package com.codeborne.invoice;

import static com.codeborne.pdftest.assertj.Assertions.assertThat;
import static com.codeborne.pdftest.assertj.Assertions.assertThatThrownBy;

import com.codeborne.pdftest.PDF;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

class InvoiceGeneratorTest {
  private static final Logger log = LoggerFactory.getLogger(InvoiceGeneratorTest.class);
  private static final Path PDF_DIR = Path.of("build", "test-pdfs").toAbsolutePath();

  private final InvoiceGenerator generator = new InvoiceGenerator();
  private final InvoiceRequest request =
      new InvoiceRequest(
          "Иван Petrović", "INV-2026/42", LocalDate.of(2026, 12, 6), new BigDecimal("1234.50"));

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          sr-RS | faktura-INV-2026_42.pdf | Фактура      | 6. децембар 2026. | RSD
          bg-BG | faktura-INV-2026_42.pdf | Фактура      | 6 декември 2026   | €
          sq-AL | fatura-INV-2026_42.pdf  | Faturë       | 6 dhjetor 2026    | Lekë
          mk-MK | faktura-INV-2026_42.pdf | Фактура      | 6 декември 2026   | ден.
          ro-MD | factura-INV-2026_42.pdf | Factură      | 6 decembrie 2026  | L
          ru-MD | schet-INV-2026_42.pdf   | Счёт-фактура | 6 декабря 2026    | L
          """)
  void generatesLocalizedInvoice(
      String languageTag, String fileName, String title, String date, String currency) {
    Document document = generator.generate(Locale.forLanguageTag(languageTag), request);
    save(document, languageTag);

    assertThat(document.fileName()).isEqualTo(fileName);
    assertThat(new PDF(document.pdf()))
        .containsText(title, date, "Иван Petrović", "INV-2026/42", "234,50 " + currency);
  }

  @Test
  void rejectsUnsupportedLocale() {
    assertThatThrownBy(() -> generator.generate(Locale.GERMANY, request))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageStartingWith("Unsupported locale: de_DE");
  }

  @Test
  void escapesHtmlInParameters() {
    InvoiceRequest evil =
        new InvoiceRequest("<b>Tom & Jerry</b>", "1", LocalDate.of(2026, 1, 1), BigDecimal.ONE);
    Document document = generator.generate(Locale.of("ro", "MD"), evil);
    save(document, "escaped");
    assertThat(new PDF(document.pdf())).containsText("<b>Tom & Jerry</b>");
  }

  /** Saves the PDF and logs a link that IDEA's console makes clickable. */
  private static void save(Document document, String prefix) {
    try {
      Files.createDirectories(PDF_DIR);
      Path file = PDF_DIR.resolve(prefix + "-" + document.fileName());
      Files.write(file, document.pdf());
      log.info("PDF generated: {}", file.toUri());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
