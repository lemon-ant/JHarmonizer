<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# Maven project root

Keep `.mvn` under version control at the repository root. Maven uses it to set `maven.multiModuleProjectDirectory`
when run from a module. The parent POM uses that property to find the shared files under `quality-gates/`.
