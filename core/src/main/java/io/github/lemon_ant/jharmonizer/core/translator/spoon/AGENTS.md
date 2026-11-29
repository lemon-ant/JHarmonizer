<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Spoon parsing and printing

- Pass new printer settings at serialization time. Keep printer options and sorting decisions out of the model
  produced by the parser.
- When adding support for a new kind of source file, use the shared source-range printer so reordered annotations
  are also applied in that file.
