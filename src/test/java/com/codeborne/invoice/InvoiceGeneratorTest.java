package com.codeborne.invoice;

import static com.codeborne.pdftest.assertj.Assertions.assertThat;
import static com.codeborne.pdftest.assertj.Assertions.assertThatThrownBy;
import static com.codeborne.pdftest.assertj.Assertions.within;
import static java.util.Locale.ROOT;

import com.codeborne.pdftest.PDF;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

class InvoiceGeneratorTest {
  private static final Logger log = LoggerFactory.getLogger(InvoiceGeneratorTest.class);
  private static final Path PDF_DIR = Path.of("build", "test-pdfs").toAbsolutePath();

  /**
   * Letters (or words) that occur in the PDF of a language, and never in the other languages.
   * Bulgarian has no letter of its own among these languages ("ъ" also exists in Russian), so it is
   * identified by words.
   */
  private static final Map<String, Pattern> LANGUAGE_MARKERS =
      Map.of(
          "sr", marker("[ђћ]"),
          "mk", marker("[ѓќѕ]"),
          "bg", marker("споразумение|имейл"),
          "ru", marker("[ыэё]"),
          "ro", marker("[șşțţăâî]"),
          "sq", marker("[ëç]"));

  /** Languages written in Latin script: no Cyrillic letters are expected in their PDFs. */
  private static final Set<String> LATIN_LANGUAGES = Set.of("ro", "sq");

  private static final Pattern CYRILLIC = marker("[а-яё]");

  private final InvoiceGenerator generator = new InvoiceGenerator();
  private final InvoiceRequest request =
      new InvoiceRequest(
          new Customer("Иван Petrović", "ivan@example.com"), "INV-2026/42", LocalDate.of(2026, 12, 6), new BigDecimal("1234.50"));

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          sr-RS | faktura-INV-2026_42.pdf | Фактура      | 6. децембар 2026. | 234,50 RSD | LEFT | Споразум о нивоу услуге | +381 11 555 0100 | Оквирни уговор | Потврђујем следеће | План отплате | 320,92 RSD
          bg-BG | faktura-INV-2026_42.pdf | Фактура      | 6 декември 2026   | 234,50 €   | RIGHT | Споразумение за ниво на обслужване | +359 2 555 0100 | Рамково споразумение | Потвърждавам следното | Погасителен план | 351,78 €
          sq-AL | fatura-INV-2026_42.pdf  | Faturë       | 6 dhjetor 2026    | 235 Lekë   | CENTER | Marrëveshja e nivelit të shërbimit | +355 4 555 0100 | Acord-cadru | Konfirmoj si vijon | Plani i pagesave | 322 Lekë
          mk-MK | faktura-INV-2026_42.pdf | Фактура      | 6 декември 2026   | 235 ден.   | LEFT | Договор за ниво на услуга | +389 2 555 0100 | Рамковен договор | Потврдувам дека | План на отплата | 296 ден.
          ro-MD | factura-INV-2026_42.pdf | Factură      | 6 decembrie 2026  | 234,50 L   | RIGHT | Acord privind nivelul serviciilor | +373 22 555 010 | Acord-cadru | Confirm următoarele | Grafic de plăți | 271,54 L
          ru-MD | schet-INV-2026_42.pdf   | Счёт-фактура | 6 декабря 2026    | 234,50 L   | RIGHT | Соглашение об уровне обслуживания | +373 22 555 010 | Рамочное соглашение | Подтверждаю следующее | График платежей | 271,54 L
          """)
  void generatesLocalizedInvoice(
      String languageTag,
      String fileName,
      String title,
      String date,
      String amount,
      LogoPosition logoPosition,
      String slaTitle,
      String slaPhone,
      String frameTitle,
      String consentTitle,
      String planTitle,
      String planTotal) {
    Document document = generator.generate(Locale.forLanguageTag(languageTag), request);
    save(document, languageTag);

    assertThat(document.fileName()).isEqualTo(fileName);
    assertThat(new PDF(document.pdf()))
        .containsText(title, date, "Иван Petrović", "ivan@example.com", "INV-2026/42", amount);
    assertLogoAt(document, logoPosition);

    PDF pdf = new PDF(document.pdf());
    assertThat(pdf.numberOfPages).as("invoice + SLA + frame agreement + consent + payment schedule").isEqualTo(5);
    assertThat(pdf).containsText(slaTitle, slaPhone, frameTitle, consentTitle, planTitle, planTotal);
  }

  @ParameterizedTest
  @ValueSource(strings = {"sr-RS", "bg-BG", "sq-AL", "mk-MK", "ro-MD", "ru-MD"})
  void usesOnlyTextsOfItsOwnLanguage(String languageTag) {
    Locale locale = Locale.forLanguageTag(languageTag);
    // A neutral customer name: it must not bring any language-specific letters
    InvoiceRequest neutral =
        new InvoiceRequest(
            new Customer("John Smith", null),
            "INV-2026/42",
            LocalDate.of(2026, 12, 6),
            new BigDecimal("1234.50"));
    String text = new PDF(generator.generate(locale, neutral).pdf()).text;

    assertThat(text)
        .as("%s PDF has its own language's letters", languageTag)
        .containsPattern(LANGUAGE_MARKERS.get(locale.getLanguage()));
    LANGUAGE_MARKERS.forEach(
        (language, marker) -> {
          if (!language.equals(locale.getLanguage())) {
            assertThat(text)
                .as("%s PDF contains text of language %s", languageTag, language)
                .doesNotContainPattern(marker);
          }
        });
    if (LATIN_LANGUAGES.contains(locale.getLanguage())) {
      assertThat(text).as("%s PDF contains Cyrillic", languageTag).doesNotContainPattern(CYRILLIC);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"sr-RS", "bg-BG", "sq-AL", "mk-MK", "ro-MD", "ru-MD"})
  void htmlHasInvoiceStructure(String languageTag) {
    Document document = generator.generate(Locale.forLanguageTag(languageTag), request);
    org.jsoup.nodes.Document html = Jsoup.parse(document.html());

    assertThat(html.selectFirst("html").attr("lang")).isEqualTo(languageTag);
    assertThat(html.select("#invoice_number").text()).isEqualTo("INV-2026/42");
    assertThat(html.select(".invoice_receiver").text()).isEqualTo("Иван Petrović");
    assertThat(html.select("#invoice_email").text()).isEqualTo("ivan@example.com");
    assertThat(html.select("#invoice_date").text()).contains("2026");
    assertThat(html.select("#invoice_amount").text()).containsPattern("\\d");
    // One page each: SLA, frame agreement, consent, payment schedule
    assertThat(html.select("div.sla, div.frame, div.consent, div.plan"))
        .extracting(Element::className)
        .containsExactly("sla", "frame", "consent", "plan");
    assertThat(html.select("img[src=logo.png]")).hasSize(1);
  }

  @Test
  void htmlOmitsEmailWhenEmailIsNull() {
    InvoiceRequest noEmail =
        new InvoiceRequest(
            new Customer("Иван Petrović", null),
            "INV-2026/42",
            LocalDate.of(2026, 12, 6),
            new BigDecimal("1234.50"));
    Document document = generator.generate(Locale.of("bg", "BG"), noEmail);

    assertThat(Jsoup.parse(document.html()).select("#invoice_email")).isEmpty();
  }

  private static Pattern marker(String regex) {
    return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
  }

  /** The logo is the only image; it must be at the top of the page, in the given third. */
  private static void assertLogoAt(Document document, LogoPosition position) {
    List<ImageLocator.Box> images = ImageLocator.images(document.pdf());
    assertThat(images).hasSize(1);
    ImageLocator.Box logo = images.getFirst();
    float pageWidth = logo.page().getWidth();
    float pageHeight = logo.page().getHeight();
    float center = (logo.left() + logo.right()) / 2;

    assertThat(logo.top()).as("logo top").isGreaterThan(pageHeight * 0.85f);
    switch (position) {
      case LEFT -> assertThat(center).as("logo center").isLessThan(pageWidth / 3);
      case CENTER ->
          assertThat(center).as("logo center").isCloseTo(pageWidth / 2, within(pageWidth / 20));
      case RIGHT -> assertThat(center).as("logo center").isGreaterThan(pageWidth * 2 / 3);
    }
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
        new InvoiceRequest(new Customer("<b>Tom & Jerry</b>", null), "1", LocalDate.of(2026, 1, 1), BigDecimal.ONE);
    Document document = generator.generate(Locale.of("ro", "MD"), evil);
    save(document, "escaped");
    assertThat(new PDF(document.pdf())).containsText("<b>Tom & Jerry</b>");
  }

  @Test
  void noPdfContainsTodoOrFixme() {
    for (Locale locale : InvoiceGenerator.SUPPORTED_LOCALES) {
      Document document = generator.generate(locale, request);
      save(document, locale.toLanguageTag() + "-todo");
      assertThat(new PDF(document.pdf()).text.toLowerCase(ROOT))
          .as("PDF for %s", locale.toLanguageTag())
          .doesNotContain("todo", "fixme");
    }
  }

  @Test
  void omitsEmailRowWhenEmailIsNull() {
    InvoiceRequest noEmail =
        new InvoiceRequest(
            new Customer("Иван Petrović", null),
            "INV-2026/42",
            LocalDate.of(2026, 12, 6),
            new BigDecimal("1234.50"));
    Document document = generator.generate(Locale.of("bg", "BG"), noEmail);
    save(document, "no-email");
    // The SLA page (page 2) has its own support email label, so check the invoice page only
    assertThat(new PDF(document.pdf()))
        .containsText("Иван Petrović")
        .doesNotContainText("null");
    assertThat(new PDF(document.pdf()).text.split("\\(SLA\\)")[0])
        .doesNotContain("Имейл");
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
