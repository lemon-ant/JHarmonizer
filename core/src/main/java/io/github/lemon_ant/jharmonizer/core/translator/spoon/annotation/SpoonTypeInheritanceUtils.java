// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Queue;
import java.util.Set;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NonNull;
import lombok.Value;
import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtRecord;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.ModifierKind;
import spoon.reflect.reference.CtTypeReference;

/** Looks up inherited member types through superclass and superinterface declarations available in one source file. */
@UtilityClass
class SpoonTypeInheritanceUtils {
    private static final int MAX_UNAMBIGUOUS_DECLARATIONS = 1;

    /**
     * Finds a uniquely inherited member type in the available parent declarations. A matching declaration closes
     * its branch. Private members contribute no candidate. An unavailable parent on an open branch blocks lookup.
     * @param compilationUnit original Spoon model of the source file
     * @param ownerType type whose inherited members are searched
     * @param memberTypeName simple name of the inherited member type
     * @return a unique declaration, a conclusive miss, or an unresolved result for an unavailable or ambiguous search
     */
    @NonNull
    static InheritedMemberTypeLookupResult findInheritedMemberTypeDeclaration(
            @NonNull CtCompilationUnit compilationUnit, @NonNull CtType<?> ownerType, @NonNull String memberTypeName) {
        Queue<CtTypeReference<?>> parentTypesToVisit = new ArrayDeque<>();
        streamParentTypeReferences(ownerType).forEach(parentTypesToVisit::add);
        // Different parent references can resolve to the same declaration in this source model.
        // Spoon's structural equals can treat two owners' empty @interface Tag {} declarations as equal.
        Set<CtType<?>> expandedTypeDeclarations = Collections.newSetFromMap(new IdentityHashMap<>());
        expandedTypeDeclarations.add(ownerType);
        Set<CtType<?>> inheritedDeclarations = Collections.newSetFromMap(new IdentityHashMap<>());
        while (!parentTypesToVisit.isEmpty()) {
            CtType<?> parentDeclaration = findSrcParentTypeDeclaration(compilationUnit, parentTypesToVisit.remove());
            if (parentDeclaration == null) {
                return InheritedMemberTypeLookupResult.UNRESOLVED;
            }
            CtType<?> declaredMemberType = parentDeclaration.getNestedType(memberTypeName);
            if (declaredMemberType != null) {
                if (!declaredMemberType.hasModifier(ModifierKind.PRIVATE)) {
                    // interface Root { @interface Tag {} }
                    // interface Left extends Root {}
                    // interface Right extends Root {}
                    // class Owner implements Left, Right {}
                    // Looking up Owner.Tag queues Root once through Left and again through Right.
                    // Both visits return the same Root.Tag node, so the set contains one not duplicated declaration.
                    inheritedDeclarations.add(declaredMemberType);
                }
                // A private Parent.Inner is not inherited but still hides Grandparent.Inner (JLS 8.5).
                // Any direct declaration ends this branch; do not inspect its owner's ancestors.
                continue;
            }
            if (expandedTypeDeclarations.add(parentDeclaration)) {
                streamParentTypeReferences(parentDeclaration).forEach(parentTypesToVisit::add);
            }
        }
        return convertDeclarationsToLookupResult(inheritedDeclarations);
    }

    /** Converts distinct declarations into absence, one declaration, or ambiguity. */
    @NonNull
    private static InheritedMemberTypeLookupResult convertDeclarationsToLookupResult(
            Set<CtType<?>> inheritedDeclarations) {
        if (inheritedDeclarations.size() > MAX_UNAMBIGUOUS_DECLARATIONS) {
            return InheritedMemberTypeLookupResult.UNRESOLVED;
        }
        return inheritedDeclarations.stream()
                .findFirst()
                .map(inheritedDeclaration -> new InheritedMemberTypeLookupResult(inheritedDeclaration, false))
                .orElse(InheritedMemberTypeLookupResult.NOT_FOUND);
    }

    /** Accepts only parents belonging to the same original Spoon source-file model instance. */
    @Nullable
    @SuppressWarnings("PMD.CompareObjectsWithEquals")
    private static CtType<?> findSrcParentTypeDeclaration(
            CtCompilationUnit compilationUnit, CtTypeReference<?> parentTypeReference) {
        CtType<?> parentDeclaration = parentTypeReference.getDeclaration();
        return parentDeclaration != null
                        && !parentDeclaration.isShadow()
                        && parentDeclaration.getPosition().getCompilationUnit() == compilationUnit
                ? parentDeclaration
                : null;
    }

    /** Enumerates parents for inherited member-type lookup, excluding fixed Object/Enum/Record superclasses. */
    @NonNull
    private static Stream<CtTypeReference<?>> streamParentTypeReferences(CtType<?> srcType) {
        Stream<CtTypeReference<?>> superclass = Stream.<CtTypeReference<?>>ofNullable(srcType.getSuperclass())
                // These fixed ancestors cannot contribute the annotation types being resolved.
                .filter(parentType -> !srcType.isEnum()
                        && !(srcType instanceof CtRecord)
                        && !Object.class.getName().equals(parentType.getQualifiedName()));
        return Stream.concat(srcType.getSuperInterfaces().stream(), superclass);
    }

    /** A unique inherited declaration, a conclusive miss, or an unresolved inheritance search. */
    @Value
    @Getter(AccessLevel.PACKAGE)
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    static class InheritedMemberTypeLookupResult {

        @NonNull
        private static final InheritedMemberTypeLookupResult NOT_FOUND =
                new InheritedMemberTypeLookupResult(null, false);

        @NonNull
        private static final InheritedMemberTypeLookupResult UNRESOLVED =
                new InheritedMemberTypeLookupResult(null, true);

        @Nullable
        CtType<?> declaration;

        boolean unresolved;
    }
}
