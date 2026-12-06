# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Sample project for PDF generation plus tests that check the generated PDFs (see `README.md`).

## Commands

- Build + tests: `./gradlew build`
- Tests only: `./gradlew test`
- Single test class / method: `./gradlew test --tests 'com.example.FooTest'` / `--tests 'com.example.FooTest.methodName'`
- HTML test report: `build/reports/tests/test/index.html`

## Setup

- Java 25 via Gradle toolchain, Gradle 9 wrapper, Groovy DSL (`build.gradle`).
- Tests: JUnit 6 (Jupiter, via `junit-bom`), Mockito, AssertJ. Mockito is loaded as a `-javaagent` from the `mockitoAgent` configuration (JDK 21+ deprecates dynamic agent loading). Keep its version in sync with `mockito-core`.
- Code style: google-java-format (configured in IntelliJ).
- CI: `.github/workflows/test.yml` runs `./gradlew test`. Only when tests fail does it publish a JUnit report as a check and upload the HTML report as an artifact.
- Dependabot (`.github/dependabot.yml`) updates Gradle dependencies and GitHub Actions weekly.
