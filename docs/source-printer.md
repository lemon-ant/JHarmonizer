<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->

# Source printer

```mermaid
flowchart LR
    Parser[SpoonParser] --> Model[SpoonAstModel]
    Model --> Sorter
    Sorter --> Result[SortingResult]
    Result -->|post-sort model and sorted orders| Flow[AbstractSrcProcessingFlow]
    Flow -->|SpoonPrintingInput| Translator[SrcAstTranslator.serialize]
    Config[PrinterConfig] --> Translator
    Translator --> Printer[SpoonSrcPrinter]
```

Before serialization, the flow builds `SpoonPrintingInput` from the working model and changed annotation orders in
`SortingResult`. The input shares the current Spoon nodes, original source and groups, and skipped types. The flow
passes `PrinterConfig` separately, so the same input can be printed with different settings. Direct printing with
source annotation order uses an empty order map.

`SpoonSrcPrinter` uses Spoon declaration order and source positions to copy original text and insert group separators.
The printer generates layout and keeps the copied source text, including declaration bodies and comments.

| Component | Responsibility |
| --- | --- |
| `SpoonPrintingInput` | Source and current AST context plus selected annotation orders, without diagnostics or configuration |
| `SpoonSrcPrinter` | Stateless serialization entry point with explicit configuration |
| `SpoonSrcPrinter.Serialization` | Per-call state, declaration layout, member spacing and boundaries, skipped-type ranges |
| `SrcPrinterOutput` | Source slices and tails, annotation-group replacements, indentation, line separator detection, output offsets |
| `SpoonTypeUtils` | Explicit source members and effective member starts shared across stages |
| `SpoonTypeMemberUtils` | Effective member ends and comment attribution for printing |
| `SrcCodeUtils` | Shared source-fragment boundary operations |
| `SpoonGroupSeparatorUtils` | Assigning separators and resolving their kind and header text |

Containers own separators. A type header, adjacent members and group metadata request one shared
blank line at each boundary. Method bodies, initializers, annotations and source comments are copied
as fragments. Nested types recurse through the same layout operation. Synthetic declarations remain
excluded; skipped types are copied as a whole and their UTF-16 output offsets are recorded.

Each type indexes its original member starts in a sorted `int[]`. Binary search finds the next source
boundary regardless of output order, including duplicate starts in multi-field declarations.
Effective starts include annotations preceding the member declaration range reported by Spoon. The reported start can
fall at a comment after those annotations. Top-level types, nested types, and members use the same
boundary calculation. It retains leading comments already included in the member range reported by Spoon;
it does not search comments independently.
Source-text helpers use half-open `[start, endExclusive)` ranges; the printer converts Spoon's inclusive source ends
before invoking them.
The output uses one `StringBuilder`, initially sized to the original source, and appends source ranges
directly. Interior line endings remain unchanged; generated lines use the dominant separator, with
CRLF, LF, CR tie precedence. The complete serialized source is not cached.

Each call creates a private `Serialization` with its own configuration reference, output buffer and range map.

When Spoon leaves leading comments outside the first type's reported range, the printer finds the adjacent
comment block. A blank line separates the block from the type. In a block reaching the beginning of the file,
comments before the first JavaDoc stay in the file preamble, while that JavaDoc and the comments after it move with
the type. A block without JavaDoc stays in the preamble if it reaches the beginning of the file. Adjacency uses Java
whitespace after Unicode translation. For example, the original spelling `/** docs */\u000a\u0020class B {}`
contains one line break and one space, and the printer preserves both escapes when moving the comment with `B`.

## Annotation group rendering

`SrcPrinterOutput` indexes groups by their original start. When copying source, it asks `AnnotationSrcGroupRenderer`
for each group's replacement text and resumes after the original group end. The same path handles groups inside
types and in `package-info.java` or `module-info.java`.

Each group contains source-order annotation fragments and one gap per fragment. The changed order map gives the
fragments for each output slot. With no entry for the group, the printer uses its original text. A fragment that
occupies its original slot keeps its original gap verbatim.

When a fragment moves, attached comments travel with the annotation and independent comments stay in their original
slots. The scanner prepares three layouts per gap, for fragments that need zero, one, or two line separators.
The selected layout supplies the leading whitespace and determines whether to use the fragment's exact separator text.
A fixed number of layouts per slot keeps preparation linear in group size.

For example, in `@A // note\r\n@B\n@C `, moving `@A` to the second slot reuses that gap's `\n`. Moving it to
the inline third slot uses its own `\r\n` so the next token stays outside the comment. See the
[comment attachment rules](config-dsl.md#annotations-ordering).

## Source tail and group separators

The source tail starts after the greatest original end offset among top-level types, independently of
their output order. `printTail` skips the leading gap, retains indentation, and copies the remaining
source range once after one blank line. Comment text, internal spacing, trailing whitespace and the
presence or absence of a final line terminator remain unchanged. Whitespace-only tails add nothing.
File bounds and comment attachment reported by Spoon are not used, so virtual sources and comments adjacent
to the closing brace follow the same rule. A Spoon type range can already include a trailing block
comment beyond its body end; that comment stays in the copied type range. Starting the tail at the
body end would duplicate it. Repeated processing preserves this boundary.

At EOF, Spoon can omit the last backslash of an attached line comment from the reported type range.
When the range reaches the original spelling of that final character, the printer copies it with the type.
Comments after the closing brace stay outside member fragments, even when Spoon attaches them to a field.

The tail can also contain empty top-level declarations (`;`), allowed by
[JLS 7.6](https://docs.oracle.com/javase/specs/jls/se21/html/jls-7.html#jls-7.6), or a terminal ASCII SUB
character, allowed by [JLS 3.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-3.html#jls-3.5).
Copying through the source end preserves these forms, including Unicode escapes, without parsing them again.

`SpoonGroupSeparatorUtils` in `core.spoon` keeps the metadata key and blank-line marker private.
Callers assign headers with `markHeader`, assign blank lines with `markBlankLine`, and read once
with `resolveSeparator`. Its immutable `GroupSeparator` contains a `UnifiedSeparator` kind
(`NONE`, `NEW_LINE`, `HEADER`) and nullable `headerText`, present only for `HEADER`.
The `NONE` and `NEW_LINE` values reuse shared instances. Raw metadata and text classification
stay inside the utility. Empty headers and unmodified header text retain their existing behavior.

`GroupBoundaryMarker` selects the first member and interprets group configuration. The printer
owns comment-position checks, duplicate-header detection and combined spacing decisions.

## Unicode escapes and source positions

Spoon and the JDT scanner parse the original input. For example, the declaration `class \u0041 {}` has the name `A`
and its identifier occupies six UTF-16 code units in the file. Spoon 11.5.0's `getOriginalSourceCode()` reads the
original spelling from disk when available. It can return `null` for a `VirtualFile` whose path does not exist.
Spoon cleans comments from the original spelling. JDT exposes translated identifiers and original token boundaries.
For a text block, JDT can return the evaluated value with its delimiters removed. [Spoon source access][spoon-source],
[Spoon comment builder][spoon-comments], [JDT scanner API][jdt-scanner], [JDT text blocks][jdt-text-blocks].

The parser and printer share the `UnicodeTranslatedSrcFile` prepared by the flow. The offset index records the end of
each escape in both texts. [Consumers of translated source](06-Processor.md#consumers-of-translated-source).
Line comments end at the first CR, LF or end of the translated input. Starting at the reported comment start
handles an escaped line break and a final escaped backslash, for which JDT can report an end inside the escape.
For `@\u0041`, annotation lookup sees the name `A`, the measured declaration length is seven, and the printer copies
all seven original characters.
Files without eligible escapes reuse the input string. Passing translated text back to a Java parser would apply
translation twice. For example, in `// \u005cu000a int x;`, the first pass produces a backslash followed by `u000a`
inside the comment. A second pass would introduce a line break and expose the declaration. [JLS §3.3][jls-unicode]

[spoon-source]: https://github.com/INRIA/spoon/blob/v11.5.0/src/main/java/spoon/support/reflect/declaration/CtCompilationUnitImpl.java
[spoon-comments]: https://github.com/INRIA/spoon/blob/v11.5.0/src/main/java/spoon/support/compiler/jdt/JDTCommentBuilder.java
[jdt-scanner]: https://help.eclipse.org/latest/topic/org.eclipse.jdt.doc.isv/reference/api/org/eclipse/jdt/core/compiler/IScanner.html
[jdt-text-blocks]: https://github.com/eclipse-jdt/eclipse.jdt.core/blob/R4_40/org.eclipse.jdt.core.compiler.batch/src/org/eclipse/jdt/internal/compiler/parser/Scanner.java#L653-L660
[jls-unicode]: https://docs.oracle.com/javase/specs/jls/se21/html/jls-3.html#jls-3.3

## Annotation scanning boundary

`AnnotationSourceScanner` uses JDT tokens to find adjacent annotation uses and capture their ranges, argument
spelling, and comment ownership directly from the supplied source. Spoon contributes declaration structure and
type references. The token scan also covers uses that Spoon omits, such as the array-dimension annotations in
`String @Z @A [] @D @C []` and the receiver annotations in `void run(@Z @A Example this) {}`.

The printer fixtures check complete output, compilation, and repeated processing. The
[type-use fixture][type-use-fixture] includes both cases. See [annotation type resolution](annotation-type-resolution.md)
for the role of Spoon references when confirming annotation identities.

[type-use-fixture]: ../core/src/test/resources/test-cases/core/e2e/printer/scenarios/18-annotation-language-constructs/input/TypeUseAnnotationOrdering.java
