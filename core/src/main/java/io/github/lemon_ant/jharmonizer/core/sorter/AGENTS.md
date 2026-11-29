<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Sorting

- Sort each freshly parsed shared AST only once per flow. Claim its shared `CtCompilationUnit` before the first
  attempt, including unchanged and failed attempts. Model views and clones of consumed units must not reset the claim.
- Return sorting data and metadata. Keep printer dependencies and printing-input construction outside sorting.
  Both `SpoonSorter.SpoonSortingResult` and public `SortingResult` retain `sortedSpoonAstModel`, the supplied context
  after in-place AST sorting, beside the separate sorted-order map. Forward the nested result's model through the
  facade without copying the parsed model to attach sorting output.
- Detect final-order changes while collecting sorted output after grouping and dependency repair. Avoid a second
  traversal of the completed AST. Compute detailed member-relocation diagnostics only when declarations changed and
  the caller requests the report.
- Return the requested diagnostics and independent `membersReordered` and `annotationsReordered` flags.
  `membersReordered` covers Spoon declaration order, including top-level types. Derive `annotationsReordered` from
  non-emptiness of the sorted-order map and `isReordered()` from the OR of the two flags.
- Retain the existing read-only sorted annotation-order map and fragment lists directly. `SortingResult` retains an
  unmodifiable view of the member-relocation list.

## Annotation order

- Keep annotation groups in file order. Sort annotations only within their own group. Leave the parsed group's
  original list of annotations and its gaps unchanged.
- When annotations change order, store the existing fragments in their new order in
  `sortedAnnotationSrcFragmentsByGroupSrcStart`, keyed by the group's original start offset. Omit groups whose
  order stays the same. Sorting must not analyze source text, rebuild groups, or prepare gap text.
- Preserve relative source order for repeated annotation identities, including visible occurrences nested in explicit
  containers. Resolve identities across written qualifications. Confirmed distinct types sharing a simple name remain
  independently sortable. Different qualified spellings alone do not prove distinct nested types because inherited
  owner aliases can denote the same annotation.
- If a pair sharing a simple name cannot be distinguished, including unresolved short names and wildcard/static
  imports, preserve its relative order. Continue sorting independent annotations in the same group without warnings.
- Use repeatable metadata from declarations in the current source file as additional dependency evidence, including
  defaulted containers. Continue sorting when external metadata is unavailable.
