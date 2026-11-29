<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Shared utilities

- When extending runtime `java.lang` lookups, reuse one index of public top-level types across source files.
  Inspect types without initializing classes or loading application dependencies.
