<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Core module

## Processing stages

- Keep source preprocessing and its result model in `preprocessor`, source parsing and printing in `translator`,
  ordering in `sorter`, and formatting in `formatter`.
- Expose only data used by downstream production code in scanner and parser results. Keep temporary parsing state
  inside the parser or scanner.
- If a parser or model handles a case in a non-obvious way, add a comment beside that branch. Show an example
  input or the relevant part of the model and explain what happens in that case.
- Use `core.spoon` for shared Spoon operations and `core.utilities` for other cross-stage utilities. A lexical
  helper used only by the annotation scanner belongs beside that scanner, even when it has no Spoon dependency.
- When reporting one duration for several consecutive operations, run all of them inside a single `StopWatch.measure`
  call.

## Source text and Spoon

- Use Spoon's compilation-unit terminology for API or model identity. Describe Spoon source positions as reported
  ranges or offsets and distinguish them from actual source boundaries and source-text rewrites.
- Read source-derived metadata from compilable Java and Spoon's unmodified parsed AST. Throw an exception and fail
  processing for that file if an observed source/model shape violates this contract. Do not substitute defaults or
  alternate AST representations for malformed input or caller-modified models. External declarations can be unavailable
  in no-classpath mode.
- Use `originalSrcFile` for a raw `OriginalSrcFile` and `unicodeTranslatedSrcFile` for a `UnicodeTranslatedSrcFile`.
  Name the original input text `originalSrcCode` and the Unicode translation result `translatedSrcCode`. Distinguish
  original and translated offsets and fragments wherever both representations are involved. Use stage-specific names
  for serialized and formatted text. Keep text utilities that accept either representation independent of its origin.
- Mark a Spoon workaround at its implementation with `TODO(Spoon <version>):` and a direct JDT scanner workaround
  with `TODO(JDT <version>):`. Reserve these markers for upstream workarounds.
