<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Annotation source processing

Keep the scanner and its name, repeatable-container, and dependency-key helpers here. Internal helpers are
package-private. They prepare the model before sorting.

## Scanning source groups

- Keep token-cursor state and annotation parsing in the scanner.
- For each parsing method in `AnnotationSourceScanner` that reads tokens, document which token must be current on
  entry and which token is current on return. If the method can return no result, say whether it advances the cursor
  on each such path and where the cursor stops.
- Construct source models once in the scanner. Nest annotation, gap, and private base-fragment types in standalone
  `AnnotationSrcGroup`. Keep group/gap/layout constructors, annotation-fragment builder, gap types, and gap list getter
  package-private. Keep the full annotation-fragment constructor private. Expose only annotations to sorting. Omit
  group/gap copying APIs.
- For each outer annotation, store its simple name, argument text, declaration length, and order-preservation keys
  in `AnnotationDescriptor`. Fragments in the same group that share a key must keep their relative source order.
  Each annotation fragment holds its descriptor, source range, and text. Gaps hold original code and ranges,
  prepared content, and whitespace. The sorter owns ordering algorithms.
- Assign comment/separator ownership while scanning. Prepare fixed gaps and moved-gap layouts for zero, one, and two
  separators in linear time. Record leading whitespace and whether to prepend the annotation's prepared separators.
  Preserve exact separators, including mixed line endings.
- Require one gap per annotation. Retain unmodifiable views of both source-order lists. Start fresh lists per group.
  Lazily interleave and cache the original mixed sequence and replacement code.
- When the sorter supplies no new order for an annotation group, return the group's original text. Otherwise,
  `AnnotationSrcGroupRenderer` writes the annotations in the supplied order, using the gaps from the original group.
  Keep the original gap text when the same annotation still precedes it. For a moved annotation, use its required
  separator count to choose a prepared layout for the destination gap. Render from these inputs without rereading
  the source or deciding which annotation owns a comment.

## Type names and declarations

- `SpoonTypeNameUtils` formats annotation type names, matches prefixes at segment boundaries, and validates annotation
  kind. Format nesting through recorded type-reference owner links even without declarations. Preserve literal `$`.
- Distinguish nesting from inheritance in names and documentation. Name member-type lookups for direct declarations
  or superclass/superinterface traversal. Include `Annotation` in helper names specific to annotation uses.
  Distinguish `@interface Tag` declarations and `@Tag` uses in lookup/index names and explicitly name
  `CtTypeReference` values for uses.
- `AnnotationTypeNameResolver` owns complete resolution, stage precedence, single imports, and fallback selection.
  `AnnotationTypeNameFromDeclarationsResolver` handles nested/inherited declarations and confirms source AST bindings
  (stages 1, 2, 4).
- Reuse the file's import and declaration indexes. Resolve each annotation at the source position of its `@` so the
  lookup uses the declarations visible there. If classes `A` and `B` each declare `@interface Tag`, then `@Tag` on a
  field in `A` denotes `A.Tag`, and `@Tag` on a field in `B` denotes `B.Tag`. Never cache that lookup by the written
  name alone. Reusing the first result for both fields would assign the wrong annotation type to the second field.
- Keep `CanonicalAnnotationTypeNameLookupResult` independent. Source constructors take `CtType<?>`, require
  `CtAnnotationType<?>`, and derive names from validated declarations. Import constructors validate available
  declarations. Exclude raw-name constructors.
- Immutable `AnnotationTypeNameResolution` has a generated package-private name/confirmation constructor and two
  convenience constructors. A name defaults to unconfirmed. A successful lookup supplies its confirmed non-null name.
  Reject nameless results. The resolver owns selection, inference, lookup, Spoon-context validation, and confirmation.
- In no-classpath mode, check lexical declarations and unavailable inherited scopes before trusting source AST bindings.
  Find enclosing types by range, including local and anonymous classes, separately from canonical indexes. The
  top-level/member index covers legal annotation declarations. JLS 9.6 forbids even indirect annotation-interface
  nesting inside local or anonymous classes.
- Keep inherited member lookup and its result in `SpoonTypeInheritanceUtils`. Check each inherited intermediate owner's
  parent chains before the next segment. Search by member name, stopping each branch at a hiding declaration even if
  a hidden ancestor is unavailable.

## Imports

- `SpoonImportUtils` extracts names and checks import shape. Resolved field/method references and unresolved static
  members supply only simple-name blockers. A field/method reference can omit an imported same-name inherited type.
  Definite type imports take precedence. Other matching static members leave lookup uncertain.
- Prepare import names, classifications, and wildcard owners once per file in shared `SpoonTypeImportContext`. Retain
  all real wildcard imports in model order. Index available source owners by original import identity. Search in that
  order and stop at an unavailable owner. Lookup stages own per-name searches and final annotation-kind validation.
  Test with the original model since Spoon import order can differ from source order.
- Pass `SpoonTypeImportContext` as one object to annotation processors.

## Fallback names and confirmation

- Return a named resolution with confirmation status. Terminal `UNRESOLVED` stops later stages. Blocked lookup or
  insufficient context retains the unconfirmed written name. A canonical-index spelling match cannot confirm fallback
  identity or authorize source metadata lookup.
- Combine written-name retention and bounded enrichment in the final stage. Only declarations, imports, or runtime-JDK
  annotations in module descriptors confirm names. After handling matching single imports, block contextual lookup on
  wildcard imports even without an AST reference. Unrelated single imports allow module `java.lang` fallback.
- Check module source/import preconditions in the resolver before the ordinary-file qualified-name guard. Search for
  the first segment as a public top-level `java.lang` type before interpreting an explicit `java.lang.` prefix. Follow
  public declared and inherited member types. Require a final annotation and take its canonical name. Missing or
  ambiguous paths retain unconfirmed spelling. Use the running JDK regardless of target API or annotation-use AST
  presence. Exclude runtime repeatable metadata from ordering.
- In ordinary files retain written qualification independently of external AST names. Enrich a simple name only on
  AST/current package agreement. Even then, Spoon can misidentify an inherited external annotation as same-package.
  Keep the result unconfirmed. A reference cannot prove declaration in this file. Both named and unnamed packages
  allow unseen homonyms hiding a `java.lang` type found at runtime.

## Repeatable annotations and dependency keys

- `AnnotationDependencyKeyResolver` owns repeatable-container metadata and order-preservation keys. Before caching
  identities or reading metadata, fail on a known final source declaration of the wrong kind. Intermediate owners
  need not be annotations, and external declarations may be unavailable.
- Keep lookup names unprefixed. Prefix every unconfirmed dependency key with `?.`, including fallback uses and
  unresolved `@Repeatable` container roots.
- Map confirmed canonical annotation names to final dependency keys. Unconfirmed terminal containers are values only.
  Keep per-use fallback keys outside the cache. Establish metadata-name confidence from source declarations and exact
  single-type imports before eager traversal, without a parallel confirmed-name set.
- Only the `computeIfAbsent` wrapper accesses the root-key cache. Its computation validates declarations and detects
  cycles locally without calling the wrapper or accessing the cache. During source-family preparation, index confirmed
  terminal identities after computation returns. Collectors may read this index.
- Prepare source repeatable relationships before group aliases, even for repeated types with no earlier confirmed use,
  to preserve defaulted-container order. Match aliases to input keys and both sides of each relationship. Retain
  original type/container keys and add each occurrence's alternatives once, without transitive expansion or merging
  confirmed distinct homonyms.
- Retain dependency-key sets (including `AnnotationDescriptor.orderPreservationGroupKeys`), resolver identity indexes,
  and prepared import collections as unmodifiable views without copying. Allocate new collections only for transformed
  contents.
