package com.codeborne.invoice;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.samskivert.mustache.Mustache;
import com.samskivert.mustache.Template;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.Collections;
import java.util.HashMap;
import org.openpdf.text.DocumentException;
import org.openpdf.text.pdf.BaseFont;
import org.xhtmlrenderer.pdf.ITextRenderer;

public class InvoiceGenerator {
  public static final Set<Locale> SUPPORTED_LOCALES =
      Set.of(
          Locale.of("sr", "RS"),
          Locale.of("bg", "BG"),
          Locale.of("sq", "AL"),
          Locale.of("mk", "MK"),
          Locale.of("ro", "MD"),
          Locale.of("ru", "MD"));

  /** Logo position by country (ISO 3166 code), matching the window of local envelopes. */
  static final Map<String, LogoPosition> LOGO_POSITIONS =
      Map.of(
          "RS", LogoPosition.LEFT,
          "BG", LogoPosition.RIGHT,
          "AL", LogoPosition.CENTER,
          "MK", LogoPosition.LEFT,
          "MD", LogoPosition.RIGHT);

  /**
   * Countries (ISO 3166 codes) where the currency's minor unit is not used in practice, although
   * ISO 4217 (and so the JDK) gives it 2 decimal places. Amounts there are rounded to whole units.
   */
  static final Set<String> COUNTRIES_WITHOUT_CENTS = Set.of("MK", "AL");

  /** Payment schedule by country (ISO 3166 code). */
  static final Map<String, PaymentSchedule.Terms> SCHEDULE_TERMS =
      Map.of(
          "RS", terms(6, "0.06", "0.01", "0"),
          "BG", terms(12, "0.08", "0", "0.015"),
          "AL", terms(4, "0.05", "0.02", "0"),
          "MK", terms(6, "0.04", "0", "0.01"),
          "MD", terms(3, "0.03", "0", "0"));

  private static final List<String> FONTS =
      List.of("fonts/DejaVuSans.ttf", "fonts/DejaVuSans-Bold.ttf");

  /** One template per country (ISO 3166 code), shared by the country's languages. */
  private final Map<String, Template> templates =
      LOGO_POSITIONS.keySet().stream()
          .collect(Collectors.toMap(country -> country, InvoiceGenerator::compileTemplate));

  /**
   * Missing keys fail loudly (JMustache throws for undefined variables). Values are XML-escaped.
   */
  private static Template compileTemplate(String country) {
    return Mustache.compiler()
        .strictSections(true)
        .withEscaper(InvoiceGenerator::escapeXml)
        .compile(readResource("/invoice/invoice_%s.mustache".formatted(country)));
  }

  public Document generate(Locale locale, InvoiceRequest request) {
    Locale supportedLocale = Locale.of(locale.getLanguage(), locale.getCountry());
    if (!SUPPORTED_LOCALES.contains(supportedLocale)) {
      throw new IllegalArgumentException(
          "Unsupported locale: " + locale + ", supported: " + SUPPORTED_LOCALES);
    }
    ResourceBundle messages = messages(supportedLocale);
    String html = render(supportedLocale, messages, request);
    String fileName =
        "%s-%s.pdf"
            .formatted(messages.getString("file.prefix"), safeFileName(request.invoiceNumber()));
    return new Document(fileName, toPdf(html), html);
  }

  private String render(Locale locale, ResourceBundle messages, InvoiceRequest request) {
    DateTimeFormatter dateFormat =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale);
    // Request values override message keys with the same name
    Map<String, Object> model = messagesModel(messages);
    model.put("lang", locale.toLanguageTag());
    model.put("logoPosition", LOGO_POSITIONS.get(locale.getCountry()).cssClass());
    model.put("customer", request.customer());
    model.put("hasEmail", request.customer().email() != null);
    model.put("invoiceNumber", request.invoiceNumber());
    model.put("date", dateFormat.format(request.date()));
    model.put("amount", formatAmount(locale, request.amount()));
    model.put(
        "schedule",
        PaymentSchedule.of(
            SCHEDULE_TERMS.get(locale.getCountry()),
            request.date(),
            request.amount(),
            COUNTRIES_WITHOUT_CENTS.contains(locale.getCountry()) ? 0 : 2,
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale),
            amount -> formatAmount(locale, amount)));
    return templates.get(locale.getCountry()).execute(model);
  }

  /** Turns dotted keys into nested maps, so that {{label.number}} resolves "label.number". */
  @SuppressWarnings("unchecked")
  private static Map<String, Object> messagesModel(ResourceBundle messages) {
    Map<String, Object> model = new HashMap<>();
    for (String key : Collections.list(messages.getKeys())) {
      String[] path = key.split("\\.");
      Map<String, Object> node = model;
      for (int i = 0; i < path.length - 1; i++) {
        node = (Map<String, Object>) node.computeIfAbsent(path[i], k -> new HashMap<>());
      }
      node.put(path[path.length - 1], messages.getString(key));
    }
    return model;
  }

  private static PaymentSchedule.Terms terms(
      int months, String interest, String admin, String insurance) {
    return new PaymentSchedule.Terms(
        months, new BigDecimal(interest), new BigDecimal(admin), new BigDecimal(insurance));
  }

  private static String formatAmount(Locale locale, BigDecimal amount) {
    NumberFormat format = NumberFormat.getCurrencyInstance(locale);
    if (COUNTRIES_WITHOUT_CENTS.contains(locale.getCountry())) {
      format.setMaximumFractionDigits(0);
      format.setMinimumFractionDigits(0);
      format.setRoundingMode(RoundingMode.HALF_UP);
    }
    return format.format(amount);
  }

  private byte[] toPdf(String html) {
    ITextRenderer renderer = new ITextRenderer();
    ByteArrayOutputStream pdf = new ByteArrayOutputStream();
    try {
      for (String font : FONTS) {
        // Embedded Unicode font: built-in PDF fonts have no Cyrillic glyphs
        renderer.getFontResolver().addFont(font, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
      }
      // Base URL for relative resources in the template, e.g. the logo
      renderer.setDocumentFromString(html, resourceUrl("/invoice/"));
      renderer.layout();
      renderer.createPDF(pdf);
    } catch (IOException e) {
      throw new UncheckedIOException("Failed to load fonts", e);
    } catch (DocumentException e) {
      throw new IllegalStateException("Failed to generate PDF", e);
    }
    return pdf.toByteArray();
  }

  private static ResourceBundle messages(Locale locale) {
    return ResourceBundle.getBundle(
        "invoice.messages",
        locale,
        ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
  }

  private static String safeFileName(String name) {
    return name.replaceAll("[^A-Za-z0-9._-]", "_");
  }

  private static String escapeXml(String text) {
    return text.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;");
  }

  private static String resourceUrl(String path) {
    var url = InvoiceGenerator.class.getResource(path);
    if (url == null) throw new IllegalStateException("Resource not found: " + path);
    return url.toExternalForm();
  }

  private static String readResource(String path) {
    try (InputStream in = InvoiceGenerator.class.getResourceAsStream(path)) {
      if (in == null) throw new IllegalStateException("Resource not found: " + path);
      return new String(in.readAllBytes(), UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
