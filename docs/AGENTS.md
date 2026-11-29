<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Technical guides

- When describing Spoon APIs or model identity, distinguish the source file from its parsed model. Describe source
  positions as ranges or offsets reported by Spoon. Distinguish those positions from actual source boundaries and
  source-text rewrites.

## Algorithm guides

- Start new or substantially revised algorithm guides with the main flow diagram. Show observable examples of protected
  behavior before implementation details. Name stages for the complete operation and explain short diagram labels and
  intermediate selections in the text. Account for early returns so examples reach the transitions they illustrate.
- When an algorithm uses a name made up of several parts, define those parts. In sorting guides, distinguish
  comparator criteria from dependency constraints. In lookup guides, distinguish the lookup outcome from the
  returned value.
- To explain a parser or framework limitation, show the source snippet that was parsed and describe the observed
  behavior. State which conditions, if any, were introduced only by the test.

## Annotation lookup and ordering

- Distinguish enclosing types, the initial lookup type, and the current lookup type. Reserve "scope" for Java name
  visibility.
- Document the ordering limitation for a defaulted annotation container when the source does not declare the repeatable
  relationship. A local container declaration alone does not establish that relationship. Include the available sorting
  opt-out.
