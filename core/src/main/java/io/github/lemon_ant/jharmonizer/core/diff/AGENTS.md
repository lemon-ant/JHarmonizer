<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Source diff reporting

- In check modes, report annotation order changes under the same `Detected formatting violations in:` heading used
  for formatting changes, even when only annotations moved. Use `DiffReporter` to render the source diff and
  `FormattingViolationPrinter` to format the message.
