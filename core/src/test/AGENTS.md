<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Core tests and fixtures

- Add source-to-output tests as numbered scenarios under `src/test/resources/test-cases/core/e2e/`. Use `reorder/`
  for sorting, `printer/` for source layout, and `regression/` for regressions. Pair `input/<Name>.java` with
  `expected/<Name>.java` and add `config.yml`. Regression scenarios may omit the config.
- Reuse the runner's compilation, full-output comparison, and `CHECK_FAIL_FAST` check on the processed output.
  Do not invoke the compiler again in a scenario test or separately compile an identical expected file.
- For whitespace or line-ending variants, transform just those characters in an existing fixture and reuse its
  processing assertions. For formatter rewrites, use valid Java whose formatting differs from the expected output.
- For sorting within one group, prefer several declarations of the same kind. Exercise secondary criteria such as
  visibility or alphabetical order where applicable.
- Use direct Java tests for contracts that a pair of source files cannot express, such as source offsets, immutable
  result state, virtual sources, or invalid helper inputs. Read fixtures through `TestCaseResourceUtils`.
- When testing built-in defaults, load the embedded `default-config.yml` through the production configuration loader.
  Do not copy the defaults into a fixture or inline YAML.
