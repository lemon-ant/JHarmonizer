<!--
SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
SPDX-License-Identifier: Apache-2.0
-->
# AGENTS.md

## Scope and convention maintenance

- Before changing, moving, or deleting a file or directory, read each `AGENTS.md` from the repository root through
  the target directory (the parent for a file). Nested rules apply within their subtree and take precedence on local
  exceptions.
- Choose scope by where a rule applies, even if it first arose in one package. Keep conventions that any module can
  follow here. If a rule mixes a shared principle with a particular implementation, split them and put the specific
  contract in the nearest common directory of the files it governs. Consult it when testing or documenting that code.
- In each task, capture recurring review feedback, agreed requirements, and constraints established through repeated
  investigation. Record each decision and its reason once, in the owning `AGENTS.md`. When moving a rule, remove its
  old copy in the same edit. Local files contain only rules and exceptions specific to their subtree. Omit discussion
  history.
- Correct missing, ambiguous, or outdated rules in their owning instruction files in the same task. Keep the
  repository-wide rules in `.github/copilot-instructions.md` aligned with this file and self-contained for Copilot.
- When shortening a rule, keep its scope, mandatory actions, exact values, and exceptions explicit.
- Verify disputed claims about a framework, plugin, or tool against its official documentation before changing code.
  If a review comment or user request conflicts with the documentation or with established behavior, explain
  the conflict in review. Propose and prefer an alternative consistent with the official documentation.

## Repository workflow

- Make the smallest complete change. Avoid unrelated or cosmetic cleanup. Reuse project and library utilities.
- JHarmonizer is consumed as one application. When changing an internal API, update callers in the same change and
  omit overloads or forwarding methods used solely for backward compatibility. Preserve user-facing contracts unless
  the task changes them.
- Keep mandatory processing steps with one implementation inside their owning processor. Pass the required input and
  context directly. Use concrete objects for stateful helpers. Avoid strategy callbacks for hypothetical alternatives
  or test substitution.
- Commit only when the user explicitly requests a commit for the current task.

## Licensing

This licensing policy is mandatory for all tracked files in the repository.

- Every tracked text file, including source, configuration, and documentation files, must include both SPDX lines
  in its file header.

  - `SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>`
  - `SPDX-License-Identifier: Apache-2.0`
- Only the repository's `LICENSE` file may omit the SPDX header and contain just the canonical Apache-2.0 license text.
- Add a third-party license header only to a file imported from upstream under a license other than Apache-2.0.

## Documentation

- Use English for documentation, comments, fixtures, and configuration text. Use concise, factual language in
  documentation, comments, changelogs, and commit messages.
- Prefer "source file" over "compilation unit" in high-level descriptions.
- Describe current behavior in algorithm guides and source comments. Keep examples for non-obvious cases. Omit
  implementation history and completed review checklists.
- For algorithm guides outside `docs/`, including algorithm sections in module READMEs, follow the
  [algorithm guide conventions](docs/AGENTS.md#algorithm-guides).
- Wrap Markdown prose at 120 characters without changing wording or structure. Preserve tables, code, diagrams, stack
  traces, and indivisible links where wrapping would change content or interpretation.
- Update `CHANGELOG.md` in the same task for user-visible features, fixes, compatibility changes, and significant
  performance changes. Include dependency updates affecting compatibility, source processing, or security. Group related
  changes for users and build integrators. Omit internal refactoring, internal API changes, tests, and quality gates.

## Java conventions

- Declare Java types explicitly. Do not use `var`.
- Use ordinary imports to avoid repeating fully qualified type names.
- Use static imports for frequently used assertions and helpers.
- Omit annotation arguments that repeat framework or library defaults.
- Use the narrowest access for classes, constructors, methods, and Lombok getters. Prefer package-private for
  package-only use. Keep nested types, their constructors, and helpers private when only the enclosing type needs
  them. Test private derived views through the production contract and keep constructor visibility independent of tests.
  Keep fields private and expose only the protected accessors subclasses need.
- Document every non-private production method and constructor with concise JavaDoc covering purpose, parameters, and
  applicable return values. When documenting a returned Java type name, specify its form (simple, written, fully
  qualified, or canonical). Preserve standard `Object` override signatures and contracts, especially `equals(Object)`,
  and omit JavaDoc and nullability annotations on those overrides.
- Package-private, protected, and public methods must never return `null`. This includes generated getters.
  If such a method has an optional result, return `Optional<T>` and use `Optional.empty()` for absence. The
  `Optional` itself must always be non-null.
- Only private methods may return `null`. Mark an intentionally nullable private return with
  `org.jspecify.annotations.Nullable`. Mark all other reference returns with `lombok.NonNull`, subject to the
  annotation exception for standard `Object` overrides above. Put the return annotation on its own line above the
  method.
- Mark reference fields and non-private reference parameters with `@NonNull` or `@Nullable` according to their
  contract. Leave private parameters unannotated except for intentional `@Nullable` inputs. Lombok `@NonNull` adds a
  runtime check to a parameter.
- Use `@UtilityClass` for non-instantiable static utilities in production and tests. Do not introduce Java records in
  production or shared test infrastructure. Fixtures in `src/test/resources/test-cases/**` may test record handling.

### Models and Lombok

- Prefer Lombok for routine accessors, constructors, `toString`, `equals`, and `hashCode`. Prefer immutable `@Value` for production and test data carriers unless they need mutation. To narrow
  constructor visibility, keep `@Value` and override the constructor access.
- For data carriers with more than five constructor parameters, use a named Lombok builder and a private generated
  constructor, for example with `@AllArgsConstructor(access = AccessLevel.PRIVATE)`. For data carriers with five or
  fewer parameters, use the generated positional constructor.
  Remove builders unless a feature such as `toBuilder` is required. Omit forwarding `staticConstructor` factories.
  After renaming or sorting fields, update positional calls to match declaration order. Keep explicit constructors only
  for validation, collection write protection or algorithmically required copies, deserialization, or inherited-state
  initialization.
- Keep models and value objects focused on state, simple access, and validation. Move non-trivial business, filtering,
  parsing, and transformation logic into processors or services. Models must never call their producers or consumers,
  including static helpers. Put shared derivation and validation in independent utilities or services.
- Derive named predicates from existing numeric state when it encodes a domain condition. Accept the representation
  naturally produced by callers and derive dependent views inside the model, eagerly or lazily. Simple partitioning
  and interleaving can enforce consistency there. Exclude dependent views from independent builder inputs.

### Collections and lookups

- Return unmodifiable collections from methods, including private and package-private helpers. Protect collections
  retained by a model in its constructor. Wrap a mutable collection once with `Collections.unmodifiableList`,
  `Collections.unmodifiableSet`, or `Collections.unmodifiableMap` as appropriate. Reuse an already unmodifiable input.
- An unmodifiable view protects the collection structure. Assume its elements are immutable. After handing off the
  view, the producer must leave the backing collection untouched through every reference. A helper that only reads a
  local collection during the call needs no wrapper.
- Never copy a collection solely for write protection, including with `List.copyOf`, `Set.copyOf`, or `Map.copyOf`.
  Copy only when the algorithm needs two independent collections, for example to sort a working list while preserving
  the original order, or to retain a result while clearing and reusing a buffer.
- If SpotBugs cannot infer the producer's protection on a verified read-only handoff, suppress only `EI_EXPOSE_REP2`
  on the receiving constructor and name that protection in the justification.
- Prefer streams when they clarify and shorten control flow.
- By default, collect a stream directly into its final unmodifiable collection. Use `Stream.toList()` for a list or
  a suitable unmodifiable collector for a set or map. Return the result directly.
- If the algorithm needs to modify the result after collection, collect directly into the required mutable collection.
  Finish the changes before handing off an unmodifiable view of that same collection.
- Prefer `Set` for unique values whose order is immaterial.
- Prefer `Objects.equals` for nullable comparisons. Check required presence separately so two absent values cannot
  satisfy it.
- Check presence on the `Optional` directly. Prefer `Optional.ofNullable(...).map(...).orElse(...)` when it clarifies
  a fallback chain.
- If an index must cover every requested key, throw a diagnostic exception for missing entries. Validate coverage
  once before dependent lookups where practical.

### Names and responsibilities

- Use descriptive variable and lambda parameter names. Never use single-letter lambda parameters. Use only established
  abbreviations such as `URL`, `URI`, and `ID`. Prefer `src*` names for source variables and parameters (`srcPath`,
  `srcCode`, `srcDiff`).
- Name variables for their domain role, maps for their values and keys (such as `srcPathsByModule`), and ordered
  collections for the order that matters. Reserve sorted-order names for sequences already sorted by the comparator.
  Document each level of a nested collection and the scope of one call, such as per-item or file-wide data.
- Name helpers for their operations and data carriers for the entities they represent. A helper or data-carrier type's
  name must make its purpose clear when imported and used outside its enclosing class. Use a domain-specific prefix
  only for a domain-specific contract. A collection helper's name should identify what it collects.
- Reserve `get*` for conventional getters. Start behavior names with clear verbs such as `collect`, `merge`, `parse`,
  or `render`. Replace ambiguous `toXxx` names when a precise verb fits. Invert and rename boolean helpers if every
  caller negates them.
- Use `find*` for searches, `infer*` for names derived from contextual rules without declaration lookup,
  `extract*`, `read*`, or `format*` for inspecting representations, and `compute*` for derived values. Reserve
  `resolve*` for domain decisions such as establishing bindings or identities. Context alone does not make a search
  a resolution step. Name extraction and resolution helpers for the operation and its result. Document validation
  separately and keep caller interpretations such as candidate status out of extraction names. Name private
  validation-only helpers `validate*` and return `void`.
- For new or substantially revised methods, order parameters from broadest context to owner or target, names,
  selection criteria, and options. Preserve framework override signatures and Lombok DTO constructor declaration order.
- A method should do only what its name describes. When a task has several steps, the method for the whole task
  calls them in order. For example, `sortMembersInFile` calls `parseSource` and then `sortMembers`.
  `parseSource` can call `parseDeclaration` because reading a declaration is part of parsing.
- Extract a helper when replacing a block of code with a named call makes the caller easier to read. If passing
  temporary values back and forth or adding fields to share them makes the code harder to follow, keep the block
  in the caller.
- When a processor class does several distinct jobs, split it by job. Document what each class does, what it needs,
  and what it produces. Pass the data it needs through its constructor or method parameters. Name the class that
  runs all the steps for the result it produces. Name each helper for its own job, such as `ImportTypeLookup` for
  a class that searches imports for a type.
- Choose the Java package for a class or helper method by checking which parts of the application use it in
  production. If only the parser uses a helper, keep it in the parser's package.
- If several processing stages use the same operation, put that operation in a shared package. For example, if the
  parser and sorter both use one method from a parser utility class, move just that method. Both callers should
  call the shared method directly. The shared code must remain independent of the stages that use it.
- A data model can stay in the package that creates its instances. For example, a parser can return a public model
  with a package-private constructor. The sorter can read the returned object, while only code in the parser's
  package can call its constructor.
- A consumer of prepared context retains only the fields it uses. Derive presence checks from retained collections.
  When only a predicate is needed and its value stays fixed for the consumer's lifetime, compute it in the constructor
  and retain just the result.
- Reduce complexity with helpers. Keep complexity checks enabled without raising thresholds or suppressing findings.
  Do not distort control flow or retain state holders solely to meet a method-count limit. For `PMD.TooManyMethods`,
  reuse suitable utilities or split by responsibility first. Document a narrow suppression only for a cohesive utility
  with no sensible split.

### Comments and workarounds

- Explain non-obvious regular expressions beside the pattern with matching rules and passing and failing examples.
- Explain external constraints beside the code they affect. Document the failure a guard prevents, including
  runtime or framework edge cases found during debugging and regressions from previously reverted simplifications.
- For non-obvious build/configuration workarounds such as dependency overrides for transitive vulnerabilities,
  document the reason, upstream component, and removal condition nearby. Retain TODOs for deferred work or dependency
  rechecks until the work is done or the stated condition has been verified.
- For a library workaround, record the input, pinned version, observed result or exception, and behavior that would
  allow removal. Attribute an internal cause only when verified. Recheck the original input after an upgrade.

## Build and verification

- Build and validate with JDK 21.
- When changing a shared Maven build-resource path, verify that Maven finds the resource when run from both the
  repository root and the affected module directory.
- Limit automatic test runs to changed modules. Skip tests of unchanged prerequisites. The user runs full-project
  verification (`mvn -B -ntp verify`). Run it only on explicit request for the current task.
- Use cross-platform Java/JVM tools or Maven plugins for builds, tests, coverage, and quality gates. Exclude shell and
  batch scripts from these tasks. Use existing Maven plugins and JaCoCo for collection, reports, and supported checks.
  Document limitations and unreachable branches instead of adding custom coverage-report parsers or counters.
- Keep one-off measurements and diagnostic artifacts in `target/`. Add permanent tools only on explicit request.

## Test conventions

These conventions apply to tests in every Maven module.

### Tools, naming, and visibility

- Use JUnit Jupiter and AssertJ. Prefer `assertThat(...)` for value assertions. Exclude
  `org.junit.jupiter.api.Assertions.*` from new and updated tests. Make failed expectations clear in names and messages.
- Name every executable test method with exactly three segments, `subject_condition_expectedResult`. Identify the
  production method, command, or feature, the minimal relevant precondition or input shape, and the observable outcome.
  Omit filler such as `should`, `when`, `then`, or `must` and vague terms such as `works`, `ok`, or `smoke1`.
  Name lifecycle methods and helpers using ordinary Java conventions, for example `setUp` or `tearDown`.
- Prefer `<ProductionClassName>Test` for unit tests and `<FeatureOrScenarioName>Test` for pipeline integration tests.
  Test class and main Java fixture names must convey the behavior independently of directory and package names.
  Give different scenarios distinct main fixture names and match each `input/` name to its `expected/` counterpart.
- Prefer `@Nested` classes for related scenarios and parameterized tests when they reduce repetition and clarify the
  cases.
- Use package-private visibility for test classes, including `@Nested` classes, and for Jupiter test and lifecycle
  methods. This includes `@Test`, `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate`,
  `@BeforeEach`, `@AfterEach`, `@BeforeAll`, and `@AfterAll`. Test and lifecycle methods cannot be private. Use
  public visibility only for a documented technical requirement, such as an extension requiring external access.
- Keep helpers, constants, and nested helper types private to their test class. Utilities shared by tests in the
  same package may be package-private. For package-private production constructors used by tests in another package,
  prefer a dedicated test creator in the production package.

### Test bodies

- Use contiguous `// Given`, `// When`, and `// Then` blocks for tests with multiple phases. Start the first block
  immediately after the opening brace. Separate blocks, including combined blocks, with exactly one blank line.
  Keep each block free of internal blank lines.
- Start test-specific setup with a standalone `// Given`, even when setup is a single assignment. Include prior
  calls, snapshots, and expected values in that block. Limit `// When` to the tested invocation and any result
  assignment. Put assertions in `// Then`.
- Omit phase comments when the entire test is a single step, such as a direct call to a shared scenario check.
  After setup, an exception assertion that performs the tested invocation may use `// When / Then`.

### Fixtures and resources

- Keep original, expected, and configuration fixtures in descriptive scenario directories under
  `src/test/resources/test-cases/**`. Store nontrivial multiline YAML, JSON, XML, Java, and expected-output text
  there even when a test copies it to a temporary file. Keep an inline snippet only for a tiny one-off where
  extracting a file would hinder readability.
- Put Java fixtures that require build-time compilation under `valid/`. Compile every Java fixture there during the
  build. Keep other valid Java inputs compilable and use `invalid/` for negative cases that may fail compilation.
  Prefer self-contained, single-file fixtures depending only on the JDK. Keep multi-file fixtures in one scenario
  directory. Write test output to `@TempDir` or `target/`. Treat `src/test/resources` as read-only during tests.
- Read or copy fixtures through shared resource helpers. Prefer `ClassLoader.getResourceAsStream` with a path
  relative to the classpath root. A leading `/` denotes an absolute resource with `Class#getResourceAsStream`.
  Prefer typed resource identifiers such as `URL`. Resolve files within a directory through a dedicated helper and
  avoid deprecated URL constructors.

### Scenario tests

- Before adding a scenario, check how the module's existing runner discovers fixtures, loads configuration, and
  verifies results, including compilation, output comparisons, and repeated runs where supported. Express scenarios
  it supports as fixtures and reuse its checks. Add a separate Java test only for a contract the runner cannot exercise.


### Shared setup and class layout

- Initialize expensive or repetitive setup shared by tests once per class. Use `@BeforeAll` for expensive or multi-step
  work such as loading fixtures, compiling config, parsing, sorting, or serialization, even when wrapped in a helper.
  Keep prepared data in ordinary fields, preferably instance fields when the lifecycle permits. Use `private final`
  fields when safe per-instance initialization suffices.
- Use `@TestInstance(TestInstance.Lifecycle.PER_CLASS)` for a non-static `@BeforeAll`. Make `@MethodSource` providers
  non-static when they use state prepared by that method. If the code under test can mutate an object, copy an immutable
  base per test or initialize fresh state in `@BeforeEach`.
- Reserve `private static final` constants for simple fixed values such as strings, numbers, enums, and small literal
  collections. Fixed `Path` or `URL` fixture locations also belong in constants initialized through resource helpers.
  Resolving a location alone requires no lifecycle method or mutable field.
- Keep ordinary fields, `@TempDir`, and a few obvious constants at the top. When many shared constants obscure the
  tests, group those constants in a private nested `Constants` class after the tests. Keep computed fixtures and
  prepared state in ordinary fields even when immutable. Group related fields and constants together, using blank
  lines only between semantic groups, including in test utilities.
- Place private static helpers and test-only utility code after the tests and any `Constants` class.

### Reuse and assertions

- Prefer production parsers, converters, compilers, and factories over test-only reimplementations. When adding,
  refactoring, or cleaning up tests, search for existing shared test utilities before copying code. Extract repeated
  or reusable fragments into shared test utility classes.
- Keep every test helper small and single-purpose, including private helpers used by only one test.
- Compare tests and fixtures by input conditions, observable expectations, and regressions detected. Before removing a
  duplicate, identify its remaining coverage and transfer unique assertions. Keep distinct boundary conditions even
  when their output or execution path coincides.
- Do not add a test whose sole purpose is to test a test-only utility class or helper method. Exercise these helpers
  through the unit and integration tests that use them. If a helper warrants dedicated tests, simplify it or move
  the logic into production. Prefer Lombok `@NonNull` for null checks on non-private parameters over
  `Objects.requireNonNull(...)`.
- Use assertions for the test contract and expected results. Utility methods must never call `fail(...)` or use
  assertions for control flow. Throw descriptive exceptions for setup failures, using `IllegalArgumentException` for
  invalid input, `IllegalStateException` for unexpected state, and `UncheckedIOException` for I/O failures.
- Test returned collection views through their write protection and processing behavior. Test independence from
  later mutations only when the algorithm requires a separate copy.
- Prefer `findXxx(...)` returning `Optional<T>` when presence or absence is a product expectation, and assert it in
  `// Then`. Prefer `requireXxx(...)` returning `T` and throwing `IllegalStateException` when a missing or ambiguous
  result indicates a broken fixture or setup.
