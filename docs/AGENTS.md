<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Technical guides

## Algorithm guides

- Open a new or substantially revised guide with the main flow diagram. Show the behavior to preserve with concrete
  examples before discussing implementation. Choose inputs that reach the illustrated stages past any early returns.
- Name each stage for its complete operation. Explain abbreviated diagram labels and intermediate selections in the
  accompanying text. Define the parts of any name the algorithm interprets.
- In sorting guides, distinguish comparator criteria from dependency constraints. For lookups, distinguish the outcome
  of the search from the returned value.
- Illustrate a parser or framework limitation with the source snippet actually parsed and the observed behavior.
  Identify any conditions introduced only by the test.

## Annotation lookup and ordering

- When explaining annotation lookup, distinguish the enclosing types, the initial lookup type, and the type currently
  being searched. Reserve "scope" for Java name visibility.
- Explain the ordering limitation for defaulted annotation containers when the source file omits the repeatable
  relationship. Show why declaring the container alone is insufficient and include the sorting opt-out.
