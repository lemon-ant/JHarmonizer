// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.sorter.spoon.dependency_graph;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import lombok.Value;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import spoon.reflect.code.CtAssignment;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtFieldAccess;
import spoon.reflect.code.CtFieldRead;
import spoon.reflect.code.CtFieldWrite;
import spoon.reflect.code.CtLambda;
import spoon.reflect.code.CtNewClass;
import spoon.reflect.code.CtOperatorAssignment;
import spoon.reflect.cu.SourcePosition;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtEnumValue;
import spoon.reflect.declaration.CtField;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtTypeMember;
import spoon.reflect.visitor.filter.TypeFilter;

@UtilityClass
@Slf4j
class DeclaringTypeFieldReferenceUtils {

    /**
     * Finds the fields read by member.
     * @param member the member
     * @param memberAstRoot the member ast root
     * @return the matching fields read by member
     */
    @NonNull
    static Set<CtField<?>> findFieldsReadByMember(@NonNull CtTypeMember member, @NonNull CtElement memberAstRoot) {
        CtType<?> declaringType = requireDeclaringType(member);
        return streamFieldAccessesInSameType(memberAstRoot, declaringType, CtFieldRead.class)
                .map(fieldAccess -> (CtField<?>) fieldAccess.getVariable().getDeclaration())
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Finds the fields written by member.
     * @param member the member
     * @param memberAstRoot the member ast root
     * @return the matching fields written by member
     */
    @NonNull
    static Set<CtField<?>> findFieldsWrittenByMember(@NonNull CtTypeMember member, @NonNull CtElement memberAstRoot) {
        CtType<?> declaringType = requireDeclaringType(member);
        return streamFieldAccessesInSameType(memberAstRoot, declaringType, CtFieldWrite.class)
                .map(fieldAccess -> (CtField<?>) fieldAccess.getVariable().getDeclaration())
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Attempts to partially evaluate an expression.
     *
     * @param expression the expression to evaluate
     * @return partially evaluated expression, or empty when Spoon/runtime failures prevent safe folding
     */
    @NonNull
    @SuppressWarnings({"PMD.AvoidCatchingGenericException", "PMD.GuardLogStatement"})
    static Optional<CtExpression<?>> findPartiallyEvaluatedExpression(@NonNull CtExpression<?> expression) {
        // TODO(Spoon 11.5.0): partiallyEvaluate() recurses through the nested anonymous classes in regression 03
        // until it throws StackOverflowError. Skip folding expressions containing CtNewClass so dependency analysis
        // can continue. Remove the guard once evaluation completes on the EMPTY_STRING_SELECTOR initializer.
        if (!expression.getElements(new TypeFilter<>(CtNewClass.class)).isEmpty()) {
            return Optional.empty();
        }

        try {
            return Optional.of(expression.partiallyEvaluate());
        } catch (RuntimeException exception) {
            // TODO(Spoon 11.5.0): In no-classpath regression 01, evaluating the self-type class literal calls
            // getActualClass() and throws SpoonClassNotFoundException. In regression 04, Map.of uses a statically
            // imported field whose declaring type is null. Dereferencing it throws NullPointerException.
            // Leave the value unproven. Narrow the catch once both initializers can be evaluated without throwing.
            log.trace(
                    "Failed to partially evaluate field initializer expression at {} ({}: {}). "
                            + "Falling back to raw expression.",
                    expression.getPosition(),
                    exception.getClass().getSimpleName(),
                    exception.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Finds same-type field accesses that target fields declared before the dependent member in source order,
     * or all same-type field accesses when relaxed mode is off.
     *
     * @param dependentMember the dependent member
     * @param dependentMemberAstRoot the AST root to scan for field accesses
     * @param relaxedForwardReferences when {@code true}, only fields declared before the member are included;
     *     when {@code false}, all same-type field accesses are included
     * @return the matching field accesses
     */
    @NonNull
    static Set<ReferencedFieldAccess> findReferencedFieldAccesses(
            @NonNull CtTypeMember dependentMember,
            @NonNull CtElement dependentMemberAstRoot,
            boolean relaxedForwardReferences) {
        CtType<?> declaringType = requireDeclaringType(dependentMember);

        return streamFieldAccessesInSameType(dependentMemberAstRoot, declaringType, CtFieldAccess.class)
                .filter(fieldAccess -> !isPureWriteOnlyAssignment(fieldAccess))
                .map(fieldAccess -> new ReferencedFieldAccess(
                        fieldAccess, (CtField<?>) fieldAccess.getVariable().getDeclaration()))
                // In relaxed mode, only include fields declared before the dependent (position-guarded).
                // In strict mode (relaxedForwardReferences=false), include all field accesses regardless of position.
                .filter(referencedFieldAccess -> !relaxedForwardReferences
                        || isProviderDeclaredBeforeDependentMember(
                                referencedFieldAccess.getProviderField(), dependentMember))
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Returns whether the field access uses simple-name (implicit) syntax rather than a qualified target.
     *
     * <p>Simple-name accesses (e.g., {@code FIELD}) are subject to Java's forward-reference restriction
     * inside field initializers and initializer blocks, so they must be tracked as ordering dependencies.
     * Qualified accesses (e.g., {@code ClassName.FIELD} or {@code this.field}) are not restricted.
     *
     * @param fieldAccess the field access to inspect
     * @return {@code true} for simple-name (implicit-target) accesses; otherwise {@code false}
     */
    static boolean isImplicitFieldAccess(@NonNull CtFieldAccess<?> fieldAccess) {
        return fieldAccess.getTarget() == null || fieldAccess.getTarget().isImplicit();
    }

    /**
     * Performs the require declaring type.
     * @param typeMember the type member
     * @return the result
     */
    @NonNull
    static CtType<?> requireDeclaringType(@NonNull CtTypeMember typeMember) {
        CtType<?> declaringType = typeMember.getDeclaringType();
        if (declaringType != null) {
            return declaringType;
        }

        SourcePosition memberPosition = typeMember.getPosition();

        throw new IllegalStateException(
                "Expected type member to have declaring type (member must come from CtType.getTypeMembers()). "
                        + "typeMember=" + typeMember.getShortRepresentation()
                        + ", position=" + memberPosition);
    }

    /**
     * Performs the require source start.
     * @param typeMember the type member
     * @return the result
     */
    static int requireSrcStart(@NonNull CtTypeMember typeMember) {
        SourcePosition memberPosition = typeMember.getPosition();
        if (memberPosition != null && memberPosition.isValidPosition()) {
            return memberPosition.getSourceStart();
        }

        throw new IllegalStateException(
                "Expected type member to have a valid SourcePosition (member must come from parsed source and "
                        + "CtType.getTypeMembers()). "
                        + "typeMember=" + typeMember.getShortRepresentation()
                        + ", position=" + memberPosition);
    }

    @SuppressWarnings("PMD.CompareObjectsWithEquals")
    private static boolean isFieldDeclaredInType(CtField<?> field, CtType<?> declaringType) {
        return field.getDeclaringType() == declaringType;
    }

    @SuppressWarnings("PMD.CompareObjectsWithEquals")
    private static boolean isInDeclaringTypeScope(
            CtType<?> declaringType, CtElement initializerAstRoot, CtFieldAccess<?> fieldAccess) {
        // Java forward-reference restriction inside initializers distinguishes access kinds:
        // - Simple-name (implicit) accesses inside a lambda body ARE subject to the restriction.
        // - Qualified accesses (e.g., ClassName.field or this.field) inside a lambda body are NOT
        //   subject to the restriction (verified experimentally: both compile as forward references).
        // - Anonymous/inner class member bodies belong to a different class scope and are never restricted.
        boolean implicitAccess = isImplicitFieldAccess(fieldAccess);
        CtElement currentParent = fieldAccess.getParent();

        while (currentParent != null) {
            // A qualified (non-implicit) access inside a lambda body does not violate the forward-reference
            // restriction, so it does not contribute to ordering dependencies.
            if (currentParent instanceof CtLambda<?> && !implicitAccess) {
                return false;
            }

            // An access inside an anonymous or inner class body belongs to a different class scope
            // and is never a forward-reference restriction for the enclosing declaring type.
            if (currentParent instanceof CtType<?> parentType && parentType != declaringType) {
                return false;
            }

            // Reached the root of the initializer subtree being scanned — the access is in scope.
            if (currentParent == initializerAstRoot) {
                return true;
            }

            currentParent = currentParent.getParent();
        }

        return false;
    }

    private static boolean isProviderDeclaredBeforeDependentMember(
            CtTypeMember providerMember, CtTypeMember dependentMember) {
        int dependentSrcStart = requireSrcStart(dependentMember);
        int providerSrcStart = requireSrcStart(providerMember);
        return providerSrcStart < dependentSrcStart;
    }

    @SuppressWarnings("PMD.CompareObjectsWithEquals")
    private static boolean isPureWriteOnlyAssignment(CtFieldAccess<?> fieldAccess) {
        if (!(fieldAccess instanceof CtFieldWrite<?>)) {
            return false;
        }

        CtElement parent = fieldAccess.getParent();
        if (!(parent instanceof CtAssignment<?, ?> assignment) || parent instanceof CtOperatorAssignment<?, ?>) {
            return false;
        }

        return assignment.getAssigned() == fieldAccess;
    }

    @NonNull
    private static <T extends CtFieldAccess<?>> Stream<T> streamFieldAccessesInSameType(
            CtElement memberAstRoot, CtType<?> declaringType, Class<T> fieldAccessClass) {
        TypeFilter<T> fieldAccessTypeFilter = new TypeFilter<>(fieldAccessClass);
        return memberAstRoot.getElements(fieldAccessTypeFilter).stream()
                .filter(fieldAccess -> !(fieldAccess.getVariable().getDeclaration() instanceof CtEnumValue<?>))
                .filter(fieldAccess -> isInDeclaringTypeScope(declaringType, memberAstRoot, fieldAccess))
                .filter(fieldAccess -> Optional.ofNullable(
                                fieldAccess.getVariable().getDeclaration())
                        .map(field -> isFieldDeclaredInType(field, declaringType))
                        .orElse(false));
    }

    @Value
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    static class ReferencedFieldAccess {

        @NonNull
        CtFieldAccess<?> fieldAccess;

        @NonNull
        CtField<?> providerField;
    }
}
