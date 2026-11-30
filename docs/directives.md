<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->

# Opt-out directives

JHarmonizer supports two opt-out directives placed as source comments.

## Directive tokens

| Directive | Effect |
|---|---|
| `@jharmonizer:fully-off` | Disable all harmonization (sorting, formatting, import fixing) |
| `@jharmonizer:sort-off` | Disable sorting only; formatting and import fixing still run |

Directive matching is case-insensitive, so variants such as `@JHarmonizer:Fully-Off` are also recognized.

## Supported comment forms

```java
// @jharmonizer:fully-off
// @jharmonizer:sort-off
/* @jharmonizer:fully-off */
/* @jharmonizer:sort-off */
```

Directive matching uses the payload of a Java source comment after Unicode translation. For example, the Java
source spelling `// \u0040jharmonizer:sort-off` is equivalent to the line-comment example above. Comment-shaped text
in an annotation string or text block has no effect.

## Supported scopes

### File scope

In an ordinary source file with declared types, place a file-scope directive in the header:

- before `package`
- between `package` and the first `import`
- between `import` statements and the first top-level type
- at the beginning of a file with no `package` declaration

In `package-info.java`, `module-info.java`, and files without declared types, a directive can appear anywhere in
the file. For example, a directive inside the braces of a module declaration applies to the whole descriptor.

Behavior:

- `@jharmonizer:fully-off` — fully disable harmonization for the entire file (no sorting, no formatting, no import
  fixing)
- `@jharmonizer:sort-off` — disable sorting only for the entire file; formatting and import fixing still run

### Type scope

Place a directive immediately before a top-level or nested type declaration.

Behavior:

- `@jharmonizer:fully-off` — fully disable harmonization for that type subtree and preserve its original source text
- `@jharmonizer:sort-off` — disable sorting only for that type subtree; it is still formatted together with the rest of
  the file

Both directives preserve annotation order on the type and throughout its subtree, including nested types, members,
parameters, and type uses. File-scope directives preserve annotation order throughout the file.

## Unsupported placements and tokens

The following are intentionally not supported and are ignored:

- member-level directives for fields, methods, constructors, or initializer blocks
- region-based `off/on` markers
- any token other than `@jharmonizer:fully-off` and `@jharmonizer:sort-off`
- directives inside method bodies or inside Javadoc

File and type resolution process applicable directives in source order. An applicable `fully-off` ends lookup at
that scope. A directive that replaces an earlier applicable directive generates a warning.
The file-level token scan also warns about unrecognized directives, directives in Javadoc, and directives that
appear after other text in the same comment payload.
