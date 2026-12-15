# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Sample project for PDF generation plus tests that check the generated PDFs (see `README.md`).

## Commands

- Build + tests: `./gradlew build`
- Tests only: `./gradlew test`
- Single test class / method: `./gradlew test --tests 'com.example.FooTest'` / `--tests 'com.example.FooTest.methodName'`
- HTML test report: `build/reports/tests/test/index.html`

## Architecture

`com.codeborne.invoice.InvoiceGenerator.generate(Locale, InvoiceRequest)` returns a `Document(fileName, pdf)`:
1. Checks the locale against `SUPPORTED_LOCALES` (sr-RS, bg-BG, sq-AL, mk-MK, ro-MD, ru-MD). Only language+country are compared; any other locale throws `IllegalArgumentException`.
2. Fills the country's template `src/main/resources/invoice/invoice_<COUNTRY>.mustache` (one per country, shared by its languages; the content may differ between countries) with JMustache (`{{key}}`; `{{#flag}}…{{/flag}}` / `{{^flag}}…{{/flag}}` for if/else, so compute conditions as flags in Java). Request values (customer, number, date, amount) override keys from `invoice/messages_<lang>_<COUNTRY>.properties` (UTF-8, no fallback bundle, so a missing locale fails loudly). Dotted message keys become nested maps (`{{label.number}}`). A missing key fails loudly (JMustache throws; `strictSections` makes missing section flags throw too, so always put `false` flags in the model). All values are XML-escaped by a custom escaper.
3. Formats date (`FormatStyle.LONG`) and amount (currency from the locale via the JDK, e.g. EUR for Bulgaria) with JDK locale data. In `COUNTRIES_WITHOUT_CENTS` (MK, AL) amounts are rounded half-up to whole units: ISO 4217 gives their currencies 2 decimals, but the minor units are not used.
4. Renders the HTML to PDF with Flying Saucer (OpenPDF backend, `org.openpdf.*` packages). The template must be well-formed XHTML.

SLA page: every invoice has a second page (`<div class="sla">` with `page-break-before: always` in each country template) with the support terms. Country-specific values (phone, email, support hours) are literals in the template; the texts are `sla.*` message keys in every language (the Moldovan template serves both ro and ru). Placeholder phones and `.example` emails, to be replaced by real ones.

Frame agreement page: the third page (`<div class="frame">`), texts in `frame.*` message keys. Two deliberate demo bugs (do not fix; `noPdfContainsTodoOrFixme` is expected to fail for Moldova because of the second one): the Albanian template has the page hard-coded in Romanian, and the Moldovan one is unfinished (half the page empty with TODO/FIXME notes).

Consent page: the fourth page (`<div class="consent">`): personal data processing and marketing consent, texts in `consent.*` message keys, date/customer and a signature line at the end.

Payment schedule page: the fifth page (`<div class="plan">`), computed by `PaymentSchedule` from the invoice amount: equal monthly installments split into base amount, interest, admin fee and insurance fee (flat percentages of the amount). Number of months and rates per country are in `InvoiceGenerator.SCHEDULE_TERMS` (a fee that does not apply has rate 0, and the country's template omits its column). Each template lays the table out differently. Amounts use the country's rounding rule (whole units in `COUNTRIES_WITHOUT_CENTS`), and rows add up exactly to the totals (the last installment takes the remainder). Texts are `plan.*` keys; the model key is `schedule`.

Logo: `invoice/logo.png` (a placeholder), loaded relative to the base URL `/invoice/` on the classpath. Its position (`LogoPosition`: left/center/right at the top) depends on the country, not the language, so that it shows through the envelope window used there. It is set in `InvoiceGenerator.LOGO_POSITIONS` (ro-MD and ru-MD share Moldova's).

Adding a language: add the locale to `SUPPORTED_LOCALES`, add the country to `LOGO_POSITIONS` and `SCHEDULE_TERMS` and add its `invoice_<COUNTRY>.mustache` (and to `COUNTRIES_WITHOUT_CENTS` if its minor currency unit is not used) if it is new, add a messages file with all keys (including `file.prefix`, ASCII), and add a row to `InvoiceGeneratorTest` (with the SLA title and phone).

`Document` also carries the rendered `html`. Tests parse it with JSoup to check the structure; the first-page cells have the hooks `#invoice_number`, `#invoice_date`, `.invoice_receiver`, `#invoice_email`, `#invoice_amount` (keep them in every country template).

Fonts: the built-in PDF fonts have no Cyrillic glyphs, so DejaVu Sans (regular + bold) is bundled in `src/main/resources/fonts/` and embedded with `IDENTITY_H`. CSS must use `font-family: 'DejaVu Sans'`. Flying Saucer re-reads fonts by path, so they are registered by classpath path, not as preloaded `BaseFont`s.

Tests check PDF content with the `pdf-test` library's AssertJ variant: `com.codeborne.pdftest.assertj.Assertions.assertThat(new PDF(bytes)).containsText(...)`. That class extends AssertJ's `Assertions`, so import every assertion from it. `ImageLocator` (PDFBox) finds where images are drawn, to check the logo position. Each test saves its PDF to `build/test-pdfs/` and logs a clickable `PDF generated: file://...` link.

## Setup

- Java 25 via Gradle toolchain, Gradle 9 wrapper, Groovy DSL (`build.gradle`).
- Main: Flying Saucer (`flying-saucer-pdf`) + `jmustache` + `slf4j-api` (Flying Saucer needs it but does not pull it in) + `jspecify` (the main package is `@NullMarked` in `package-info.java`: everything is non-null, mark exceptions with `@Nullable`). Tests use `slf4j-simple`.
- Tests: JUnit 6 (Jupiter, via `junit-bom`), Mockito, AssertJ, `com.codeborne:pdf-test`, JSoup. Mockito is loaded as a `-javaagent` from the `mockitoAgent` configuration (JDK 21+ deprecates dynamic agent loading). Keep its version in sync with `mockito-core`.
- Code style: google-java-format (configured in IntelliJ).
- CI: `.github/workflows/test.yml` runs `./gradlew test`. Only when tests fail does it publish a JUnit report as a check and upload the HTML report as an artifact.
- Dependabot (`.github/dependabot.yml`) updates Gradle dependencies and GitHub Actions weekly.
