<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Shared utilities

- Keep generic raw source-offset and whitespace operations in `SrcCodeUtils`.
- Cache public top-level `java.lang` types once in `RuntimeTypeUtils`. Inspect runtime types without initialization
  or loading application dependencies.
