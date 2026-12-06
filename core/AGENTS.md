<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Core module

## Processing stages

- Add a field to a scanner or parser result only when a later production stage uses it. Keep intermediate state
  private to the stage that computes it.
- Keep lexical helpers with the stage that uses them, even when several processors in that stage share a helper
  or the helper has no Spoon dependencies.
- When reporting one duration for several consecutive operations, run all of them inside a single `StopWatch.measure`
  call.

## Source text and Spoon

- Derive source metadata from compilable Java and the unmodified Spoon AST. If an observed source or model shape
  violates that contract, throw an exception for that file. A missing external declaration is valid in no-classpath
  mode. Explain a surprising parser or model branch with the input that triggers it and its outcome in a nearby comment.
- When describing a source edit, distinguish the offsets Spoon reports from the source boundaries used for the edit.
- Use `originalSrcFile` and `originalSrcCode` for the original file and text, and `unicodeTranslatedSrcFile` and
  `translatedSrcCode` after Unicode translation. Name offsets and fragments for the representation they refer to
  whenever both are in scope. Distinguish serialized text from formatted text in names.
- Mark a Spoon workaround at its implementation with `TODO(Spoon <version>):` and a direct JDT scanner workaround
  with `TODO(JDT <version>):`. Reserve these markers for upstream workarounds.
