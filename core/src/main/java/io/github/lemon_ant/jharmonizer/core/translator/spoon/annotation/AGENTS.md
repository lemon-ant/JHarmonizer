<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Annotation source processing

## Extending the scanner or printer

- Document which token a parsing method expects on entry and leaves on return. For every path that returns no result,
  state whether it consumes any tokens and where the cursor stops.
- When reporting an unexpected token, read its offset from the cursor where the error is detected. Do not pass a
  saved offset through parsing methods just for the diagnostic.
- When supporting a new annotation layout, decide during scanning which comments move with an annotation and which
  stay in the gap. Prepare gap layouts in linear time, including moves that require zero, one, or two line breaks.
  Preserve the exact separators, including mixed line endings.
- When rendering a reordered group, place the selected annotations in the original gap slots. Use the original gap
  text when its annotation stays in place. After a move, choose the destination gap's prepared layout using the moved
  annotation's separator requirement. Return the original group text verbatim if its order is unchanged.

## Resolving annotation names without a classpath

- When adding a lookup or cache, resolve each use at the position of its `@`. Two enclosing types can each declare
  `@interface Tag`, so a match for one `@Tag` cannot establish what the same spelling means elsewhere in the file.
  Share file-wide import and declaration indexes. Include local and anonymous types when locating an enclosing type.
- Confirm a Spoon binding to a source declaration only when the written path independently identifies that declaration.
  A single-type import confirms only the imported type. For example, importing `Derived` cannot establish which
  type declared an inherited `@Derived.Tag`. When lookup is blocked, keep the written name unconfirmed.
- Before changing lookup precedence, check the [shadowing and inheritance cases][lookup]. Exercise import changes
  with the original parsed import order. Preserve literal `$` characters when formatting nested Java names.
- Allow the runtime `java.lang` fallback only for module descriptors after checking matching single imports and
  excluding wildcard imports, even when the annotation use has no AST reference. Require an unambiguous public type
  path ending in an annotation. In ordinary source files, a same-package type can shadow a JDK type.

## Extending repeatable-annotation support

- Read repeatable metadata only for confirmed annotation types declared in the current file. Reject a known
  non-annotation at the end of a lookup path. Intermediate owners can be classes or interfaces.
- Cache dependency keys only under confirmed canonical names. Prefix unconfirmed dependency keys with `?.`,
  including unresolved container names. Keep the prefix out of lookup results. Publish a confirmed terminal
  identity only after validating its source container chain and checking for cycles.
- Include source-declared repeatable relationships even when the repeated type has no earlier confirmed use.
  Match possible aliases against the group's original keys and both ends of each repeatable relationship.
  Apply alternatives once per occurrence. Transitive expansion can incorrectly tie distinct confirmed types together.

[lookup]: ../../../../../../../../../../../../docs/annotation-type-resolution.md
