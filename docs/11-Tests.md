<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->

# Testing strategy

Maven Surefire runs JUnit Jupiter tests in each module. Test classes follow the production package layout and use
AssertJ for assertions. Repository conventions cover naming, structure and fixture ownership. [AGENTS.md](../AGENTS.md)

## Categories

### Unit and integration tests

- `core` tests individual configuration, parser, sorter, printer, formatter and reporting contracts. Integration tests
  also check results that rendered Java alone cannot show, such as source offsets, skip ranges, status flags, logged
  diagnostics, backups and fail-fast behavior across files.
- `dependency-aware-sorting` tests sorting contracts with in-memory objects and comparators. Its JSON runner compares
  the item sequence against an explicit expected order for graphs supported by the simplified sorter.
- `cli` tests command behavior in process. Maven Failsafe also runs the shaded JAR in a separate JVM against temporary
  project copies, checking its packaging, exit codes, output and changes to project files.
- `maven-plugin` tests its Mojo classes and runs projects under `src/it/` through Maven Invoker. Each project declares
  the Maven goals to execute and the expected build outcome. Its verification script checks the build log or files.

### End-to-end / regression tests

The core E2E runner discovers each `input/*.java` under the numbered scenarios in
`core/src/test/resources/test-cases/core/e2e/`. Each input runs independently in a temporary directory with a matching
`expected/<filename>`. It checks the initial `CHECK_FAIL_FAST` result against whether a rewrite is expected, runs
`REORDER`, verifies that `CHECK_FAIL_FAST` succeeds on the processed file, and compares the complete output text.

- `reorder/` covers ordering and whole-file processing. `printer/scenarios/` covers source boundaries and layout.
  Both suites require the original and processed Java to compile with `javac --release 21` and run a detected
  `public static void main` before and after processing, requiring exit code zero. Parameterized printer tests use
  the same runner for line endings, indentation and end-of-file variants.
- `regression/` also accepts partial examples with unavailable dependencies. If the original compiles, the processed
  source must compile. If the original main executes, the processed main must return the same exit code.

Pending examples with a `.~java` suffix under `reorder/` fall outside fixture discovery.

### Sorting benchmark

`SortingAlgorithmBenchmark` (under `core/src/test/java/.../sorter/`) is a JMH harness
exercising `SpoonSorter.sortCompilationUnitRecursively(...)` over the same E2E
fixtures. It is gated behind the `benchmark-sort` Maven profile and is not part of the
default `verify` build. See [`benchmark.md`](benchmark.md).

## Running the tests

The standard repository command runs unit and integration tests together with the rest
of the quality gates:

```bash
mvn verify
```

Individual modules can be tested with the usual Maven flags
(`mvn -pl core -am test`, etc.).

## Fixture rules

The core Maven `compile-java-test-cases` execution compiles `**/valid/**/*.java` under the test cases directory during
`process-test-resources`. The E2E runner compiles the temporary original and processed files independently of that
gate. Fixtures under `invalid/` may intentionally fail to compile. Formatter-focused inputs should demonstrate a
rewrite in the expected output.
