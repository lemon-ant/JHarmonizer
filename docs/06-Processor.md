<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->

# Source Processor (`SrcProcessor`)

## Purpose

`io.github.lemon_ant.jharmonizer.core.SrcProcessor` is the entry point of the core
module. It owns the `CompiledConfig` and per-run components (`Formatter`, `Sorter`,
`PrinterConfig`) and dispatches each processing run to one of the three flows.

## Construction

```java
new SrcProcessor()                                  // default config only
new SrcProcessor(FlexibleUnifiedConfig externalConfig) // default + overlay
```

The constructor compiles the active config via
`ConfigurationManager.overrideDefaultConfig(externalConfig)` (see
[`02-Configurator.md`](02-Configurator.md)), then builds the per-run helpers:

- `Formatter(formatter-style, fix-imports)` — Palantir wrapper.
- `Sorter(compiledConfig)` — member sorter.
- `PrinterConfig(blank-line-after-type-header, blank-line-before-comment, blank-line-between-fields)` — passed to the
  flow and supplied explicitly to the Spoon custom printer during serialization.

## Public API

```java
SrcProcessingResult processSources(
        Path baseDir,
        Collection<String> includeGlobs,
        Collection<String> excludeGlobs,
        FlowType flowType);
```

| Parameter      | Description                                                                                  |
|----------------|----------------------------------------------------------------------------------------------|
| `baseDir`      | Root directory to scan (relative paths are resolved against it).                             |
| `includeGlobs` | `PathMatcher` `glob:` patterns of files to include (`**/*.java`, etc.).                      |
| `excludeGlobs` | `PathMatcher` `glob:` patterns of files to exclude.                                          |
| `flowType`     | One of `REORDER`, `CHECK_ALL`, `CHECK_FAIL_FAST`.                                            |

There are no separate single-file or single-string entry points — the same call
processes one file or many files depending on the resolved file set.

## Result

`SrcProcessingResult` carries:

- `AggregatedProcessingStatistic` — file count, total size, wall-clock and CPU
  timings, per-status breakdown, list of files with unexpected errors, list of
  non-conforming files.
- `boolean success` — computed by the active flow (`flow.isSuccessful(...)`).

The CLI / Maven plugin layer maps `success` to the documented exit codes.

## Flow types

| `FlowType`        | Implementation       | Modifying | Stream behavior        | Success rule                                          |
|-------------------|----------------------|-----------|------------------------|-------------------------------------------------------|
| `REORDER`         | `ReorderFlow`        | yes       | parallel, full         | `true` unless an unexpected per-file error occurred.  |
| `CHECK_ALL`       | `CheckAllFlow`       | no        | parallel, full         | `true` only when no file is non-conforming.           |
| `CHECK_FAIL_FAST` | `CheckFailFastFlow`  | no        | parallel, short-circuit | `true` only when no file is non-conforming. Stops at the first non-conforming file. |

## Internal pipeline

The active flow receives a parallel `Stream<SrcFile>` from `SrcFilesHandler.readJavaFiles(...)`. For each file that
passes the flow's initial checks, it runs these stages in order.

1. **Preprocess** — `JavaUnicodeSourceTranslator.translate(originalSrcFile)` prepares a `UnicodeTranslatedSrcFile`.
2. **Parse** — `SrcAstTranslator.parse(unicodeTranslatedSrcFile)` builds the Spoon model and resolves opt-out
   directives.
3. **Opt-out short-circuit** — file-level `fully-off` and `sorting-off` reuse the original text without sorting or
   printing, so no printing input is constructed. The result retains the unchanged supplied model and empty orders.
   `fully-off` records `SKIPPED`; `sorting-off` still permits formatting.
4. **Sort** — `Sorter.sort(...)` reorders members per `CompiledConfig` and returns the supplied model after sorting,
   selected annotation orders, requested member-relocation diagnostics, and independent `annotationsReordered` and
   `membersReordered` flags. Flows use their computed OR, `isReordered()`, for sorting violations and status; the
   annotation flag selects source diffs.
5. **Serialize** — the flow builds `SpoonPrintingInput` from the model and annotation orders in `SortingResult`.
   `SrcAstTranslator.serialize(printingInput, printerConfig)` passes this context and flow settings to
   `SpoonSrcPrinter`, which assembles source fragments in the working AST's declaration order and selected annotation
   order.
6. **Format** — `Formatter.formatSrc(...)` runs the Palantir pass and (optionally)
   import fixing, skipping ranges marked `@jharmonizer:fully-off` using opt-outs from the returned model.
7. **Diff** — `DiffReporter` compares original and rewritten text when needed by the flow.
8. **Write / report** — `REORDER` writes the new text to disk (with optional `.bak`
   backup); the `CHECK_*` flows only record the violation.

## Source preprocessing

`SrcFilesHandler` loads the path and original text. The flow calls `JavaUnicodeSourceTranslator.translate` once
per file so JHarmonizer can interpret escapes wherever Java recognizes them and still preserve their original spelling.
The resulting `UnicodeTranslatedSrcFile` holds `originalSrcCode`, `translatedSrcCode` and an index mapping UTF-16
offsets between them. A file without eligible escapes reuses the same string for both texts and shares an empty index.

Spoon and the JDT token scanner receive the original text and report positions in that text. The printer copies
original source fragments, and the flow compares the result with the original input when reporting changes.
See [Unicode escapes and source positions](source-printer.md#unicode-escapes-and-source-positions).

A malformed Unicode escape fails preprocessing. The flow marks the file as `ERROR` and logs its path and the
original UTF-16 offset. If preprocessing succeeds but Spoon fails to build its model, the flow attempts formatting
on the original text.

### Consumers of translated source

- **Annotation scanning.** The scanner checks for `@`, including one written as `\u0040`. It reads text-block
  arguments with their delimiters and excludes line-comment terminators and incidental text-block whitespace when
  measuring annotation lengths. It maps the retained spans back to the original spelling for measurement.
- **Opt-out directives.** Directive matching reads the translated comment, so `// \u0040jharmonizer:sort-off`
  has the same effect as `// @jharmonizer:sort-off`. A translated CR, LF or end of file terminates a line comment.
- **Comments before the first top-level type.** The printer uses translated whitespace to decide which leading
  comments move with the type. For example, `/** docs */\u000a\u0020class B {}` has an adjacent JavaDoc.
- **Trailing line comments at end of file.** Spoon can omit a final backslash from a top-level type's reported range.
  The printer checks the last translated character and uses its original offset to preserve the complete spelling.

## Statistics output

With `processing-statistics-mode: FULL`, the report lists preprocessing time separately from parsing, sorting,
serialization and formatting time. `MINIMAL` (the default) emits a one-line summary at `INFO`. `DISABLED` emits a
completion summary at `DEBUG`. Both of these modes also log any files with unexpected errors.

## Backups

Backups are controlled by `backups-enabled` in the configuration (default `true`,
overridable via the CLI `--no-backup` flag and the Maven plugin
`jharmonizer.backupsEnabled` parameter). Only `REORDER` writes — and only when the
output text actually differs from the input. The backup file is `<file>.bak` in the
same directory.
