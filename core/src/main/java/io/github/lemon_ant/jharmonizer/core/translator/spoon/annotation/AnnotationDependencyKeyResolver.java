// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation;

import static io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.AnnotationDependencyKeyUtils.formatUnconfirmedGroupKey;
import static io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.SpoonTypeNameUtils.formatCanonicalTypeName;

import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonTypeTreeUtils;
import java.lang.annotation.Repeatable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.NonNull;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtFieldRead;
import spoon.reflect.code.CtTypeAccess;
import spoon.reflect.cu.SourcePosition;
import spoon.reflect.declaration.CtAnnotation;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtType;
import spoon.reflect.reference.CtTypeReference;

/** Computes dependency keys from annotation-use names and repeatable relationships declared in one source file. */
final class AnnotationDependencyKeyResolver {

    @NonNull
    private final AnnotationTypeNameResolver annotationTypeNameResolver;

    /** Exact single-type import evidence shared with annotation-use lookup. */
    @NonNull
    private final Set<String> canonicalSingleImportedTypeNames;

    /** Top-level and member types declared in this source file, including ordinary types for kind validation. */
    @NonNull
    private final Map<String, CtType<?>> declaredTypesByCanonicalName;

    /**
     * Maps confirmed canonical annotation names to terminal group keys. Examples for a source file in package {@code p}:
     * <ul>
     *     <li>{@code @interface Marker {}} gives {@code p.Marker -> p.Marker}.</li>
     *     <li>{@code @Repeatable(Tags.class)} on {@code Tag} and {@code @Repeatable(TagGroups.class)} on
     *         {@code Tags} give {@code p.Tag -> p.TagGroups} and {@code p.Tags -> p.TagGroups}.
     *         The terminal container has the entry {@code p.TagGroups -> p.TagGroups}.</li>
     *     <li>{@code @Repeatable(library.Tags.class)} on {@code Tag}, without a declaration or exact import for
     *         {@code library.Tags}, gives {@code p.Tag -> ?.library.Tags}. The uncertain terminal is a value only.</li>
     * </ul>
     * An unconfirmed use such as {@code @library.Derived.Tag} returns {@code ?.library.Derived.Tag} directly.
     */
    @NonNull
    private final Map<String, String> rootGroupKeyByAnnotationCanonicalTypeName;

    /**
     * Prepares source declarations and repeatable relationships before scanning annotation uses.
     * @param compilationUnit original Spoon model of the source file
     */
    @SuppressWarnings("PMD.UseConcurrentHashMap")
    AnnotationDependencyKeyResolver(@NonNull CtCompilationUnit compilationUnit) {
        this.rootGroupKeyByAnnotationCanonicalTypeName = new HashMap<>();
        this.declaredTypesByCanonicalName = SpoonTypeTreeUtils.streamAllTypes(compilationUnit)
                .collect(Collectors.toUnmodifiableMap(
                        srcType -> formatCanonicalTypeName(srcType.getReference()), srcType -> srcType));
        SpoonTypeImportContext typeImportContext =
                SpoonImportUtils.collectTypeImportContext(compilationUnit, this.declaredTypesByCanonicalName);
        this.annotationTypeNameResolver = new AnnotationTypeNameResolver(compilationUnit, typeImportContext);
        this.canonicalSingleImportedTypeNames = typeImportContext.getCanonicalSingleTypeNames();
        // Discover every source repeatable relationship before scanning uses. In @Tags @Owner.Tag("direct"),
        // @Tags can supply defaulted values and @Owner.Tag can be unconfirmed. Neither use discovers Tag -> Tags.
        this.declaredTypesByCanonicalName.entrySet().stream()
                .filter(typeEntry -> typeEntry.getValue().isAnnotationType())
                .map(Map.Entry::getKey)
                .forEach(annotationCanonicalTypeName -> {
                    String rootGroupKey = resolveRootGroupKey(annotationCanonicalTypeName);
                    if (AnnotationDependencyKeyUtils.isConfirmedGroupKey(rootGroupKey)) {
                        // The traversal has established the terminal. Register it even if it is an imported
                        // container, so the collector can validate every confirmed key it receives.
                        this.rootGroupKeyByAnnotationCanonicalTypeName.putIfAbsent(rootGroupKey, rootGroupKey);
                    }
                });
    }

    /**
     * Expands the original keys of one adjacent annotation group using the file's repeatable relationships.
     * For {@code @Owner.Tags @p.Sample.Owner.Tag("direct")}, suppose the first use is confirmed and the second is
     * unconfirmed. The input is {@code [{p.Sample.Owner.Tags}, {?.p.Sample.Owner.Tag}]}. The source declaration
     * {@code @Repeatable(Tags.class)} on {@code Owner.Tag} yields
     * {@code [{p.Sample.Owner.Tags}, {?.p.Sample.Owner.Tag, p.Sample.Owner.Tags}]}.
     * @param groupKeysPerAnnotationInSrcOrder read-only list of read-only key sets, one per outer annotation,
     *                                       including keys from its nested arguments
     * @return read-only key sets in the original annotation order
     */
    @NonNull
    List<Set<String>> collectConservativeOrderPreservationGroupKeys(
            @NonNull List<Set<String>> groupKeysPerAnnotationInSrcOrder) {
        return AnnotationOrderPreservationKeyCollector.collect(
                rootGroupKeyByAnnotationCanonicalTypeName, groupKeysPerAnnotationInSrcOrder);
    }

    /**
     * Selects a confirmed type's terminal key or prefixes the unconfirmed name with {@code ?.}.
     * Only confirmed names can select source repeatable metadata.
     * @param annotationSrcStartOffset source offset of the annotation's opening {@code @}
     * @param writtenAnnotationTypeName tokenized type name with the written qualification
     * @return original dependency key for the annotation use
     */
    @NonNull
    String resolveOriginalGroupKey(int annotationSrcStartOffset, @NonNull String writtenAnnotationTypeName) {
        AnnotationTypeNameResolution annotationTypeNameResolution =
                annotationTypeNameResolver.resolveAnnotationTypeName(
                        annotationSrcStartOffset, writtenAnnotationTypeName);
        String annotationTypeName = annotationTypeNameResolution.getAnnotationTypeName();
        if (annotationTypeNameResolution.isCanonicalTypeNameConfirmed()) {
            return resolveRootGroupKey(annotationTypeName);
        }
        return formatUnconfirmedGroupKey(annotationTypeName);
    }

    @NonNull
    private static IllegalStateException createInvalidRepeatableContainerException(
            CtAnnotation<?> repeatableAnnotation, String reason) {
        SourcePosition position = repeatableAnnotation.getPosition();
        String location = position.isValidPosition() ? " at source offset " + position.getSourceStart() : "";
        return new IllegalStateException("Invalid @Repeatable container" + location + ": " + reason);
    }

    @NonNull
    private static CtTypeReference<?> resolveRepeatableContainerType(CtAnnotation<?> repeatableAnnotation) {
        // Read the class literal from Spoon's AST to avoid loading container classes during evaluation.
        CtExpression<?> containerValue = repeatableAnnotation.getValues().get("value");
        // Spoon parses Tags.class as a field read named "class", with Tags in both declaring and target types.
        // References can be unresolved, but the parsed class-literal structure must remain intact.
        if (!(containerValue instanceof CtFieldRead<?> classLiteral)
                || classLiteral.getVariable() == null
                || !"class".equals(classLiteral.getVariable().getSimpleName())
                || !(classLiteral.getTarget() instanceof CtTypeAccess<?> typeAccess)) {
            throw createInvalidRepeatableContainerException(
                    repeatableAnnotation, "expected a parsed class literal such as Tags.class");
        }
        // In a parsed Tags.class literal, the separate declaring and target references must both denote Tags.
        return Optional.ofNullable(classLiteral.getVariable().getDeclaringType())
                .filter(containerType -> Objects.equals(containerType, typeAccess.getAccessedType()))
                .orElseThrow(() -> createInvalidRepeatableContainerException(
                        repeatableAnnotation, "missing or inconsistent class-literal type references"));
    }

    /**
     * Follows source {@code @Repeatable} links and checks for cycles during the traversal.
     * Source declarations and exact single-type imports confirm each next name. An unconfirmed name ends the
     * traversal with a {@code ?.} key. A confirmed type without source metadata is its own terminal key.
     */
    @NonNull
    private String computeRootGroupKey(String annotationCanonicalTypeName) {
        Set<String> traversedRepeatableTypeNames = new HashSet<>();
        String currentAnnotationCanonicalTypeName = annotationCanonicalTypeName;
        while (true) {
            Optional<CtAnnotation<?>> repeatableAnnotation = Optional.ofNullable(
                            declaredTypesByCanonicalName.get(currentAnnotationCanonicalTypeName))
                    .map(SpoonTypeNameUtils::requireAnnotationTypeDeclaration)
                    .flatMap(annotationDeclaration -> annotationDeclaration.getAnnotations().stream()
                            .filter(metaAnnotation -> Repeatable.class
                                    .getName()
                                    .equals(formatCanonicalTypeName(metaAnnotation.getAnnotationType())))
                            .findFirst());
            if (repeatableAnnotation.isEmpty()) {
                return currentAnnotationCanonicalTypeName;
            }
            if (!traversedRepeatableTypeNames.add(currentAnnotationCanonicalTypeName)) {
                throw createInvalidRepeatableContainerException(
                        repeatableAnnotation.get(),
                        "cyclic container relationship for " + currentAnnotationCanonicalTypeName);
            }
            CtTypeReference<?> containerType = resolveRepeatableContainerType(repeatableAnnotation.get());
            String containerTypeName = formatCanonicalTypeName(containerType);
            // A formatted Spoon reference can still be an inherited owner alias such as Derived.Tags.
            if (!declaredTypesByCanonicalName.containsKey(containerTypeName)
                    && !canonicalSingleImportedTypeNames.contains(containerTypeName)) {
                return formatUnconfirmedGroupKey(containerTypeName);
            }
            currentAnnotationCanonicalTypeName = containerTypeName;
        }
    }

    @NonNull
    private String resolveRootGroupKey(String annotationCanonicalTypeName) {
        return rootGroupKeyByAnnotationCanonicalTypeName.computeIfAbsent(
                annotationCanonicalTypeName, this::computeRootGroupKey);
    }
}
