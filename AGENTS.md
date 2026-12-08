# Didit Java / Kotlin SDK (`sdk-java`)

Official server-side library (`me.didit:didit-java`). Shared contract: `docs/DESIGN.md` (byte-identical across all 7 server SDKs; enforced by `DesignContractTest`, `ContractTest`, `AuthenticationContractTest`, and jqwik invariants).

## Toolchain

JDK 21 (Java 11 bytecode), Gradle Kotlin DSL, Python 3.10+ stdlib (`codegen/`), JUnit 5 + jqwik, ErrorProne + NullAway (`-Werror`), Spotless (`google-java-format`, `ktfmt`), JaCoCo (90% core gate).

## Boundaries

- **Generated (never edit):** `src/main/java/me/didit/{resources,types}`, `src/test/java/me/didit/resources`. Edit `codegen/` or `openapi/overlay.json`, then regenerate.
- **Upstream specs (never edit):** `openapi/{verification,account,authentication,webhook-vectors,breaking-vectors}.json`, `codegen/tests/pinned/`.
- **Hand-written core:** `src/main/java/me/didit/{Didit.java,core,errors,webhooks,authentication}`, `examples/`.

## Commands

- Generate / check: `python3 codegen/generate.py` (`--check`)
- Codegen tests: `python3 -m unittest discover -s codegen/tests -t codegen`
- Test / build: `./gradlew test` (`-PtestJavaVersion=11`) · `./gradlew build`
- Lint / compile: `./gradlew spotlessCheck` (`spotlessApply`) · `./gradlew compileJava compileTestJava`
- Examples: `./gradlew :examples:build` · `./gradlew :examples:quickstartDemo`

## Rules

- Never push tags, edit `CHANGELOG.md`, or publish manually (`release-please` owns releases).
- Core contract changes ship across all 7 SDKs; API changes flow via `mintlify-docs` spec sync.
- Unit tests are offline with synthetic fixtures.
