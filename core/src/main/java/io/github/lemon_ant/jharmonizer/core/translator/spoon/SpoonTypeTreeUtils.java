// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator.spoon;

import static io.github.lemon_ant.jharmonizer.core.spoon.SpoonTypeUtils.streamExplicitSrcTypeMembers;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import spoon.reflect.cu.SourcePosition;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtTypeMember;
import spoon.reflect.declaration.CtTypeParameter;
import spoon.reflect.visitor.filter.TypeFilter;

/** Traverses Spoon type declarations and identifies enclosing types by their reported source ranges. */
@UtilityClass
public class SpoonTypeTreeUtils {

    @NonNull
    private static final TypeFilter<CtType<?>> TYPE_FILTER = new TypeFilter<>(CtType.class);

    /**
     * Finds types whose valid ranges reported by Spoon contain the given offset.
     * @param srcTypes type declarations from one source file
     * @param srcOffset source offset to locate
     * @return unmodifiable list ordered by decreasing reported start, so inner types usually precede outer types
     */
    @NonNull
    public static List<CtType<?>> collectEnclosingSrcTypes(@NonNull List<CtType<?>> srcTypes, int srcOffset) {
        return srcTypes.stream()
                .filter(srcType -> {
                    SourcePosition position = srcType.getPosition();
                    return position.isValidPosition()
                            && position.getSourceStart() <= srcOffset
                            && srcOffset <= position.getSourceEnd();
                })
                .sorted(Comparator.comparingInt(
                        srcType -> -srcType.getPosition().getSourceStart()))
                .toList();
    }

    /**
     * Collects top-level, member, local, and anonymous type declarations in one source file.
     * The source-file model's {@code getDeclaredTypes()} supplies only top-level roots. Spoon's
     * {@code getElements()} includes each root and descends into its AST, including method bodies and
     * expressions that can contain local or anonymous classes.
     * Spoon also models generic parameters such as {@code T} in {@code Box<T>} as {@code CtType} nodes.
     * The collection excludes these parameters, which have no type body.
     * @param compilationUnit original Spoon model of the source file
     * @return unmodifiable list of types in Spoon traversal order
     */
    @NonNull
    public static List<CtType<?>> collectSrcTypesIncludingLocalAndAnonymousClasses(
            @NonNull CtCompilationUnit compilationUnit) {
        return compilationUnit.getDeclaredTypes().stream()
                .flatMap(rootType -> rootType.getElements(TYPE_FILTER).stream())
                .filter(srcType -> !(srcType instanceof CtTypeParameter))
                .toList();
    }

    /**
     * Streams top-level and member types through direct declaration nesting, excluding local and anonymous classes.
     * @param compilationUnit Spoon model of the source file to inspect
     * @return top-level/member declarations in nesting order, without collecting an intermediate list
     */
    @NonNull
    public static Stream<CtType<?>> streamTopLevelAndMemberTypes(@NonNull CtCompilationUnit compilationUnit) {
        return compilationUnit.getDeclaredTypes().stream()
                .flatMap(SpoonTypeTreeUtils::streamTypeAndMemberTypesRecursively);
    }

    /**
     * Checks whether the source-file model has no sortable type declarations.
     * @param compilationUnit Spoon model of the source file to inspect
     * @return {@code true} when the unit is not TYPE_DECLARATION or has no declared types
     */
    static boolean hasNoDeclaredTypes(@NonNull CtCompilationUnit compilationUnit) {
        return compilationUnit.getUnitType() != CtCompilationUnit.UNIT_TYPE.TYPE_DECLARATION
                || compilationUnit.getDeclaredTypes().isEmpty();
    }

    /**
     * Streams top-level types and their explicit, source-positioned members in current declaration-list order.
     * @param compilationUnit Spoon model of the source file to inspect
     * @return types and members, recursively descending into member types
     */
    @NonNull
    static Stream<CtTypeMember> streamTypesAndExplicitMembersInDeclarationOrder(
            @NonNull CtCompilationUnit compilationUnit) {
        return compilationUnit.getDeclaredTypes().stream()
                .flatMap(SpoonTypeTreeUtils::streamTypeAndExplicitMembersRecursively);
    }

    /**
     * Current order for a type: the type, then its members as they are in lists; recurse for nested types.
     */
    @NonNull
    private static Stream<CtTypeMember> streamTypeAndExplicitMembersRecursively(CtType<?> ownerType) {
        Stream<CtTypeMember> self = Stream.of(ownerType);
        Stream<CtTypeMember> membersAndNested = streamExplicitSrcTypeMembers(ownerType)
                .flatMap(member -> {
                    if (member instanceof CtType<?> nestedType) {
                        // include the nested type declaration, then descend into its own members
                        return streamTypeAndExplicitMembersRecursively(nestedType);
                    }
                    return Stream.of(member);
                });
        return Stream.concat(self, membersAndNested);
    }

    @NonNull
    private static Stream<CtType<?>> streamTypeAndMemberTypesRecursively(CtType<?> type) {
        return Stream.concat(
                Stream.of(type),
                type.getNestedTypes().stream().flatMap(SpoonTypeTreeUtils::streamTypeAndMemberTypesRecursively));
    }
}
