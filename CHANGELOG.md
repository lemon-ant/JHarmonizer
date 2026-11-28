<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->

# Changelog

All notable changes to JHarmonizer will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## 1.1.0 - unreleased

### Added

- Configurable annotation sorting through [`annotations-ordering`](docs/config-dsl.md#annotations-ordering), including
  annotations on packages, modules, declarations, parameters, record components, and type uses.
- Checks detect annotation-only ordering violations and report source diffs.
- The detailed processing report shows source preprocessing time separately from parsing time.

### Changed

- Annotation sorting is enabled by default: declaration length, name length, alphabetical name, then argument text.
  Use `annotations-ordering: []` to preserve source order; file and type sorting opt-outs also apply.
- Faster source printing with reduced memory allocation.
- Updated the Java parser to Spoon 11.5.0 and Palantir Java Format to 2.103.0.
- Updated Jackson to 2.23.0 for YAML configuration, java-diff-utils to 4.18 for source diffs, and Logback to 1.6.8
  for CLI logging.
- Building JHarmonizer from source now explicitly requires Maven 3.9.9 or newer.

### Fixed

- Preserved relative order for repeatable annotations across qualified names and explicit containers.
  [Library containers with hidden defaults](docs/config-dsl.md#annotations-ordering) may still require
  a sorting opt-out.
- Preserved annotations, attached comments, JavaDoc, file footers, and line endings during reordering; fixed extra blank
  lines and comment indentation.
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
[1.0.1]: https://github.com/lemon-ant/JHarmonizer/releases/tag/v1.0.1
