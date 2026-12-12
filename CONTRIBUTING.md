# Contributing

This is the official Didit Java and Kotlin SDK (`me.didit:didit-java`). It follows [docs/DESIGN.md](docs/DESIGN.md) (shared across all seven server SDKs) and [AGENTS.md](AGENTS.md) (toolchain, layout, and commands).

## Setup & Verification

- Install JDK 21 (compiles to Java 11 bytecode; Gradle downloads other matrix JDKs automatically) and Python 3.10+ (stdlib only for `codegen/`).
- Run `./gradlew build` (tests, ErrorProne/NullAway `-Werror`, Spotless, Javadoc, 90% core JaCoCo coverage gate, and `:examples:build`) and `python3 codegen/generate.py --check`. The workflow tests in `.github/tests` need PyYAML: `python3 -m pip install -r .github/tests/requirements.txt && python3 -m unittest discover -s .github/tests`.
- Live sandbox smoke tests are opt-in: `DIDIT_SANDBOX_API_KEY=... ./gradlew liveTest`. Unit tests must never touch the network; webhook secrets in tests use the `whsec_test_` prefix.

## Changing the SDK

- **Generated code:** Edit `codegen/` or `openapi/overlay.json`, then run `python3 codegen/generate.py`. A new operation missing SDK naming fails codegen; add it to `openapi/overlay.json` (or upstream `x-didit-sdk`).
- **Contract enforcement:** `ContractTest` verifies 1:1 parity with `openapi/`; `AuthenticationContractTest` checks `authentication.json`; `DesignContractTest` checks core invariants, generated-file markers, `AGENTS.md`/`CLAUDE.md` drift, and the pinned SHA-256 of `docs/DESIGN.md`.
- **Commits & semver:** Use conventional commits (`feat:`, `fix:`). Use `feat!:` or `BREAKING CHANGE:` only for SDK design changes (DESIGN 13), never for upstream API changes. Update `README.md` and tests for public API changes.
- **Core parity:** Hand-written core behavior described in `docs/DESIGN.md` (options, errors, retries, pagination, webhooks, Authentication) ships in all seven server SDKs together. Local `.github/workflows/spec-sync.yml` only references `docs/DESIGN.md` in comments, while cross-SDK byte identity across all seven repositories is checked by `didit-protocol/product-automations/scripts/server-sdks/design_check.py`; keep `docs/DESIGN.md` byte-identical and update the pinned SHA-256 in `DesignContractTest` and `.github/workflows/ci.yml` only as part of a coordinated seven-repo update.

## Spec Sync & Releases

- **Spec sync** (`.github/workflows/spec-sync.yml`): runs daily (and on `workflow_dispatch`), regenerates from `openapi/`, checks breaking changes against `openapi/breaking-vectors.json` (`test_breaking_vectors.py`), and opens `<type>(spec): sync API spec YYYY-MM-DD` (`feat(spec)` for observable API changes, `chore(spec)` for doc-only changes). Merge with **Squash and merge** so release-please reads `BEGIN_COMMIT_OVERRIDE` once. Deprecated removed operations remain for one minor version (`ContractTest` enforces timely removal).
- **Releases** (`.github/workflows/release-please.yml`): release-please cuts releases from conventional commits (`CHANGELOG.md` is generated; never edit by hand). Merging the release PR creates `vX.Y.Z`, triggers Maven Central Portal publishing (`maven-central` environment: `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`, `MAVEN_SIGNING_KEY`, `MAVEN_SIGNING_KEY_PASSWORD`) with provenance attestation, and verifies registry availability. The Central Portal user token expires on **2027-04-29**: generate a new token and replace both `MAVEN_CENTRAL_USERNAME` and `MAVEN_CENTRAL_PASSWORD` in the `maven-central` environment before then. Never push release tags or publish manually. If a publish fails due to an external or credential error, fix/rotate the credentials first and then rerun the failed `publish` job on the tag rather than re-tagging; for code fixes, merge to `main` and release a patch.
