<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Sorting

- Route every sorting entry point through the same one-attempt check on the shared `CtCompilationUnit`, before
  changing the AST. Reject a second attempt even if the first failed or made no changes. An alternate model view
  or a clone taken after that attempt must not allow a retry.
- When extending a sorting result, return the same working AST. Pass additional ordering data separately and leave
  printer setup to the caller.
- Detect changes while collecting the final order after grouping and dependency repair. Track declaration moves
  (including top-level types) independently of annotation moves. Compute detailed member relocations only when a
  declaration moved and the caller requested the report.
- Build declaration-order dependencies between explicit source members. A read of a record component can resolve to
  an implicit backing field with no independent source position. Keep dependencies on explicit fields in its qualifier.

## Annotation order

- Keep annotation groups in file order. Reorder only within a group and leave its original fragments and gaps
  intact. For each changed group, return its original start offset and the new sequence of existing fragments.
  Omit unchanged groups and leave all text layout to the printer.
- Preserve the relative order of uses of the same annotation type, including uses nested in explicit containers.
  Different written qualifications can denote the same inherited type. For annotations sharing a simple name,
  reorder them independently only when their identities are known to differ.
- Use repeatable relationships declared in the current file to protect order even when a container value is
  defaulted. If external metadata is unavailable, preserve the order of ambiguous pairs and continue sorting
  independent annotations without warnings.
