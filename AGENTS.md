<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# AGENTS.md

## Maintaining instructions

- Before changing, moving, or deleting a file or directory, read each `AGENTS.md` from the repository root through
  the affected directory, including its own instructions. Also consult the owning package's rules when writing tests
  or documentation for that code.
- During each task, capture agreed requirements and decisions from recurring feedback or investigation when they will
  guide a future change. State what to do, when it applies, and any non-obvious reason, exact value or exception.
  Omit routine programming advice and descriptions of how the current code works. Explain implementation details that
  need clarification in the code, beside the relevant branch or workaround.
- Record each rule in the nearest common directory of the files it governs. Keep repository-wide rules here.
  A nested rule takes precedence within its subtree. Fix omissions, ambiguity and outdated rules in the same task.
  Remove the old copy when moving a rule. Keep repository-wide rules complete in `.github/copilot-instructions.md`
  so Copilot can follow them without opening other files.
- Verify disputed framework, plugin, or tool behavior against official documentation before changing code. When a
  request or review comment conflicts with the documentation or with established behavior, explain the conflict in
  review. Propose and prefer an alternative consistent with the official documentation.

## Workflow and build

- Commit only on explicit request for the current task.
- When changing an internal module API, update its callers in the same change. Omit overloads and forwarding methods
  kept solely for internal compatibility. Preserve user-facing contracts unless the task changes them.
- Build and validate with JDK 21. Limit automatic tests to changed modules. When building prerequisites, skip their
  tests unless those modules also changed. Run full-project verification (`mvn -B -ntp verify`) only on explicit
  request for the current task.
- When changing a shared Maven resource path, verify it from both the repository root and the affected module directory.
- Use cross-platform JVM tooling or Maven plugins for builds, tests and quality gates. Use JaCoCo for coverage and
  supported thresholds. Document unreachable branches and tool limitations. Do not add PowerShell, shell or batch
  scripts for these tasks or custom coverage-report parsers. Keep one-off measurements and diagnostics under
  `target/`. Turn them into permanent tools only on explicit request.
- Keep complexity checks enabled without suppressions or threshold increases. For `PMD.TooManyMethods`, suppress
  only on a cohesive class with no sensible split and document why it must stay together.

## Licensing

- Apply the repository license policy to every tracked file. Include both of the following SPDX lines in the header
  of every tracked text file, including source, configuration and documentation.

  - `SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>`
  - `SPDX-License-Identifier: Apache-2.0`
- Only the repository's `LICENSE` may omit the header and contain just the canonical Apache-2.0 license text.
  Add a third-party license header only to a file imported from a differently licensed upstream source.

## Documentation

- Use English in documentation, source comments, fixtures and configuration text. Prefer "source file" over
  "compilation unit" in high-level descriptions. Use Spoon's terminology for its APIs and model identity.
  Keep implementation history and completed review checklists out of source comments and algorithm guides.
- Follow the [algorithm guide conventions](docs/AGENTS.md#algorithm-guides) also in guides outside `docs/`,
  including algorithm sections in module READMEs.
- Wrap Markdown prose at 120 characters. Preserve tables, code blocks, diagrams, stack traces and indivisible links
  when wrapping would change their content or interpretation.
- Update `CHANGELOG.md` in the same task for user-visible features, fixes, compatibility changes and significant
  performance changes. Include dependency updates affecting compatibility, source processing or security. Omit
  internal refactoring, internal API changes, tests and quality gates. Describe a new feature and its behavior together
  under `Added` until its first release. Reserve `Fixed` for defects in previously released behavior.
- Document a library workaround beside the code with the pinned version, the input, the observed result or exception,
  and the behavior that would allow removal. For a build workaround, identify the upstream component and removal
  condition. Recheck the original case after an upgrade before removing its TODO.
- Document non-obvious regular expressions beside the pattern with examples that match and fail.

## Java APIs and models

- Declare explicit Java types. Do not use `var`. Use ordinary imports for repeated fully qualified names and static
  imports for frequently used assertions and helpers. Omit annotation arguments that repeat library or framework
  defaults.
- Keep fields private. Expose only the protected accessors subclasses need. Tests must use the production access
  contract. Keep constructors and derived getters private when only the enclosing class needs them, including
  Lombok-generated members.
- In Java constructors, use `this.field` whenever reading or writing a field of the current instance, even when
  no parameter or local variable has the same name.
- Document every non-private production method and constructor with JavaDoc covering purpose, parameters and any
  return value. For a returned Java type name, specify its form (simple, written, fully qualified or canonical).
  Keep standard `Object` override signatures and omit JavaDoc and nullability annotations on those overrides.
- Package-private, protected and public methods, including generated getters, must return non-null values. Represent
  expected absence with a non-null `Optional<T>`. Only private methods may return `null`.
- For reference types use `lombok.NonNull` and `org.jspecify.annotations.Nullable`. Mark fields, non-private
  parameters, and method returns explicitly, including private reference returns. Put return annotations on their
  own line. Leave private parameters unannotated unless they intentionally accept `null`, in which case use `@Nullable`.
- Use `@UtilityClass` for static utility classes in production and tests. Do not introduce Java records in production
  or shared test infrastructure. Fixtures may use records when the scenario exercises record handling.
- Prefer Lombok for boilerplate and `@Value` for immutable data carriers in production and tests. To narrow
  constructor access, keep `@Value` and override its constructor visibility.
- For a data carrier with more than five constructor parameters, use a named Lombok builder and a private generated
  constructor. With five or fewer, use the generated positional constructor unless a feature such as `toBuilder`
  requires a builder. When fields move, update positional callers. Omit forwarding `staticConstructor` factories.
  Keep explicit constructors only for validation, collection protection or algorithmic copies, deserialization,
  or inherited state.
- Keep mandatory steps with a single implementation inside their processor. Use a concrete object for stateful
  steps. Do not add strategy callbacks solely for test substitution or hypothetical implementations.
- Keep models independent of their producing and consuming processors, including static helpers. Accept one input
  representation and derive dependent views in the model. Do not give a builder independent inputs for those views.

### Collection ownership

- Return unmodifiable collections, including from private and package-private methods. A model must protect retained
  collections in its constructor. Wrap mutable input once with the appropriate `Collections.unmodifiable*` view and
  reuse already protected input. A helper that only reads a local collection during the call needs no wrapper.
- Assume immutable elements. Once a collection is handed off, the producer must stop mutating its backing storage.
  Never copy solely for write protection, including with `List.copyOf`, `Set.copyOf`, or `Map.copyOf`. Copy only
  when the algorithm needs independent contents, for example to keep a result while reusing a buffer.
- Collect streams directly into their final unmodifiable collection (`Stream.toList()` for lists). If more mutations
  are required, collect into the needed mutable type, finish the changes, and hand off an unmodifiable view of it.
- If SpotBugs cannot infer a verified read-only handoff, suppress only `EI_EXPOSE_REP2` on the receiving constructor
  and identify the producer's protection in the justification.
- When an index must cover every requested key, reject missing entries with a diagnostic exception. Check coverage
  once before dependent lookups where practical.

### Names and package placement

- Never use single-letter lambda parameters. Prefer `src*` for source variables and parameters. Name maps for both
  values and keys, for example `srcPathsByModule`. Indicate meaningful order in collection names and reserve
  sorted-order names for lists already sorted. For nested collections document what each level holds and the scope
  of one call.
- Choose helper and data-carrier type names that make their purpose clear when imported and used outside their
  enclosing class. Use a domain-specific prefix only for a domain-specific contract.
- Reserve `get*` for ordinary getters, `find*` for searches, `infer*` for names derived without looking up a
  declaration, and `resolve*` for domain decisions such as establishing identity. Name helpers that only validate
  `validate*` and return `void`. Invert a boolean helper if every caller negates it.
- For new or substantially revised methods, order parameters from the broadest context to the owner or target,
  then names, selection criteria and options. Preserve framework signatures and Lombok constructor declaration order.
- Keep helpers in the package of the processing stage that uses them. Move an operation into a shared package when
  different stages actually call it. A cross-stage model can stay beside its producer to keep construction
  package-private.

## Tests

- Use JUnit Jupiter and AssertJ. Prefer `assertThat` for value assertions. Do not use
  `org.junit.jupiter.api.Assertions.*` in new or updated tests.
- Name each executable test method `subject_condition_expectedResult`, exactly three segments. Omit filler such as
  `should`, `when`, `then`, or `must`. Use ordinary Java names for lifecycle and helper methods.
- Prefer `<ProductionClassName>Test` for unit tests and `<FeatureOrScenarioName>Test` for pipeline tests. Prefer
  `@Nested` for related scenarios. Give distinct scenarios distinct main Java fixture names and match the
  `input/` and `expected/` filenames.
- Keep JUnit test and lifecycle methods and test classes, including `@Nested` classes, package-private. Document
  any framework requirement for public access. If a test needs a package-private production constructor from
  another package, prefer a test creator in the production type's package.
- Use `// Given`, `// When`, and `// Then` for tests with multiple phases. Start the first block immediately after
  the opening brace. Leave exactly one blank line between blocks and none inside. Use a standalone `// Given` even
  for one setup assignment. Put prior calls, snapshots and expected values there. Reserve `// When` for the tested
  invocation and its result. A single-step test needs no phase comments. An exception assertion after setup may use
  `// When / Then`.
- Store nontrivial input, expected output and configuration under `src/test/resources/test-cases/**`, including data
  copied into temporary files. Group related files by scenario. Put Java fixtures that require build-time compilation
  under `valid/` and compile every Java fixture there. Use `invalid/` for negative cases that may fail to compile.
  Prefer single-file fixtures that depend only on the JDK. Keep `src/test/resources` read-only during tests and
  write output to `@TempDir` or `target/`.
- Exercise source-output scenarios through the module's existing fixture runner when it can express the contract.
  Use direct Java tests for checks it cannot express. Before deleting a similar case, identify the regression each
  catches and preserve its distinct assertions and boundary inputs.
- Put expensive shared preparation in `@BeforeAll`, including loading, parsing, sorting and serialization. Keep
  prepared data in ordinary fields. Keep fixed fixture locations as `private static final Path` or `URL` constants
  resolved with resource helpers.
- If shared constants obscure the tests, group them in a private nested `Constants` class after the tests. Keep
  `@TempDir` and prepared state in ordinary fields. Place private static helpers after the tests and `Constants`.
- Keep every test helper small and single-purpose, including a private helper used by one test. Do not add a test
  whose sole purpose is to test a test-only utility or helper. Exercise it through its test callers. If it warrants
  independent tests, simplify it or move the logic into production.
- In test helpers, signal a broken fixture with `IllegalStateException`, invalid arguments with
  `IllegalArgumentException`, and I/O failures with `UncheckedIOException`. Reserve assertions for product behavior.
  Prefer `requireXxx` for setup that needs exactly one match and `findXxx` returning `Optional<T>` when the test
  asserts presence or absence in `// Then`.
- Test collection write protection on the returned view. Test independence from later mutations only when the
  algorithm requires a separate copy.
