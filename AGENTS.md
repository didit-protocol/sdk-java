# Didit Java / Kotlin SDK (`sdk-java`)

`me.didit:didit-java`. Contract: `docs/DESIGN.md` (enforced by `DesignContractTest`, `ContractTest`, `AuthenticationContractTest`, jqwik).

## Toolchain

JDK 21 compiler (Java 11 bytecode), Gradle (`./gradlew`), Python 3.10+ (`codegen/`), JUnit 5 + jqwik, ErrorProne/NullAway (`-Werror`), Spotless, JaCoCo (90% core gate).

## Boundary

- **Generated (never edit):** `src/{main,test}/java/me/didit/resources`, `src/main/java/me/didit/types`. Edit `codegen/` or `openapi/overlay.json`, then regenerate.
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
- Core changes ship across all 7 SDKs; API changes come via `mintlify-docs` spec sync.
- Unit tests never touch the network; synthetic fixtures only.
