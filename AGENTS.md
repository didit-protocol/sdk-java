# Didit Java / Kotlin SDK (`sdk-java`)

Official server-side library (`me.didit:didit-java`). Shared contract: `docs/DESIGN.md` (binding across all 7 server SDKs; executable rules enforced by `DesignContractTest`, `ContractTest`, `AuthenticationContractTest`, and jqwik invariant tests).

## Toolchain

JDK 21 compiler (Java 11 bytecode), Gradle Kotlin DSL (`./gradlew`), Python 3.10+ stdlib (`codegen/`), JUnit 5 + jqwik, ErrorProne + NullAway (`-Werror`), Spotless (`google-java-format`, `ktfmt`), JaCoCo (90% core line gate).

## Generated vs Hand-Written Boundary

- **Generated (never edit by hand):** `src/main/java/me/didit/{resources,types}`, `src/test/java/me/didit/resources`. Change `codegen/` or `openapi/overlay.json`, then regenerate.
- **Upstream specs (never edit by hand):** `openapi/{verification,account,authentication,webhook-vectors,breaking-vectors}.json`, `codegen/tests/pinned/`.
- **Hand-written core:** `src/main/java/me/didit/Didit.java`, `core`, `errors`, `webhooks`, `authentication`, `examples/`.

## Commands

| Task | Command |
|---|---|
| Generate / check | `python3 codegen/generate.py` (`--check`) |
| Codegen tests | `python3 -m unittest discover -s codegen/tests -t codegen` |
| Test / build | `./gradlew test` (`-PtestJavaVersion=11`) · `./gradlew build` |
| Lint / typecheck | `./gradlew spotlessCheck` (`spotlessApply`) · `./gradlew compileJava compileTestJava` |
| Examples | `./gradlew :examples:build` · `./gradlew :examples:quickstartDemo` |

## Rules

- Never push release tags, edit `CHANGELOG.md`, or publish manually (release-please owns releases).
- Core contract changes (`docs/DESIGN.md`) ship across all 7 server SDKs; backend API changes flow through `mintlify-docs` OpenAPI spec sync.
- Unit tests never touch the network; fixtures are synthetic (no real secrets or customer data).
