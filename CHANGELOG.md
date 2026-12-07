<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->

# Changelog

All notable changes to JHarmonizer will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [1.1.0] - 2026-12-08

### Added

- Added support for sorting adjacent annotations by multiple criteria. By default, shorter declarations come first.
  Ties are broken by simple name length (shortest first), then alphabetically by simple name, then by argument text.
  In the configuration file, set [`annotations-ordering`](docs/config-dsl.md#annotations-ordering) to choose the
  criteria and their order, or use `[]` to keep source order. Repeatable annotations keep their relative order across
  qualified names and recognized containers. Attached comments move with their annotations, and reordering preserves
  Javadoc, file footers, and line endings.
- Source preprocessing now translates Java Unicode escapes for analysis (e.g., `\u0040` becomes `@`) and preserves
  their original spelling in the output.

### Changed

- The default JUnit layout now places `@Nested` classes immediately after test methods and before teardown and helper
  methods. `@BeforeAll` comes before `@BeforeEach`, and `@AfterEach` comes before `@AfterAll`. Methods with the same
  lifecycle annotation are sorted alphabetically by name. The same layout applies inside each `@Nested` class.
- Improved the source printer. In benchmarks, it printed 1.4–5.1× as fast and allocated 7–66% less memory per batch.
- Updated Spoon to 11.5.0 and Palantir Java Formatter to 2.103.0.

### Fixed

- Fixed an internal error that prevented sorting records with initialized static fields or direct reads of component
  fields in initializers.
- Recognized Unicode-escaped opt-out directives and leading type comment gaps. Comment-shaped annotation strings
  in package and module descriptors no longer disable processing.
- Files with malformed Java Unicode escapes report the original character offset before parsing or formatting.
- Preserved the last backslash of a line comment at end of file, including its Unicode escape spelling.
- Null entries in YAML configuration collections now produce a configuration error.
- TRACE logging no longer creates intermediate Java files under `debug/` or fails processing while writing them.

## [1.0.1] — 2026-05-07

### Added

- Core pipeline: parse → classify → sort → print → format.
- Declaration-order dependency graph for direct initializer/read-write scenarios.
- Accessor bundling (`keepAccessorsTogether` option).
- Cycle detection with relaxed forward-reference fallback.
- Comment-based opt-out directives: `@jharmonizer:fully-off`, `@jharmonizer:sort-off` at file and type scope.
- Configurable member grouping and ordering via YAML/JSON configuration DSL.
- Maven plugin (`jharmonizer-maven-plugin`) with `reorder`, `check`, and `check-fast` goals.
- CLI fat JAR with `reorder`, `check-all`, and `check-fast` commands.
- JMH sorting performance benchmark (activate with `-Pbenchmark-sort`).
- Support for Maven archetype template files (graceful skip on non-Java placeholders).
- `CONTRIBUTING.md` — contributor guide covering fork/clone workflow, environment setup, build commands, code style, and
  review process.
- `SECURITY.md` — vulnerability disclosure policy.
- `CHANGELOG.md` — this file.
- `docs/directives.md` — full opt-out directives reference.
- `docs/known-limitations.md` — known formatter edge cases and workarounds.
- `docs/benchmark.md` — JMH sorting benchmark usage.
- GitHub Actions Verify workflow (`.github/workflows/verify.yml`) that builds and tests every push and pull request.

[Unreleased]: https://github.com/lemon-ant/JHarmonizer/compare/v1.0.1...HEAD
[1.1.0]: https://github.com/lemon-ant/JHarmonizer/releases/tag/v1.1.0
[1.0.1]: https://github.com/lemon-ant/JHarmonizer/releases/tag/v1.0.1
