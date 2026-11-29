<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Spoon parsing and printing

- Keep parser-stage type-tree traversal, source type nesting, and enclosing-type selection in `SpoonTypeTreeUtils`.
  Keep the purpose of enclosing-type lookups in the caller.
- Keep printer settings out of the parser and source models. Keep sorted annotation orders in the sorting result.
  `SpoonAstModel` supplies the shared working AST throughout the flow.
- `SpoonPrintingInput` retains the existing read-only source and opt-out views, sorted annotation-order map, and
  fragment lists directly.
- `SrcPrinterOutput` owns source-range copying and annotation group replacement for all source files. Delegate joining
  a selected annotation order with its prepared gaps to `AnnotationSrcGroupRenderer`.
