# Didit Java / Kotlin SDK (`sdk-java`)

Official server SDK (`me.didit:didit-java`). Shared contract: `docs/DESIGN.md` (enforced by `DesignContractTest`, `ContractTest`, `AuthenticationContractTest`, and jqwik tests).

## Toolchain

JDK 21 compiler (Java 11 bytecode), Gradle wrapper (`./gradlew`), Python 3.10+ stdlib (`codegen/`), JUnit 5 + jqwik, ErrorProne + NullAway (`-Werror`), Spotless, JaCoCo (90% core line gate).

## Boundary

- **Generated (never edit):** `src/main/java/me/didit/{resources,types}`, `src/test/java/me/didit/resources`. Edit `codegen/` or `openapi/overlay.json`, then regenerate.
- **Upstream (never edit):** `openapi/{verification,account,authentication,webhook-vectors,breaking-vectors}.json`, `codegen/tests/pinned/`.
- **Hand-written:** `Didit.java`, `core`, `errors`, `webhooks`, `authentication`, `examples/`.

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
- Core design changes ship across all 7 server SDKs; API changes flow from `mintlify-docs` spec sync.
- Unit tests never touch the network; use synthetic fixtures only.
