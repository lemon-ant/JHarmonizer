<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Core tests and fixtures

## Source-processing scenarios

- Express source-to-output changes as numbered scenarios under `src/test/resources/test-cases/core/e2e/`. Use
  `reorder/` for reordering, `printer/` for printing, and `regression/` for regressions. Each scenario has
  `input/<Name>.java`, `expected/<Name>.java`, and `config.yml`. Regression scenarios may omit the config.
- The runner discovers input/expected pairs, loads the scenario configuration, compiles original and processed sources,
  compares the full output, and reruns processing in `CHECK_FAIL_FAST` mode to check the fixed point. Do not invoke
  the compiler again in a scenario test or separately compile an expected file identical to the processed output.
- To test a whitespace or line-ending variant, start with an existing fixture, change only the whitespace needed
  for that case, and reuse the same processing assertions.
- For a formatter test that checks a rewrite, use valid Java input whose formatting differs from the expected output.
- When testing the order of declarations within one group, prefer several declarations of the same kind. Choose inputs
  that exercise secondary ordering criteria such as visibility or alphabetical order where applicable.
- The source-output runner cannot check source offsets, immutable result state, virtual sources, or invalid helper
  inputs. Cover those contracts in direct Java tests.

## Fixture resources

- Read fixture resources with `TestCaseResourceUtils`.
- When testing JHarmonizer's built-in defaults, load the embedded `default-config.yml` through the production
  configuration loader. Do not duplicate the default configuration in a test fixture or inline YAML.
- Maven compiles `**/valid/**/*.java` under `src/test/resources/test-cases/` in the `compile-java-test-cases` execution.
